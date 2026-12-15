package com.prabhu.kaalam.security

import android.content.Context
import android.content.SharedPreferences

/** Phone-only settings (not copied to Drive). */
object Prefs {
    private lateinit var sp: SharedPreferences

    fun init(ctx: Context) {
        if (!::sp.isInitialized) sp = ctx.applicationContext.getSharedPreferences("kaalam_settings", Context.MODE_PRIVATE)
    }

    private fun str(k: String): String? = sp.getString(k, null)
    private fun setStr(k: String, v: String?) = sp.edit().apply { if (v == null) remove(k) else putString(k, v) }.apply()
    private fun bool(k: String, def: Boolean) = sp.getBoolean(k, def)
    private fun setBool(k: String, v: Boolean) = sp.edit().putBoolean(k, v).apply()

    // ---- password / vault ----
    var pinHash: String? get() = str("pinHash"); set(v) = setStr("pinHash", v)
    var pinSalt: String? get() = str("pinSalt"); set(v) = setStr("pinSalt", v)
    var dataSalt: String? get() = str("dataSalt"); set(v) = setStr("dataSalt", v)
    var wrappedKey: String? get() = str("wrappedKey"); set(v) = setStr("wrappedKey", v)
    var failedAttempts: Int get() = sp.getInt("failed", 0); set(v) = sp.edit().putInt("failed", v).apply()
    var lockoutUntil: Long get() = sp.getLong("lockoutUntil", 0); set(v) = sp.edit().putLong("lockoutUntil", v).apply()
    var pinChangedAt: Long get() = sp.getLong("pinChangedAt", 0); set(v) = sp.edit().putLong("pinChangedAt", v).apply()

    // ---- security ----
    var biometric: Boolean get() = bool("biometric", true); set(v) = setBool("biometric", v)
    var lockAfterSec: Int get() = sp.getInt("lockAfter", 60); set(v) = sp.edit().putInt("lockAfter", v).apply()
    var lockAdmin: Boolean get() = bool("lockAdmin", true); set(v) = setBool("lockAdmin", v)
    var hidePreview: Boolean get() = bool("hidePreview", true); set(v) = setBool("hidePreview", v)
    var blockScreenshots: Boolean get() = bool("blockShots", false); set(v) = setBool("blockShots", v)

    // ---- Google ----
    var googleEmail: String? get() = str("googleEmail"); set(v) = setStr("googleEmail", v)

    // ---- Drive ----
    var autoSave: Boolean get() = bool("autoSave", true); set(v) = setBool("autoSave", v)
    var dailyBackup: Boolean get() = bool("dailyBackup", true); set(v) = setBool("dailyBackup", v)
    var wifiOnly: Boolean get() = bool("wifiOnly", false); set(v) = setBool("wifiOnly", v)
    var lastBackupAt: Long get() = sp.getLong("lastBackupAt", 0); set(v) = sp.edit().putLong("lastBackupAt", v).apply()
    var lastDailyBackup: String? get() = str("lastDailyBackup"); set(v) = setStr("lastDailyBackup", v)

    // ---- Calendar ----
    var calendarId: String? get() = str("calendarId"); set(v) = setStr("calendarId", v)
    var calendarTag: Boolean get() = bool("calTag", true); set(v) = setBool("calTag", v)
    var calendarEmoji: Boolean get() = bool("calEmoji", true); set(v) = setBool("calEmoji", v)
    var autoSyncCalendar: Boolean get() = bool("calAuto", true); set(v) = setBool("calAuto", v)
    var calendarReminders: Boolean get() = bool("calReminders", false); set(v) = setBool("calReminders", v)
    var lastCalendarSync: Long get() = sp.getLong("lastCalSync", 0); set(v) = sp.edit().putLong("lastCalSync", v).apply()

    // ---- Appearance ----
    var themeAccent: String get() = str("themeAccent") ?: "TEAL"; set(v) = setStr("themeAccent", v)
    var themeMode: String get() = str("themeMode") ?: "SYSTEM"; set(v) = setStr("themeMode", v)
    var mascot: String get() = str("mascot") ?: "CUPCAKE"; set(v) = setStr("mascot", v)
    var mascotColor: Int get() = sp.getInt("mascotColor", 0); set(v) = sp.edit().putInt("mascotColor", v).apply()
    var animations: Boolean get() = bool("animations", true); set(v) = setBool("animations", v)

    // ---- Wish (last used choices) ----
    var wishVideo: Boolean get() = bool("wishVideo", true); set(v) = setBool("wishVideo", v)
    /** "anim", "myvideo" or "picture" */
    var wishMode: String get() = str("wishMode") ?: (if (wishVideo) "anim" else "picture"); set(v) = setStr("wishMode", v)
    var lastWishVideo: String? get() = str("lastWishVideo"); set(v) = setStr("lastWishVideo", v)
    var myVideoText: Boolean get() = bool("myVideoText", true); set(v) = setBool("myVideoText", v)
    var myVideoPhoto: Boolean get() = bool("myVideoPhoto", true); set(v) = setBool("myVideoPhoto", v)
    var myVideoEffect: String get() = str("myVideoEffect") ?: "PETALS"; set(v) = setStr("myVideoEffect", v)
    var wishEffect: String get() = str("wishEffect") ?: "CONFETTI"; set(v) = setStr("wishEffect", v)
    var wishMotion: String get() = str("wishMotion") ?: "WAVE"; set(v) = setStr("wishMotion", v)
    var wishSeconds: Int get() = sp.getInt("wishSeconds", 8); set(v) = sp.edit().putInt("wishSeconds", v).apply()

    // ---- Star birthday ----
    var starTwiceRule: String get() = str("starTwice") ?: "SECOND"; set(v) = setStr("starTwice", v)
    var placeName: String get() = str("placeName") ?: "Chennai"; set(v) = setStr("placeName", v)

    // ---- App updates ----
    var lastUpdateCheck: Long get() = sp.getLong("lastUpdateCheck", 0); set(v) = sp.edit().putLong("lastUpdateCheck", v).apply()
    var autoUpdateCheck: Boolean get() = bool("autoUpdate", true); set(v) = setBool("autoUpdate", v)

    // ---- Notifications ----
    var reminderHour: Int get() = sp.getInt("reminderHour", 7); set(v) = sp.edit().putInt("reminderHour", v).apply()
    var sentKeys: Set<String>
        get() = sp.getStringSet("sentKeys", emptySet())?.toSet() ?: emptySet()
        set(v) = sp.edit().putStringSet("sentKeys", v).apply()
}
