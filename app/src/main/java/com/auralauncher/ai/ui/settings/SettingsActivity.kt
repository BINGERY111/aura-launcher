package com.auralauncher.ai.ui.settings

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.auralauncher.ai.AuraApplication
import com.auralauncher.ai.model.WallpaperPreset
import com.auralauncher.ai.ui.theme.AuraTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

class SettingsActivity : FragmentActivity() {

    private var resumeTick by mutableIntStateOf(0)

    private val roleLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        resumeTick++
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        resumeTick++
    }

    private val galleryWallpaperLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            importCustomWallpaper(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = AuraApplication.instance
        val initialSection = intent?.getIntExtra("initial_section", -1) ?: -1

        setContent {
            AuraTheme(forceDark = true) {
                SettingsScreenRoot(
                    app = app,
                    initialSection = initialSection,
                    resumeTick = resumeTick,
                    onBack = { finish() },
                    onRequestDefaultHome = {
                        runCatching {
                            roleLauncher.launch(app.systemActions.createDefaultHomeIntent())
                        }.onFailure {
                            Toast.makeText(this, "请在系统设置中将灵枢桌面设为默认主屏幕", Toast.LENGTH_LONG).show()
                        }
                    },
                    onRequestRuntimePermissions = {
                        permissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.RECORD_AUDIO,
                                Manifest.permission.READ_CONTACTS,
                                Manifest.permission.CALL_PHONE
                            )
                        )
                    },
                    onPickGalleryWallpaper = {
                        galleryWallpaperLauncher.launch("image/*")
                    },
                    onCopyToClipboard = { label, text ->
                        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText(label, text))
                        Toast.makeText(this, "已复制到剪贴板", Toast.LENGTH_SHORT).show()
                    },
                    onReadClipboard = {
                        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString().orEmpty()
                    },
                    onShowToast = { msg ->
                        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        resumeTick++
    }

    private fun importCustomWallpaper(uri: Uri) {
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val dir = File(filesDir, "wallpapers").apply { mkdirs() }
                    val out = File(dir, "custom_wallpaper_${System.currentTimeMillis()}.jpg")
                    // Clean older custom wallpaper files
                    dir.listFiles()?.forEach { if (it != out) it.delete() }
                    contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(out).use { output -> input.copyTo(output) }
                    } ?: throw IllegalStateException("无法读取所选图片")
                    // Validate image decodes
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(out.absolutePath, opts)
                    require(opts.outWidth > 0 && opts.outHeight > 0) { "图片格式无效" }
                    out.absolutePath
                }
            }
            result.fold(
                onSuccess = { path ->
                    AuraApplication.instance.settingsRepository.updateSettings {
                        it.copy(
                            wallpaperPreset = WallpaperPreset.CUSTOM_IMAGE,
                            customWallpaperPath = path
                        )
                    }
                    Toast.makeText(this@SettingsActivity, "已应用相册壁纸！还可点击下方设为系统全局壁纸", Toast.LENGTH_SHORT).show()
                },
                onFailure = { e ->
                    Toast.makeText(this@SettingsActivity, "导入壁纸失败：${e.message}", Toast.LENGTH_SHORT).show()
                }
            )
        }
    }
}
