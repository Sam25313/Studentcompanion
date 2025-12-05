import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.ktx.auth
import com.google.firebase.auth.ktx.signInAnonymously
import com.google.firebase.auth.ktx.signInWithCustomToken
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ktx.firestore
import com.google.firebase.ktx.Firebase
import com.google.gson.Gson
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID

// --- Global Firebase and Application Initialization ---

// Global variables provided by the execution environment
private val appId = if (::__app_id.isInitialized) __app_id else "default-student-app"
private val firebaseConfigString = if (::__firebase_config.isInitialized) __firebase_config else "{}"
private val initialAuthToken = if (::__initial_auth_token.isInitialized) __initialAuthToken else null

// Parse Firebase configuration (simple way for demonstration)
private val firebaseConfig: Map<String, String> = try {
    Gson().fromJson(firebaseConfigString, Map::class.java) as Map<String, String>
} catch (e: Exception) {
    println("Error parsing firebase config: $e")
    emptyMap()
}

// Global Firebase service instances (initialized in the Composable's LaunchedEffect)
lateinit var db: FirebaseFirestore
lateinit var auth: FirebaseAuth

// --- Navigation Routes ---
object Routes {
    const val SPLASH = "splash" // New splash screen route
    const val LOGIN = "login"
    const val SIGNUP = "signup"
    const val HOME = "home"
}

/**
 * Main application entry point and root navigation host.
 */
