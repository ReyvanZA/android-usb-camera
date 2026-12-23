package com.greenlight.usbcam

import android.content.Context
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import java.io.IOException

interface Texts {
    fun get(@StringRes id: Int, vararg args: Any): String
    fun count(@PluralsRes id: Int, n: Int): String
}

class AndroidTexts(private val context: Context) : Texts {
    override fun get(id: Int, vararg args: Any): String = if (args.isEmpty()) context.getString(id) else context.getString(id, *args)
    override fun count(id: Int, n: Int): String = context.resources.getQuantityString(id, n, n)
}

val Context.texts: Texts get() = AndroidTexts(this)

class ExplainedException(@StringRes val text: Int, message: String, vararg val args: Any) : IOException(message)
