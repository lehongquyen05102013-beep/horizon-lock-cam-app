package com.example.media

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.camera.core.ImageProxy
import com.example.data.AspectRatioOption
import com.example.data.CapturedPhoto
import com.example.sensor.HorizonMath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt

object HorizonMediaStore {

    private const val ALBUM_FOLDER = "HorizonLock"
    private const val RELATIVE_PATH = "Pictures/$ALBUM_FOLDER"

    suspend fun saveLevelledPhoto(
        context: Context,
        imageProxy: ImageProxy,
        horizonCompensationDeg: Float,
        aspectRatio: AspectRatioOption,
        isFrontCamera: Boolean,
        maxCropZoom: Float,
    ): Result<CapturedPhoto> = withContext(Dispatchers.IO) {
        try {
            val rawBitmap = imageProxy.toBitmap()
            val exifRotation = imageProxy.imageInfo.rotationDegrees.toFloat()

            // First orient upright (and mirror front selfie feed to match preview)
            val uprightMatrix = Matrix().apply {
                postRotate(exifRotation)
                if (isFrontCamera) {
                    postScale(-1f, 1f)
                }
            }
            val upright = Bitmap.createBitmap(
                rawBitmap,
                0,
                0,
                rawBitmap.width,
                rawBitmap.height,
                uprightMatrix,
                true,
            )
            if (upright !== rawBitmap) rawBitmap.recycle()

            // Determine centered target frame matching selected aspect ratio
            val targetAspectPortrait = aspectRatio.heightRatio / aspectRatio.widthRatio
            val targetAspect = if (upright.width > upright.height) {
                aspectRatio.widthRatio / aspectRatio.heightRatio
            } else {
                targetAspectPortrait
            }

            val baseW: Float
            val baseH: Float
            if (upright.width.toFloat() / upright.height.toFloat() > targetAspect) {
                baseH = upright.height.toFloat()
                baseW = baseH * targetAspect
            } else {
                baseW = upright.width.toFloat()
                baseH = baseW / targetAspect
            }

            // Rotate by exact horizon compensation angle and crop inside safe bounds
            val finalBitmap = if (kotlin.math.abs(horizonCompensationDeg) > 0.25f) {
                val scale = HorizonMath.computeHorizonScale(
                    frameWidth = baseW,
                    frameHeight = baseH,
                    angleDeg = horizonCompensationDeg,
                    maxZoom = maxCropZoom,
                )
                val rotMatrix = Matrix().apply {
                    postRotate(horizonCompensationDeg)
                }
                val rotated = Bitmap.createBitmap(
                    upright,
                    0,
                    0,
                    upright.width,
                    upright.height,
                    rotMatrix,
                    true,
                )
                if (rotated !== upright) upright.recycle()

                val cropW = (baseW / scale).roundToInt().coerceIn(1, rotated.width)
                val cropH = (baseH / scale).roundToInt().coerceIn(1, rotated.height)
                val startX = ((rotated.width - cropW) / 2).coerceAtLeast(0)
                val startY = ((rotated.height - cropH) / 2).coerceAtLeast(0)
                val cropped = Bitmap.createBitmap(rotated, startX, startY, cropW, cropH)
                if (cropped !== rotated) rotated.recycle()
                cropped
            } else {
                val cropW = baseW.roundToInt().coerceIn(1, upright.width)
                val cropH = baseH.roundToInt().coerceIn(1, upright.height)
                val startX = ((upright.width - cropW) / 2).coerceAtLeast(0)
                val startY = ((upright.height - cropH) / 2).coerceAtLeast(0)
                val cropped = Bitmap.createBitmap(upright, startX, startY, cropW, cropH)
                if (cropped !== upright) upright.recycle()
                cropped
            }

            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val displayName = "HL_${timestamp}.jpg"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, RELATIVE_PATH)
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                } else {
                    @Suppress("DEPRECATION")
                    val dir = Environment.getExternalStoragePublicDirectory(
                        Environment.DIRECTORY_PICTURES,
                    ).resolve(ALBUM_FOLDER)
                    dir.mkdirs()
                    put(MediaStore.Images.Media.DATA, dir.resolve(displayName).absolutePath)
                }
            }

            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IOException("Không thể tạo bản ghi MediaStore")

            try {
                resolver.openOutputStream(uri)?.use { stream ->
                    finalBitmap.compress(Bitmap.CompressFormat.JPEG, 94, stream)
                } ?: throw IOException("Không thể mở luồng ghi ảnh")

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val ready = ContentValues().apply {
                        put(MediaStore.Images.Media.IS_PENDING, 0)
                    }
                    resolver.update(uri, ready, null, null)
                }
            } finally {
                finalBitmap.recycle()
            }

            Result.success(
                CapturedPhoto(
                    uri = uri,
                    displayName = displayName,
                    dateAddedSec = System.currentTimeMillis() / 1000L,
                ),
            )
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            imageProxy.close()
        }
    }

    suspend fun loadRecentPhotos(context: Context): List<CapturedPhoto> =
        withContext(Dispatchers.IO) {
            val result = mutableListOf<CapturedPhoto>()
            val projection = arrayOf(
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.DISPLAY_NAME,
                MediaStore.Images.Media.DATE_ADDED,
            )
            val selection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                "${MediaStore.Images.Media.RELATIVE_PATH} LIKE ?"
            } else {
                "${MediaStore.Images.Media.DISPLAY_NAME} LIKE ?"
            }
            val args = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                arrayOf("%$ALBUM_FOLDER%")
            } else {
                arrayOf("HL_%")
            }

            try {
                context.contentResolver.query(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    projection,
                    selection,
                    args,
                    "${MediaStore.Images.Media.DATE_ADDED} DESC",
                )?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                    val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                    val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
                    while (cursor.moveToNext() && result.size < 60) {
                        val id = cursor.getLong(idCol)
                        val name = cursor.getString(nameCol) ?: "HL.jpg"
                        val date = cursor.getLong(dateCol)
                        val uri = ContentUris.withAppendedId(
                            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                            id,
                        )
                        result.add(CapturedPhoto(uri = uri, displayName = name, dateAddedSec = date))
                    }
                }
            } catch (_: Exception) {
                // Scoped storage safely returns empty if inaccessible
            }
            result
        }

    suspend fun deletePhoto(context: Context, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.delete(uri, null, null) > 0
        } catch (_: Exception) {
            false
        }
    }

    suspend fun loadScaledBitmap(context: Context, uri: Uri, maxDimPx: Int): Bitmap? =
        withContext(Dispatchers.IO) {
            try {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, bounds)
                }
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null
                var sample = 1
                val largest = min(bounds.outWidth, bounds.outHeight)
                while (largest / sample > maxDimPx * 2) sample *= 2
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, decodeOpts)
                }
            } catch (_: Exception) {
                null
            }
        }
}
