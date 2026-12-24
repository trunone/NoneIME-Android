package com.github.trunone.nonime.imecore.platform

import android.content.Context
import android.content.SharedPreferences
import com.github.trunone.nonime.imecore.DefaultPreferences
import com.github.trunone.nonime.imecore.IMEPreferences

/// 偏好設定 — SharedPreferences（單一 APK，IME 與設定頁直接共用；對應 iOS App Group UserDefaults）。
/// 只保留引擎相關偏好；UI／主題／觸覺等偏好不在這次移植範圍。
object Prefs : IMEPreferences {
    private lateinit var sp: SharedPreferences

    fun install(context: Context) {
        sp = context.getSharedPreferences("NoneImePrefs", Context.MODE_PRIVATE)
        DefaultPreferences.backing = this
        DefaultPreferences.setSuggestEnabled = { suggestEnabled = it }
    }

    fun addListener(l: SharedPreferences.OnSharedPreferenceChangeListener) =
        sp.registerOnSharedPreferenceChangeListener(l)

    fun removeListener(l: SharedPreferences.OnSharedPreferenceChangeListener) =
        sp.unregisterOnSharedPreferenceChangeListener(l)

    /// 唯一候選且無法再延伸時自動送出
    override var autoCommit: Boolean
        get() = sp.getBoolean("autoCommit", false)
        set(v) = sp.edit().putBoolean("autoCommit", v).apply()

    /// 頂字上屏：滿碼且有候選時，下一鍵自動送出首選、開始下一字。
    override var overflowAutoCommit: Boolean
        get() = sp.getBoolean("overflowAutoCommit", false)
        set(v) = sp.edit().putBoolean("overflowAutoCommit", v).apply()

    /// 送字後顯示字根碼提示
    override var showCodeHint: Boolean
        get() = sp.getBoolean("showCodeHint", false)
        set(v) = sp.edit().putBoolean("showCodeHint", v).apply()

    /// 聯想總開關
    override var suggestEnabled: Boolean
        get() = sp.getBoolean("suggestEnabled", true)
        set(v) = sp.edit().putBoolean("suggestEnabled", v).apply()

    /// 接實體鍵盤時是否仍顯示聯想（與軟鍵盤分開）
    var suggestWithHardKeyboard: Boolean
        get() = sp.getBoolean("suggestWithHardKeyboard", false)
        set(v) = sp.edit().putBoolean("suggestWithHardKeyboard", v).apply()

    /// 無候選時嘗試相鄰鍵模糊比對
    override var fuzzyMatch: Boolean
        get() = sp.getBoolean("fuzzyMatch", true)
        set(v) = sp.edit().putBoolean("fuzzyMatch", v).apply()

    /// 聯想策略（極簡版僅萌典詞組，維持介面相容）
    override var suggestStrategy: String
        get() = sp.getString("suggestStrategy", "general") ?: "general"
        set(v) = sp.edit().putString("suggestStrategy", v).apply()

    /// 詞級語料 — 極簡版只有萌典
    override var wordCorpus: String
        get() = sp.getString("wordCorpus", "moedict") ?: "moedict"
        set(v) = sp.edit().putString("wordCorpus", v).apply()

    /// 字級聯想（bigram/trigram）— 極簡版無字級語料，保留介面
    override var charSuggest: Boolean
        get() = sp.getBoolean("charSuggest", true)
        set(v) = sp.edit().putBoolean("charSuggest", v).apply()

    /// 地區用詞：tw / cn（極簡版無地區語料，保留介面）
    override var regionVariant: String
        get() = sp.getString("regionVariant", "tw") ?: "tw"
        set(v) = sp.edit().putString("regionVariant", v).apply()

    /// 標點配對：打「自動補」
    override var punctuationPairing: Boolean
        get() = sp.getBoolean("punctuationPairing", true)
        set(v) = sp.edit().putBoolean("punctuationPairing", v).apply()

    /// 同音字查詢包含多音字的罕見讀音
    override var homophoneMultiReading: Boolean
        get() = sp.getBoolean("homophoneMultiReading", false)
        set(v) = sp.edit().putBoolean("homophoneMultiReading", v).apply()

    /// 上次使用的語言模式（true = 英文）— 鍵盤啟動時還原
    var lastEnglishMode: Boolean
        get() = sp.getBoolean("lastEnglishMode", false)
        set(v) = sp.edit().putBoolean("lastEnglishMode", v).apply()

    /// 首次啟動：語言模式歸零成中文模式
    fun resetToChineseMode() { lastEnglishMode = false }

    /// 首次啟動整理是否已做過
    var firstLaunchDone: Boolean
        get() = sp.getBoolean("firstLaunchDone", false)
        set(v) = sp.edit().putBoolean("firstLaunchDone", v).apply()

    /// 中文（米）模式字母鍵與組字區以大寫顯示
    override var uppercaseLettersInChinese: Boolean
        get() = sp.getBoolean("uppercaseLettersInChinese", true)
        set(v) = sp.edit().putBoolean("uppercaseLettersInChinese", v).apply()

    /// 蝦米模式組字時隱藏不可能為下一個字根的按鍵
    override var hideImpossibleKeys: Boolean
        get() = sp.getBoolean("hideImpossibleKeys", false)
        set(v) = sp.edit().putBoolean("hideImpossibleKeys", v).apply()

    /// 詞庫開關 — 極簡版僅萌典詞組，預設開啟
    override fun domainEnabled(key: String): Boolean =
        if (sp.contains(key)) sp.getBoolean(key, false) else key == "domain_phrases"

    override fun domainPriority(key: String): Int = sp.getInt(key + "_pri", 0)
}
