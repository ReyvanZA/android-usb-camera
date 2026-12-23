package com.greenlight.usbcam

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.widget.NestedScrollView
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDragHandleView
import com.google.android.material.materialswitch.MaterialSwitch

class OptionsSheet(private val context: Context, private val title: String) {
    private val dialog = BottomSheetDialog(context)
    private val list = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(0, 0, 0, context.dp(16))
    }

    fun clear() = list.removeAllViews()

    fun heading(text: String) = label(text, 14f, R.color.accent, context.dp(20), context.dp(4)).also { ViewCompat.setAccessibilityHeading(it, true) }

    fun note(text: String) = label(text, 13f, R.color.on_surface_dim, 0, context.dp(8))

    fun row(@DrawableRes icon: Int, title: String, value: String? = null, onTap: () -> Unit) {
        val below = value != null && value.length > LONGEST_BESIDE
        val view = option(icon, title, value.takeIf { below })
        if (below) view.findViewById<TextView>(R.id.rowNote).setTextColor(ContextCompat.getColor(context, R.color.accent))
        else if (value != null) view.findViewById<TextView>(R.id.rowValue).apply { text = value; visibility = View.VISIBLE }
        view.setOnClickListener { dialog.dismiss(); onTap() }
    }

    fun switch(@DrawableRes icon: Int, title: String, on: Boolean, note: String? = null, onChange: (Boolean) -> Unit) {
        val view = option(icon, title, note)
        val toggle = view.findViewById<MaterialSwitch>(R.id.rowSwitch)
        fun describe() = ViewCompat.setStateDescription(view, context.getString(if (toggle.isChecked) R.string.label_on else R.string.label_off))
        toggle.visibility = View.VISIBLE
        toggle.isChecked = on
        describe()
        view.setOnClickListener { toggle.toggle(); describe(); onChange(toggle.isChecked) }
    }

    fun add(view: View, width: Int = ViewGroup.LayoutParams.MATCH_PARENT) =
        list.addView(view, LinearLayout.LayoutParams(width, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            marginStart = context.dp(24); marginEnd = context.dp(24); topMargin = context.dp(8); bottomMargin = context.dp(8)
        })

    fun content(): View = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        addView(BottomSheetDragHandleView(context), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        addView(text(title, 20f, R.color.on_surface, 0, context.dp(4)).also { ViewCompat.setAccessibilityHeading(it, true) })
        addView(NestedScrollView(context).apply { addView(list) }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
    }

    fun show() {
        dialog.setContentView(content())
        dialog.showInFull()
    }

    private fun option(@DrawableRes icon: Int, title: String, note: String?): View {
        val view = LayoutInflater.from(context).inflate(R.layout.row_option, list, false)
        if (icon != 0) view.findViewById<ImageView>(R.id.rowIcon).apply { setImageResource(icon); visibility = View.VISIBLE }
        view.findViewById<TextView>(R.id.rowTitle).text = title
        if (note != null) view.findViewById<TextView>(R.id.rowNote).apply { text = note; visibility = View.VISIBLE }
        list.addView(view)
        return view
    }

    private fun label(words: String, size: Float, color: Int, top: Int, bottom: Int) = text(words, size, color, top, bottom).also(list::addView)

    private fun text(words: String, size: Float, color: Int, top: Int, bottom: Int) = TextView(context).apply {
        text = words
        textSize = size
        setTextColor(ContextCompat.getColor(context, color))
        setPadding(context.dp(24), top, context.dp(24), bottom)
    }

    private companion object {
        const val LONGEST_BESIDE = 20
    }
}
