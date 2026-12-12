package ir.jrweb.cardpay

import android.content.Context
import androidx.work.Worker
import androidx.work.WorkerParameters
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

class SmsUploadWorker(context: Context, params: WorkerParameters) : Worker(context, params) {

    override fun doWork(): Result {
        val prefs = PrefsManager(applicationContext)
        val endpoint = prefs.getEndpointUrl()
        val secretKey = prefs.secretKey

        if (endpoint.isEmpty() || secretKey.isEmpty()) return Result.failure()

        val sender = inputData.getString("sender") ?: return Result.failure()
        val amount = inputData.getLong("amount", 0)
        val rawText = inputData.getString("raw_text") ?: ""
        val timestamp = (System.currentTimeMillis() / 1000).toString()

        val payloadToSign = "$sender|$amount|$timestamp"
        val signature = hmacSha256(payloadToSign, secretKey)

        val jsonBody = JSONObject().apply {
            put("sender", sender)
            put("amount", amount)
            put("raw_text", rawText)
            put("timestamp", timestamp)
            put("signature", signature)
        }

        val client = OkHttpClient()
        val body = jsonBody.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
        val request = Request.Builder()
            .url(endpoint)
            .post(body)
            .build()

        return try {
            client.newCall(request).execute().use { response ->
                val respStr = response.body?.string() ?: ""
                if (response.isSuccessful) {
                    val msg = try { JSONObject(respStr).optString("message", "ارسال موفق") } catch (e: Exception) { "ارسال موفق" }
                    prefs.addLog(sender, amount, "موفق: $msg", rawText)
                    Result.success()
                } else {
                    prefs.addLog(sender, amount, "خطای سرور (${response.code}) - تلاش مجدد", rawText)
                    Result.retry()
                }
            }
        } catch (e: Exception) {
            prefs.addLog(sender, amount, "خطای شبکه - در صف تلاش مجدد", rawText)
            Result.retry()
        }
    }

    private fun hmacSha256(data: String, key: String): String {
        val algorithm = "HmacSHA256"
        val mac = Mac.getInstance(algorithm)
        val secretKeySpec = SecretKeySpec(key.toByteArray(Charsets.UTF_8), algorithm)
        mac.init(secretKeySpec)
        val bytes = mac.doFinal(data.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
