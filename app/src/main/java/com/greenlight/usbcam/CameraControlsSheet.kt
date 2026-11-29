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

import android.content.Context
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.materialswitch.MaterialSwitch

/**
 * List of the camera's adjustments. Switches and anti-flicker work in place; tapping a slider row
 * closes the list and opens that slider over the live picture.
 */
class CameraControlsSheet(
    private val context: Context,
    private val controls: CameraControls,
    private val onPickSlider: (SliderControl) -> Unit,
    private val onPickMode: () -> Unit,
) {
    private val dialog = BottomSheetDialog(context)
    private val list = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(20), dp(8), dp(20), dp(24))
    }

    fun show() {
        build()
        dialog.setContentView(ScrollView(context).apply { addView(list) })
        dialog.show()
    }

    private fun build() {
        list.removeAllViews()
        list.addView(TextView(context).apply {
            text = context.getString(R.string.adjust)
            textSize = 20f
            setPadding(0, dp(8), 0, dp(4))
        })
        list.addView(TextView(context).apply {
            text = "Saved for this camera, and restored next time it's used."
            textSize = 12f; alpha = 0.7f
            setPadding(0, 0, 0, dp(8))
        })

        list.addView(TextView(context).apply {
            text = "Resolution and frame rate   ›"
            textSize = 16f
            setPadding(0, dp(14), 0, dp(14))
            setBackgroundResource(android.R.drawable.list_selector_background)
            setOnClickListener { dialog.dismiss(); onPickMode() }
        })

        controls.toggles.forEach { t ->
            list.addView(MaterialSwitch(context).apply {
                text = t.label
                isChecked = runCatching { t.get() }.getOrDefault(false)
                setPadding(0, dp(8), 0, 0)
                setOnCheckedChangeListener { _, on -> safe(t.label) { t.set(on) } }
            })
        }

        controls.sliders.forEach { c ->
            list.addView(TextView(context).apply {
                text = "${c.label}   ${runCatching { c.percent() }.getOrDefault(0)}%   ›"
                textSize = 16f
                setPadding(0, dp(14), 0, dp(14))
                setBackgroundResource(android.R.drawable.list_selector_background)
                setOnClickListener { dialog.dismiss(); onPickSlider(c) }
            })
        }

        controls.powerline?.let { p ->
            list.addView(TextView(context).apply {
                text = "Anti-flicker (mains frequency)"; setPadding(0, dp(12), 0, dp(4))
            })
            val group = MaterialButtonToggleGroup(context).apply { isSingleSelection = true; isSelectionRequired = true }
            listOf("Off" to 0, "50 Hz" to 1, "60 Hz" to 2).forEach { (name, v) ->
                group.addView(MaterialButton(context, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                    id = 1000 + v; text = name
                })
            }
            group.check(1000 + runCatching { p.get() }.getOrDefault(0).coerceIn(0, 2))
            group.addOnButtonCheckedListener { _, id, checked -> if (checked) safe("anti-flicker") { p.set(id - 1000) } }
            list.addView(group, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { gravity = Gravity.START })
        }

        if (controls.isEmpty) {
            list.addView(TextView(context).apply {
                text = "This camera doesn't offer any adjustable controls."
                setPadding(0, dp(16), 0, dp(16))
            })
        } else {
            list.addView(MaterialButton(context, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                text = "Reset all to camera defaults"
                setOnClickListener { controls.resetAll(); build() }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(16) })
        }
    }

    private fun dp(v: Int) = context.dp(v)
}
