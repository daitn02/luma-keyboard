package dev.luma.keyboard.clipboard

import android.content.*
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.UUID

data class ClipEntry(val id: String,val text: String,val mime: String,val created: Long,val pinned: Boolean=false) {
    val image get()=mime.startsWith("image/")
    val label get()=if(image)"Hình ảnh đã sao chép"else text.replace('\n',' ').take(80)
}
private val Context.clipHistoryStore by preferencesDataStore(name="clipboard_history")
class ClipboardHistory(private val context: Context) {
    private val data=context.applicationContext.clipHistoryStore
    private val key=stringPreferencesKey("clips")
    private val directory=File(context.filesDir,"clipboard_images").apply { mkdirs() }
    private val clock=flow { while(true) { emit(System.currentTimeMillis());delay(30000) } }
    val entries=combine(data.data.catch { if(it is IOException)emit(emptyPreferences())else throw it },clock) { preferences,_ -> val now=System.currentTimeMillis();decode(preferences[key]).filter { visible(it,now) } }.distinctUntilChanged()
    suspend fun addText(text: String) {
        if(text.isNotBlank())insert(ClipEntry(UUID.randomUUID().toString(),text.take(10000),"text/plain",System.currentTimeMillis()))
    }
    suspend fun addImage(uri: Uri,mime: String): ClipEntry? {
        if(!mime.startsWith("image/"))return null
        val id=UUID.randomUUID().toString();val file=fileFor(id,mime)
        try {
            context.contentResolver.openInputStream(uri)?.use { input -> file.outputStream().use { output ->
                val buffer=ByteArray(32768);var total=0
                while(true) { val n=input.read(buffer);if(n<0)break;total+=n;if(total>16*1024*1024)throw IOException("Image too large");output.write(buffer,0,n) }
            } } ?: return null
            val entry=ClipEntry(id,"",mime,System.currentTimeMillis());insert(entry);return entry
        } catch(e: Exception) { file.delete();return null }
    }
    suspend fun capture(clip: ClipData) {
        if(clip.description.extras?.getBoolean("android.content.extra.IS_SENSITIVE",false)==true || clip.itemCount==0)return
        val item=clip.getItemAt(0);val uri=item.uri;val mime=uri?.let { context.contentResolver.getType(it) }
        if(uri!=null && mime?.startsWith("image/")==true)addImage(uri,mime)else item.text?.toString()?.let { addText(it) }
    }
    private fun fileFor(id: String,mime: String): File {
        val extension=android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)?.takeIf { it.matches(Regex("[A-Za-z0-9]{1,8}")) } ?: "img"
        return File(directory,"$id.$extension")
    }
    fun imageUri(entry: ClipEntry): Uri? = fileFor(entry.id,entry.mime).takeIf { entry.image && it.isFile }?.let { FileProvider.getUriForFile(context,"${context.packageName}.clipboard",it) }
    suspend fun pin(id: String): Boolean {
        var changed=false
        data.edit { p -> val items=decode(p[key]);val target=items.firstOrNull { it.id==id } ?: return@edit
            if(!target.pinned && items.count { it.pinned }>=20)return@edit
            p[key]=encode(items.map { if(it.id==id)it.copy(pinned=!it.pinned)else it });changed=true
        };return changed
    }
    suspend fun delete(id: String) { data.edit { p -> val items=decode(p[key]);p[key]=encode(items.filterNot { it.id==id });removeFiles(items,items.filterNot { it.id==id }) } }
    suspend fun clear() { data.edit { p -> removeFiles(decode(p[key]),emptyList());p.remove(key) } }
    suspend fun prune() { data.edit { p -> val old=decode(p[key]);val kept=old.filter { it.pinned || System.currentTimeMillis()-it.created in 0..TTL };removeFiles(old,kept);p[key]=encode(kept) } }
    private suspend fun insert(entry: ClipEntry) { data.edit { p ->
        val old=decode(p[key]);val duplicate=old.firstOrNull { !entry.image && !it.image && it.text==entry.text }
        val newest=if(duplicate?.pinned==true)entry.copy(id=duplicate.id,pinned=true)else entry
        val unique=old.filterNot { it.id==duplicate?.id }
        val kept=(unique.filter { it.pinned }+listOf(newest)+unique.filter { !it.pinned && System.currentTimeMillis()-it.created in 0..TTL }.take(19)).distinctBy { it.id }
        removeFiles(old,kept);p[key]=encode(kept)
    } }
    private fun removeFiles(old: List<ClipEntry>,kept: List<ClipEntry>) { old.filter { it.image && kept.none { k -> k.id==it.id } }.forEach { fileFor(it.id,it.mime).delete() } }
    private fun encode(values: List<ClipEntry>)=JSONArray().apply { values.forEach { put(JSONObject().put("id",it.id).put("text",it.text).put("mime",it.mime).put("created",it.created).put("pinned",it.pinned)) } }.toString()
    private fun decode(raw: String?)=runCatching { val a=JSONArray(raw ?: "[]");(0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let { j -> val id=j.optString("id");if(!id.matches(Regex("[A-Za-z0-9-]{1,64}")))null else ClipEntry(id,j.optString("text"),j.optString("mime","text/plain"),j.optLong("created"),j.optBoolean("pinned")) } } }.getOrDefault(emptyList())
    companion object {
        const val TTL=60*60*1000L
        internal fun visible(entry: ClipEntry,now: Long)=entry.pinned || now-entry.created in 0..TTL
    }
}
