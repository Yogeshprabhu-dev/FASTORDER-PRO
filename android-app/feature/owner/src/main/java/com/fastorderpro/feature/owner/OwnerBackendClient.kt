package com.fastorderpro.feature.owner

import com.fastorderpro.core.common.BackendUrlValidator
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

interface OwnerBackendClient {
    suspend fun verifyOwner(idToken: String): Result<OwnerDashboardStats>
    suspend fun searchCaptains(idToken: String, query: String): Result<List<OwnerCaptainItem>>
    suspend fun setCaptainStatus(idToken: String, captainId: String, status: String, reason: String): Result<Unit>
    suspend fun manageMembership(
        idToken: String,
        captainId: String,
        operation: String,
        durationHours: Int,
        planId: String,
        reason: String,
        internalNote: String
    ): Result<Unit>
    suspend fun savePlan(
        idToken: String,
        planId: String,
        name: String,
        priceInr: Int,
        durationHours: Int,
        enabled: Boolean,
        promotional: Boolean,
        reason: String
    ): Result<Unit>
    suspend fun searchPayments(idToken: String, query: String, status: String): Result<List<OwnerPaymentItem>>
    suspend fun listPaymentRequests(idToken: String, query: String, status: String): Result<List<OwnerPaymentRequestItem>>
    suspend fun fetchPaymentScreenshot(idToken: String, paymentRequestId: String): Result<ByteArray>
    suspend fun approvePaymentRequest(idToken: String, paymentRequestId: String, note: String = ""): Result<Unit>
    suspend fun rejectPaymentRequest(idToken: String, paymentRequestId: String, reason: String): Result<Unit>
    suspend fun listSupportTickets(idToken: String, query: String = "", status: String = "", category: String = ""): Result<List<OwnerSupportTicket>>
    suspend fun replySupportTicket(idToken: String, ticketId: String, reply: String, status: String, privateNote: String): Result<Unit>
    suspend fun listOwnerFaqs(idToken: String): Result<List<OwnerFaqItem>>
    suspend fun saveOwnerFaq(idToken: String, id: String?, category: String, question: String, answer: String, published: Boolean, orderIndex: Int): Result<Unit>
    suspend fun deleteOwnerFaq(idToken: String, faqId: String): Result<Unit>
    suspend fun publishAnnouncement(idToken: String, title: String, body: String): Result<Unit>
    suspend fun listAuditLogs(idToken: String): Result<List<AuditLogItem>>
}

