package com.example.util

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import com.example.model.AppLanguage
import com.example.model.StudioTab

val LocalAppLanguage = staticCompositionLocalOf { AppLanguage.EN }

/**
 * Lightweight, instant English/Bengali localization table allowing live switching inside Compose
 * without recreating the Activity or interrupting an active RTMP broadcast.
 */
object StudioStrings {
    fun tabLabel(tab: StudioTab, lang: AppLanguage): String = when (lang) {
        AppLanguage.EN -> tab.shortLabel
        AppLanguage.BN -> when (tab) {
            StudioTab.DASHBOARD -> "হোম"
            StudioTab.STUDIO -> "স্টুডিও"
            StudioTab.SOURCES -> "সোর্স"
            StudioTab.SCENES -> "সিন"
            StudioTab.ANALYTICS -> "পরিসংখ্যান"
            StudioTab.SETTINGS -> "সেটিংস"
        }
    }

    fun get(key: String, lang: AppLanguage): String = when (lang) {
        AppLanguage.EN -> en[key] ?: key
        AppLanguage.BN -> bn[key] ?: en[key] ?: key
    }

    private val en = mapOf(
        "app_tagline" to "Pro Mobile Broadcast",
        "go_live" to "Go Live",
        "stop_live" to "Stop Stream",
        "start_record" to "Record",
        "stop_record" to "Stop Rec",
        "live_badge" to "LIVE",
        "offline_badge" to "OFFLINE",
        "settings_title" to "Settings",
        "search_settings" to "Search settings…",
        "language" to "Language",
        "theme_mode" to "Appearance Theme",
        "accent_preset" to "Studio Accent Color",
        "experience_mode" to "Experience Mode",
        "workspace_density" to "Workspace Density",
        "check_updates" to "Check for Updates",
        "update_available" to "Update Available",
        "mandatory_update" to "Mandatory Update Required",
        "download_update" to "Download & Verify APK",
        "install_update" to "Install Update",
        "later" to "Later",
        "up_to_date" to "You're on the latest version",
        "support_center" to "Support & Developer",
        "cloud_account" to "Google Cloud Account",
        "sign_in_google" to "Sign in with Google",
        "sign_out" to "Sign Out",
        "multi_dest_title" to "Multi-Destination RTMP",
        "audio_dsp_title" to "Audio DSP & Noise Controls",
        "scene_presets_title" to "Reusable Scene Presets",
        "storage_title" to "Storage & Recording Library",
        "clean_cache" to "Clean Cache",
        "noise_gate" to "Noise Gate",
        "high_pass" to "High-Pass Filter (Wind/Rumble)",
        "compressor" to "Voice Soft Limiter",
        "auto_ducking" to "Auto-Duck BGM on Voice",
        "submit_ticket" to "Submit Ticket",
        "maintenance_title" to "Scheduled Maintenance",
        "remote_sync" to "Sync Remote Config",
    )

    private val bn = mapOf(
        "app_tagline" to "প্রো মোবাইল ব্রডকাস্ট",
        "go_live" to "লাইভ শুরু করুন",
        "stop_live" to "স্ট্রিম বন্ধ করুন",
        "start_record" to "রেকর্ড",
        "stop_record" to "রেকর্ড বন্ধ",
        "live_badge" to "লাইভ",
        "offline_badge" to "অফলাইন",
        "settings_title" to "সেটিংস",
        "search_settings" to "সেটিংস খুঁজুন…",
        "language" to "ভাষা",
        "theme_mode" to "থিম মোড",
        "accent_preset" to "স্টুডিও অ্যাকসেন্ট রঙ",
        "experience_mode" to "অভিজ্ঞতা মোড",
        "workspace_density" to "ওয়ার্কস্পেস লেআউট",
        "check_updates" to "আপডেট চেক করুন",
        "update_available" to "নতুন আপডেট পাওয়া গেছে",
        "mandatory_update" to "বাধ্যতামূলক আপডেট প্রয়োজন",
        "download_update" to "APK ডাউনলোড ও যাচাই",
        "install_update" to "আপডেট ইনস্টল করুন",
        "later" to "পরে",
        "up_to_date" to "আপনার অ্যাপটি সর্বশেষ সংস্করণে আছে",
        "support_center" to "সাপোর্ট ও ডেভেলপার",
        "cloud_account" to "গুগল ক্লাউড অ্যাকাউন্ট",
        "sign_in_google" to "গুগল দিয়ে সাইন ইন",
        "sign_out" to "সাইন আউট",
        "multi_dest_title" to "মাল্টি-ডেস্টিনেশন RTMP",
        "audio_dsp_title" to "অডিও DSP ও নয়েজ কন্ট্রোল",
        "scene_presets_title" to "সংরক্ষিত সিন প্রিসেট",
        "storage_title" to "স্টোরেজ ও রেকর্ডিং লাইব্রেরি",
        "clean_cache" to "ক্যাশে পরিষ্কার করুন",
        "noise_gate" to "নয়েজ গেট",
        "high_pass" to "হাই-পাস ফিল্টার (বাতাস/শব্দ কমান)",
        "compressor" to "ভয়েস সফট লিমিটার",
        "auto_ducking" to "কথা বললে মিউজিক কমান",
        "submit_ticket" to "টিকেট পাঠান",
        "maintenance_title" to "নির্ধারিত রক্ষণাবেক্ষণ",
        "remote_sync" to "রিমোট কনফিগ সিঙ্ক",
    )
}

@Composable
@ReadOnlyComposable
fun tr(key: String): String = StudioStrings.get(key, LocalAppLanguage.current)
