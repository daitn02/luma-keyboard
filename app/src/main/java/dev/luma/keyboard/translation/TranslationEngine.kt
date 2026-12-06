package dev.luma.keyboard.translation

import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import com.google.android.gms.tasks.Task
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class TranslationLanguage(val code: String,val label: String)
object TranslationLanguages {
    const val AUTO="auto"
    val all: List<TranslationLanguage> by lazy {
        val locale=Locale.forLanguageTag("vi")
        TranslateLanguage.getAllLanguages().map {TranslationLanguage(it,Locale.forLanguageTag(it).getDisplayLanguage(locale).replaceFirstChar(Char::titlecase))}
            .sortedWith(compareBy<TranslationLanguage> {listOf("vi","en","zh","ja","ru").indexOf(it.code).takeIf {i->i>=0} ?: 99}.thenBy {it.label})
    }
    fun known(code: String)=all.any {it.code==code}
    fun label(code: String)=if(code==AUTO)"Tự nhận diện" else all.firstOrNull {it.code==code}?.label ?: code
    /** Cheap script-based guess used only when auto-detect must fall back to offline models. */
    fun guess(text: String): String {
        var latin=0;var vietnamese=0;var han=0;var kana=0;var hangul=0;var cyrillic=0;var thai=0;var arabic=0
        for(c in text) when {
            c in 'a'..'z' || c in 'A'..'Z'->latin++
            c in "ăâđêôơưĂÂĐÊÔƠƯ" || c.code in 0x1EA0..0x1EF9->vietnamese++
            c.code in 0x3040..0x30FF->kana++
            c.code in 0x4E00..0x9FFF->han++
            c.code in 0xAC00..0xD7AF->hangul++
            c.code in 0x0400..0x04FF->cyrillic++
            c.code in 0x0E00..0x0E7F->thai++
            c.code in 0x0600..0x06FF->arabic++
        }
        return when {
            kana>0->"ja"
            hangul>0->"ko"
            han>0->"zh"
            cyrillic>0->"ru"
            thai>0->"th"
            arabic>0->"ar"
            vietnamese>0->"vi"
            else->"en"
        }
    }
}

/** Offline (ML Kit) side of the hybrid translator. */
interface TranslationEngine: AutoCloseable {
    suspend fun ready(source: String,target: String): Boolean
    suspend fun download(source: String,target: String,wifiOnly: Boolean)
    suspend fun translate(source: String,target: String,text: String): String
    suspend fun downloaded(): Set<String> = emptySet()
}

/**
 * Offline text is split into sentences/lines: the small on-device model drops or merges content on long
 * multi-sentence input, and per-sentence results can be cached while the user keeps typing.
 */
object SentenceSplitter {
    private const val terminators=".!?…。！？"
    /** Pieces concatenate back to exactly [text]. */
    fun split(text: String): List<String> {
        val pieces=mutableListOf<String>();val current=StringBuilder();var i=0
        while(i<text.length) {
            val c=text[i];current.append(c);i++
            val cjk=c in "。！？"
            if(c=='\n' || cjk || (c in terminators && i<text.length && text[i].isWhitespace())) {
                while(i<text.length && text[i].isWhitespace() && text[i]!='\n'){current.append(text[i]);i++}
                if(i<text.length && text[i]=='\n' && c!='\n')continue
                pieces+=current.toString();current.clear()
            }
        }
        if(current.isNotEmpty())pieces+=current.toString()
        return pieces
    }
    suspend fun translate(text: String,translate: suspend (String)->String): String {
        val out=StringBuilder()
        for(piece in split(text)) {
            val core=piece.trim()
            if(core.isEmpty()){out.append(piece);continue}
            val lead=piece.substring(0,piece.indexOf(core[0]))
            val trail=piece.substring(lead.length+core.length)
            out.append(lead).append(translate(core).trim()).append(trail)
        }
        return out.toString()
    }
}

