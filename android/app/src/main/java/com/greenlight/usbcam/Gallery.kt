package com.greenlight.usbcam

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import android.util.Size
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

object Gallery {
    data class Item(val uri: Uri, val mime: String, val dateAdded: Long, val durationMs: Long = 0) {
        val isVideo get() = mime.startsWith("video")
    }

    fun byDay(items: List<Item>, zone: ZoneId): List<Pair<LocalDate, List<Item>>> =
        items.groupBy { dayOf(it.dateAdded, zone) }.toList()

    fun dayOf(seconds: Long, zone: ZoneId): LocalDate = Instant.ofEpochSecond(seconds).atZone(zone).toLocalDate()

    fun all(context: Context): List<Item> =
        (query(context, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, "image/jpeg", "${MediaFiles.PHOTO_DIR}/", Int.MAX_VALUE) +
         query(context, MediaStore.Video.Media.EXTERNAL_CONTENT_URI, "video/mp4", "${MediaFiles.VIDEO_DIR}/", Int.MAX_VALUE))
            .sortedByDescending { it.dateAdded }

    fun latest(context: Context): Item? {
        val img = newest(context, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, "image/jpeg", "${MediaFiles.PHOTO_DIR}/")
        val vid = newest(context, MediaStore.Video.Media.EXTERNAL_CONTENT_URI, "video/mp4", "${MediaFiles.VIDEO_DIR}/")
        return listOfNotNull(img, vid).maxByOrNull { it.dateAdded }
    }

    private fun newest(context: Context, collection: Uri, mime: String, relPath: String): Item? =
        query(context, collection, mime, relPath, 1).firstOrNull()

    private fun query(context: Context, collection: Uri, mime: String, relPath: String, limit: Int): List<Item> = try {
        val (sel, args) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
            "${MediaStore.MediaColumns.RELATIVE_PATH} = ?" to arrayOf(relPath)
        else
            "${MediaStore.MediaColumns.DATA} LIKE ?" to arrayOf("%/" + relPath + "%")
        context.contentResolver.query(
            collection,
            if (mime.startsWith("video")) arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DATE_ADDED, MediaStore.Video.VideoColumns.DURATION)
            else arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DATE_ADDED),
            sel, args, "${MediaStore.MediaColumns.DATE_ADDED} DESC"
        )?.use { c ->
            val out = mutableListOf<Item>()
            while (c.moveToNext() && out.size < limit) {
                out += Item(ContentUris.withAppendedId(collection, c.getLong(0)), mime, c.getLong(1),
                    if (c.columnCount < 3 || c.isNull(2)) 0 else c.getLong(2))
            }
            out
        } ?: emptyList()
    } catch (t: Throwable) {
        Log.w(TAG, "gallery query failed", t); emptyList()
    }

    @Suppress("DEPRECATION")
    fun thumbnail(context: Context, item: Item): Bitmap? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            context.contentResolver.loadThumbnail(item.uri, Size(360, 360), null)
        } else {
            val id = ContentUris.parseId(item.uri)
            if (item.mime.startsWith("video"))
                MediaStore.Video.Thumbnails.getThumbnail(context.contentResolver, id, MediaStore.Video.Thumbnails.MINI_KIND, null)
            else
                MediaStore.Images.Thumbnails.getThumbnail(context.contentResolver, id, MediaStore.Images.Thumbnails.MINI_KIND, null)
        }
    } catch (t: Throwable) {
        Log.w(TAG, "thumbnail failed", t); null
    }
}
