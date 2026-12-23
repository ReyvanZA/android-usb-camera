package com.greenlight.usbcam

import android.content.Context
import android.view.ViewGroup
import android.widget.LinearLayout
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup

class CameraControlsSheet(
    private val context: Context,
    private val controls: CameraControls,
    private val onPickSlider: (SliderControl) -> Unit,
    private val onPickMode: () -> Unit,
) {
    private val sheet = OptionsSheet(context, context.getString(R.string.adjust))

    fun show() {
        build()
        sheet.show()
    }

    private fun build() {
        fun text(id: Int) = context.getString(id)
        sheet.clear()
        sheet.note(text(R.string.adjust_saved))
        sheet.row(R.drawable.ic_video, text(R.string.resolution_and_rate), onTap = onPickMode)

        if (controls.toggles.isNotEmpty()) sheet.heading(text(R.string.section_exposure))
        controls.toggles.forEach { t ->
            sheet.switch(0, text(t.label), runCatching { t.get() }.getOrDefault(false)) { on -> safe(t.key) { t.set(on) } }
        }

        if (controls.sliders.isNotEmpty()) sheet.heading(text(R.string.section_picture))
        controls.sliders.forEach { c ->
            sheet.row(0, text(c.label), percent(runCatching { c.percent() }.getOrDefault(0))) { onPickSlider(c) }
        }

        controls.powerline?.let { p ->
            sheet.heading(text(R.string.anti_flicker_mains))
            val group = MaterialButtonToggleGroup(context).apply { isSingleSelection = true; isSelectionRequired = true }
            listOf(text(R.string.label_off) to 0, "50 Hz" to 1, "60 Hz" to 2).forEach { (name, v) ->
                group.addView(MaterialButton(context, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                    id = 1000 + v; text = name
                }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            }
            group.check(1000 + runCatching { p.get() }.getOrDefault(0).coerceIn(0, 2))
            group.addOnButtonCheckedListener { _, id, checked -> if (checked) safe("anti-flicker") { p.set(id - 1000) } }
            sheet.add(group)
        }

        if (controls.isEmpty) {
            sheet.note(text(R.string.adjust_none))
        } else {
            sheet.add(MaterialButton(context, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                text = context.getString(R.string.adjust_reset_all)
                setOnClickListener { controls.resetAll(); build() }
            })
        }
    }
}
