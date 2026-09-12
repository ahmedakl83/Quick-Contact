package com.example.quickcontact

enum class AppLanguage(val code: String, val displayName: String, val isRtl: Boolean) {
    ARABIC("ar", "العربية", true),
    ENGLISH("en", "English", false);

    companion object {
        fun fromCode(code: String): AppLanguage {
            return when (code.lowercase()) {
                "ar" -> ARABIC
                "en" -> ENGLISH
                else -> {
                    val defaultLang = java.util.Locale.getDefault().language
                    if (defaultLang == "ar") ARABIC else ENGLISH
                }
            }
        }
    }
}

data class AppText(
    val appTitle: String,
    val countryLabel: String,
    val phoneOrNameLabel: String,
    val invalidPhoneError: String,
    val whatsappButton: String,
    val telegramButton: String,
    val dialButton: String,
    val copyWhatsappLink: String,
    val linkCopiedToast: String,
    val chooseWhatsappVersionTitle: String,
    val chooseWhatsappVersionMessage: String,
    val whatsappStandard: String,
    val whatsappBusiness: String,
    val autoRedialDialogTitle: String,
    val autoRedialDialogMessage: String,
    val autoRedialConfirm: String,
    val autoRedialActiveTitle: String,
    val callStatusTitle: String,
    val cancelAutoRedial: String,
    val recentLabel: String,
    val settingsTitle: String,
    val defaultCountrySection: String,
    val themeSection: String,
    val themeLight: String,
    val themeDark: String,
    val themeSystem: String,
    val languageSection: String,
    val recentNumbersSection: String,
    val editNumberTitle: String,
    val clearAllRecent: String,
    val clearAllRecentConfirmTitle: String,
    val clearAllRecentConfirmMessage: String,
    val noRecentNumbers: String,
    val delete: String,
    val edit: String,
    val save: String,
    val cancel: String,
    val callPermissionRequired: String,
    val callConnectedSuccess: String,
    val callCancelledByUser: String,
    val autoRedialFailed: String,
    val searchPlaceholder: String
)

val EnglishStrings = AppText(
    appTitle = "Quick Contact",
    countryLabel = "Country",
    phoneOrNameLabel = "Phone or Name",
    invalidPhoneError = "Enter a valid phone number",
    whatsappButton = "WhatsApp",
    telegramButton = "Telegram",
    dialButton = "DIAL",
    copyWhatsappLink = "Copy WhatsApp Link",
    linkCopiedToast = "Link copied to clipboard",
    chooseWhatsappVersionTitle = "Choose WhatsApp Version",
    chooseWhatsappVersionMessage = "Which WhatsApp version would you like to use?",
    whatsappStandard = "WhatsApp",
    whatsappBusiness = "WhatsApp Business",
    autoRedialDialogTitle = "Auto Redial",
    autoRedialDialogMessage = "Call could not be completed (line is closed, busy, or unreachable).\n\nWould you like to start Auto Redial with an attempt every 10 seconds?",
    autoRedialConfirm = "Yes, Redial",
    autoRedialActiveTitle = "Auto Redial Active",
    callStatusTitle = "Call Status",
    cancelAutoRedial = "Cancel Auto Redial",
    recentLabel = "Recent:",
    settingsTitle = "Settings",
    defaultCountrySection = "Default Country",
    themeSection = "Theme",
    themeLight = "Light",
    themeDark = "Dark",
    themeSystem = "System",
    languageSection = "Language",
    recentNumbersSection = "Recent Numbers",
    editNumberTitle = "Edit Number",
    clearAllRecent = "Clear All",
    clearAllRecentConfirmTitle = "Clear Call History",
    clearAllRecentConfirmMessage = "Are you sure you want to clear all recent numbers?",
    noRecentNumbers = "No recent numbers found.",
    delete = "Delete",
    edit = "Edit",
    save = "Save",
    cancel = "Cancel",
    callPermissionRequired = "Call permission is required to dial directly.",
    callConnectedSuccess = "Call connected successfully",
    callCancelledByUser = "Call cancelled by user.",
    autoRedialFailed = "Auto Redial stopped: 5 attempts failed.",
    searchPlaceholder = "Search country..."
)

val ArabicStrings = AppText(
    appTitle = "جهات الاتصال السريعة",
    countryLabel = "الدولة",
    phoneOrNameLabel = "رقم الهاتف أو الاسم",
    invalidPhoneError = "أدخل رقم هاتف صحيح",
    whatsappButton = "واتساب",
    telegramButton = "تليجرام",
    dialButton = "اتصال",
    copyWhatsappLink = "نسخ رابط واتساب",
    linkCopiedToast = "تم نسخ الرابط إلى الحافظة",
    chooseWhatsappVersionTitle = "اختر نسخة واتساب",
    chooseWhatsappVersionMessage = "ما هي نسخة واتساب التي تود استخدامها؟",
    whatsappStandard = "واتساب",
    whatsappBusiness = "واتساب للأعمال",
    autoRedialDialogTitle = "إعادة الاتصال التلقائي",
    autoRedialDialogMessage = "تعذر إتمام الاتصال بالرقم (الخط مغلق، مشغول، أو خارج التغطية).\n\nهل ترغب في بدء إعادة الاتصال التلقائي بمعدل محاولة كل 10 ثوانٍ؟",
    autoRedialConfirm = "نعم، أعد الاتصال",
    autoRedialActiveTitle = "إعادة الاتصال التلقائي نشطة",
    callStatusTitle = "حالة الاتصال",
    cancelAutoRedial = "إلغاء إعادة الاتصال",
    recentLabel = "الأخيرة:",
    settingsTitle = "الإعدادات",
    defaultCountrySection = "الدولة الافتراضية",
    themeSection = "السمة",
    themeLight = "نهاري",
    themeDark = "ليلي",
    themeSystem = "حسب النظام",
    languageSection = "اللغة",
    recentNumbersSection = "سجل الأرقام الأخيرة",
    editNumberTitle = "تعديل الرقم",
    clearAllRecent = "مسح الكل",
    clearAllRecentConfirmTitle = "مسح السجل",
    clearAllRecentConfirmMessage = "هل أنت متأكد من مسح جميع الأرقام الأخيرة؟",
    noRecentNumbers = "لا توجد أرقام أخيرة.",
    delete = "حذف",
    edit = "تعديل",
    save = "حفظ",
    cancel = "إلغاء",
    callPermissionRequired = "إذن الاتصال مطلوب لإجراء المكالمات مباشرة.",
    callConnectedSuccess = "تم الاتصال بنجاح",
    callCancelledByUser = "تم إلغاء الاتصال من قبل المستخدم.",
    autoRedialFailed = "توقف إعادة الاتصال التلقائي: فشلت 5 محاولات.",
    searchPlaceholder = "بحث عن دولة..."
)

fun getStrings(language: AppLanguage): AppText {
    return when (language) {
        AppLanguage.ARABIC -> ArabicStrings
        AppLanguage.ENGLISH -> EnglishStrings
    }
}
