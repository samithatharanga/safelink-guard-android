package com.example.domain

enum class AppLanguage(
    val code: String,
    val shortLabel: String,
    val nativeName: String
) {
    ENGLISH(code = "en", shortLabel = "EN", nativeName = "English"),
    SINHALA(code = "si", shortLabel = "සිං", nativeName = "සිංහල"),
    TAMIL(code = "ta", shortLabel = "தமிழ்", nativeName = "தமிழ்");

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: ENGLISH
    }
}

enum class AppThemeMode(val storageKey: String) {
    LIGHT("light"),
    DARK("dark"),
    SYSTEM("system");

    companion object {
        fun fromKey(key: String?): AppThemeMode =
            entries.firstOrNull { it.storageKey.equals(key, ignoreCase = true) } ?: LIGHT
    }
}