/** Only model downloads/SDK metrics use network. translate() never invokes a cloud text API. */
class LocalTranslationEngine: TranslationEngine {
    private val manager=RemoteModelManager.getInstance()
    private var pair: Pair<String,String>?=null
    private var client: Translator?=null
    private val cache=object: LinkedHashMap<String,String>(64,.75f,true) {override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String,String>?)=size>128}
    private fun client(source: String,target: String): Translator {
        require(source in TranslateLanguage.getAllLanguages() && target in TranslateLanguage.getAllLanguages())
        if(pair!=(source to target)) {client?.close();client=Translation.getClient(TranslatorOptions.Builder().setSourceLanguage(source).setTargetLanguage(target).build());pair=source to target}
        return client!!
    }
    override suspend fun downloaded(): Set<String> =manager.getDownloadedModels(TranslateRemoteModel::class.java).awaitResult().map {it.language}.toSet()+"en"
    override suspend fun ready(source: String,target: String): Boolean {
        if(source==target)return true
        val installed=downloaded()
        return listOf(source,target).all {it in installed}
    }
    override suspend fun download(source: String,target: String,wifiOnly: Boolean) {
        val conditions=DownloadConditions.Builder().apply {if(wifiOnly)requireWifi()}.build()
        client(source,target).downloadModelIfNeeded(conditions).awaitResult()
    }
    override suspend fun translate(source: String,target: String,text: String): String {
        require(text.length<=TranslationDraft.LIMIT)
        if(source==target)return text
        check(ready(source,target))
        val translator=client(source,target)
        return SentenceSplitter.translate(text) {sentence ->
            val key="$source|$target|$sentence"
            cache[key] ?: translator.translate(sentence).awaitResult().also {cache[key]=it}
        }
    }
    override fun close(){client?.close();client=null;pair=null;cache.clear()}
}

class CloudTranslationException(val code: Int,message: String,val provider: String="google"): Exception(message) {
    /** Problems with the key/quota: retrying the same request will not help. */
    val configuration get()=code==400 || code==401 || code==403 || code==429
    fun describe()=if(provider=="gemini") when(code) {
        400->"Key Gemini không hợp lệ"
        401,403->"Key Gemini bị chặn hoặc chưa bật"
        404->"Model Gemini không khả dụng"
        429->"Gemini tạm hết lượt miễn phí"
        422->"Gemini không trả bản dịch"
        else->"Gemini lỗi ($code)"
    } else when(code) {
        400->"API key không hợp lệ"
        401,403->"API key bị chặn hoặc chưa bật Cloud Translation API"
        429->"Đã hết hạn mức Cloud Translation"
        else->"Máy chủ dịch lỗi ($code)"
    }
}
data class CloudResult(val text: String,val detected: String?)

/** Google Cloud Translation v2 (Basic) with the user's own API key. The key travels only in a header. */
open class CloudTranslationEngine(protected val context: Context) {
    protected val certificate by lazy {runCatching {signingSha1(context)}.getOrNull()}
    private var last: Triple<String,String,String>?=null
    private var lastResult: CloudResult?=null
    open fun available(): Boolean {
        val manager=context.getSystemService(ConnectivityManager::class.java) ?: return false
        val caps=manager.getNetworkCapabilities(manager.activeNetwork ?: return false) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }
    open suspend fun translate(key: String,source: String,target: String,text: String): CloudResult {
        val request=Triple(source,target,text)
        if(request==last)lastResult?.let {return it}
        return withContext(Dispatchers.IO) {
            val connection=URL("https://translation.googleapis.com/language/translate/v2").openConnection() as HttpURLConnection
            try {
                connection.requestMethod="POST";connection.connectTimeout=5000;connection.readTimeout=8000;connection.doOutput=true;connection.useCaches=false
                connection.setRequestProperty("Content-Type","application/json; charset=utf-8")
                connection.setRequestProperty("X-Goog-Api-Key",key)
                connection.setRequestProperty("X-Android-Package",context.packageName)
                certificate?.let {connection.setRequestProperty("X-Android-Cert",it)}
                val body=JSONObject().put("q",JSONArray().put(text)).put("target",cloudCode(target)).put("format","text")
                if(source!=TranslationLanguages.AUTO)body.put("source",cloudCode(source))
                connection.outputStream.use {it.write(body.toString().toByteArray())}
                val code=connection.responseCode
                if(code !in 200..299) {
                    val detail=runCatching {JSONObject(connection.errorStream.bufferedReader().use {it.readText()}).getJSONObject("error").optString("message")}.getOrDefault("")
                    throw CloudTranslationException(code,detail)
                }
                val item=JSONObject(connection.inputStream.bufferedReader().use {it.readText()}).getJSONObject("data").getJSONArray("translations").getJSONObject(0)
                CloudResult(item.getString("translatedText"),item.optString("detectedSourceLanguage").takeIf {it.isNotBlank()}?.let(::fromCloud))
            } finally {connection.disconnect()}
        }.also {last=request;lastResult=it}
    }
    private fun cloudCode(code: String)=if(code=="he")"iw" else code
    private fun fromCloud(code: String)=code.lowercase().substringBefore('-').let {if(it=="iw")"he" else it}
    companion object {
        @Suppress("DEPRECATION")
        fun signingSha1(context: Context): String? {
            val pm=context.packageManager
            val signatures=if(Build.VERSION.SDK_INT>=28) pm.getPackageInfo(context.packageName,PackageManager.GET_SIGNING_CERTIFICATES).signingInfo?.apkContentsSigners
            else pm.getPackageInfo(context.packageName,PackageManager.GET_SIGNATURES).signatures
            val cert=signatures?.firstOrNull() ?: return null
            return MessageDigest.getInstance("SHA-1").digest(cert.toByteArray()).joinToString("") {"%02X".format(it)}
        }
    }
}

