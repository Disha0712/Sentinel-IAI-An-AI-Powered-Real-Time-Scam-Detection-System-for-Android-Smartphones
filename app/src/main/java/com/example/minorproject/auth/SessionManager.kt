package com.example.minorproject.auth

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
