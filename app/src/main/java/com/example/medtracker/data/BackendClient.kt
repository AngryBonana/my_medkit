package com.example.medtracker.data

import android.util.Base64
import com.example.medtracker.BuildConfig
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

internal class BackendUnavailable : IOException()
internal class BackendStatus(val status: Int) : IOException()

internal data class RemoteMedicine(
    val id: String,
    val name: String,
    val manufactureDate: String,
    val expiryDate: String,
    val photo: ByteArray?,
    val deleted: Boolean,
    val revision: Long,
    val mutationId: String,
)

internal data class MedicinePage(val items: List<RemoteMedicine>, val hasMore: Boolean)

internal class BackendClient(private val baseUrl: String = BuildConfig.MEDKIT_BACKEND_URL) {
    val configured: Boolean
        get() = baseUrl.startsWith("https://") || (BuildConfig.DEBUG && baseUrl.startsWith("http://"))

    fun authenticate(email: String, password: String, register: Boolean): AccountSession {
        val action = if (register) "register" else "login"
        val body = JSONObject().put("email", email.trim()).put("password", password)
        val result = request("POST", "/api/auth/$action", body = body)
        val user = result.getJSONObject("user")
        val token = result.getString("token")
        val id = user.getLong("id")
        if (id <= 0 || token.isBlank()) throw IOException("Invalid session response")
        return AccountSession(baseUrl, id, user.getString("email"), token)
    }

    fun changes(token: String, after: Long): MedicinePage {
        val result = request("GET", "/api/medicines?after=$after", token)
        val items = result.getJSONArray("items")
        return MedicinePage(
            List(items.length()) { parseMedicine(items.getJSONObject(it)) },
            result.getBoolean("has_more"),
        )
    }

    fun put(token: String, item: StoredMedicine, photo: ByteArray?): RemoteMedicine {
        val body = JSONObject()
            .put("base_revision", item.revision)
            .put("mutation_id", item.pendingMutation)
            .put("deleted", item.deleted)
        if (!item.deleted) {
            body.put("name", item.name)
                .put("manufacture_date", item.manufactureDate)
                .put("expiry_date", item.expiryDate)
            if (photo != null) body.put("photo", Base64.encodeToString(photo, Base64.NO_WRAP))
        }
        val result = request("PUT", "/api/medicines/${item.id}", token, body, allowConflict = true)
        return parseMedicine(result).also {
            if (it.id != item.id) throw IOException("Unexpected medicine ID")
        }
    }

    private fun parseMedicine(json: JSONObject): RemoteMedicine {
        val id = json.getString("id")
        if (UUID.fromString(id).toString() != id) throw IOException("Invalid medicine ID")
        val photo = if (json.isNull("photo")) null else Base64.decode(json.getString("photo"), Base64.DEFAULT)
        return RemoteMedicine(
            id, json.getString("name"), json.getString("manufacture_date"), json.getString("expiry_date"),
            photo, json.getBoolean("deleted"), json.getLong("revision"), json.getString("mutation_id"),
        )
    }

    private fun request(
        method: String,
        path: String,
        token: String? = null,
        body: JSONObject? = null,
        allowConflict: Boolean = false,
    ): JSONObject {
        if (!configured) throw BackendUnavailable()
        val connection = URL(baseUrl + path).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.setRequestProperty("Accept", "application/json")
            token?.let { connection.setRequestProperty("Authorization", "Bearer $it") }
            if (body != null) {
                val bytes = body.toString().toByteArray(Charsets.UTF_8)
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.setFixedLengthStreamingMode(bytes.size)
                connection.outputStream.use { it.write(bytes) }
            }
            val status = connection.responseCode
            val conflict = allowConflict && status == HttpURLConnection.HTTP_CONFLICT
            if (status !in 200..299 && !conflict) throw BackendStatus(status)
            val stream = if (conflict) connection.errorStream else connection.inputStream
            return stream?.bufferedReader(Charsets.UTF_8)?.use { JSONObject(it.readText()) }
                ?: throw IOException("Empty server response")
        } finally {
            connection.disconnect()
        }
    }
}
