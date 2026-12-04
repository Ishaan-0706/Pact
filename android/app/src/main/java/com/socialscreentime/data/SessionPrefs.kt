package com.socialscreentime.data

import android.content.Context

class SessionPrefs(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var baseUrl: String
        get() = prefs.getString(KEY_BASE_URL, DEFAULT_BASE_URL)?.takeIf { it.isNotBlank() } ?: DEFAULT_BASE_URL
        set(value) = prefs.edit().putString(KEY_BASE_URL, value.trim()).apply()

    var authToken: String?
        get() = prefs.getString(KEY_AUTH_TOKEN, null)?.takeIf { it.isNotBlank() }
        set(value) = prefs.edit().putString(KEY_AUTH_TOKEN, value?.trim()).apply()

    var groupId: String?
        get() = prefs.getString(KEY_GROUP_ID, null)?.takeIf { it.isNotBlank() }
        set(value) = prefs.edit().putString(KEY_GROUP_ID, value?.trim()).apply()

    var shareConsent: Boolean
        get() = prefs.getBoolean(KEY_SHARE_CONSENT, true)
        set(value) = prefs.edit().putBoolean(KEY_SHARE_CONSENT, value).apply()

    fun isConfigured(): Boolean = !authToken.isNullOrBlank() && !groupId.isNullOrBlank()

    companion object {
        private const val PREFS_NAME = "social_screentime_session"
        private const val KEY_BASE_URL = "base_url"
        private const val KEY_AUTH_TOKEN = "auth_token"
        private const val KEY_GROUP_ID = "group_id"
        private const val KEY_SHARE_CONSENT = "share_consent"
        const val DEFAULT_BASE_URL = "http://10.0.2.2:3000"
    }
}
