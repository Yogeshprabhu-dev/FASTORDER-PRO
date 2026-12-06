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
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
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
    suspend fun getPaymentConfig(idToken: String): Result<UpiPaymentConfig>
    suspend fun listPaymentRequests(idToken: String): Result<List<PaymentRequestItem>>
    suspend fun createPaymentRequest(planId: String, idToken: String): Result<PaymentRequestItem>
    suspend fun uploadScreenshot(
        paymentRequestId: String,
        mimeType: String,
        bytes: ByteArray,
        idToken: String
    ): Result<PaymentRequestItem>
    suspend fun submitPaymentDetails(
        paymentRequestId: String,
        utrReference: String,
        screenshotStoragePath: String?,
        idToken: String
    ): Result<PaymentRequestItem>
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

    override suspend fun getPaymentConfig(idToken: String): Result<UpiPaymentConfig> =
        withContext(Dispatchers.IO) {
            runCatching {
                val base = validatedBaseUrl ?: throw BackendNotConfiguredException()
                val json = requestJson("GET", "$base/api/payments/config", idToken)
                val plans = json["plans"]?.jsonArray?.mapNotNull { el ->
                    val obj = el.jsonObject
                    MembershipPlan.fromId(obj["id"]?.jsonPrimitive?.contentOrNull)
                }?.takeIf { it.isNotEmpty() } ?: MembershipPlan.entries
                UpiPaymentConfig(
                    activePaymentProvider = json["activePaymentProvider"]?.jsonPrimitive?.contentOrNull ?: "MANUAL_UPI",
                    razorpayEnabled = json["razorpayEnabled"]?.jsonPrimitive?.booleanOrNull ?: false,
                    upiId = json["upiId"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    upiConfigured = json["upiConfigured"]?.jsonPrimitive?.booleanOrNull ?: false,
                    upiPayeeName = json["upiPayeeName"]?.jsonPrimitive?.contentOrNull ?: "FASTORDER PRO",
                    paymentInstructions = json["paymentInstructions"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    storageConfigured = json["storageConfigured"]?.jsonPrimitive?.booleanOrNull ?: false,
                    supportWhatsappNumber = json["supportWhatsappNumber"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    plans = plans
                )
            }
        }

    override suspend fun listPaymentRequests(idToken: String): Result<List<PaymentRequestItem>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val base = validatedBaseUrl ?: throw BackendNotConfiguredException()
                val json = requestJson("GET", "$base/api/payments/requests", idToken)
                json["requests"]?.jsonArray?.map { parsePaymentRequest(it.jsonObject) }.orEmpty()
            }
        }

    override suspend fun createPaymentRequest(planId: String, idToken: String): Result<PaymentRequestItem> =
        withContext(Dispatchers.IO) {
            runCatching {
                val base = validatedBaseUrl ?: throw BackendNotConfiguredException()
                val body = buildJsonObject {
                    put("planId", planId)
                }.toString()
                val json = requestJson("POST", "$base/api/payments/requests", idToken, body)
                parsePaymentRequest(json.getValue("paymentRequest").jsonObject)
            }
        }

    override suspend fun uploadScreenshot(
        paymentRequestId: String,
        mimeType: String,
        bytes: ByteArray,
        idToken: String
    ): Result<PaymentRequestItem> = withContext(Dispatchers.IO) {
        runCatching {
            val base = validatedBaseUrl ?: throw BackendNotConfiguredException()
            val json = requestBinary(
                urlString = "$base/api/payments/requests/$paymentRequestId/screenshot",
                mimeType = mimeType,
                bytes = bytes,
                idToken = idToken
            )
            parsePaymentRequest(json.getValue("paymentRequest").jsonObject)
        }
    }

    override suspend fun submitPaymentDetails(
        paymentRequestId: String,
        utrReference: String,
        screenshotStoragePath: String?,
        idToken: String
    ): Result<PaymentRequestItem> = withContext(Dispatchers.IO) {
        runCatching {
            val base = validatedBaseUrl ?: throw BackendNotConfiguredException()
            val body = buildJsonObject {
                put("utrReference", utrReference)
                if (!screenshotStoragePath.isNullOrBlank()) {
                    put("screenshotStoragePath", screenshotStoragePath)
                }
            }.toString()
            val json = requestJson("POST", "$base/api/payments/requests/$paymentRequestId/submit", idToken, body)
            parsePaymentRequest(json.getValue("paymentRequest").jsonObject)
        }
    }

    private fun parsePaymentRequest(obj: JsonObject): PaymentRequestItem {
        return PaymentRequestItem(
            paymentRequestId = obj.getValue("paymentRequestId").jsonPrimitive.content,
            captainId = obj["captainId"]?.jsonPrimitive?.contentOrNull
                ?: obj["captainUid"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            planId = obj.getValue("planId").jsonPrimitive.content,
            planName = obj["planName"]?.jsonPrimitive?.contentOrNull ?: "Plan",
            amountInr = obj["amountInr"]?.jsonPrimitive?.intOrNull
                ?: ((obj["amountPaise"]?.jsonPrimitive?.intOrNull ?: 0) / 100),
            amountPaise = obj["amountPaise"]?.jsonPrimitive?.intOrNull ?: 0,
            paymentProvider = obj["paymentProvider"]?.jsonPrimitive?.contentOrNull ?: "MANUAL_UPI",
            utrReference = obj["utrReference"]?.jsonPrimitive?.contentOrNull,
            screenshotStoragePath = obj["screenshotStoragePath"]?.jsonPrimitive?.contentOrNull,
            status = PaymentRequestStatus.fromString(obj["status"]?.jsonPrimitive?.contentOrNull),
            createdAtMillis = obj["createdAtMillis"]?.jsonPrimitive?.longOrNull ?: 0L,
            submittedAtMillis = obj["submittedAtMillis"]?.jsonPrimitive?.longOrNull,
            reviewedAtMillis = obj["reviewedAtMillis"]?.jsonPrimitive?.longOrNull,
            rejectionReason = obj["rejectionReason"]?.jsonPrimitive?.contentOrNull
        )
    }

    private fun requestJson(
        method: String,
        urlString: String,
        idToken: String,
        jsonBody: String? = null
    ): JsonObject {
        return try {
            val conn = connectionFactory(URL(urlString)).apply {
                requestMethod = method
                connectTimeout = 30_000
                readTimeout = 45_000
                setRequestProperty("Authorization", "Bearer $idToken")
                if (jsonBody != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                }
            }
            try {
                if (jsonBody != null) {
                    conn.outputStream.use { it.write(jsonBody.toByteArray(Charsets.UTF_8)) }
                }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (code in 502..504) {
                    throw BackendUnavailableException()
                }
                if (code !in 200..299) {
                    error(extractApiError(code, text))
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

    private fun requestBinary(
        urlString: String,
        mimeType: String,
        bytes: ByteArray,
        idToken: String
    ): JsonObject {
        return try {
            val conn = connectionFactory(URL(urlString)).apply {
                requestMethod = "POST"
                connectTimeout = 30_000
                readTimeout = 45_000
                doOutput = true
                setRequestProperty("Authorization", "Bearer $idToken")
                setRequestProperty("Content-Type", mimeType)
            }
            try {
                conn.outputStream.use { it.write(bytes) }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (code in 502..504) {
                    throw BackendUnavailableException()
                }
                if (code !in 200..299) {
                    error(extractApiError(code, text))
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

    private fun extractApiError(code: Int, text: String): String {
        val parsed = runCatching { Json.parseToJsonElement(text).jsonObject }.getOrNull()
        val msg = parsed?.get("message")?.jsonPrimitive?.contentOrNull
        val err = parsed?.get("error")?.jsonPrimitive?.contentOrNull
        return msg ?: err ?: "Backend error ($code)"
    }
}

interface MembershipRepository {
    fun isBackendConfigured(): Boolean
    fun observePaymentHistory(): Flow<List<PaymentHistoryItem>>
    suspend fun getPaymentConfig(): Result<UpiPaymentConfig>
    suspend fun listPaymentRequests(): Result<List<PaymentRequestItem>>
    suspend fun createPaymentRequest(plan: MembershipPlan): Result<PaymentRequestItem>
    suspend fun uploadScreenshot(
        paymentRequestId: String,
        mimeType: String,
        bytes: ByteArray
    ): Result<PaymentRequestItem>
    suspend fun submitPaymentDetails(
        paymentRequestId: String,
        utrReference: String,
        screenshotStoragePath: String?
    ): Result<PaymentRequestItem>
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

    private suspend fun requireIdToken(): String {
        val user = firebaseAuth.currentUser ?: error("Not signed in.")
        return user.getIdToken(false).await().token ?: error("Auth token unavailable.")
    }

    override suspend fun getPaymentConfig(): Result<UpiPaymentConfig> = runCatching {
        backendClient.getPaymentConfig(requireIdToken()).getOrThrow()
    }

    override suspend fun listPaymentRequests(): Result<List<PaymentRequestItem>> = runCatching {
        backendClient.listPaymentRequests(requireIdToken()).getOrThrow()
    }

    override suspend fun createPaymentRequest(plan: MembershipPlan): Result<PaymentRequestItem> = runCatching {
        backendClient.createPaymentRequest(plan.id, requireIdToken()).getOrThrow()
    }

    override suspend fun uploadScreenshot(
        paymentRequestId: String,
        mimeType: String,
        bytes: ByteArray
    ): Result<PaymentRequestItem> = runCatching {
        backendClient.uploadScreenshot(paymentRequestId, mimeType, bytes, requireIdToken()).getOrThrow()
    }

    override suspend fun submitPaymentDetails(
        paymentRequestId: String,
        utrReference: String,
        screenshotStoragePath: String?
    ): Result<PaymentRequestItem> = runCatching {
        backendClient.submitPaymentDetails(
            paymentRequestId = paymentRequestId,
            utrReference = utrReference,
            screenshotStoragePath = screenshotStoragePath,
            idToken = requireIdToken()
        ).getOrThrow()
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
