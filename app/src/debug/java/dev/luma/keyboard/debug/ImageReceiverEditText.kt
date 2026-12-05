package dev.luma.keyboard.debug

import android.content.Context
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.widget.EditText
import androidx.core.view.inputmethod.EditorInfoCompat
import androidx.core.view.inputmethod.InputConnectionCompat

/** Receives only the synthetic clipboard PNG used by the physical IME harness. */
@android.annotation.SuppressLint("AppCompatCustomView") // Native API26+ fixture, deliberately no AppCompat theme.
class ImageReceiverEditText(context: Context,private val report: (String)->Unit): EditText(context) {
    override fun onCreateInputConnection(info: EditorInfo): InputConnection? {
        val base=super.onCreateInputConnection(info) ?: return null
        EditorInfoCompat.setContentMimeTypes(info,arrayOf("image/png"))
        @Suppress("DEPRECATION")
        return InputConnectionCompat.createWrapper(base,info) { content,flags,_ ->
            runCatching {
                if(flags and InputConnectionCompat.INPUT_CONTENT_GRANT_READ_URI_PERMISSION!=0)content.requestPermission()
                try {
                    check(content.description.hasMimeType("image/png"))
                    check(context.contentResolver.openInputStream(content.contentUri)?.use { it.read() }==137)
                    report("PASS · PNG received through InputConnection");true
                } finally { content.releasePermission() }
            }.getOrElse { report("FAIL · ${it.javaClass.simpleName}");false }
        }
    }
}
