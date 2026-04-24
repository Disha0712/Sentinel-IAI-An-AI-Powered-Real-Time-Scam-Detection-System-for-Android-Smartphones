// ============================================================
// FILE: app/src/main/java/com/sentinelx/auth/SessionManager.kt
// ============================================================
package com.sentinelx.auth

import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

object SessionManager {
    private val auth = FirebaseAuth.getInstance()

    fun isLoggedIn(): Boolean = auth.currentUser != null

    fun isEmailVerified(): Boolean = auth.currentUser?.isEmailVerified == true

    fun currentUID(): String? = auth.currentUser?.uid

    fun currentEmail(): String? = auth.currentUser?.email

    /** Gets a fresh Firebase ID token — USE THIS for all API calls, not a device_token */
    suspend fun getIdToken(): String? = suspendCancellableCoroutine { cont ->
        val user = auth.currentUser
        if (user == null) {
            cont.resume(null)
            return@suspendCancellableCoroutine
        }
        user.getIdToken(true)  // forceRefresh = true ensures token is never expired
            .addOnSuccessListener { result -> cont.resume(result.token) }
            .addOnFailureListener { cont.resume(null) }
    }

    fun signOut() = auth.signOut()
}


// ============================================================
// FILE: app/src/main/java/com/sentinelx/auth/AuthViewModel.kt
// ============================================================
package com.sentinelx.auth

import android.content.Context
import android.provider.Settings
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

sealed class AuthState {
    object LoggedIn : AuthState()
    object EmailNotVerified : AuthState()
    object VerificationEmailSent : AuthState()
    object PasswordResetSent : AuthState()
    object Loading : AuthState()
    data class Error(val message: String) : AuthState()
}

class AuthViewModel : ViewModel() {

    private val auth = FirebaseAuth.getInstance()
    private val firestore = FirebaseFirestore.getInstance()
    val authState = MutableLiveData<AuthState>()

    fun login(email: String, password: String) {
        if (email.isBlank() || password.isBlank()) {
            authState.value = AuthState.Error("Email and password are required")
            return
        }
        authState.value = AuthState.Loading
        viewModelScope.launch {
            try {
                auth.signInWithEmailAndPassword(email.trim(), password).await()

                // Reload user to get fresh email verification status
                auth.currentUser?.reload()?.await()

                if (SessionManager.isEmailVerified()) {
                    authState.postValue(AuthState.LoggedIn)
                } else {
                    authState.postValue(AuthState.EmailNotVerified)
                }
            } catch (e: Exception) {
                authState.postValue(AuthState.Error(e.message ?: "Login failed"))
            }
        }
    }

    fun signup(email: String, password: String, displayName: String, context: Context) {
        if (email.isBlank() || password.isBlank() || displayName.isBlank()) {
            authState.value = AuthState.Error("All fields are required")
            return
        }
        if (password.length < 8) {
            authState.value = AuthState.Error("Password must be at least 8 characters")
            return
        }
        authState.value = AuthState.Loading
        viewModelScope.launch {
            try {
                val result = auth.createUserWithEmailAndPassword(email.trim(), password).await()
                val uid = result.user!!.uid

                // Send verification email immediately
                result.user!!.sendEmailVerification().await()

                // Get device ID for binding
                val deviceId = Settings.Secure.getString(
                    context.contentResolver, Settings.Secure.ANDROID_ID
                )

                // Create Firestore user document
                firestore.collection("users").document(uid).set(
                    mapOf(
                        "email" to email.trim(),
                        "displayName" to displayName.trim(),
                        "deviceId" to deviceId,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "emailVerified" to false,
                        "planType" to "free",
                        "detectionEnabled" to true
                    )
                ).await()

                authState.postValue(AuthState.VerificationEmailSent)
            } catch (e: Exception) {
                authState.postValue(AuthState.Error(e.message ?: "Signup failed"))
            }
        }
    }

