package com.fastorderpro.core.database.repository

import com.fastorderpro.core.common.MembershipStatus
import com.fastorderpro.core.database.FirestoreCollections
import com.fastorderpro.core.database.model.AccountStatus
import com.fastorderpro.core.database.model.CaptainProfile
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

sealed interface ProfileLoadState {
    data object Loading : ProfileLoadState
    data class Loaded(val profile: CaptainProfile?) : ProfileLoadState
    data class PermissionDenied(val message: String) : ProfileLoadState
    data class Error(val message: String, val isNetworkOrUnavailable: Boolean = false) : ProfileLoadState
}

interface CaptainProfileRepository {
    fun observeProfile(uid: String): Flow<CaptainProfile?>
    fun observeProfileState(uid: String): Flow<ProfileLoadState>
    suspend fun getProfile(uid: String): Result<CaptainProfile?>
    suspend fun createInitialProfile(
        uid: String,
        email: String,
        displayName: String,
        phone: String,
        city: String
    ): Result<Unit>
    suspend fun updateEditableProfile(
        uid: String,
        displayName: String,
        phone: String,
        city: String
    ): Result<Unit>
    suspend fun requestAccountDeletion(uid: String): Result<Unit>
}

@Singleton
class FirestoreCaptainProfileRepository @Inject constructor(
    private val firestore: FirebaseFirestore
) : CaptainProfileRepository {

    override fun observeProfile(uid: String): Flow<CaptainProfile?> = callbackFlow {
        val registration = firestore.collection(FirestoreCollections.USERS)
            .document(uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(null)
                    close()
                    return@addSnapshotListener
                }
                val profile = snapshot?.takeIf { it.exists() }?.let(::mapDocumentToProfile)
                trySend(profile)
            }
        awaitClose { registration.remove() }
    }

    override fun observeProfileState(uid: String): Flow<ProfileLoadState> = callbackFlow {
        trySend(ProfileLoadState.Loading)
        val registration = firestore.collection(FirestoreCollections.USERS)
            .document(uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(mapFirestoreError(error))
                    close()
                    return@addSnapshotListener
                }
                val profile = snapshot?.takeIf { it.exists() }?.let(::mapDocumentToProfile)
                trySend(ProfileLoadState.Loaded(profile))
            }
        awaitClose { registration.remove() }
    }

    private fun mapFirestoreError(error: FirebaseFirestoreException): ProfileLoadState =
        when (error.code) {
            FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                ProfileLoadState.PermissionDenied(
                    "Your account could not be loaded. Please try again or contact support."
                )
            FirebaseFirestoreException.Code.UNAVAILABLE,
            FirebaseFirestoreException.Code.DEADLINE_EXCEEDED ->
                ProfileLoadState.Error(
                    "Network unavailable while loading your account. Please retry.",
                    isNetworkOrUnavailable = true
                )
            FirebaseFirestoreException.Code.UNAUTHENTICATED ->
                ProfileLoadState.Error("Your session has expired. Please sign in again.")
            else ->
                ProfileLoadState.Error("Unable to load your account. Please try again or contact support.")
        }

    override suspend fun getProfile(uid: String): Result<CaptainProfile?> = runCatching {
        val doc = firestore.collection(FirestoreCollections.USERS)
            .document(uid)
            .get()
            .await()
        if (doc.exists()) mapDocumentToProfile(doc) else null
    }

    override suspend fun createInitialProfile(
        uid: String,
        email: String,
        displayName: String,
        phone: String,
        city: String
    ): Result<Unit> = runCatching {
        val payload = hashMapOf<String, Any?>(
            "uid" to uid,
            "email" to email.trim(),
            "displayName" to displayName.trim(),
            "phone" to phone.trim(),
            "city" to city.trim(),
            "role" to "captain",
            "accountStatus" to AccountStatus.ACTIVE.name,
            "membershipStatus" to MembershipStatus.NONE.name,
            "deletionRequested" to false,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        firestore.collection(FirestoreCollections.USERS)
            .document(uid)
            .set(payload)
            .await()
    }

    override suspend fun updateEditableProfile(
        uid: String,
        displayName: String,
        phone: String,
        city: String
    ): Result<Unit> = runCatching {
        val updates = mapOf(
            "displayName" to displayName.trim(),
            "phone" to phone.trim(),
            "city" to city.trim(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        firestore.collection(FirestoreCollections.USERS)
            .document(uid)
            .update(updates)
            .await()
    }

    override suspend fun requestAccountDeletion(uid: String): Result<Unit> = runCatching {
        val updates = mapOf(
            "deletionRequested" to true,
            "deletionRequestedAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        firestore.collection(FirestoreCollections.USERS)
            .document(uid)
            .update(updates)
            .await()
    }

    private fun mapDocumentToProfile(
        doc: com.google.firebase.firestore.DocumentSnapshot
    ): CaptainProfile {
        val expiryTs = doc.get("membershipExpiryAt") as? Timestamp
        val expiryMillis = doc.getLong("membershipExpiryMillis") ?: expiryTs?.toDate()?.time
        val activatedMillis = doc.getLong("membershipActivatedAtMillis")
        val createdTs = doc.get("createdAt") as? Timestamp
        val membershipRaw = doc.getString("membershipStatus")
        val membershipStatus = MembershipStatus.entries.firstOrNull {
            it.name.equals(membershipRaw, ignoreCase = true)
        } ?: MembershipStatus.NONE

        return CaptainProfile(
            uid = doc.getString("uid") ?: doc.id,
            email = doc.getString("email").orEmpty(),
            displayName = doc.getString("displayName").orEmpty(),
            phone = doc.getString("phone").orEmpty(),
            city = doc.getString("city").orEmpty(),
            role = doc.getString("role") ?: "captain",
            accountStatus = AccountStatus.fromString(doc.getString("accountStatus")),
            membershipStatus = membershipStatus,
            activePlanId = doc.getString("activePlanId"),
            membershipActivatedEpochMillis = activatedMillis,
            membershipExpiryEpochMillis = expiryMillis,
            complimentary = doc.getBoolean("complimentary") ?: false,
            deletionRequested = doc.getBoolean("deletionRequested") ?: false,
            createdAtEpochMillis = createdTs?.toDate()?.time
        )
    }
}
