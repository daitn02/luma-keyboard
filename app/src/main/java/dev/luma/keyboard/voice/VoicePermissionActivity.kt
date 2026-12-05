package dev.luma.keyboard.voice

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat

/** Visible platform permission request, invoked by an explicit microphone action only. */
class VoicePermissionActivity: ComponentActivity() {
    private val permission=registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if(!granted)Toast.makeText(this,"Chưa được cấp quyền micro. Bạn vẫn gõ bằng phím bình thường.",Toast.LENGTH_LONG).show()
        finish()
    }
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        if(ContextCompat.checkSelfPermission(this,Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED)finish()
        else if(state==null)permission.launch(Manifest.permission.RECORD_AUDIO)
    }
}