/**
 * Gemini (Google AI Studio key, free tier without billing) used as a translator. Deterministic prompt, no thinking,
 * output = translation only. Tries the floating "flash-latest" alias first and falls back to pinned models on 404.
 */
open class GeminiTranslationEngine(context: Context): CloudTranslationEngine(context) {
    // Fastest first: a keyboard translation must come back in ~1-2 s. "Latest" aliases may point at slower thinking models.
    private val models=listOf("gemini-2.5-flash-lite","gemini-flash-lite-latest","gemini-2.5-flash","gemini-flash-latest")
    private var modelIndex=0
    private var withThinkingConfig=true
    private var last: Triple<String,String,String>?=null
    private var lastResult: CloudResult?=null
    private fun languageName(code: String)=if(code==TranslationLanguages.AUTO)"" else Locale.forLanguageTag(code).getDisplayLanguage(Locale.ENGLISH).ifBlank { code }
    override suspend fun translate(key: String,source: String,target: String,text: String): CloudResult {
        val request=Triple(source,target,text)
        if(request==last)lastResult?.let {return it}
        return withContext(Dispatchers.IO) {
            var attempt=0
            while(true) {
                try { return@withContext call(key,source,target,text) }
                catch(e: java.net.SocketTimeoutException) {
                    // A model that is too slow for typing: move to the next one for this and later requests.
                    attempt++
                    if(modelIndex<models.lastIndex && attempt<3){modelIndex++;continue}
                    throw e
                }
                catch(e: CloudTranslationException) {
                    attempt++
                    if(e.code==404 && modelIndex<models.lastIndex && attempt<5){modelIndex++;continue}
                    // Some models reject thinkingConfig with a bare "invalid argument": retry once without it (not for key errors).
                    if(e.code==400 && withThinkingConfig && !e.message.orEmpty().contains("API key",true) && attempt<5){withThinkingConfig=false;continue}
                    throw e
                }
            }
            @Suppress("UNREACHABLE_CODE") throw IllegalStateException()
        }.also {last=request;lastResult=it}
    }
    private fun call(key: String,source: String,target: String,text: String): CloudResult {
        val from=languageName(source);val to=languageName(target)
        val instruction="You are a translation engine inside a phone keyboard. Translate the user's text "+
            (if(from.isEmpty())"(detect its language) " else "from $from ")+"into $to. "+
            "Reply with the translation only: no quotes, notes, explanations or transliteration. Keep line breaks, emoji, names, numbers and URLs. "+
            "If the text is already in $to, return it unchanged."
        val config=JSONObject().put("temperature",0)
        if(withThinkingConfig)config.put("thinkingConfig",JSONObject().put("thinkingBudget",0))
        val body=JSONObject()
            .put("systemInstruction",JSONObject().put("parts",JSONArray().put(JSONObject().put("text",instruction))))
            .put("contents",JSONArray().put(JSONObject().put("role","user").put("parts",JSONArray().put(JSONObject().put("text",text)))))
            .put("generationConfig",config)
        val connection=URL("https://generativelanguage.googleapis.com/v1beta/models/${models[modelIndex]}:generateContent").openConnection() as HttpURLConnection
        try {
            connection.requestMethod="POST";connection.connectTimeout=8000;connection.readTimeout=10000;connection.doOutput=true;connection.useCaches=false
            connection.setRequestProperty("Content-Type","application/json; charset=utf-8")
            connection.setRequestProperty("x-goog-api-key",key)
            connection.setRequestProperty("X-Android-Package",context.packageName)
            certificate?.let {connection.setRequestProperty("X-Android-Cert",it)}
            connection.outputStream.use {it.write(body.toString().toByteArray())}
            val code=connection.responseCode
            if(code !in 200..299) {
                val detail=runCatching {JSONObject(connection.errorStream.bufferedReader().use {it.readText()}).getJSONObject("error").optString("message")}.getOrDefault("")
                throw CloudTranslationException(code,detail,"gemini")
            }
            val json=JSONObject(connection.inputStream.bufferedReader().use {it.readText()})
            val parts=json.optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")
            val out=buildString { if(parts!=null)for(i in 0 until parts.length())append(parts.optJSONObject(i)?.optString("text").orEmpty()) }.trim()
            if(out.isEmpty())throw CloudTranslationException(422,"empty","gemini")
            return CloudResult(out,null)
        } finally {connection.disconnect()}
    }
}

