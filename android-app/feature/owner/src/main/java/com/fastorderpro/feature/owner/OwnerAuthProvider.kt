package com.fastorderpro.feature.owner

import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

data class AuthenticatedOwnerUser(
    val uid: String,
    val email: String,
    val idToken: String
)

interface OwnerAuthProvider {
    suspend fun signInAndFetchToken(email: String, password: String): Result<AuthenticatedOwnerUser>
    suspend fun currentIdToken(forceRefresh: Boolean = false): Result<AuthenticatedOwnerUser>
    suspend fun reauthenticate(password: String): Result<AuthenticatedOwnerUser>
    fun signOut()
}

@Singleton
class FirebaseOwnerAuthProvider @Inject constructor(
    private val firebaseAuth: FirebaseAuth
) : OwnerAuthProvider {

    override suspend fun signInAndFetchToken(email: String, password: String): Result<AuthenticatedOwnerUser> =
        runCatching {
            val res = firebaseAuth.signInWithEmailAndPassword(email.trim(), password).await()
            val user = res.user ?: error("Authentication returned no user.")
            val token = user.getIdToken(true).await().token ?: error("Token unavailable.")
            AuthenticatedOwnerUser(user.uid, user.email.orEmpty(), token)
        }

    override suspend fun currentIdToken(forceRefresh: Boolean): Result<AuthenticatedOwnerUser> =
        runCatching {
            val user = firebaseAuth.currentUser ?: error("Not authenticated.")
            val token = user.getIdToken(forceRefresh).await().token ?: error("Token unavailable.")
            AuthenticatedOwnerUser(user.uid, user.email.orEmpty(), token)
        }

    override suspend fun reauthenticate(password: String): Result<AuthenticatedOwnerUser> =
        runCatching {
            val user = firebaseAuth.currentUser ?: error("Not authenticated.")
            val email = user.email ?: error("Owner email unavailable.")
            val credential = EmailAuthProvider.getCredential(email, password)
            user.reauthenticate(credential).await()
            val token = user.getIdToken(true).await().token ?: error("Token unavailable.")
            AuthenticatedOwnerUser(user.uid, email, token)
        }

    override fun signOut() {
        firebaseAuth.signOut()
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class OwnerAuthModule {
    @Binds
    @Singleton
    abstract fun bindOwnerAuthProvider(impl: FirebaseOwnerAuthProvider): OwnerAuthProvider
}
