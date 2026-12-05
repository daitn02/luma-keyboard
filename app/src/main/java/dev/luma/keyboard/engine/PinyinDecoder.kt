package dev.luma.keyboard.engine

import android.content.Context
import java.io.File

/** Native calls must run on one serialized worker; native also guards its upstream global state. */
data class PinyinCandidate(val id: Int,val text: String)
class PinyinDecoder {
    private var initialized=false
    fun initialize(context: Context): Boolean {
        if(initialized)return true
        val file=File(context.filesDir,"pinyin-system-v1.dat")
        if(file.length()!=1068442L) context.assets.open("pinyin/dict_pinyin.dat").use { input -> file.outputStream().use { out -> input.copyTo(out) } }
        initialized=nativeOpen(file.absolutePath)
        return initialized
    }
    fun search(raw: String) = if(initialized && raw.length<=39) nativeSearch(raw).mapIndexedNotNull { id,text -> if(!text.isNullOrEmpty()) PinyinCandidate(id,text) else null } else emptyList()
    fun choose(index: Int): Pair<String,String> {
        val result=nativeChoose(index)
        return result.getOrNull(0).orEmpty() to result.getOrNull(1).orEmpty()
    }
    private external fun nativeOpen(path: String): Boolean
    private external fun nativeSearch(raw: String): Array<String?>
    private external fun nativeChoose(index: Int): Array<String?>
    companion object { init { System.loadLibrary("luma_pinyin") } }
}
