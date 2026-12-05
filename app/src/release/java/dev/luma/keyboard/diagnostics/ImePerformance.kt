@file:Suppress("UNUSED_PARAMETER", "NOTHING_TO_INLINE")
package dev.luma.keyboard.diagnostics

import android.view.Window
import dev.luma.keyboard.ui.IosKeyboardView

/** Release builds contain no collector, replay runner or frame listeners. */
object ImePerformance {
    inline fun attach(view: IosKeyboardView,owner: Window?) {}
    inline fun beginKey()=0L
    inline fun endKey(start: Long){}
    inline fun endSection(index: Int,start: Long){}
    inline fun event(index: Int){}
}
