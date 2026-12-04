package com.socialscreentime.data

import com.socialscreentime.model.CreateGroupResponse
import com.socialscreentime.model.GroupPoolSummary
import com.socialscreentime.model.GroupState
import com.socialscreentime.model.JoinGroupResponse
import com.socialscreentime.model.MemberUsage
import com.socialscreentime.model.TrackingHealth
import com.socialscreentime.model.UsageEvent
import com.socialscreentime.model.UsageEventsResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.net.HttpURLConnection
import java.net.URL

class ApiClient(
    private val baseUrl: String,
    private val authTokenProvider: () -> String?
) {
    suspend fun postUsageEvents(events: List<UsageEvent>): Result<UsageEventsResponse> =
        withContext(Dispatchers.IO) {
            runCatching {
                val payload = JSONObject().apply {
                    put("events", JSONArray().apply {
                        events.forEach { event ->
                            put(JSONObject().apply {
                                put("event_id", event.eventId)
                                put("group_id", event.groupId)
                                put("app_id", event.appId)
                                put("started_at", event.startedAt)
                                put("duration_seconds", event.durationSeconds)
                                put("is_offline_reconciliation", event.isOfflineReconciliation)
                            })
                        }
                    })
                }
                val body = request("POST", "/v1/usage-events", payload.toString())
                parseUsageEventsResponse(JSONObject(body))
            }
        }

    suspend fun getGroupState(groupId: String): Result<GroupState> =
        withContext(Dispatchers.IO) {
            runCatching {
                val body = request("GET", "/v1/groups/$groupId/state", null)
                parseGroupState(JSONObject(body))
            }
        }

    suspend fun createGroup(
        name: String,
        ianaTimezone: String,
        dailyAllowanceSeconds: Int,
        shareUsageConsent: Boolean
    ): Result<CreateGroupResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = JSONObject().apply {
                put("name", name)
                put("iana_timezone", ianaTimezone)
                put("daily_allowance_seconds", dailyAllowanceSeconds)
                put("share_usage_consent", shareUsageConsent)
            }
            val json = JSONObject(request("POST", "/v1/groups", payload.toString()))
            CreateGroupResponse(
                groupId = json.getString("group_id"),
                inviteCode = json.getString("invite_code"),
                periodDate = json.getString("period_date"),
                remainingSeconds = json.getInt("remaining_seconds")
            )
        }
    }

    suspend fun joinGroup(
        inviteCode: String,
        shareUsageConsent: Boolean
    ): Result<JoinGroupResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = JSONObject().apply {
                put("invite_code", inviteCode)
                put("share_usage_consent", shareUsageConsent)
            }
            val json = JSONObject(request("POST", "/v1/groups/join", payload.toString()))
            JoinGroupResponse(
                groupId = json.getString("group_id"),
                memberId = json.getString("member_id"),
                joinedAt = json.getString("joined_at")
            )
        }
    }

    suspend fun postHealth(groupId: String, health: TrackingHealth): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val payload = JSONObject().put("tracking_health", health.name)
                request("POST", "/v1/groups/$groupId/health", payload.toString())
                Unit
            }
        }

    private fun request(method: String, path: String, jsonBody: String?): String {
        val url = URL(baseUrl.trimEnd('/') + path)
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 10_000
            readTimeout = 10_000
            setRequestProperty("Accept", "application/json")
            authTokenProvider()?.let { token ->
                setRequestProperty("Authorization", "Bearer $token")
            }
            if (jsonBody != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                outputStream.use { it.write(jsonBody.toByteArray(Charsets.UTF_8)) }
            }
        }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader()?.use(BufferedReader::readText).orEmpty()
        if (code !in 200..299) {
            throw IllegalStateException("HTTP $code from $path: $text")
        }
        return text
    }

    private fun parseUsageEventsResponse(json: JSONObject): UsageEventsResponse {
        val gs = json.getJSONObject("group_state")
        return UsageEventsResponse(
            acceptedEventIds = json.optJSONArray("accepted_event_ids").toStringList(),
            duplicateEventIds = json.optJSONArray("duplicate_event_ids").toStringList(),
            rejectedEventIds = json.optJSONArray("rejected_events").toRejectedEventIds(),
            groupState = GroupPoolSummary(
                groupId = gs.getString("group_id"),
                periodDate = gs.getString("period_date"),
                dailyAllowanceSeconds = gs.getInt("daily_allowance_seconds"),
                consumedSeconds = gs.getInt("consumed_seconds"),
                remainingSeconds = gs.getInt("remaining_seconds"),
                isExhausted = gs.getBoolean("is_exhausted")
            )
        )
    }

    private fun parseGroupState(json: JSONObject): GroupState {
        val membersJson = json.optJSONArray("members")
        val members = buildList {
            if (membersJson != null) {
                for (i in 0 until membersJson.length()) {
                    val m = membersJson.getJSONObject(i)
                    val health = runCatching {
                        TrackingHealth.valueOf(m.getString("tracking_health"))
                    }.getOrDefault(TrackingHealth.UNAVAILABLE)
                    add(
                        MemberUsage(
                            memberId = m.getString("member_id"),
                            displayName = m.getString("display_name"),
                            consumedSeconds = m.getInt("consumed_seconds"),
                            trackingHealth = health
                        )
                    )
                }
            }
        }
        return GroupState(
            groupId = json.getString("group_id"),
            name = json.getString("name"),
            ianaTimezone = json.getString("iana_timezone"),
            periodDate = json.getString("period_date"),
            resetsAtUtc = json.getString("resets_at_utc"),
            dailyAllowanceSeconds = json.getInt("daily_allowance_seconds"),
            consumedSeconds = json.getInt("consumed_seconds"),
            remainingSeconds = json.getInt("remaining_seconds"),
            isExhausted = json.getBoolean("is_exhausted"),
            members = members
        )
    }

    private fun JSONArray?.toStringList(): List<String> = buildList {
        if (this@toStringList != null) {
            for (i in 0 until length()) add(optString(i))
        }
    }

    private fun JSONArray?.toRejectedEventIds(): List<String> = buildList {
        if (this@toRejectedEventIds != null) {
            for (i in 0 until length()) {
                val obj = optJSONObject(i)
                val id = obj?.optString("event_id")?.takeIf { it.isNotBlank() }
                    ?: optString(i).takeIf { it.isNotBlank() }
                if (id != null) add(id)
            }
        }
    }
}
