package com.example.features.drawer

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.BuildConfig
import com.example.domain.validation.Tak1UserDataValidator
import com.example.features.activation.Tak1RedBankConfig
import com.example.utilities.PersianTextUtils

enum class Tak1ContactCategory(
    val title: String,
    val subtitle: String,
    val emailSubject: String
) {
    GENERAL_SUPPORT(
        title = "پشتیبانی عمومی",
        subtitle = "سوالات عمومی و راهنمایی استفاده از برنامه",
        emailSubject = "درخواست پشتیبانی همراه تک۱"
    ),
    BUG_REPORT(
        title = "گزارش مشکل",
        subtitle = "اعلام خطا، باگ یا مشکل فنی در بخش‌های مختلف برنامه",
        emailSubject = "گزارش مشکل همراه تک۱"
    ),
    REOPEN_REQUEST(
        title = "درخواست بازگشایی رایگان هوش مصنوعی",
        subtitle = "درخواست بررسی و فعال‌سازی رایگان هوش مصنوعی همراه تک۱",
        emailSubject = "درخواست بازگشایی رایگان هوش مصنوعی همراه تک۱"
    )
}

data class FreeActivationValidationResult(
    val isValid: Boolean,
    val normalizedName: String,
    val normalizedPhone: String,
    val nameError: String? = null,
    val phoneError: String? = null
)

data class BugReportValidationResult(
    val isValid: Boolean,
    val normalizedName: String,
    val normalizedPhone: String,
    val normalizedDescription: String,
    val nameError: String? = null,
    val phoneError: String? = null,
    val descriptionError: String? = null
)

sealed interface EmailLaunchOutcome {
    data object Opened : EmailLaunchOutcome
    data object NoEmailAppInstalled : EmailLaunchOutcome
}

sealed interface EitaaLaunchOutcome {
    data object OpenedInEitaa : EitaaLaunchOutcome
    data object OpenedInBrowser : EitaaLaunchOutcome
    data object Failed : EitaaLaunchOutcome
}

object Tak1SupportContactHelper {

    const val SUPPORT_EMAIL = Tak1RedBankConfig.OWNER_EMAIL
    const val GENERAL_EMAIL_SUBJECT = "درخواست پشتیبانی همراه تک۱"
    const val FREE_ACTIVATION_EMAIL_SUBJECT = "درخواست فعال‌سازی رایگان همراه تک۱"
    const val EITAA_ID = "Tosedahndeantk1"
    const val EITAA_URL = "https://eitaa.com/Tosedahndeantk1"
    const val EITAA_PACKAGE_NAME = "ir.eitaa.messenger"

    private val LOCAL_IRAN_MOBILE_11_REGEX = Regex("^09\\d{9}$")

    fun buildCategoryMessageBody(
        category: Tak1ContactCategory,
        versionName: String = BuildConfig.VERSION_NAME,
        applicantName: String = "",
        applicantPhone: String = ""
    ): String {
        val persianVersion = PersianTextUtils.toPersianDigits(versionName)
        return when (category) {
            Tak1ContactCategory.GENERAL_SUPPORT -> """
سلام، وقت بخیر

من از کاربران برنامه همراه تک۱ هستم و برای دریافت پشتیبانی پیام می‌دهم.

موضوع درخواست:
توضیحات:

نسخه برنامه: $persianVersion

با تشکر
""".trimIndent()

            Tak1ContactCategory.BUG_REPORT -> """
سلام، وقت بخیر

من از کاربران برنامه همراه تک۱ هستم و قصد گزارش یک مشکل فنی را دارم.

بخش دارای مشکل:
شرح دقیق مشکل و مراحل بروز خطا:

نسخه برنامه: $persianVersion

با تشکر
""".trimIndent()

            Tak1ContactCategory.REOPEN_REQUEST -> """
سلام، وقت بخیر

درخواست بازگشایی رایگان هوش مصنوعی برنامه همراه تک۱ را دارم.

اطلاعات متقاضی:
نام و نام خانوادگی: ${applicantName.trim()}
شماره تماس ۱۱ رقمی: ${applicantPhone.trim()}
نوع درخواست: بازگشایی رایگان هوش مصنوعی

لطفاً درخواست من را بررسی و نتیجه را اعلام کنید.

نسخه برنامه: $persianVersion

با تشکر
کاربر همراه تک۱
""".trimIndent()
        }
    }

