package com.fastorderpro.feature.authentication

import com.fastorderpro.core.database.repository.CaptainProfileRepository
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

sealed interface AuthSessionState {
    data object Loading : AuthSessionState
    data object SignedOut : AuthSessionState
    data class SignedIn(val uid: String, val email: String) : AuthSessionState
}

interface AuthRepository {
    fun observeSession(): Flow<AuthSessionState>
    suspend fun signIn(email: String, password: String): Result<Unit>
    suspend fun register(
        displayName: String,
        email: String,
        password: String,
        phone: String,
        city: String
    ): Result<Unit>
    suspend fun sendPasswordReset(email: String): Result<Unit>
    fun signOut()
}

@Singleton
class FirebaseAuthRepository @Inject constructor(
    private val firebaseAuth: FirebaseAuth,
    private val profileRepository: CaptainProfileRepository
) : AuthRepository {

    override fun observeSession(): Flow<AuthSessionState> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            trySend(auth.currentUser.toSessionState())
        }
        firebaseAuth.addAuthStateListener(listener)
        awaitClose { firebaseAuth.removeAuthStateListener(listener) }
    }

    override suspend fun signIn(email: String, password: String): Result<Unit> = runCatching {
        firebaseAuth.signInWithEmailAndPassword(email.trim(), password).await()
        Unit
    }

    override suspend fun register(
        displayName: String,
        email: String,
        password: String,
        phone: String,
        city: String
    ): Result<Unit> = runCatching {
        val result = firebaseAuth.createUserWithEmailAndPassword(email.trim(), password).await()
        val user = result.user ?: error("Registration completed without user session.")
        profileRepository.createInitialProfile(
            uid = user.uid,
            email = email.trim(),
            displayName = displayName,
            phone = phone,
            city = city
        ).getOrThrow()
    }

    override suspend fun sendPasswordReset(email: String): Result<Unit> = runCatching {
        firebaseAuth.sendPasswordResetEmail(email.trim()).await()
        Unit
    }

    override fun signOut() {
        firebaseAuth.signOut()
    }

    private fun FirebaseUser?.toSessionState(): AuthSessionState =
        if (this == null) {
            AuthSessionState.SignedOut
        } else {
            AuthSessionState.SignedIn(uid = uid, email = email.orEmpty())
        }
}

object AuthInputValidator {
    private val emailRegex = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")

    fun validateEmail(email: String): String? {
        val trimmed = email.trim()
        return when {
            trimmed.isEmpty() -> "Email address is required."
            !emailRegex.matches(trimmed) -> "Enter a valid email address."
            else -> null
        }
    }

    fun validatePassword(password: String): String? = when {
        password.isEmpty() -> "Password is required."
        password.length < 8 -> "Password must be at least 8 characters."
        else -> null
    }

    fun validateDisplayName(name: String): String? = when {
        name.trim().length < 2 -> "Full name must be at least 2 characters."
        else -> null
    }
}
