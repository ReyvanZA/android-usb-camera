/*
 * USB Cam - Android app for UVC USB cameras
 * Copyright (C) 2026 ReyvanZA
 * Based on USB Cam by ReyvanZA - https://github.com/ReyvanZA/android-usb-camera
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 * Licensed under the GNU GPL v3 or later, with an additional attribution term
 * (GPL section 7(b)). See the LICENSE and NOTICE files.
 */

package com.greenlight.usbcam

import android.app.RecoverableSecurityException
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.util.LruCache
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.util.Locale
import java.util.concurrent.Executors

/** Grid of everything the app has saved. Tap to open, long-press to share or delete. */
class GalleryActivity : AppCompatActivity() {

    private val io = Executors.newFixedThreadPool(3)
    private val cache = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    private var items: List<Gallery.Item> = emptyList()
    private lateinit var grid: RecyclerView
    private lateinit var empty: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setUpToolbarScreen(getString(R.string.gallery_title))
        layoutInflater.inflate(R.layout.activity_gallery, findViewById(R.id.content), true)
        grid = findViewById(R.id.grid)
        empty = findViewById(R.id.empty)
        val span = maxOf(3, (resources.displayMetrics.widthPixels / resources.displayMetrics.density / 120).toInt())
        grid.layoutManager = GridLayoutManager(this, span)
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
        io.execute {
            val list = Gallery.all(this)
            runOnUiThread {
                items = list
                adapter.notifyDataSetChanged()
                empty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
                supportActionBar?.subtitle = "${list.count { !it.isVideo }} photos · ${list.count { it.isVideo }} videos"
            }
        }
    }

    private fun open(item: Gallery.Item) {
        val view = Intent(Intent.ACTION_VIEW).setDataAndType(item.uri, item.mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try { startActivity(view) } catch (e: Exception) {
            Toast.makeText(this, "No app found to open this", Toast.LENGTH_SHORT).show()
        }
    }

    private fun share(item: Gallery.Item) {
        val send = Intent(Intent.ACTION_SEND).setType(item.mime)
            .putExtra(Intent.EXTRA_STREAM, item.uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        startActivity(Intent.createChooser(send, "Share"))
    }

    private fun confirmDelete(item: Gallery.Item) {
        AlertDialog.Builder(this)
            .setMessage(if (item.isVideo) "Delete this video?" else "Delete this photo?")
            .setPositiveButton("Delete") { _, _ ->
                try {
                    contentResolver.delete(item.uri, null, null)
                } catch (e: SecurityException) {
                    // Files from an earlier install can need the user's OK on Android 10+
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && e is RecoverableSecurityException) {
                        startIntentSenderForResult(e.userAction.actionIntent.intentSender, 1, null, 0, 0, 0)
                    } else Toast.makeText(this, "Couldn't delete it", Toast.LENGTH_SHORT).show()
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

    private val adapter = object : RecyclerView.Adapter<Holder>() {
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            Holder(LayoutInflater.from(parent.context).inflate(R.layout.item_gallery, parent, false))

        override fun getItemCount() = items.size

        override fun onBindViewHolder(h: Holder, position: Int) {
            val item = items[position]
            val key = item.uri.toString()
            h.itemView.tag = key
            h.badge.visibility = if (item.isVideo) View.VISIBLE else View.GONE
            if (item.isVideo) {
                val s = item.durationMs / 1000
                h.badge.text = String.format(Locale.US, "▶ %d:%02d", s / 60, s % 60)
            }
            h.itemView.setOnClickListener { open(item) }
            h.itemView.setOnLongClickListener {
                AlertDialog.Builder(this@GalleryActivity)
                    .setItems(arrayOf("Open", "Share", "Delete")) { _, which ->
                        when (which) { 0 -> open(item); 1 -> share(item); 2 -> confirmDelete(item) }
                    }.show()
                true
            }
            val cached = cache.get(key)
            if (cached != null) { h.thumb.setImageBitmap(cached); return }
            h.thumb.setImageDrawable(null)
            io.execute {
                val bmp = Gallery.thumbnail(this@GalleryActivity, item) ?: return@execute
                cache.put(key, bmp)
                runOnUiThread { if (h.itemView.tag == key) h.thumb.setImageBitmap(bmp) }
            }
        }
    }

    class Holder(v: View) : RecyclerView.ViewHolder(v) {
        val thumb: ImageView = v.findViewById(R.id.thumb)
        val badge: TextView = v.findViewById(R.id.badge)
    }
}
