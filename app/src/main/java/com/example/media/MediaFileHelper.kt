package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max

private const val TAG = "MediaFileHelper"

object MediaFileHelper {

    fun projectDir(context: Context, projectId: String): File {
        val dir = File(context.filesDir, "cineforge/$projectId")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun copyPickedUriToInternal(context: Context, uri: Uri, destPrefix: String = "src"): String? {
        return try {
            val dir = File(context.filesDir, "cineforge/uploads")
            if (!dir.exists()) dir.mkdirs()
            val outFile = File(dir, "${destPrefix}_${System.currentTimeMillis()}_${uri.lastPathSegment?.filter { it.isLetterOrDigit() }?.take(12) ?: "img"}.jpg")
            val bitmap = decodeScaledBitmap(context, uri, maxDim = 1280) ?: return null
            FileOutputStream(outFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 88, fos)
            }
            bitmap.recycle()
            Uri.fromFile(outFile).toString()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to copy picked image URI", e)
            null
        }
    }

    fun saveBitmapToProject(
        context: Context,
        projectId: String,
        fileName: String,
        bitmap: Bitmap,
    ): String {
        val outFile = File(projectDir(context, projectId), fileName)
        FileOutputStream(outFile).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 92, fos)
        }
        return Uri.fromFile(outFile).toString()
    }

    fun decodeScaledBitmap(context: Context, uriString: String, maxDim: Int = 1024): Bitmap? {
        return try {
            decodeScaledBitmap(context, Uri.parse(uriString), maxDim)
        } catch (e: Exception) {
            Log.w(TAG, "Invalid bitmap URI: $uriString", e)
            null
        }
    }

    fun decodeScaledBitmap(context: Context, uri: Uri, maxDim: Int = 1024): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            openUriStream(context, uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val srcW = bounds.outWidth
            val srcH = bounds.outHeight
            if (srcW <= 0 || srcH <= 0) return null

            var sample = 1
            while (max(srcW / sample, srcH / sample) > maxDim * 2) {
                sample *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            val decoded = openUriStream(context, uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
                ?: return null

            val longest = max(decoded.width, decoded.height)
            if (longest <= maxDim) return decoded

            val scale = maxDim.toFloat() / longest.toFloat()
            val matrix = Matrix().apply { postScale(scale, scale) }
            val scaled = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
            if (scaled != decoded) decoded.recycle()
            scaled
        } catch (e: Exception) {
            Log.e(TAG, "Failed decoding scaled bitmap from $uri", e)
            null
        }
    }

    private fun openUriStream(context: Context, uri: Uri) =
        if (uri.scheme == "file") {
            uri.path?.let { File(it) }?.takeIf { it.exists() }?.inputStream()
        } else {
            context.contentResolver.openInputStream(uri)
        }
}
