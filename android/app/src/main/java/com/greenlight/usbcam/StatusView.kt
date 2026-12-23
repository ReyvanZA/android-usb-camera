package com.greenlight.usbcam

import android.content.Context
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.DrawableRes
import com.google.android.material.button.MaterialButton

class StatusView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : LinearLayout(context, attrs) {
    private val icon: ImageView
    private val title: TextView
    private val body: TextView
    private val action: MaterialButton

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(context.dp(24), context.dp(24), context.dp(24), context.dp(24))
        inflate(context, R.layout.view_status, this)
        icon = findViewById(R.id.statusIcon)
        title = findViewById(R.id.statusTitle)
        body = findViewById(R.id.statusBody)
        action = findViewById(R.id.statusAction)
    }

    fun show(@DrawableRes image: Int, text: String, button: String? = null, onTap: (() -> Unit)? = null) {
        val (first, rest) = parts(text)
        icon.setImageResource(image)
        title.text = first
        body.text = rest
        body.visibility = if (rest.isEmpty()) View.GONE else View.VISIBLE
        action.text = button
        action.visibility = if (button != null) View.VISIBLE else View.GONE
        action.setOnClickListener(onTap?.let { { _: View -> it() } })
        val room = resources.configuration.screenHeightDp >= ROOM_FOR_ICON_DP
        icon.visibility = if (room || (rest.isEmpty() && button == null)) View.VISIBLE else View.GONE
        visibility = View.VISIBLE
    }

    companion object {
        private const val ROOM_FOR_ICON_DP = 480

        fun parts(text: String): Pair<String, String> = text.substringBefore("\n\n") to text.substringAfter("\n\n", "")
    }
}
