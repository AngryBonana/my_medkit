package com.example.medtracker.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.medtracker.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.IOException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal data class AccountSession(val backend: String, val id: Long, val email: String, val token: String?) {
    val owner: String get() = "$backend#$id"
}

internal class SessionStore(context: Context) {
    private val prefs = context.getSharedPreferences("medkit_session", Context.MODE_PRIVATE)
    private val current = MutableStateFlow(read())
    val session = current.asStateFlow()

    @Synchronized
    fun save(session: AccountSession?) {
        val editor = prefs.edit()
        if (session == null) {
            editor.remove("session")
        } else {
            val json = JSONObject().put("backend", session.backend).put("id", session.id)
                .put("email", session.email).put("token", session.token ?: JSONObject.NULL)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key())
            val encrypted = cipher.doFinal(json.toString().toByteArray(Charsets.UTF_8))
            editor.putString("session", Base64.encodeToString(cipher.iv + encrypted, Base64.NO_WRAP))
        }
        if (!editor.commit()) throw IOException("Could not save session")
        current.value = session
    }

    @Synchronized
    fun expire(expected: AccountSession) {
        if (current.value == expected) save(expected.copy(token = null))
    }

    private fun read(): AccountSession? {
        val encoded = prefs.getString("session", null) ?: return null
        return runCatching {
            val bytes = Base64.decode(encoded, Base64.DEFAULT)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, 12))
            val json = JSONObject(cipher.doFinal(bytes, 12, bytes.size - 12).toString(Charsets.UTF_8))
            AccountSession(
                json.getString("backend"), json.getLong("id"), json.getString("email"),
                if (json.isNull("token")) null else json.getString("token"),
            ).takeIf { it.backend == BuildConfig.MEDKIT_BACKEND_URL }
        }.getOrNull()
    }

    private fun key(): SecretKey {
        val alias = "medkit.account.v1"
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(alias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build(),
        )
        return generator.generateKey()
    }
}