@Singleton
class HttpOwnerBackendClient @Inject constructor(
    @Named("paymentBackendUrl") private val baseUrl: String
) : OwnerBackendClient {

    override suspend fun verifyOwner(idToken: String): Result<OwnerDashboardStats> = withContext(Dispatchers.IO) {
        runCatching {
            val json = requestJson("GET", "$baseUrl/api/owner/verify", idToken)
            val s = json.getJSONObject("stats")
            OwnerDashboardStats(
                totalCaptains = s.optInt("totalCaptains"),
                activeCaptains = s.optInt("activeCaptains"),
                blockedCaptains = s.optInt("blockedCaptains"),
                activeMemberships = s.optInt("activeMemberships"),
                expiredMemberships = s.optInt("expiredMemberships"),
                newRegistrations = s.optInt("newRegistrations"),
                dailyRevenueInr = s.optDouble("dailyRevenueInr"),
                weeklyRevenueInr = s.optDouble("weeklyRevenueInr"),
                monthlyRevenueInr = s.optDouble("monthlyRevenueInr"),
                successfulPayments = s.optInt("successfulPayments"),
                failedPayments = s.optInt("failedPayments"),
                refunds = s.optInt("refunds"),
                openSupportTickets = s.optInt("openSupportTickets")
            )
        }
    }

    override suspend fun searchCaptains(idToken: String, query: String): Result<List<OwnerCaptainItem>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val enc = URLEncoder.encode(query, "UTF-8")
                val json = requestJson("GET", "$baseUrl/api/owner/captains?q=$enc", idToken)
                val arr = json.optJSONArray("captains") ?: JSONArray()
                buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        add(
                            OwnerCaptainItem(
                                uid = o.optString("uid"),
                                email = o.optString("email"),
                                displayName = o.optString("displayName"),
                                phone = o.optString("phone"),
                                accountStatus = o.optString("accountStatus", "ACTIVE"),
                                membershipStatus = o.optString("membershipStatus", "NONE"),
                                activePlanId = o.optString("activePlanId").takeIf { it.isNotEmpty() },
                                complimentary = o.optBoolean("complimentary")
                            )
                        )
                    }
                }
            }
        }

    override suspend fun setCaptainStatus(
        idToken: String,
        captainId: String,
        status: String,
        reason: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val body = JSONObject().put("accountStatus", status).put("reason", reason).toString()
            requestJson("POST", "$baseUrl/api/owner/captains/$captainId/status", idToken, body)
            Unit
        }
    }

    override suspend fun manageMembership(
        idToken: String,
        captainId: String,
        operation: String,
        durationHours: Int,
        planId: String,
        reason: String,
        internalNote: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val body = JSONObject()
                .put("operation", operation)
                .put("durationHours", durationHours)
                .put("planId", planId)
                .put("reason", reason)
                .put("internalNote", internalNote)
                .toString()
            requestJson("POST", "$baseUrl/api/owner/captains/$captainId/membership", idToken, body)
            Unit
        }
    }

    override suspend fun savePlan(
        idToken: String,
        planId: String,
        name: String,
        priceInr: Int,
        durationHours: Int,
        enabled: Boolean,
        promotional: Boolean,
        reason: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val body = JSONObject()
                .put("planId", planId)
                .put("name", name)
                .put("priceInr", priceInr)
                .put("durationHours", durationHours)
                .put("enabled", enabled)
                .put("promotional", promotional)
                .put("reason", reason)
                .toString()
            requestJson("POST", "$baseUrl/api/owner/plans", idToken, body)
            Unit
        }
    }

    override suspend fun searchPayments(
        idToken: String,
        query: String,
        status: String
    ): Result<List<OwnerPaymentItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val q = URLEncoder.encode(query, "UTF-8")
            val st = URLEncoder.encode(status, "UTF-8")
            val json = requestJson("GET", "$baseUrl/api/owner/payments?q=$q&status=$st", idToken)
            val arr = json.optJSONArray("payments") ?: JSONArray()
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        OwnerPaymentItem(
                            orderId = o.optString("orderId"),
                            paymentId = o.optString("paymentId").takeIf { it.isNotEmpty() },
                            captainId = o.optString("captainId"),
                            planId = o.optString("planId"),
                            amountInr = o.optInt("amountInr"),
                            status = o.optString("status"),
                            complimentary = o.optBoolean("complimentary"),
                            createdAtMillis = o.optLong("createdAtMillis")
                        )
                    )
                }
            }
        }
    }

    override suspend fun listPaymentRequests(
        idToken: String,
        query: String,
        status: String
    ): Result<List<OwnerPaymentRequestItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val q = URLEncoder.encode(query, "UTF-8")
            val st = URLEncoder.encode(status, "UTF-8")
            val json = requestJson("GET", "$baseUrl/api/owner/payment-requests?q=$q&status=$st", idToken)
            val arr = json.optJSONArray("requests") ?: JSONArray()
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        OwnerPaymentRequestItem(
                            paymentRequestId = o.optString("paymentRequestId"),
                            captainUid = o.optString("captainUid"),
                            captainId = o.optString("captainId"),
                            planId = o.optString("planId"),
                            planName = o.optString("planName"),
                            amountInr = o.optInt("amountInr"),
                            amountPaise = o.optInt("amountPaise"),
                            utrReference = o.optString("utrReference").takeIf { it.isNotEmpty() && it != "null" },
                            screenshotStoragePath = o.optString("screenshotStoragePath").takeIf { it.isNotEmpty() && it != "null" },
                            status = o.optString("status"),
                            createdAtMillis = o.optLong("createdAtMillis"),
                            submittedAtMillis = o.optLong("submittedAtMillis").takeIf { it > 0L },
                            reviewedAtMillis = o.optLong("reviewedAtMillis").takeIf { it > 0L },
                            rejectionReason = o.optString("rejectionReason").takeIf { it.isNotEmpty() && it != "null" }
                        )
                    )
                }
            }
        }
    }

    override suspend fun fetchPaymentScreenshot(
        idToken: String,
        paymentRequestId: String
    ): Result<ByteArray> = withContext(Dispatchers.IO) {
        runCatching {
            val validatedBase = BackendUrlValidator.normalizeAndValidateHttpsUrl(baseUrl)
                ?: error(BackendUrlValidator.PAYMENT_SERVICE_NOT_CONFIGURED_MESSAGE)
            val conn = (URL("$validatedBase/api/owner/payment-requests/$paymentRequestId/screenshot").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 20_000
                setRequestProperty("Authorization", "Bearer $idToken")
            }
            try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    val text = conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                    error("Screenshot fetch error ($code): $text")
                }
                conn.inputStream.use { it.readBytes() }
            } finally {
                conn.disconnect()
            }
        }
    }

    override suspend fun approvePaymentRequest(
        idToken: String,
        paymentRequestId: String,
        note: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val body = JSONObject().put("note", note).toString()
            requestJson("POST", "$baseUrl/api/owner/payment-requests/$paymentRequestId/approve", idToken, body)
            Unit
        }
    }

    override suspend fun rejectPaymentRequest(
        idToken: String,
        paymentRequestId: String,
        reason: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val body = JSONObject().put("reason", reason).toString()
            requestJson("POST", "$baseUrl/api/owner/payment-requests/$paymentRequestId/reject", idToken, body)
            Unit
        }
    }

    override suspend fun listSupportTickets(
        idToken: String,
        query: String,
        status: String,
        category: String
    ): Result<List<OwnerSupportTicket>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val q = URLEncoder.encode(query, "UTF-8")
                val st = URLEncoder.encode(status, "UTF-8")
                val cat = URLEncoder.encode(category, "UTF-8")
                val json = requestJson("GET", "$baseUrl/api/owner/support?q=$q&status=$st&category=$cat", idToken)
                val arr = json.optJSONArray("tickets") ?: JSONArray()
                buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        add(
                            OwnerSupportTicket(
                                id = o.optString("id"),
                                captainId = o.optString("captainId"),
                                category = o.optString("category"),
                                subject = o.optString("subject"),
                                status = o.optString("status"),
                                internalNote = o.optString("internalNote"),
                                whatsappPhone = o.optString("whatsappPhone").takeIf { it.isNotEmpty() }
                            )
                        )
                    }
                }
            }
        }

    override suspend fun listOwnerFaqs(idToken: String): Result<List<OwnerFaqItem>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val json = requestJson("GET", "$baseUrl/api/owner/faqs", idToken)
                val arr = json.optJSONArray("faqs") ?: JSONArray()
                buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        add(
                            OwnerFaqItem(
                                id = o.optString("id"),
                                category = o.optString("category"),
                                question = o.optString("question"),
                                answer = o.optString("answer"),
                                published = o.optBoolean("published"),
                                orderIndex = o.optInt("orderIndex")
                            )
                        )
                    }
                }
            }
        }

    override suspend fun saveOwnerFaq(
        idToken: String,
        id: String?,
        category: String,
        question: String,
        answer: String,
        published: Boolean,
        orderIndex: Int
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val body = JSONObject()
                .put("id", id)
                .put("category", category)
                .put("question", question)
                .put("answer", answer)
                .put("published", published)
                .put("orderIndex", orderIndex)
                .toString()
            requestJson("POST", "$baseUrl/api/owner/faqs", idToken, body)
            Unit
        }
    }

    override suspend fun deleteOwnerFaq(idToken: String, faqId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                requestJson("DELETE", "$baseUrl/api/owner/faqs/$faqId", idToken)
                Unit
            }
        }

    override suspend fun replySupportTicket(
        idToken: String,
        ticketId: String,
        reply: String,
        status: String,
        privateNote: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val body = JSONObject()
                .put("replyMessage", reply)
                .put("status", status)
                .put("privateNote", privateNote)
                .toString()
            requestJson("POST", "$baseUrl/api/owner/support/$ticketId/reply", idToken, body)
            Unit
        }
    }

    override suspend fun publishAnnouncement(
        idToken: String,
        title: String,
        body: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = JSONObject().put("title", title).put("body", body).put("active", true).toString()
            requestJson("POST", "$baseUrl/api/owner/announcements", idToken, payload)
            Unit
        }
    }

    override suspend fun listAuditLogs(idToken: String): Result<List<AuditLogItem>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val json = requestJson("GET", "$baseUrl/api/owner/audit-logs", idToken)
                val arr = json.optJSONArray("logs") ?: JSONArray()
                buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        add(
                            AuditLogItem(
                                id = o.optString("id"),
                                actorUid = o.optString("actorUid"),
                                action = o.optString("action"),
                                targetId = o.optString("targetId"),
                                reason = o.optString("reason"),
                                timestampMillis = o.optLong("timestampMillis")
                            )
                        )
                    }
                }
            }
        }

    private fun requestJson(
        method: String,
        urlString: String,
        idToken: String,
        jsonBody: String? = null
    ): JSONObject {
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
        if (code !in 200..299) {
            error("Owner API error ($code): $text")
        }
        return JSONObject(text.ifBlank { "{}" })
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class OwnerModule {
    @Binds
    @Singleton
    abstract fun bindOwnerBackendClient(impl: HttpOwnerBackendClient): OwnerBackendClient
}