@Composable
fun App() {
    val navController = rememberNavController()
    var isFirebaseInitialized by remember { mutableStateOf(false) }
    var currentUserId by remember { mutableStateOf<String?>(null) }
    var isAuthUserLoggedIn by remember { mutableStateOf(false) } // State to track non-anonymous login status
    val coroutineScope = rememberCoroutineScope()

    // 1. Firebase Initialization and Authentication Setup
    LaunchedEffect(Unit) {
        try {
            // Initialize Firebase App if not already done
            if (FirebaseApp.getApps().isEmpty()) {
                println("Simulating Firebase initialization...")
            }

            // Get service instances
            auth = Firebase.auth
            db = Firebase.firestore

            // Authenticate user using the provided token or anonymously
            val user = if (initialAuthToken != null) {
                // Custom token sign-in for authenticated users
                val result = auth.signInWithCustomToken(initialAuthToken).await()
                result.user
            } else {
                // Anonymous sign-in for unauthenticated users (required for Firestore access)
                val result = auth.signInAnonymously().await()
                result.user
            }

            currentUserId = user?.uid ?: UUID.randomUUID().toString()

            // Determine if the user is a non-anonymous authenticated user
            isAuthUserLoggedIn = auth.currentUser != null && !auth.currentUser!!.isAnonymous

            isFirebaseInitialized = true
            println("Firebase initialized. User ID: $currentUserId. Logged In: $isAuthUserLoggedIn")
        } catch (e: Exception) {
            println("Firebase Initialization/Authentication Error: $e")
            isFirebaseInitialized = true
        }
    }

    // 2. Theme and UI Shell
    MaterialTheme(colorScheme = lightColorScheme(
        primary = Color(0xFF1976D2), // KSTVET Primary: Deep Blue/Navy
        secondary = Color(0xFF4CAF50), // KSTVET Secondary: Professional Green
        background = Color(0xFFF5F5F5), // Light Gray Background
        surface = Color.White
    )) {
        Scaffold(
            topBar = {
                // Only show TopBar on main screens, not on Splash or Auth screens
                if (navController.currentDestination?.route == Routes.HOME) {
                    CenterAlignedTopAppBar(
                        title = { Text("Student Companion", fontWeight = FontWeight.Bold) },
                        colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            titleContentColor = Color.White
                        )
                    )
                }
            }
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .background(MaterialTheme.colorScheme.background)
            ) {
                // Set up navigation starting with the splash screen
                NavHost(navController, startDestination = Routes.SPLASH) {
                    composable(Routes.SPLASH) {
                        SplashScreen(
                            isAppReady = isFirebaseInitialized,
                            isUserAuthenticated = isAuthUserLoggedIn,
                            onSplashFinished = {
                                val startRoute = if (isAuthUserLoggedIn) Routes.HOME else Routes.LOGIN
                                navController.navigate(startRoute) { popUpTo(Routes.SPLASH) { inclusive = true } }
                            }
                        )
                    }
                    composable(Routes.LOGIN) {
                        LoginScreen(
                            onLoginSuccess = {
                                currentUserId = auth.currentUser?.uid
                                isAuthUserLoggedIn = true
                                navController.navigate(Routes.HOME) { popUpTo(Routes.LOGIN) { inclusive = true } }
                            },
                            onNavigateToSignup = { navController.navigate(Routes.SIGNUP) }
                        )
                    }
                    composable(Routes.SIGNUP) {
                        SignUpScreen(
                            onSignUpSuccess = {
                                currentUserId = auth.currentUser?.uid
                                isAuthUserLoggedIn = true
                                navController.navigate(Routes.HOME) { popUpTo(Routes.LOGIN) { inclusive = true } }
                            },
                            onNavigateToLogin = { navController.navigate(Routes.LOGIN) }
                        )
                    }
                    composable(Routes.HOME) {
                        HomeScreen(
                            currentUserId = currentUserId ?: "N/A",
                            onLogout = {
                                coroutineScope.launch {
                                    auth.signOut()
                                    isAuthUserLoggedIn = false
                                    navController.navigate(Routes.LOGIN) { popUpTo(Routes.HOME) { inclusive = true } }
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

// --- NEW SPLASH SCREEN ---

@Composable
fun SplashScreen(isAppReady: Boolean, isUserAuthenticated: Boolean, onSplashFinished: () -> Unit) {
    LaunchedEffect(isAppReady) {
        if (isAppReady) {
            // Ensure the splash screen is visible for a minimum of 1.5 seconds
            delay(1500L)
            onSplashFinished()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.primary), // Use primary color for splash background
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Filled.CheckCircle,
            contentDescription = "App Icon",
            modifier = Modifier.size(96.dp),
            tint = Color.White
        )
        Spacer(Modifier.height(24.dp))
        Text(
            "Student Companion",
            color = Color.White,
            fontSize = 40.sp,
            fontWeight = FontWeight.ExtraBold
        )
        Spacer(Modifier.height(8.dp))
        if (!isAppReady) {
            // Loading indicator while waiting for Firebase/Auth to initialize
            CircularProgressIndicator(color = Color.White)
            Spacer(Modifier.height(8.dp))
            Text("Loading resources...", color = Color.White.copy(alpha = 0.8f))
        }
    }
}


// --- AUTHENTICATION SCREENS (No change to logic, just location in file) ---

@Composable
fun LoginScreen(onLoginSuccess: () -> Unit, onNavigateToSignup: () -> Unit) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val coroutineScope = rememberCoroutineScope()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            "Welcome Back!",
            fontSize = 32.sp,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            "Sign in to access your resources.",
            fontSize = 16.sp,
            color = Color.Gray,
            modifier = Modifier.padding(bottom = 32.dp, top = 8.dp)
        )

        // Email Field
        OutlinedTextField(
            value = email,
            onValueChange = { email = it },
            label = { Text("Email") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            isError = errorMessage != null
        )
        Spacer(modifier = Modifier.height(16.dp))

        // Password Field
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("Password") },
            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            isError = errorMessage != null,
            trailingIcon = {
                val image = if (passwordVisible)
                    Icons.Filled.Visibility
                else Icons.Filled.VisibilityOff

                IconButton(onClick = { passwordVisible = !passwordVisible }) {
                    Icon(imageVector = image, contentDescription = if (passwordVisible) "Hide password" else "Show password")
                }
            }
        )

        // Error Message
        errorMessage?.let {
            Text(
                it,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
        Spacer(modifier = Modifier.height(24.dp))

        // Login Button
        Button(
            onClick = {
                if (email.isBlank() || password.isBlank()) {
                    errorMessage = "Please fill in all fields."
                    return@Button
                }
                isLoading = true
                errorMessage = null
                coroutineScope.launch {
                    try {
                        auth.signInWithEmailAndPassword(email, password).await()
                        onLoginSuccess()
                    } catch (e: Exception) {
                        errorMessage = "Login failed: Invalid credentials or check your connection."
                        println("Login Error: $e")
                    } finally {
                        isLoading = false
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().height(50.dp),
            enabled = !isLoading,
            shape = MaterialTheme.shapes.medium
        ) {
            if (isLoading) {
                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(24.dp))
            } else {
                Text("Log In", fontWeight = FontWeight.SemiBold)
            }
        }
        Spacer(modifier = Modifier.height(16.dp))

        // Navigate to Sign Up
        TextButton(onClick = onNavigateToSignup) {
            Text("Don't have an account? Sign Up", color = MaterialTheme.colorScheme.secondary)
        }
    }
}

@Composable
fun SignUpScreen(onSignUpSuccess: () -> Unit, onNavigateToLogin: () -> Unit) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val coroutineScope = rememberCoroutineScope()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            "Create Account",
            fontSize = 32.sp,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            "Join the Student Companion community.",
            fontSize = 16.sp,
            color = Color.Gray,
            modifier = Modifier.padding(bottom = 32.dp, top = 8.dp)
        )

        // Email Field
        OutlinedTextField(
            value = email,
            onValueChange = { email = it },
            label = { Text("Email") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            isError = errorMessage != null
        )
        Spacer(modifier = Modifier.height(16.dp))

        // Password Field
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("Password") },
            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            isError = errorMessage != null,
            trailingIcon = {
                val image = if (passwordVisible) Icons.Filled.Visibility else Icons.Filled.VisibilityOff
                IconButton(onClick = { passwordVisible = !passwordVisible }) {
                    Icon(imageVector = image, contentDescription = if (passwordVisible) "Hide password" else "Show password")
                }
            }
        )
        Spacer(modifier = Modifier.height(16.dp))

        // Confirm Password Field
        OutlinedTextField(
            value = confirmPassword,
            onValueChange = { confirmPassword = it },
            label = { Text("Confirm Password") },
            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            isError = errorMessage != null
        )

        // Error Message
        errorMessage?.let {
            Text(
                it,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
        Spacer(modifier = Modifier.height(24.dp))

        // Sign Up Button
        Button(
            onClick = {
                if (email.isBlank() || password.isBlank() || confirmPassword.isBlank()) {
                    errorMessage = "Please fill in all fields."
                    return@Button
                }
                if (password.length < 6) {
                    errorMessage = "Password must be at least 6 characters long."
                    return@Button
                }
                if (password != confirmPassword) {
                    errorMessage = "Passwords do not match."
                    return@Button
                }

                isLoading = true
                errorMessage = null
                coroutineScope.launch {
                    try {
                        auth.createUserWithEmailAndPassword(email, password).await()
                        onSignUpSuccess()
                    } catch (e: Exception) {
                        errorMessage = "Sign up failed: Email may be in use or is invalid."
                        println("Sign Up Error: $e")
                    } finally {
                        isLoading = false
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().height(50.dp),
            enabled = !isLoading,
            shape = MaterialTheme.shapes.medium
        ) {
            if (isLoading) {
                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(24.dp))
            } else {
                Text("Sign Up", fontWeight = FontWeight.SemiBold)
            }
        }
        Spacer(modifier = Modifier.height(16.dp))

        // Navigate to Log In
        TextButton(onClick = onNavigateToLogin) {
            Text("Already have an account? Log In", color = MaterialTheme.colorScheme.secondary)
        }
    }
}

// --- HOME SCREEN (No change to logic, just location in file) ---

@Composable
fun HomeScreen(currentUserId: String, onLogout: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
            // Changed background color to match the new scheme (lighter background)
            .background(Color(0xFFE3F2FD), shape = MaterialTheme.shapes.medium)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)
    ) {
        Text("Welcome to Student Companion!",
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary)

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("App ID: $appId", style = MaterialTheme.typography.bodySmall)
                Text("User ID: $currentUserId", style = MaterialTheme.typography.bodySmall)
                Spacer(modifier = Modifier.height(8.dp))
                Text("Authentication successful!", color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.Medium) // Use secondary for positive confirmation
                Text("Current Features: Placeholder UI (Next: Implement Auth and Features)", style = MaterialTheme.typography.bodyMedium)
            }
        }

        // Feature objectives as reminders
        Text("Your Objectives:", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
        listOf("1. Academic Resources (Notes, Timetable)", "2. Schedule Management (Reminders, Tasks)")
            .forEach { objective ->
                Text(objective, style = MaterialTheme.typography.bodyMedium)
            }

        Spacer(modifier = Modifier.height(24.dp))

        Button(
            onClick = onLogout,
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF44336)) // Red for Logout/Danger
        ) {
            Text("Logout")
        }
    }
}

// Helper function to simulate coroutine suspension (required for sign-in calls)
suspend fun <T> com.google.android.gms.tasks.Task<T>.await(): T {
    return kotlinx.coroutines.tasks.await()
}