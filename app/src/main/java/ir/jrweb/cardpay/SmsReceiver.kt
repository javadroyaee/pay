package ir.jrweb.cardpay

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import androidx.work.*
import java.util.concurrent.TimeUnit

class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return

        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isEmpty()) return

        val sender = messages[0].originatingAddress ?: return
        val fullBody = messages.joinToString("\n") { it.messageBody ?: "" }

        val prefs = PrefsManager(context)
        if (prefs.siteUrl.isEmpty() || prefs.secretKey.isEmpty()) return

        // استانداردسازی شماره فرستنده (حذف فاصله‌ها و تبدیل +98 به 0)
        val cleanSender = normalizePhone(sender)
        val allowedList = prefs.allowedSenders
            .split(",")
            .map { normalizePhone(it) }
            .filter { it.isNotEmpty() }

        val isSenderAllowed = allowedList.isEmpty() || allowedList.any {
            cleanSender.contains(it) || it.contains(cleanSender)
        }

        if (!isSenderAllowed) return

        val normalizedBody = convertPersianDigits(fullBody)
        val keywords = prefs.depositKeywords.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        val hasKeyword = keywords.any { normalizedBody.contains(it) }

        if (!hasKeyword) {
            prefs.addLog(sender, 0, "رد شد (فاقد کلمه کلیدی واریز)", fullBody)
            return
        }

        val extractedAmount = extractAmount(normalizedBody, keywords)
        if (extractedAmount <= 0) {
            prefs.addLog(sender, 0, "خطا در تشخیص مبلغ", fullBody)
            return
        }

        val finalRial = if (prefs.smsIsToman) extractedAmount * 10 else extractedAmount

        prefs.addLog(sender, finalRial, "در صف ارسال به سایت...", fullBody)

        val data = workDataOf(
            "sender" to sender,
            "amount" to finalRial,
            "raw_text" to fullBody
        )

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val uploadRequest = OneTimeWorkRequestBuilder<SmsUploadWorker>()
            .setInputData(data)
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
            .build()

        WorkManager.getInstance(context).enqueue(uploadRequest)
    }

    private fun normalizePhone(raw: String): String {
        var s = convertPersianDigits(raw).replace(" ", "").replace("-", "").trim().lowercase()
        if (s.startsWith("+98")) {
            s = "0" + s.substring(3)
        } else if (s.startsWith("0098")) {
            s = "0" + s.substring(4)
        }
        return s
    }

    private fun convertPersianDigits(input: String): String {
        val persian = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')
        val arabic = charArrayOf('٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩')
        var result = input
        for (i in 0..9) {
            result = result.replace(persian[i], ('0' + i))
            result = result.replace(arabic[i], ('0' + i))
        }
        return result
    }

    private fun extractAmount(text: String, keywords: List<String>): Long {
        // بخش مربوط به "موجودی" یا "مانده" را جدا می‌کنیم تا مبلغ واریز با موجودی حساب اشتباه نشود
        val relevantText = text.split("موجودی", "مانده").firstOrNull() ?: text

        // تشخیص عدد حتی اگر مستقیماً به حروف فارسی مثل "100,020ریال" چسبیده باشد
        val regex = Regex("""(\d{1,3}(?:,\d{3})+|\d{3,})""")
        val matches = regex.findAll(relevantText).toList()

        // اگر در بخش اول عددی نبود، کل متن را بگرد
        val targetMatches = if (matches.isNotEmpty()) matches else regex.findAll(text).toList()
        if (targetMatches.isEmpty()) return 0

        var bestAmount = 0L
        var minDistance = Int.MAX_VALUE

        for (match in targetMatches) {
            val numStr = match.value.replace(",", "")
            val numVal = numStr.toLongOrNull() ?: continue
            if (numStr.length > 12) continue

            for (kw in keywords) {
                val kwIndex = text.indexOf(kw)
                if (kwIndex != -1) {
                    val dist = kotlin.math.abs(match.range.first - kwIndex)
                    if (dist < minDistance) {
                        minDistance = dist
                        bestAmount = numVal
                    }
                }
            }
        }
        return bestAmount
    }
}
