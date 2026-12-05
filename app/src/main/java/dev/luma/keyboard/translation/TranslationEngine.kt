package dev.luma.keyboard.translation

import com.google.android.gms.tasks.Task
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.*
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class TranslationLanguage(val code: String,val label: String)
object TranslationLanguages {
    val all: List<TranslationLanguage> by lazy {
        val locale=Locale.forLanguageTag("vi")
        TranslateLanguage.getAllLanguages().map {TranslationLanguage(it,Locale.forLanguageTag(it).getDisplayLanguage(locale).replaceFirstChar(Char::titlecase))}
            .sortedWith(compareBy<TranslationLanguage> {listOf("vi","en","zh","ja","ru").indexOf(it.code).takeIf {i->i>=0} ?: 99}.thenBy {it.label})
    }
    fun label(code: String)=all.firstOrNull {it.code==code}?.label ?: code
}
interface TranslationEngine: AutoCloseable {
    suspend fun ready(source: String,target: String): Boolean
    suspend fun download(source: String,target: String,wifiOnly: Boolean)
    suspend fun translate(source: String,target: String,text: String): String
}

/** Only model downloads/SDK metrics use network. translate() never invokes a cloud text API. */
class LocalTranslationEngine: TranslationEngine {
    private val manager=RemoteModelManager.getInstance()
    private var pair: Pair<String,String>?=null
    private var client: Translator?=null
    private fun client(source: String,target: String): Translator {
        require(source in TranslateLanguage.getAllLanguages() && target in TranslateLanguage.getAllLanguages())
        if(pair!=(source to target)) {client?.close();client=Translation.getClient(TranslatorOptions.Builder().setSourceLanguage(source).setTargetLanguage(target).build());pair=source to target}
        return client!!
    }
    override suspend fun ready(source: String,target: String): Boolean {
        if(source==target)return true
        val installed=manager.getDownloadedModels(TranslateRemoteModel::class.java).awaitResult().map {it.language}.toSet()
        return listOf(source,target).filter {it!="en"}.all {it in installed}
    }
    override suspend fun download(source: String,target: String,wifiOnly: Boolean) {
        val conditions=DownloadConditions.Builder().apply {if(wifiOnly)requireWifi()}.build()
        client(source,target).downloadModelIfNeeded(conditions).awaitResult()
    }
    override suspend fun translate(source: String,target: String,text: String): String {
        require(text.length<=1000)
        if(source==target)return text
        check(ready(source,target))
        return client(source,target).translate(text).awaitResult()
    }
    override fun close(){client?.close();client=null;pair=null}
}
private suspend fun <T> Task<T>.awaitResult(): T=suspendCancellableCoroutine {continuation ->
    addOnSuccessListener {if(continuation.isActive)continuation.resume(it)}
    addOnFailureListener {if(continuation.isActive)continuation.resumeWithException(it)}
    addOnCanceledListener {continuation.cancel()}
}

/** A response is insertable only for the exact current text, pair and editor generation. */
class TranslationDraft {
    var version=0L;private set
    var field=0L;private set
    var source="vi";private set
    var target="en";private set
    var text="";private set
    var result="";private set
    fun open(field: Long,source: String,target: String){this.field=field;this.source=source;this.target=target;text="";result="";version++}
    fun edit(value: String){text=value.take(1000);result="";version++}
    fun languages(source: String,target: String){this.source=source;this.target=target;result="";version++}
    fun invalidateResult(){result="";version++}
    fun accept(token: Long,field: Long,value: String): Boolean {
        if(token!=version || field!=this.field)return false
        result=value;return true
    }
    fun close(){text="";result="";version++;field=-1}
}
