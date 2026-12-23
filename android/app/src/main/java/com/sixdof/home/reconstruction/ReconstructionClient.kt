package com.sixdof.home.reconstruction

import android.content.Context
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

data class ReconstructedModel(val model: File, val collision: File?)

object ReconstructionClient {
    private const val PREFS = "reconstruction_settings"
    private const val MAX_ARCHIVE_BYTES = 1024L * 1024L * 1024L

    fun savedBaseUrl(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("base_url", "") ?: ""

    fun savedEmail(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("email", "") ?: ""

    suspend fun reconstruct(
        context: Context,
        scanId: String,
        scanDirectory: File,
        baseUrlInput: String,
        emailInput: String,
        passwordInput: String,
        onProgress: (Int, String) -> Unit
    ): ReconstructedModel = withContext(Dispatchers.IO) {
        val baseUrl = baseUrlInput.trim().trimEnd('/')
        require(baseUrl.startsWith("https://", ignoreCase = true)) {
            "Use an HTTPS reconstruction server URL. Plain HTTP is blocked for security."
        }
        require(emailInput.contains("@")) { "Enter a valid email address." }
        require(passwordInput.length >= 10) { "Password must contain at least 10 characters." }
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.edit().putString("base_url", baseUrl).putString("email", emailInput.trim()).apply()

        onProgress(2, "Signing in to the reconstruction server")
        val token = authenticate(baseUrl, emailInput.trim(), passwordInput)
        prefs.edit().putString("token", token).putString("token_base_url", baseUrl)
            .putString("token_email", emailInput.trim()).apply()

        val archive = File(scanDirectory, "reconstruction-upload.zip")
        try {
            onProgress(5, "Preparing scan photos")
            createArchive(scanDirectory, archive)
            require(archive.length() in 1..MAX_ARCHIVE_BYTES) {
                "Scan archive is empty or larger than 1 GB. Reduce the number of photos."
            }
            onProgress(10, "Uploading ${archive.length() / (1024 * 1024)} MB to the server")
            val jobId = upload(baseUrl, token, scanId, archive)
            var lastProgress = 10
            while (true) {
                delay(4000)
                val status = requestJson("GET", "$baseUrl/v1/reconstructions/$jobId", token)
                val progress = status.optInt("progress", lastProgress).coerceIn(0, 100)
                val message = status.optString("message", status.optString("stage", "Reconstructing"))
                lastProgress = progress
                onProgress(progress, message)
                when (status.optString("status")) {
                    "complete" -> break
                    "failed" -> throw IllegalStateException(
                        status.optString("error").ifBlank { "Reconstruction failed. Capture more overlapping photos." }
                    )
                    "queued", "processing" -> Unit
                    else -> throw IllegalStateException("The server returned an unknown reconstruction state.")
                }
            }

            onProgress(96, "Downloading the textured 3D model")
            val model = File(scanDirectory, "reconstructed-model.glb")
            download("$baseUrl/v1/reconstructions/$jobId/model", token, model)
            require(model.length() > 1024) { "The server returned an invalid GLB model." }
            val collision = File(scanDirectory, "collision.bin")
            val collisionFile = runCatching {
                download("$baseUrl/v1/reconstructions/$jobId/collision", token, collision)
                collision.takeIf { it.length() >= 36 && it.length() % 36L == 0L }
            }.getOrNull()
            onProgress(100, "3D reconstruction is ready")
            ReconstructedModel(model, collisionFile)
        } finally {
            archive.delete()
        }
    }

    private fun authenticate(baseUrl: String, email: String, password: String): String {
        val body = JSONObject().put("email", email).put("password", password)
        val login = runCatching { requestJson("POST", "$baseUrl/auth/login", null, body) }
        if (login.isSuccess) return login.getOrThrow().getString("access_token")

        val register = runCatching { requestJson("POST", "$baseUrl/auth/register", null, body) }
        if (register.isSuccess) return register.getOrThrow().getString("access_token")
        val retryLogin = runCatching { requestJson("POST", "$baseUrl/auth/login", null, body) }
        if (retryLogin.isSuccess) return retryLogin.getOrThrow().getString("access_token")
        throw IllegalStateException(
            retryLogin.exceptionOrNull()?.message
                ?: register.exceptionOrNull()?.message
                ?: login.exceptionOrNull()?.message
                ?: "Could not authenticate with the reconstruction server."
        )
    }

    private fun createArchive(directory: File, archive: File) {
        val photos = directory.listFiles()
            ?.filter { it.isFile && it.extension.lowercase() in setOf("jpg", "jpeg", "png") }
            ?.sortedBy { it.name }
            .orEmpty()
        require(photos.size >= 12) { "At least 12 photos are required for reconstruction." }
        ZipOutputStream(BufferedOutputStream(archive.outputStream())).use { zip ->
            photos.forEach { photo ->
                zip.putNextEntry(ZipEntry("images/${photo.name}"))
                photo.inputStream().buffered().use { it.copyTo(zip) }
                zip.closeEntry()
            }
            val motion = File(directory, "motion.json")
            if (motion.isFile) {
                zip.putNextEntry(ZipEntry("motion.json"))
                motion.inputStream().buffered().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    private fun upload(baseUrl: String, token: String, scanId: String, archive: File): String {
        val boundary = "HomeCapture-${UUID.randomUUID()}"
        val connection = URL("$baseUrl/v1/reconstructions").openConnection() as HttpURLConnection
        connection.requestMethod = "POST"
        connection.connectTimeout = 30_000
        connection.readTimeout = 180_000
        connection.doOutput = true
        connection.setChunkedStreamingMode(1024 * 1024)
        connection.setRequestProperty("Authorization", "Bearer $token")
        connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
        connection.setRequestProperty("Accept", "application/json")
        try {
            connection.outputStream.use { raw ->
                val out = BufferedOutputStream(raw)
                fun write(value: String) = out.write(value.toByteArray(Charsets.UTF_8))
                write("--$boundary\r\nContent-Disposition: form-data; name=\"scan_id\"\r\n\r\n$scanId\r\n")
                write("--$boundary\r\nContent-Disposition: form-data; name=\"archive\"; filename=\"scan.zip\"\r\nContent-Type: application/zip\r\n\r\n")
                archive.inputStream().buffered().use { it.copyTo(out) }
                write("\r\n--$boundary--\r\n")
                out.flush()
            }
            val code = connection.responseCode
            val response = (if (code in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw IllegalStateException(parseError(response, code))
            return JSONObject(response).getString("job_id")
        } finally {
            connection.disconnect()
        }
    }

    private fun requestJson(method: String, url: String, token: String?, body: JSONObject? = null): JSONObject {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.requestMethod = method
        connection.connectTimeout = 20_000
        connection.readTimeout = 30_000
        connection.setRequestProperty("Accept", "application/json")
        if (token != null) connection.setRequestProperty("Authorization", "Bearer $token")
        if (body != null) {
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        }
        try {
            val code = connection.responseCode
            val response = (if (code in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw IllegalStateException(parseError(response, code))
            return JSONObject(response)
        } finally {
            connection.disconnect()
        }
    }

    private fun download(url: String, token: String, destination: File) {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 30_000
        connection.readTimeout = 180_000
        connection.setRequestProperty("Authorization", "Bearer $token")
        try {
            val code = connection.responseCode
            if (code !in 200..299) {
                val error = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                throw IllegalStateException(parseError(error, code))
            }
            val temp = File(destination.parentFile, destination.name + ".part")
            try {
                BufferedInputStream(connection.inputStream).use { input ->
                    BufferedOutputStream(temp.outputStream()).use { output -> input.copyTo(output) }
                }
                require(temp.length() > 0) { "Downloaded model file is empty." }
                if (!temp.renameTo(destination)) {
                    destination.delete()
                    check(temp.renameTo(destination)) { "Could not save downloaded model." }
                }
            } finally {
                temp.delete()
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun parseError(response: String, code: Int): String {
        val detail = runCatching {
            val json = JSONObject(response)
            json.optString("detail").ifBlank { json.optString("message") }
        }.getOrNull().orEmpty()
        return detail.ifBlank { "Reconstruction server error ($code)." }
    }
}