    fun validateFreeActivationInput(
        rawName: String,
        rawPhone: String
    ): FreeActivationValidationResult {
        val nameResult = Tak1UserDataValidator.validatePersianName(rawName)
        val phoneResult = Tak1UserDataValidator.validateIranMobile(rawPhone)

        return FreeActivationValidationResult(
            isValid = nameResult.isValid && phoneResult.isValid,
            normalizedName = nameResult.normalizedValue,
            normalizedPhone = if (phoneResult.isValid) phoneResult.normalizedValue else "",
            nameError = nameResult.errorMessage,
            phoneError = phoneResult.errorMessage
        )
    }

    fun validateBugReportInput(
        rawName: String,
        rawPhone: String,
        rawDescription: String
    ): BugReportValidationResult {
        val nameResult = Tak1UserDataValidator.validatePersianName(rawName)
        val phoneResult = Tak1UserDataValidator.validateIranMobile(rawPhone)
        val cleanDescription = rawDescription.trim().replace(Regex("\\s+"), " ")
        val descriptionError = when {
            cleanDescription.isBlank() -> "لطفاً شرح مشکل را وارد کنید."
            cleanDescription.length < 10 -> "شرح مشکل باید حداقل ۱۰ کاراکتر باشد تا بررسی دقیق انجام شود."
            cleanDescription.length > 500 -> "شرح مشکل نباید بیش از ۵۰۰ کاراکتر باشد."
            else -> null
        }

        return BugReportValidationResult(
            isValid = nameResult.isValid && phoneResult.isValid && descriptionError == null,
            normalizedName = nameResult.normalizedValue,
            normalizedPhone = if (phoneResult.isValid) phoneResult.normalizedValue else "",
            normalizedDescription = cleanDescription,
            nameError = nameResult.errorMessage,
            phoneError = phoneResult.errorMessage,
            descriptionError = descriptionError
        )
    }

    fun buildBugReportMessageBody(
        fullName: String,
        phone11Digits: String,
        problemDescription: String,
        versionName: String = BuildConfig.VERSION_NAME
    ): String {
        val persianVersion = PersianTextUtils.toPersianDigits(versionName)
        return """
سلام، وقت بخیر

من از کاربران برنامه همراه تک۱ هستم و گزارش مشکل زیر را ارسال می‌کنم:

نام و نام خانوادگی: ${fullName.trim()}
شماره تماس ۱۱ رقمی: ${phone11Digits.trim()}

شرح مشکل:
${problemDescription.trim()}

نسخه برنامه: $persianVersion

با تشکر
کاربر همراه تک۱
""".trimIndent()
    }

    /**
     * Validates an 11-digit Iranian mobile number (accepts ASCII, Persian, and Arabic-Indic digits).
     * Rejects 10-digit, 12-digit, letters, or invalid symbols.
     */
    fun normalizeStrict11DigitPhone(rawPhone: String): String? {
        val result = Tak1UserDataValidator.validateIranMobile(rawPhone)
        return result.normalizedValue.takeIf { result.isValid && LOCAL_IRAN_MOBILE_11_REGEX.matches(it) }
    }

