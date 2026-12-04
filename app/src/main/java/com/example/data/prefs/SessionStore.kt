package com.example.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import com.example.security.KeystoreCryptoManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.UUID

private val Context.chatLankaDataStore by preferencesDataStore(name = "chat_lanka_prefs")

data class StoredSession(
    val accessToken: String = "",
    val refreshToken: String = "",
    val userId: String = "",
    val username: String = "",
    val displayName: String = "",
    val phoneNumber: String = "",
    val profilePicture: String = "",
    val about: String = "",
    val serverUrl: String = BuildConfig.CHAT_LANKA_API_URL.ifBlank { "http://10.0.2.2:3000" },
    val deviceId: String = "",
)

class SessionStore(private val context: Context) {
    private object Keys {
        val SEALED_ACCESS = stringPreferencesKey("sealed_access_token")
        val SEALED_REFRESH = stringPreferencesKey("sealed_refresh_token")
        val USER_ID = stringPreferencesKey("user_id")
        val USERNAME = stringPreferencesKey("username")
        val DISPLAY_NAME = stringPreferencesKey("display_name")
        val PHONE_NUMBER = stringPreferencesKey("phone_number")
        val PROFILE_PIC = stringPreferencesKey("profile_pic")
        val ABOUT = stringPreferencesKey("about")
        val SERVER_URL = stringPreferencesKey("server_url")
        val DEVICE_ID = stringPreferencesKey("device_id")
    }

    val sessionFlow: Flow<StoredSession> = context.chatLankaDataStore.data.map { prefs ->
        val defaultUrl = BuildConfig.CHAT_LANKA_API_URL.ifBlank { "http://10.0.2.2:3000" }
        StoredSession(
            accessToken = unsealSafe(prefs[Keys.SEALED_ACCESS]),
            refreshToken = unsealSafe(prefs[Keys.SEALED_REFRESH]),
            userId = prefs[Keys.USER_ID].orEmpty(),
            username = prefs[Keys.USERNAME].orEmpty(),
            displayName = prefs[Keys.DISPLAY_NAME].orEmpty(),
            phoneNumber = prefs[Keys.PHONE_NUMBER].orEmpty(),
            profilePicture = prefs[Keys.PROFILE_PIC].orEmpty(),
            about = prefs[Keys.ABOUT].orEmpty(),
            serverUrl = prefs[Keys.SERVER_URL]?.takeIf { it.isNotBlank() } ?: defaultUrl,
            deviceId = prefs[Keys.DEVICE_ID].orEmpty(),
        )
    }

    suspend fun getOrCreateDeviceId(): String {
        val current = context.chatLankaDataStore.data.first()[Keys.DEVICE_ID]
        if (!current.isNullOrBlank()) return current
        val created = "android_${UUID.randomUUID()}"
        context.chatLankaDataStore.edit { it[Keys.DEVICE_ID] = created }
        return created
    }

    suspend fun saveServerUrl(url: String) {
        val cleaned = url.trim().trimEnd('/')
        context.chatLankaDataStore.edit { it[Keys.SERVER_URL] = cleaned }
    }

    suspend fun saveAuthSession(
        accessToken: String,
        refreshToken: String,
        userId: String,
        username: String,
        displayName: String,
        phoneNumber: String,
        profilePicture: String,
        about: String,
    ) {
        context.chatLankaDataStore.edit { prefs ->
            prefs[Keys.SEALED_ACCESS] = KeystoreCryptoManager.seal(accessToken.toByteArray(Charsets.UTF_8))
            prefs[Keys.SEALED_REFRESH] = KeystoreCryptoManager.seal(refreshToken.toByteArray(Charsets.UTF_8))
            prefs[Keys.USER_ID] = userId
            prefs[Keys.USERNAME] = username
            prefs[Keys.DISPLAY_NAME] = displayName
            prefs[Keys.PHONE_NUMBER] = phoneNumber
            prefs[Keys.PROFILE_PIC] = profilePicture
            prefs[Keys.ABOUT] = about
        }
    }

    suspend fun updateTokens(accessToken: String, refreshToken: String) {
        context.chatLankaDataStore.edit { prefs ->
            prefs[Keys.SEALED_ACCESS] = KeystoreCryptoManager.seal(accessToken.toByteArray(Charsets.UTF_8))
            prefs[Keys.SEALED_REFRESH] = KeystoreCryptoManager.seal(refreshToken.toByteArray(Charsets.UTF_8))
        }
    }

    suspend fun updateUserProfile(displayName: String, username: String, about: String, profilePicture: String) {
        context.chatLankaDataStore.edit { prefs ->
            prefs[Keys.DISPLAY_NAME] = displayName
            prefs[Keys.USERNAME] = username
            prefs[Keys.ABOUT] = about
            prefs[Keys.PROFILE_PIC] = profilePicture
        }
    }

    suspend fun clearSession() {
        context.chatLankaDataStore.edit { prefs ->
            prefs.remove(Keys.SEALED_ACCESS)
            prefs.remove(Keys.SEALED_REFRESH)
            prefs.remove(Keys.USER_ID)
            prefs.remove(Keys.USERNAME)
            prefs.remove(Keys.DISPLAY_NAME)
            prefs.remove(Keys.PHONE_NUMBER)
            prefs.remove(Keys.PROFILE_PIC)
            prefs.remove(Keys.ABOUT)
        }
    }

    private fun unsealSafe(sealed: String?): String {
        if (sealed.isNullOrBlank()) return ""
        return try {
            String(KeystoreCryptoManager.unseal(sealed), Charsets.UTF_8)
        } catch (_: Exception) {
            ""
        }
    }
}
