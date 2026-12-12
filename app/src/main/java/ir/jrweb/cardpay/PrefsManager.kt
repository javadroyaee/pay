package ir.jrweb.cardpay

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class PrefsManager(context: Context) {
    private val prefs = context.getSharedPreferences("jrweb_card_prefs", Context.MODE_PRIVATE)

    var siteUrl: String
        get() = prefs.getString("site_url", "") ?: ""
        set(value) {
            prefs.edit().putString("site_url", normalizeUrl(value)).apply()
        }

    var secretKey: String
        get() = prefs.getString("secret_key", "") ?: ""
        set(value) = prefs.edit().putString("secret_key", value.trim()).apply()

    var allowedSenders: String
        get() = prefs.getString("allowed_senders", "09999987641,+982000,983000,BLU,MELLI,MELLAT,SAMAN,PASARGAD") ?: ""
        set(value) = prefs.edit().putString("allowed_senders", value.trim()).apply()

    var depositKeywords: String
        get() = prefs.getString("deposit_keywords", "واریز,نشست,افزایش,انتقال به,به حساب") ?: ""
        set(value) = prefs.edit().putString("deposit_keywords", value.trim()).apply()

    // پیش‌فرض false است تا مبلغ پیامک بانکی دقیقاً به ریال (مطابق با افزونه وردپرس) ارسال شود
    var smsIsToman: Boolean
        get() = prefs.getBoolean("sms_is_toman", false)
        set(value) = prefs.edit().putBoolean("sms_is_toman", value).apply()

    fun normalizeUrl(raw: String): String {
        var url = raw.trim()
        if (url.isEmpty()) return ""
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            url = "https://$url"
        }
        url = url.trimEnd('/')
        if (url.endsWith("/wp-json")) {
            url = url.removeSuffix("/wp-json")
        }
        return url
    }

    fun getEndpointUrl(): String {
        val base = normalizeUrl(siteUrl)
        return if (base.isNotEmpty()) "$base/wp-json/jrweb-card/v1/verify-sms" else ""
    }

    fun addLog(sender: String, amountRial: Long, status: String, snippet: String) {
        val arr = JSONArray(prefs.getString("sms_logs", "[]"))
        val obj = JSONObject().apply {
            put("sender", sender)
            put("amount", amountRial)
            put("status", status)
            put("snippet", snippet.take(60))
            put("time", java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date()))
        }
        val newArr = JSONArray()
        newArr.put(obj)
        for (i in 0 until minOf(arr.length(), 49)) {
            newArr.put(arr.getJSONObject(i))
        }
        prefs.edit().putString("sms_logs", newArr.toString()).apply()
    }

    fun getLogs(): List<JSONObject> {
        val arr = JSONArray(prefs.getString("sms_logs", "[]"))
        val list = mutableListOf<JSONObject>()
        for (i in 0 until arr.length()) {
            list.add(arr.getJSONObject(i))
        }
        return list
    }
}
