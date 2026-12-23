package com.greenlight.usbcam

import android.app.RecoverableSecurityException
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.text.format.DateUtils
import android.util.Log
import android.util.LruCache
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import java.util.concurrent.Executors

class GalleryActivity : AppCompatActivity() {
    private val io = Executors.newFixedThreadPool(3)
    private val cache = object : LruCache<String, Bitmap>(48 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    private var cells: List<Any> = emptyList()
    private lateinit var grid: RecyclerView
    private lateinit var empty: StatusView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setUpToolbarScreen(getString(R.string.gallery_title))
        layoutInflater.inflate(R.layout.activity_gallery, findViewById(R.id.content), true)
        grid = findViewById(R.id.grid)
        empty = findViewById(R.id.empty)
        val span = maxOf(3, (resources.displayMetrics.widthPixels / resources.displayMetrics.density / 120).toInt())
        grid.layoutManager = GridLayoutManager(this, span).apply {
            spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
                override fun getSpanSize(position: Int) = if (cells[position] is Gallery.Item) 1 else span
            }
        }
        grid.adapter = adapter
    }

    override fun onResume() {
        super.onResume()
        load()
    }

    override fun onDestroy() {
        super.onDestroy()
        io.shutdownNow()
    }

    override fun onSupportNavigateUp(): Boolean { finish(); return true }

    private fun load() {
        if (io.isShutdown) return
        io.execute {
            val list = Gallery.all(this)
            val days = Gallery.byDay(list, ZoneId.systemDefault()).flatMap { (day, items) -> listOf(dayName(day, items.first().dateAdded * 1000)) + items }
            val videos = list.count { it.isVideo }
            val photos = list.size - videos
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                if (days != cells) { cells = days; adapter.notifyDataSetChanged() }
                if (list.isEmpty()) empty.show(R.drawable.ic_photos, getString(R.string.gallery_empty) + "\n\n" + getString(R.string.gallery_empty_hint))
                else empty.visibility = View.GONE
                supportActionBar?.subtitle = listOfNotNull(
                    texts.count(R.plurals.photo_count, photos).takeIf { photos > 0 },
                    texts.count(R.plurals.video_count, videos).takeIf { videos > 0 },
                ).joinToString(" · ").ifEmpty { null }
            }
        }
    }

    private fun dayName(day: LocalDate, time: Long): String {
        val name = if (day >= LocalDate.now().minusDays(1)) DateUtils.getRelativeTimeSpanString(time, System.currentTimeMillis(), DateUtils.DAY_IN_MILLIS).toString()
            else DateUtils.formatDateTime(this, time, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_WEEKDAY)
        return name.replaceFirstChar { it.titlecase(Locale.getDefault()) }
    }

    private fun open(item: Gallery.Item) {
        val view = Intent(Intent.ACTION_VIEW).setDataAndType(item.uri, item.mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try { startActivity(view) } catch (e: Exception) {
            Toast.makeText(this, R.string.gallery_no_app_open, Toast.LENGTH_SHORT).show()
        }
    }

    private fun share(item: Gallery.Item) {
        val send = Intent(Intent.ACTION_SEND).setType(item.mime)
            .putExtra(Intent.EXTRA_STREAM, item.uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try { startActivity(Intent.createChooser(send, getString(R.string.action_share))) } catch (e: Exception) {
            Toast.makeText(this, R.string.gallery_no_app_share, Toast.LENGTH_SHORT).show()
        }
    }

    private fun confirmDelete(item: Gallery.Item) {
        MaterialAlertDialogBuilder(this)
            .setMessage(if (item.isVideo) R.string.gallery_delete_video else R.string.gallery_delete_photo)
            .setPositiveButton(R.string.action_delete) { _, _ ->
                try {
                    contentResolver.delete(item.uri, null, null)
                } catch (e: SecurityException) {
                    val asked = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && e is RecoverableSecurityException &&
                        runCatching { startIntentSenderForResult(e.userAction.actionIntent.intentSender, 1, null, 0, 0, 0) }.isSuccess
                    if (!asked) Toast.makeText(this, R.string.gallery_delete_failed, Toast.LENGTH_SHORT).show()
                } catch (e: Exception) {
                    Log.w(TAG, "delete failed", e)
                    Toast.makeText(this, R.string.gallery_delete_failed, Toast.LENGTH_SHORT).show()
                }
                load()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        load()
    }

    private val adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        override fun getItemViewType(position: Int) = if (cells[position] is Gallery.Item) PICTURE else DAY

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val inflater = LayoutInflater.from(parent.context)
            return if (viewType == DAY) DayHolder(inflater.inflate(R.layout.item_gallery_day, parent, false) as TextView)
            else Holder(inflater.inflate(R.layout.item_gallery, parent, false))
        }

        override fun getItemCount() = cells.size

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val cell = cells[position]
            if (holder is DayHolder) holder.title.text = cell as String
            else if (holder is Holder) bind(holder, cell as Gallery.Item)
        }

        private fun bind(h: Holder, item: Gallery.Item) {
            val key = item.uri.toString()
            h.itemView.tag = key
            h.badge.visibility = if (item.isVideo) View.VISIBLE else View.GONE
            if (item.isVideo) {
                val s = item.durationMs / 1000
                h.badge.text = String.format(Locale.US, "▶ %d:%02d", s / 60, s % 60)
            }
            h.itemView.contentDescription = listOfNotNull(h.badge.text.takeIf { item.isVideo },
                DateUtils.formatDateTime(this@GalleryActivity, item.dateAdded * 1000, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME)).joinToString(", ")
            h.itemView.setOnClickListener { open(item) }
            h.itemView.setOnLongClickListener {
                MaterialAlertDialogBuilder(this@GalleryActivity)
                    .setItems(arrayOf(getString(R.string.action_open), getString(R.string.action_share), getString(R.string.action_delete))) { _, which ->
                        when (which) { 0 -> open(item); 1 -> share(item); 2 -> confirmDelete(item) }
                    }.show()
                true
            }
            val cached = cache.get(key)
            if (cached != null) { h.thumb.setImageBitmap(cached); return }
            h.thumb.setImageDrawable(null)
            if (io.isShutdown) return
            io.execute {
                val bmp = Gallery.thumbnail(this@GalleryActivity, item) ?: return@execute
                cache.put(key, bmp)
                runOnUiThread { if (h.itemView.tag == key) h.thumb.setImageBitmap(bmp) }
            }
        }
    }

    class DayHolder(val title: TextView) : RecyclerView.ViewHolder(title)

    class Holder(v: View) : RecyclerView.ViewHolder(v) {
        val thumb: ImageView = v.findViewById(R.id.thumb)
        val badge: TextView = v.findViewById(R.id.badge)
    }

    private companion object {
        const val DAY = 0
        const val PICTURE = 1
    }
}
