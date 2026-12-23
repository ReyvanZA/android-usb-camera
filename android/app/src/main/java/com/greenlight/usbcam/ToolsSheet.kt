package com.greenlight.usbcam

import android.content.Context
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.materialswitch.MaterialSwitch

class ToolsSheet(private val context: Context) {
    private val dialog = BottomSheetDialog(context)
    private val list = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(context.dp(20), context.dp(8), context.dp(20), context.dp(24))
        addView(TextView(context).apply {
            text = context.getString(R.string.tools)
            textSize = 20f
            setPadding(0, context.dp(8), 0, context.dp(4))
        })
    }

    fun row(title: String, value: String? = null, onTap: () -> Unit) {
        list.addView(TextView(context).apply {
            text = if (value == null) title else context.getString(R.string.tools_row, title, value)
            textSize = 16f
            setPadding(0, context.dp(14), 0, context.dp(14))
            setBackgroundResource(android.R.drawable.list_selector_background)
            setOnClickListener { dialog.dismiss(); onTap() }
        })
    }

    fun switch(title: String, on: Boolean, onChange: (Boolean) -> Unit) {
        list.addView(MaterialSwitch(context).apply {
            text = title
            textSize = 16f
            isChecked = on
            setPadding(0, context.dp(8), 0, context.dp(8))
            setOnCheckedChangeListener { _, checked -> onChange(checked) }
        })
    }

    fun note(text: String) {
        list.addView(TextView(context).apply { this.text = text; textSize = 12f; alpha = 0.7f })
    }

    fun show() {
        dialog.setContentView(ScrollView(context).apply { addView(list) })
        dialog.showInFull()
    }
}
