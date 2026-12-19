package com.offlineshare.ui

import android.os.Bundle
import com.offlineshare.databinding.ActivityConnectionGuideBinding

class ConnectionGuideActivity : BaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val b = ActivityConnectionGuideBinding.inflate(layoutInflater)
        setContentView(b.root)
        b.toolbar.setNavigationOnClickListener { finish() }
        b.tvBody.text = """
نصب و راه‌اندازی

۱. فایل APK را از GitHub Releases یا منبع معتبر بگیرید.
۲. در تنظیمات گوشی، نصب از آن منبع را مجاز کنید.
۳. نصب را تمام کنید و نقل نو را باز کنید.
۴. مراحل خوش‌آمدگویی را بخوانید (یا رد کنید).
۵. در تنظیمات، نام دستگاه و در صورت تمایل تصویر/لوگو را تنظیم کنید.

ارسال فایل (پیشنهادی: هات‌اسپات)

۱. روی گوشی فرستنده هات‌اسپات را روشن کنید.
۲. نقل نو → ارسال → انتخاب فایل(ها) → شروع سرور.
۳. QR یا آدرس IP:پورت را ببینید.
۴. گیرنده به همان هات‌اسپات وصل شود (اینترنت لازم نیست).
۵. دریافت → اسکن QR یا ورود آدرس → دانلود.

Wi-Fi Direct

• Location را روشن کنید.
• ارسال: گزینه Direct → ساخت گروه.
• دریافت: جستجوی نزدیک.
• اگر ناپایدار بود به هات‌اسپات برگردید.

فایل‌های چند گیگ

• PIN را خاموش کنید تا Resume ممکن باشد.
• فضای خالی گیرنده بیشتر از حجم فایل باشد.
• صفحه را روشن نگه دارید؛ از قطع شبکه جلوگیری کنید.

رفع اشکال

• هر دو روی یک شبکه باشند.
• یک‌بار سرور را Stop و دوباره Start کنید.
• صرفه‌جویی باتری نقل نو را محدود نکند.
• چند گیرنده می‌توانند هم‌زمان از یک فرستنده دانلود کنند.
        """.trimIndent()
    }
}
