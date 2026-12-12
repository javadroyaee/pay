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
        val fullBody = messages.joinToString("") { it.messageBody ?: "" }

        val prefs = PrefsManager(context)
        if (prefs.siteUrl.isEmpty() || prefs.secretKey.isEmpty()) return

        // 1. بررسی سرشماره در لیست مجاز
        val allowedList = prefs.allowedSenders.split(",").map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        val cleanSender = sender.trim().lowercase()
        val isSenderAllowed = allowedList.isEmpty() || allowedList.any { cleanSender.contains(it) || it.contains(cleanSender) }

        if (!isSenderAllowed) return

        // 2. تبدیل اعداد فارسی/عربی به انگلیسی و بررسی کلمات کلیدی واریز
        val normalizedBody = convertPersianDigits(fullBody)
        val keywords = prefs.depositKeywords.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        val hasKeyword = keywords.any { normalizedBody.contains(it) }

        if (!hasKeyword) {
            prefs.addLog(sender, 0, "رد شد (فاقد کلمه کلیدی واریز)", fullBody)
            return
        }

        // 3. استخراج مبلغ واریزی
        val extractedAmount = extractAmount(normalizedBody, keywords)
        if (extractedAmount <= 0) {
            prefs.addLog(sender, 0, "خطا در تشخیص مبلغ", fullBody)
            return
        }

        // تبدیل ریال به تومان در صورت نیاز
        val finalToman = if (prefs.currencyIsRial && extractedAmount >= 10000) extractedAmount / 10 else extractedAmount

        prefs.addLog(sender, finalToman, "در صف ارسال به سایت...", fullBody)

        // 4. ارسال در پس‌زمینه با صف تلاش مجدد (WorkManager)
        val data = workDataOf(
            "sender" to sender,
            "amount" to finalToman,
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
        val regex = Regex("""(\d{1,3}(?:,\d{3})+|\d{4,})""")
        val matches = regex.findAll(text).toList()
        if (matches.isEmpty()) return 0

        // اولویت با عددی است که نزدیک‌ترین فاصله را با کلمه کلیدی واریز دارد (تا با موجودی حساب اشتباه نشود)
        var bestAmount = 0L
        var minDistance = Int.MAX_VALUE

        for (match in matches) {
            val numStr = match.value.replace(",", "")
            val numVal = numStr.toLongOrNull() ?: continue
            // نادیده گرفتن شماره حساب یا کارت‌های خیلی طولانی
            if (numStr.length > 11) continue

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
