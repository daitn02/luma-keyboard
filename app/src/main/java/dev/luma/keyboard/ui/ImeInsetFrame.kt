package dev.luma.keyboard.ui

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.view.WindowInsets
import android.widget.FrameLayout

/** IME caption bars contain the system hide/switch buttons, beyond the gesture strip. */
class ImeInsetFrame(context: Context): FrameLayout(context) {
    init { if(android.os.Build.VERSION.SDK_INT>=29)isForceDarkAllowed=false }
    override fun onAttachedToWindow() { super.onAttachedToWindow();requestApplyInsets() }
    override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
        if(Build.VERSION.SDK_INT>=30) {
            val bars=WindowInsets.Type.navigationBars() or WindowInsets.Type.captionBar()
            // In landscape the window spans the short-edge camera area; keep system controls safe.
            val landscape=resources.configuration.orientation==Configuration.ORIENTATION_LANDSCAPE
            val safe=insets.getInsets(bars or if(landscape)0 else WindowInsets.Type.displayCutout())
            if(paddingLeft!=safe.left || paddingRight!=safe.right || paddingBottom!=safe.bottom)setPadding(safe.left,0,safe.right,safe.bottom)
        } else {
            @Suppress("DEPRECATION")
            if(paddingLeft!=insets.systemWindowInsetLeft || paddingRight!=insets.systemWindowInsetRight || paddingBottom!=insets.systemWindowInsetBottom)setPadding(insets.systemWindowInsetLeft,0,insets.systemWindowInsetRight,insets.systemWindowInsetBottom)
        }
        return super.onApplyWindowInsets(insets)
    }
}
