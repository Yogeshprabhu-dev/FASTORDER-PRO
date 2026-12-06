package com.fastorderpro.feature.membership

import com.fastorderpro.core.common.BackendUrlValidator
import com.fastorderpro.core.database.FirestoreCollections
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

class BackendNotConfiguredException(
    message: String = BackendUrlValidator.PAYMENT_SERVICE_NOT_CONFIGURED_MESSAGE
) : IllegalStateException(message)

class BackendUnavailableException(
    message: String = BackendUrlValidator.PAYMENT_SERVICE_UNAVAILABLE_MESSAGE,
    cause: Throwable? = null
) : IOException(message, cause)

data class CreatedOrderResponse(
    val orderId: String,
    val amountPaise: Int,
    val currency: String,
    val keyId: String
)

interface PaymentBackendClient {
    fun isBackendConfigured(): Boolean
    suspend fun createOrder(planId: String, idToken: String): Result<CreatedOrderResponse>
    suspend fun verifyPayment(
        orderId: String,
        paymentId: String,
        signature: String,
        planId: String,
        idToken: String
    ): Result<Unit>
}

@Singleton
class HttpPaymentBackendClient internal constructor(
    baseUrl: String,
    private val connectionFactory: (URL) -> HttpURLConnection
) : PaymentBackendClient {

    @Inject
    constructor(
        @Named("paymentBackendUrl") baseUrl: String
    ) : this(baseUrl, { url -> url.openConnection() as HttpURLConnection })

    private val validatedBaseUrl: String? =
        BackendUrlValidator.normalizeAndValidateHttpsUrl(baseUrl)

    override fun isBackendConfigured(): Boolean = validatedBaseUrl != null

    override suspend fun createOrder(planId: String, idToken: String): Result<CreatedOrderResponse> =
        withContext(Dispatchers.IO) {
            runCatching {
                val resolvedBaseUrl = validatedBaseUrl
                    ?: throw BackendNotConfiguredException()
                val body = buildJsonObject {
                    put("planId", planId)
                }.toString()
                val resJson = postJson("$resolvedBaseUrl/api/payments/create-order", body, idToken)
                CreatedOrderResponse(
                    orderId = resJson.getValue("orderId").jsonPrimitive.content,
                    amountPaise = resJson.getValue("amountPaise").jsonPrimitive.int,
                    currency = resJson.getValue("currency").jsonPrimitive.content,
                    keyId = resJson.getValue("keyId").jsonPrimitive.content
                )
            }
        }

    override suspend fun verifyPayment(
        orderId: String,
        paymentId: String,
        signature: String,
        planId: String,
        idToken: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val resolvedBaseUrl = validatedBaseUrl
                ?: throw BackendNotConfiguredException()
            val body = buildJsonObject {
                put("orderId", orderId)
                put("paymentId", paymentId)
                put("signature", signature)
                put("planId", planId)
            }.toString()
            postJson("$resolvedBaseUrl/api/payments/verify", body, idToken)
            Unit
        }
    }

    private fun postJson(urlString: String, jsonBody: String, idToken: String): JsonObject {
        return try {
            val conn = connectionFactory(URL(urlString)).apply {
                requestMethod = "POST"
                connectTimeout = 10_000
                readTimeout = 15_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Authorization", "Bearer $idToken")
            }
            try {
                conn.outputStream.use { it.write(jsonBody.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (code in 502..504) {
                    throw BackendUnavailableException()
                }
                if (code !in 200..299) {
                    error("Backend error ($code): $text")
                }
                Json.parseToJsonElement(text.ifBlank { "{}" }).jsonObject
            } finally {
                conn.disconnect()
            }
        } catch (e: BackendUnavailableException) {
            throw e
        } catch (e: IOException) {
            throw BackendUnavailableException(cause = e)
        }
    }
}

interface MembershipRepository {
    fun isBackendConfigured(): Boolean
    fun observePaymentHistory(): Flow<List<PaymentHistoryItem>>
    suspend fun createOrder(plan: MembershipPlan): Result<CreatedOrderResponse>
    suspend fun verifyPayment(orderId: String, paymentId: String, signature: String, plan: MembershipPlan): Result<Unit>
}

@Singleton
class FirebaseMembershipRepository @Inject constructor(
    private val firebaseAuth: FirebaseAuth,
    private val firestore: FirebaseFirestore,
    private val backendClient: PaymentBackendClient
) : MembershipRepository {

    override fun isBackendConfigured(): Boolean = backendClient.isBackendConfigured()

    override fun observePaymentHistory(): Flow<List<PaymentHistoryItem>> {
        val uid = firebaseAuth.currentUser?.uid ?: return flowOf(emptyList())
        return callbackFlow {
            val reg = firestore.collection(FirestoreCollections.PAYMENTS)
                .whereEqualTo("captainId", uid)
                .orderBy("createdAtMillis", Query.Direction.DESCENDING)
                .addSnapshotListener { snap, err ->
                    if (err != null) {
                        trySend(emptyList())
                        return@addSnapshotListener
                    }
                    val items = snap?.documents?.mapNotNull { doc ->
                        PaymentHistoryItem(
                            orderId = doc.getString("orderId") ?: doc.id,
                            paymentId = doc.getString("paymentId"),
                            planId = doc.getString("planId").orEmpty(),
                            planName = doc.getString("planName") ?: "Plan",
                            amountInr = (doc.getLong("amountInr") ?: 0L).toInt(),
                            status = PaymentStatus.fromString(doc.getString("status")),
                            complimentary = doc.getBoolean("complimentary") ?: false,
                            createdAtMillis = doc.getLong("createdAtMillis") ?: 0L,
                            failureReason = doc.getString("failureReason")
                        )
                    }.orEmpty()
                    trySend(items)
                }
            awaitClose { reg.remove() }
        }
    }

    override suspend fun createOrder(plan: MembershipPlan): Result<CreatedOrderResponse> = runCatching {
        val user = firebaseAuth.currentUser ?: error("Not signed in.")
        val token = user.getIdToken(false).await().token ?: error("Auth token unavailable.")
        backendClient.createOrder(plan.id, token).getOrThrow()
    }

    override suspend fun verifyPayment(
        orderId: String,
        paymentId: String,
        signature: String,
        plan: MembershipPlan
    ): Result<Unit> = runCatching {
        val user = firebaseAuth.currentUser ?: error("Not signed in.")
        val token = user.getIdToken(false).await().token ?: error("Auth token unavailable.")
        backendClient.verifyPayment(orderId, paymentId, signature, plan.id, token).getOrThrow()
    }
}

data class MembershipSession(
    val uid: String,
    val email: String
)

interface MembershipSessionProvider {
    fun currentSession(): MembershipSession?
}

@Singleton
class FirebaseMembershipSessionProvider @Inject constructor(
    private val firebaseAuth: FirebaseAuth
) : MembershipSessionProvider {
    override fun currentSession(): MembershipSession? {
        val user = firebaseAuth.currentUser ?: return null
        return MembershipSession(uid = user.uid, email = user.email.orEmpty())
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class MembershipModule {
    @Binds
    @Singleton
    abstract fun bindMembershipSessionProvider(
        impl: FirebaseMembershipSessionProvider
    ): MembershipSessionProvider

    @Binds
    @Singleton
    abstract fun bindPaymentBackendClient(impl: HttpPaymentBackendClient): PaymentBackendClient

    @Binds
    @Singleton
    abstract fun bindMembershipRepository(impl: FirebaseMembershipRepository): MembershipRepository
}