/** Translation preferences live outside DataStore: tiny, read synchronously when the panel opens. Backup is disabled app-wide. */
class TranslationSettings(context: Context) {
    private val prefs=context.applicationContext.getSharedPreferences("translation",Context.MODE_PRIVATE)
    var online: Boolean
        get()=prefs.getBoolean("online",false)
        set(value){prefs.edit().putBoolean("online",value).apply()}
    var apiKey: String
        get()=prefs.getString("apiKey","").orEmpty()
        set(value){prefs.edit().putString("apiKey",value.trim()).apply()}
    /** Online provider: "google" (Cloud Translation, needs billing) or "gemini" (AI Studio key, free tier). */
    var provider: String
        get()=prefs.getString("provider","google").takeIf { it=="gemini" } ?: "google"
        set(value){prefs.edit().putString("provider",value).apply()}
    var geminiKey: String
        get()=prefs.getString("geminiKey","").orEmpty()
        set(value){prefs.edit().putString("geminiKey",value.trim()).apply()}
    val gemini get()=provider=="gemini"
    val activeKey get()=if(gemini)geminiKey else apiKey
    val onlineReady get()=online && activeKey.isNotBlank()
    val source get()=prefs.getString("source",null)
    val target get()=prefs.getString("target",null)
    fun recent(source: Boolean)=prefs.getString(if(source)"recentSource" else "recentTarget","").orEmpty().split('|').filter {it.isNotBlank()}
    fun remember(source: String,target: String) {
        fun push(key: String,code: String)=(listOf(code)+prefs.getString(key,"").orEmpty().split('|').filter {it.isNotBlank() && it!=code}).take(4).joinToString("|")
        prefs.edit().putString("source",source).putString("target",target)
            .putString("recentSource",push("recentSource",source)).putString("recentTarget",push("recentTarget",target)).apply()
    }
}

private suspend fun <T> Task<T>.awaitResult(): T=suspendCancellableCoroutine {continuation ->
    addOnSuccessListener {if(continuation.isActive)continuation.resume(it)}
    addOnFailureListener {if(continuation.isActive)continuation.resumeWithException(it)}
    addOnCanceledListener {continuation.cancel()}
}

/** A response is usable only for the exact current text, pair and editor generation. */
class TranslationDraft {
    companion object {const val LIMIT=2000}
    var version=0L;private set
    var field=0L;private set
    var source="vi";private set
    var target="en";private set
    var text="";private set
    var result="";private set
    fun open(field: Long,source: String,target: String){this.field=field;this.source=source;this.target=target;text="";result="";version++}
    fun edit(value: String){text=value.take(LIMIT);result="";version++}
    fun languages(source: String,target: String){this.source=source;this.target=target;result="";version++}
    fun invalidateResult(){result="";version++}
    fun accept(token: Long,field: Long,value: String): Boolean {
        if(token!=version || field!=this.field)return false
        result=value;return true
    }
    fun close(){text="";result="";version++;field=-1}
}