    fun buildFreeActivationRequestMessage(
        fullName: String,
        phone11Digits: String
    ): String {
        return """
سلام، وقت بخیر

درخواست فعال‌سازی رایگان برنامه همراه تک۱ را دارم.

اطلاعات متقاضی:

نام و نام خانوادگی: ${fullName.trim()}

شماره تماس: ${phone11Digits.trim()}

نوع درخواست: فعال‌سازی رایگان

لطفاً درخواست من را بررسی و نتیجه را اعلام کنید.

با تشکر
کاربر همراه تک۱
""".trimIndent()
    }

    fun buildMailtoIntent(
        email: String = SUPPORT_EMAIL,
        subject: String,
        body: String
    ): Intent {
        val mailtoUri = Uri.parse(
            "mailto:$email" +
                "?subject=" + Uri.encode(subject) +
                "&body=" + Uri.encode(body)
        )
        return Intent(Intent.ACTION_SENDTO, mailtoUri)
    }

    fun buildEitaaAppIntent(url: String = EITAA_URL): Intent =
        Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            setPackage(EITAA_PACKAGE_NAME)
        }

    fun buildBrowserIntent(url: String = EITAA_URL): Intent =
        Intent(Intent.ACTION_VIEW, Uri.parse(url))

    fun copyToClipboard(
        context: Context,
        label: String,
        text: String
    ): Boolean {
        return runCatching {
            val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                ?: return false
            manager.setPrimaryClip(ClipData.newPlainText(label, text))
            true
        }.getOrDefault(false)
    }

    fun isEitaaInstalled(context: Context): Boolean {
        return runCatching {
            val pm = context.packageManager
            val appIntent = buildEitaaAppIntent()
            appIntent.resolveActivity(pm) != null || pm.getLaunchIntentForPackage(EITAA_PACKAGE_NAME) != null
        }.getOrDefault(false)
    }

    fun isEmailAppAvailable(context: Context): Boolean {
        return runCatching {
            val probe = buildMailtoIntent(
                email = SUPPORT_EMAIL,
                subject = GENERAL_EMAIL_SUBJECT,
                body = ""
            )
            probe.resolveActivity(context.packageManager) != null
        }.getOrDefault(false)
    }

    fun launchEmailClient(
        context: Context,
        email: String = SUPPORT_EMAIL,
        subject: String,
        body: String
    ): EmailLaunchOutcome {
        val intent = buildMailtoIntent(email = email, subject = subject, body = body).apply {
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        val pm = context.packageManager
        val canResolve = runCatching { intent.resolveActivity(pm) != null }.getOrDefault(false)
        if (!canResolve) {
            return EmailLaunchOutcome.NoEmailAppInstalled
        }
        return runCatching {
            context.startActivity(intent)
            EmailLaunchOutcome.Opened
        }.getOrElse {
            EmailLaunchOutcome.NoEmailAppInstalled
        }
    }

    fun launchEitaaSupport(
        context: Context,
        url: String = EITAA_URL
    ): EitaaLaunchOutcome {
        if (isEitaaInstalled(context)) {
            val eitaaIntent = buildEitaaAppIntent(url).apply {
                if (context !is Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            val openedDirect = runCatching {
                context.startActivity(eitaaIntent)
                true
            }.getOrDefault(false)
            if (openedDirect) {
                return EitaaLaunchOutcome.OpenedInEitaa
            }
        }

        val browserIntent = buildBrowserIntent(url).apply {
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        val canResolveBrowser = runCatching {
            browserIntent.resolveActivity(context.packageManager) != null
        }.getOrDefault(false)
        if (!canResolveBrowser) {
            return EitaaLaunchOutcome.Failed
        }
        return runCatching {
            context.startActivity(browserIntent)
            EitaaLaunchOutcome.OpenedInBrowser
        }.getOrElse {
            EitaaLaunchOutcome.Failed
        }
    }

    fun sharePlainText(
        context: Context,
        subject: String,
        text: String
    ): Boolean {
        return runCatching {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_TEXT, text)
            }
            val chooser = Intent.createChooser(intent, "ارسال پیام پشتیبانی همراه تک۱").apply {
                if (context !is Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }
}