    fun resetPassword(email: String) {
        if (email.isBlank()) {
            authState.value = AuthState.Error("Enter your email address")
            return
        }
        authState.value = AuthState.Loading
        viewModelScope.launch {
            try {
                auth.sendPasswordResetEmail(email.trim()).await()
                authState.postValue(AuthState.PasswordResetSent)
            } catch (e: Exception) {
                authState.postValue(AuthState.Error(e.message ?: "Could not send reset email"))
            }
        }
    }

    fun resendVerificationEmail() {
        viewModelScope.launch {
            try {
                auth.currentUser?.sendEmailVerification()?.await()
                authState.postValue(AuthState.VerificationEmailSent)
            } catch (e: Exception) {
                authState.postValue(AuthState.Error("Could not resend email: ${e.message}"))
            }
        }
    }

    fun checkEmailVerified() {
        viewModelScope.launch {
            try {
                auth.currentUser?.reload()?.await()
                if (SessionManager.isEmailVerified()) {
                    // Update Firestore document
                    val uid = SessionManager.currentUID() ?: return@launch
                    firestore.collection("users").document(uid)
                        .update("emailVerified", true).await()
                    authState.postValue(AuthState.LoggedIn)
                } else {
                    authState.postValue(AuthState.EmailNotVerified)
                }
            } catch (e: Exception) {
                authState.postValue(AuthState.Error(e.message ?: "Verification check failed"))
            }
        }
    }

    fun signOut() {
        SessionManager.signOut()
    }
}


// ============================================================
// FILE: app/src/main/java/com/sentinelx/MainActivity.kt
// ============================================================
package com.sentinelx

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.sentinelx.auth.LoginActivity
import com.sentinelx.auth.SessionManager
import com.sentinelx.auth.EmailVerificationActivity

class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
    }

    override fun onStart() {
        super.onStart()
        enforceAuthGate()
    }

    private fun enforceAuthGate() {
        when {
            // Not logged in at all → go to login
            !SessionManager.isLoggedIn() -> {
                startActivity(Intent(this, LoginActivity::class.java))
                finish()
            }

            // Logged in but email not verified → verification screen
            // DETECTION IS BLOCKED until email is verified
            !SessionManager.isEmailVerified() -> {
                startActivity(Intent(this, EmailVerificationActivity::class.java))
                finish()
            }

            // Logged in and verified → proceed to dashboard
            // Main UI layout loads here (your existing dashboard design)
            else -> {
                setupDashboard()
            }
        }
    }

    private fun setupDashboard() {
        // Load your existing dashboard fragment/navigation
        // Dashboard connects to real Supabase data (see DashboardViewModel)
    }
}


// ============================================================
// FILE: app/src/main/java/com/sentinelx/auth/LoginActivity.kt
// ============================================================
package com.sentinelx.auth

import android.content.Intent
import android.os.Bundle
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import com.sentinelx.MainActivity

class LoginActivity : AppCompatActivity() {

    private val viewModel: AuthViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_login)  // YOUR existing login layout

        // If already logged in and verified, skip login
        if (SessionManager.isLoggedIn() && SessionManager.isEmailVerified()) {
            goToMain()
            return
        }

        setupObserver()
        setupClickListeners()
    }

    private fun setupObserver() {
        viewModel.authState.observe(this) { state ->
            when (state) {
                is AuthState.Loading -> showLoading(true)
                is AuthState.LoggedIn -> {
                    showLoading(false)
                    goToMain()
                }
                is AuthState.EmailNotVerified -> {
                    showLoading(false)
                    startActivity(Intent(this, EmailVerificationActivity::class.java))
                    finish()
                }
                is AuthState.VerificationEmailSent -> {
                    showLoading(false)
                    startActivity(Intent(this, EmailVerificationActivity::class.java))
                    finish()
                }
                is AuthState.PasswordResetSent -> {
                    showLoading(false)
                    showMessage("Password reset email sent. Check your inbox.")
                }
                is AuthState.Error -> {
                    showLoading(false)
                    showError(state.message)
                }
                else -> showLoading(false)
            }
        }
    }

    private fun setupClickListeners() {
        // Connect to YOUR existing UI elements by ID
        // Replace these IDs with your actual layout IDs

        // btnLogin.setOnClickListener {
        //     val email = etEmail.text.toString()
        //     val password = etPassword.text.toString()
        //     viewModel.login(email, password)
        // }

        // btnSignup.setOnClickListener {
        //     startActivity(Intent(this, SignupActivity::class.java))
        // }

        // tvForgotPassword.setOnClickListener {
        //     val email = etEmail.text.toString()
        //     viewModel.resetPassword(email)
        // }
    }

    private fun goToMain() {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }

    private fun showLoading(show: Boolean) {
        // progressBar.isVisible = show
        // btnLogin.isEnabled = !show
    }

    private fun showError(msg: String) {
        // Snackbar.make(root, msg, Snackbar.LENGTH_LONG).show()
    }

    private fun showMessage(msg: String) {
        // Snackbar.make(root, msg, Snackbar.LENGTH_LONG).show()
    }
}


