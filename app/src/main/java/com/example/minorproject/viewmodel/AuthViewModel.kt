package com.example.minorproject.viewmodel

import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.UserProfileChangeRequest
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

data class UserProfile(
    val displayName: String = "",
    val email: String = ""
)

class AuthViewModel : ViewModel() {

    private val auth = FirebaseAuth.getInstance()

    val isLoggedIn = mutableStateOf(auth.currentUser != null)
    val currentUser = mutableStateOf<UserProfile?>(
        auth.currentUser?.let {
            UserProfile(
                displayName = it.displayName ?: it.email?.substringBefore("@")?.replaceFirstChar { c -> c.uppercase() } ?: "",
                email = it.email ?: ""
            )
        }
    )
    val isLoading = mutableStateOf(false)
    val errorMessage = mutableStateOf<String?>(null)

    init {
        // Listen for auth state changes (e.g. token refresh, sign out from another device)
        auth.addAuthStateListener { firebaseAuth ->
            val user = firebaseAuth.currentUser
            if (user != null) {
                currentUser.value = UserProfile(
                    displayName = user.displayName ?: user.email?.substringBefore("@")?.replaceFirstChar { it.uppercase() } ?: "",
                    email = user.email ?: ""
                )
                isLoggedIn.value = true
            } else {
                currentUser.value = null
                isLoggedIn.value = false
            }
        }
    }

    fun login(email: String, password: String) {
        if (email.isBlank() || password.isBlank()) {
            errorMessage.value = "Please fill in all fields"
            return
        }
        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            errorMessage.value = "Please enter a valid email address"
            return
        }
        if (password.length < 6) {
            errorMessage.value = "Password must be at least 6 characters"
            return
        }

        isLoading.value = true
        errorMessage.value = null

        viewModelScope.launch {
            try {
                auth.signInWithEmailAndPassword(email.trim(), password).await()
                val user = auth.currentUser
                currentUser.value = UserProfile(
                    displayName = user?.displayName ?: email.substringBefore("@").replaceFirstChar { it.uppercase() },
                    email = user?.email ?: email
                )
                isLoggedIn.value = true
            } catch (e: Exception) {
                errorMessage.value = mapFirebaseError(e)
            } finally {
                isLoading.value = false
            }
        }
    }

    fun signup(name: String, email: String, password: String, confirmPassword: String) {
        if (name.isBlank() || email.isBlank() || password.isBlank()) {
            errorMessage.value = "Please fill in all fields"
            return
        }
        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            errorMessage.value = "Please enter a valid email address"
            return
        }
        if (password.length < 6) {
            errorMessage.value = "Password must be at least 6 characters"
            return
        }
        if (password != confirmPassword) {
            errorMessage.value = "Passwords do not match"
            return
        }

        isLoading.value = true
        errorMessage.value = null

        viewModelScope.launch {
            try {
                val result = auth.createUserWithEmailAndPassword(email.trim(), password).await()

                // Set the display name on the Firebase user profile
                val profileUpdates = UserProfileChangeRequest.Builder()
                    .setDisplayName(name.trim())
                    .build()
                result.user?.updateProfile(profileUpdates)?.await()

                currentUser.value = UserProfile(displayName = name, email = email)
                isLoggedIn.value = true
            } catch (e: Exception) {
                errorMessage.value = mapFirebaseError(e)
            } finally {
                isLoading.value = false
            }
        }
    }

    fun logout() {
        auth.signOut()
        currentUser.value = null
        isLoggedIn.value = false
    }

    fun clearError() {
        errorMessage.value = null
    }

    /** Maps Firebase exceptions to user-friendly error messages */
    private fun mapFirebaseError(e: Exception): String {
        val msg = e.message ?: return "An unknown error occurred"
        return when {
            "INVALID_LOGIN_CREDENTIALS" in msg || "INVALID_EMAIL" in msg ->
                "Invalid email or password"
            "USER_NOT_FOUND" in msg ->
                "No account found with this email"
            "WRONG_PASSWORD" in msg ->
                "Incorrect password"
            "EMAIL_ALREADY_IN_USE" in msg ->
                "An account with this email already exists"
            "WEAK_PASSWORD" in msg ->
                "Password is too weak. Use at least 6 characters"
            "TOO_MANY_REQUESTS" in msg ->
                "Too many attempts. Please try again later"
            "NETWORK" in msg ->
                "Network error. Check your internet connection"
            else -> msg
        }
    }
}
