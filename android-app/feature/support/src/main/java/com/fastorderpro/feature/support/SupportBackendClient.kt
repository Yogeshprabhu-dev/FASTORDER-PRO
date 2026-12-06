package com.fastorderpro.feature.support

import com.fastorderpro.core.common.BackendUrlValidator
import com.google.firebase.auth.FirebaseAuth
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

data class SupportAuthSession(
    val uid: String,
    val idToken: String
)

interface SupportAuthProvider {
    suspend fun currentSession(): Result<SupportAuthSession>
}

@Singleton
class FirebaseSupportAuthProvider @Inject constructor(
    private val firebaseAuth: FirebaseAuth
) : SupportAuthProvider {
    override suspend fun currentSession(): Result<SupportAuthSession> = runCatching {
        val user = firebaseAuth.currentUser ?: error("Please sign in to access support.")
        val token = user.getIdToken(false).await().token ?: error("Authentication expired. Please sign in again.")
        SupportAuthSession(user.uid, token)
    }
}

interface SupportBackendClient {
    suspend fun getSupportConfig(idToken: String): Result<SupportConfig>
    suspend fun listPublishedFaqs(idToken: String): Result<List<FaqEntry>>
    suspend fun listMyTickets(idToken: String, limit: Int = 20, offset: Int = 0): Result<List<SupportTicket>>
    suspend fun createTicket(idToken: String, draft: TicketDraft): Result<SupportTicket>
    suspend fun getTicketDetail(idToken: String, ticketId: String): Result<Pair<SupportTicket, List<SupportMessage>>>
    suspend fun replyToTicket(idToken: String, ticketId: String, message: String): Result<Unit>
    suspend fun closeTicket(idToken: String, ticketId: String): Result<Unit>
}

@Singleton
class HttpSupportBackendClient @Inject constructor(
    @Named("paymentBackendUrl") private val baseUrl: String
) : SupportBackendClient {

    override suspend fun getSupportConfig(idToken: String): Result<SupportConfig> = withContext(Dispatchers.IO) {
        runCatching {
            val json = requestJson("GET", "$baseUrl/api/support/config", idToken).getJSONObject("config")
            SupportConfig(
                whatsappNumber = json.optString("whatsappNumber"),
                supportPhoneNumber = json.optString("supportPhoneNumber"),
                defaultWhatsappMessage = json.optString(
                    "defaultWhatsappMessage",
                    "Hello FASTORDER PRO Support, I need assistance."
                )
            )
        }
    }

    override suspend fun listPublishedFaqs(idToken: String): Result<List<FaqEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val arr = requestJson("GET", "$baseUrl/api/support/faqs", idToken).optJSONArray("faqs") ?: JSONArray()
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        FaqEntry(
                            id = o.optString("id"),
                            category = o.optString("category"),
                            question = o.optString("question"),
                            answer = o.optString("answer"),
                            orderIndex = o.optInt("orderIndex")
                        )
                    )
                }
            }
        }
    }

    override suspend fun listMyTickets(idToken: String, limit: Int, offset: Int): Result<List<SupportTicket>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val arr = requestJson("GET", "$baseUrl/api/support/tickets?limit=$limit&offset=$offset", idToken)
                    .optJSONArray("tickets") ?: JSONArray()
                buildList {
                    for (i in 0 until arr.length()) {
                        add(parseTicket(arr.getJSONObject(i)))
                    }
                }
            }
        }

    override suspend fun createTicket(idToken: String, draft: TicketDraft): Result<SupportTicket> =
        withContext(Dispatchers.IO) {
            runCatching {
                val body = JSONObject()
                    .put("category", draft.category.label)
                    .put("subject", draft.subject)
                    .put("description", draft.description)
                    .put("orderReference", draft.orderReference)
                    .put("clientRequestId", draft.clientRequestId)
                    .toString()
                val res = requestJson("POST", "$baseUrl/api/support/tickets", idToken, body)
                parseTicket(res.getJSONObject("ticket"))
            }
        }

    override suspend fun getTicketDetail(
        idToken: String,
        ticketId: String
    ): Result<Pair<SupportTicket, List<SupportMessage>>> = withContext(Dispatchers.IO) {
        runCatching {
            val res = requestJson("GET", "$baseUrl/api/support/tickets/$ticketId", idToken)
            val ticket = parseTicket(res.getJSONObject("ticket"))
            val arr = res.optJSONArray("messages") ?: JSONArray()
            val msgs = buildList {
                for (i in 0 until arr.length()) {
                    val m = arr.getJSONObject(i)
                    add(
                        SupportMessage(
                            id = m.optString("id"),
                            ticketId = m.optString("ticketId"),
                            senderRole = m.optString("senderRole"),
                            message = m.optString("message"),
                            createdAtMillis = m.optLong("createdAtMillis")
                        )
                    )
                }
            }
            ticket to msgs
        }
    }

    override suspend fun replyToTicket(idToken: String, ticketId: String, message: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val body = JSONObject().put("message", message).toString()
                requestJson("POST", "$baseUrl/api/support/tickets/$ticketId/reply", idToken, body)
                Unit
            }
        }

    override suspend fun closeTicket(idToken: String, ticketId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                requestJson("POST", "$baseUrl/api/support/tickets/$ticketId/close", idToken, "{}")
                Unit
            }
        }

    private fun parseTicket(o: JSONObject): SupportTicket = SupportTicket(
        id = o.optString("id"),
        captainId = o.optString("captainId"),
        category = o.optString("category"),
        subject = o.optString("subject"),
        description = o.optString("description"),
        orderReference = o.optString("orderReference"),
        status = SupportTicketStatus.fromString(o.optString("status")),
        createdAtMillis = o.optLong("createdAtMillis"),
        updatedAtMillis = o.optLong("updatedAtMillis")
    )

    private fun requestJson(method: String, urlString: String, idToken: String, jsonBody: String? = null): JSONObject {
        val validatedBase = BackendUrlValidator.normalizeAndValidateHttpsUrl(baseUrl)
            ?: error(BackendUrlValidator.PAYMENT_SERVICE_NOT_CONFIGURED_MESSAGE)
        val path = urlString.removePrefix(baseUrl)
        val conn = (URL("$validatedBase$path").openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 10_000
            readTimeout = 15_000
            setRequestProperty("Authorization", "Bearer $idToken")
            if (jsonBody != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
        }
        if (jsonBody != null) {
            conn.outputStream.use { it.write(jsonBody.toByteArray(Charsets.UTF_8)) }
        }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        if (code !in 200..299) error("Support API error ($code): $text")
        return JSONObject(text.ifBlank { "{}" })
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class SupportModule {
    @Binds
    @Singleton
    abstract fun bindSupportAuthProvider(impl: FirebaseSupportAuthProvider): SupportAuthProvider

    @Binds
    @Singleton
    abstract fun bindSupportBackendClient(impl: HttpSupportBackendClient): SupportBackendClient
}
