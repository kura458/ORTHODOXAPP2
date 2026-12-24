package com.example.orthodoxapp.util

import androidx.compose.runtime.staticCompositionLocalOf

enum class Language(val code: String, val label: String) {
    ENGLISH("en", "English"),
    AMHARIC("am", "አማርኛ")
}

data class AppStrings(
    val loginTitle: String,
    val loginSubtitle: String,
    val emailLabel: String,
    val passwordLabel: String,
    val loginButton: String,
    val registerButton: String,
    val forgotPassword: String,
    val registerPrompt: String,
    val dashboard: String,
    val income: String,
    val expenses: String,
    val chure: String,
    val map: String,
    val notifications: String,
    val settings: String,
    val dioceses: String,
    val churches: String,
    val approvals: String,
    val reports: String,
    val profile: String,
    val profileSettings: String,
    val personalIdentity: String,
    val editProfile: String,
    val languageSettings: String,
    val chooseLanguage: String,
    val languageLabel: String,
    val systemSettings: String,
    val signOut: String,
    val save: String,
    val cancel: String,
    val phoneLabel: String,
    val roleLabel: String,
    val scopeLabel: String,
    val ethiopianMonths: List<String>
)

val EnglishStrings = AppStrings(
    loginTitle = "TEWAHEDO FINANCE MANAGER",
    loginSubtitle = "Manage • Transparency • Faith",
    emailLabel = "Email or Phone Number",
    passwordLabel = "Password",
    loginButton = "LOGIN",
    registerButton = "REGISTER",
    forgotPassword = "Forgot Password?",
    registerPrompt = "Don't have an account? Register",
    dashboard = "Dashboard",
    income = "Income",
    expenses = "Expenses",
    chure = "Chure",
    map = "Map",
    notifications = "Notifications",
    settings = "Settings",
    dioceses = "Dioceses",
    churches = "Churches",
    approvals = "Approvals",
    reports = "Reports",
    profile = "Profile",
    profileSettings = "Profile & Settings",
    personalIdentity = "Personal Identity",
    editProfile = "Edit Profile Information",
    languageSettings = "Language Settings",
    chooseLanguage = "Choose System Language",
    languageLabel = "Language",
    systemSettings = "System & Server Settings",
    signOut = "Sign Out",
    save = "Save",
    cancel = "Cancel",
    phoneLabel = "Phone Number",
    roleLabel = "Ecclesiastical Role",
    scopeLabel = "Assigned Scope",
    ethiopianMonths = listOf(
        "Meskerem", "Tikimt", "Hidar", "Tahsas", "Tir", "Yakatit",
        "Magabit", "Miyazya", "Ginbot", "Sane", "Hamle", "Nehasse", "Pagume"
    )
)

val AmharicStrings = AppStrings(
    loginTitle = "ተዋህዶ የፋይናንስ አስተዳዳሪ",
    loginSubtitle = "አስተዳደር • ግልጽነት • እምነት",
    emailLabel = "ኢሜይል ወይም ስልክ ቁጥር",
    passwordLabel = "የይለፍ ቃል",
    loginButton = "ግባ",
    registerButton = "ተመዝገብ",
    forgotPassword = "የይለፍ ቃል ረስተዋል?",
    registerPrompt = "አካውንት የለዎትም? ይመዝገቡ",
    dashboard = "ዳሽቦርድ",
    income = "ገቢ",
    expenses = "ወጪ",
    chure = "ጩሬ",
    map = "ካርታ",
    notifications = "ማሳወቂያዎች",
    settings = "ቅንብሮች",
    dioceses = "ሀገረ ስብከቶች",
    churches = "አብያተ ክርስቲያናት",
    approvals = "ማጽደቂያዎች",
    reports = "ሪፖርቶች",
    profile = "መገለጫ",
    profileSettings = "መገለጫ እና ቅንብሮች",
    personalIdentity = "የግል መረጃ",
    editProfile = "የግል መረጃን አስተካክል",
    languageSettings = "የቋንቋ ቅንብሮች",
    chooseLanguage = "የሲስተም ቋንቋ ይምረጡ",
    languageLabel = "ቋንቋ",
    systemSettings = "የሲስተም እና የሰርቨር ቅንብሮች",
    signOut = "ውጣ",
    save = "አስቀምጥ",
    cancel = "ሰርዝ",
    phoneLabel = "ስልክ ቁጥር",
    roleLabel = "የአገልግሎት ድርሻ",
    scopeLabel = "የተመደበበት ቦታ",
    ethiopianMonths = listOf(
        "መስከረም", "ጥቅምት", "ህዳር", "ታኅሣሥ", "ጥር", "የካቲት",
        "መጋቢት", "ሚያዝያ", "ግንቦት", "ሰኔ", "ሐምሌ", "ነሐሴ", "ጳጉሜ"
    )
)

val LocalAppStrings = staticCompositionLocalOf { EnglishStrings }
