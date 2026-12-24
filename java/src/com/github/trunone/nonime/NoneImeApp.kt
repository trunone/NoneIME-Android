package com.github.trunone.nonime

import android.app.Application
import com.github.trunone.nonime.imecore.AppEnv
import com.github.trunone.nonime.imecore.platform.ClipboardProcessor
import com.github.trunone.nonime.imecore.platform.Prefs
import java.io.File

/// Application：初始化共享目錄、複製 assets 資料檔、掛上偏好與剪貼簿橋接。
class NoneImeApp : Application() {

    override fun onCreate() {
        super.onCreate()
        AppEnv.sharedDir = File(filesDir, "shared").path
        AppEnv.ensureDirs()
        copyAssetsIfNeeded()
        Prefs.install(this)
        // 首次啟動：語言模式歸零成中文模式
        if (!Prefs.firstLaunchDone) {
            Prefs.resetToChineseMode()
            Prefs.firstLaunchDone = true
        }
        ClipboardProcessor.install(this)
    }

    /// assets → sharedDir。assets 只會隨 APK 更新而變，記住 lastUpdateTime 避免每次全量複製。
    private fun copyAssetsIfNeeded() {
        val names = listOf(
            "cintable.bin", "phrases.bin", "zhuyin_data.bin", "pinyin_data.bin",
            "char_freq.bin", "t2s.json", "s2t.json",
        )
        val stamp = try {
            packageManager.getPackageInfo(packageName, 0).lastUpdateTime
        } catch (e: Exception) {
            0L
        }
        val prefs = getSharedPreferences("asset_sync", MODE_PRIVATE)
        if (prefs.getLong("apk_stamp", -1L) == stamp &&
            names.all { File(AppEnv.sharedDir, it).exists() }
        ) return
        var allOk = true
        for (name in names) {
            try {
                val dst = File(AppEnv.sharedDir, name)
                assets.open(name).use { input ->
                    dst.outputStream().use { output -> input.copyTo(output) }
                }
            } catch (e: Exception) {
                allOk = false
            }
        }
        if (allOk) {
            prefs.edit().putLong("apk_stamp", stamp).apply()
            File(AppEnv.sharedDir, "legacy.cin").delete()
        }
    }
}
