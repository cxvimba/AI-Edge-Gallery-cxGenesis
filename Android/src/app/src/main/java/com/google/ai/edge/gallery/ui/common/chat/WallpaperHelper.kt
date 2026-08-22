package com.google.ai.edge.gallery.ui.common.chat

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.io.FileOutputStream

object WallpaperHelper {
    private const val WALLPAPER_FILE_NAME = "custom_chat_wallpaper.jpg"
    private const val PREFS_NAME = "wallpaper_prefs"
    private const val KEY_DIM_LEVEL = "key_dim_level"
    const val DEFAULT_DIM = 0.35f

    var wallpaperVersion by mutableLongStateOf(0L)
        private set

    fun notifyChanged() {
        wallpaperVersion = System.currentTimeMillis()
    }

    fun hasWallpaper(context: Context): Boolean {
        return File(context.filesDir, WALLPAPER_FILE_NAME).exists()
    }

    private fun getWallpaperFile(context: Context): File {
        return File(context.filesDir, WALLPAPER_FILE_NAME)
    }

    fun loadWallpaperBitmap(context: Context): Bitmap? {
        val file = getWallpaperFile(context)
        return if (file.exists()) {
            try {
                BitmapFactory.decodeFile(file.absolutePath)
            } catch (e: Exception) {
                null
            }
        } else {
            null
        }
    }

    fun saveWallpaper(context: Context, uri: Uri): Boolean {
        return try {
            val inputStream = context.contentResolver.openInputStream(uri) ?: return false
            val bitmap = BitmapFactory.decodeStream(inputStream)
            inputStream.close()
            if (bitmap != null) {
                val file = getWallpaperFile(context)
                FileOutputStream(file).use { fos ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 90, fos)
                }
                notifyChanged()
                true
            } else {
                false
            }
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    fun clearWallpaper(context: Context) {
        val file = getWallpaperFile(context)
        if (file.exists()) {
            file.delete()
        }
        notifyChanged()
    }

    fun getDimLevel(context: Context): Float {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getFloat(KEY_DIM_LEVEL, DEFAULT_DIM)
    }

    fun setDimLevel(context: Context, dimLevel: Float) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putFloat(KEY_DIM_LEVEL, dimLevel).apply()
        notifyChanged()
    }
}