// ============================================================
// FILE: app/src/main/java/com/sentinelx/auth/SignupActivity.kt
// ============================================================
package com.sentinelx.auth

import android.os.Bundle
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import android.content.Intent

class SignupActivity : AppCompatActivity() {

    private val viewModel: AuthViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_signup)  // YOUR existing signup layout

        viewModel.authState.observe(this) { state ->
            when (state) {
                is AuthState.Loading -> showLoading(true)
                is AuthState.VerificationEmailSent -> {
                    showLoading(false)
                    startActivity(Intent(this, EmailVerificationActivity::class.java))
                    finish()
                }
                is AuthState.Error -> {
                    showLoading(false)
                    showError(state.message)
                }
                else -> showLoading(false)
            }
        }

        // Connect to YOUR existing layout IDs:
        // btnSignup.setOnClickListener {
        //     viewModel.signup(
        //         email = etEmail.text.toString(),
        //         password = etPassword.text.toString(),
        //         displayName = etName.text.toString(),
        //         context = this
        //     )
        // }
    }

    private fun showLoading(show: Boolean) { /* connect to your progress bar */ }
    private fun showError(msg: String) { /* connect to your error text/snackbar */ }
}


// ============================================================
// FILE: app/src/main/java/com/sentinelx/auth/EmailVerificationActivity.kt
// ============================================================
package com.sentinelx.auth

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import com.sentinelx.MainActivity

class EmailVerificationActivity : AppCompatActivity() {

    private val viewModel: AuthViewModel by viewModels()
    private val checkHandler = Handler(Looper.getMainLooper())
    private val CHECK_INTERVAL_MS = 5000L  // Check every 5 seconds

    // Runnable that auto-checks if user verified email
    private val verificationChecker = object : Runnable {
        override fun run() {
            viewModel.checkEmailVerified()
            checkHandler.postDelayed(this, CHECK_INTERVAL_MS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_email_verification)  // YOUR existing layout

        viewModel.authState.observe(this) { state ->
            when (state) {
                is AuthState.LoggedIn -> {
                    // Email verified! Go to main app
                    stopAutoCheck()
                    startActivity(Intent(this, MainActivity::class.java))
                    finish()
                }
                is AuthState.VerificationEmailSent -> {
                    showMessage("Verification email sent to ${SessionManager.currentEmail()}")
                }
                is AuthState.Error -> showError(state.message)
                else -> {}
            }
        }

        // Connect to YOUR existing layout:
        // tvEmail.text = "Verification sent to ${SessionManager.currentEmail()}"
        // btnResend.setOnClickListener { viewModel.resendVerificationEmail() }
        // btnSignOut.setOnClickListener {
        //     viewModel.signOut()
        //     startActivity(Intent(this, LoginActivity::class.java))
        //     finish()
        // }
    }

    override fun onResume() {
        super.onResume()
        startAutoCheck()
    }

    override fun onPause() {
        super.onPause()
        stopAutoCheck()
    }

    private fun startAutoCheck() = checkHandler.post(verificationChecker)
    private fun stopAutoCheck() = checkHandler.removeCallbacks(verificationChecker)

    private fun showMessage(msg: String) { /* Snackbar */ }
    private fun showError(msg: String) { /* Snackbar */ }
}
