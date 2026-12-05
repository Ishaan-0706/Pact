package com.socialscreentime.data

import android.content.Context
import java.util.UUID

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

    var displayName: String?
        get() = prefs.getString(KEY_DISPLAY_NAME, null)?.takeIf { it.isNotBlank() }
        set(value) = prefs.edit().putString(KEY_DISPLAY_NAME, value?.trim()).apply()

    var inviteCode: String?
        get() = prefs.getString(KEY_INVITE_CODE, null)?.takeIf { it.isNotBlank() }
        set(value) = prefs.edit().putString(KEY_INVITE_CODE, value?.trim()).apply()

    var avatarIndex: Int
        get() = prefs.getInt(KEY_AVATAR_INDEX, 0)
        set(value) = prefs.edit().putInt(KEY_AVATAR_INDEX, value).apply()

    var customAvatarPath: String?
        get() = prefs.getString(KEY_CUSTOM_AVATAR_PATH, null)?.takeIf { it.isNotBlank() }
        set(value) = prefs.edit().putString(KEY_CUSTOM_AVATAR_PATH, value).apply()

    val deviceId: String
        get() = prefs.getString(KEY_DEVICE_ID, null)?.takeIf { it.isNotBlank() }
            ?: UUID.randomUUID().toString().also { prefs.edit().putString(KEY_DEVICE_ID, it).apply() }

    var shareConsent: Boolean
        get() = prefs.getBoolean(KEY_SHARE_CONSENT, true)
        set(value) = prefs.edit().putBoolean(KEY_SHARE_CONSENT, value).apply()

    fun isConfigured(): Boolean = !authToken.isNullOrBlank() && !groupId.isNullOrBlank()

    fun clearGroup() {
        prefs.edit().remove(KEY_GROUP_ID).remove(KEY_INVITE_CODE).apply()
    }

    companion object {
        private const val PREFS_NAME = "social_screentime_session"
        private const val KEY_BASE_URL = "base_url"
        private const val KEY_AUTH_TOKEN = "auth_token"
        private const val KEY_GROUP_ID = "group_id"
        private const val KEY_DISPLAY_NAME = "display_name"
        private const val KEY_INVITE_CODE = "invite_code"
        private const val KEY_AVATAR_INDEX = "avatar_index"
        private const val KEY_CUSTOM_AVATAR_PATH = "custom_avatar_path"
        private const val KEY_DEVICE_ID = "device_id"
        private const val KEY_SHARE_CONSENT = "share_consent"
        const val DEFAULT_BASE_URL = "http://localhost:3000"
    }
}
