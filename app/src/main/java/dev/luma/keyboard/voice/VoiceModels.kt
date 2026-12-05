package dev.luma.keyboard.voice

import android.content.Context
import dev.luma.keyboard.engine.InputLanguage
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.net.URL
import java.security.MessageDigest
import java.util.zip.ZipInputStream

enum class VoiceBackend { VOSK, VIET_ASR }
data class VoiceModel(val language: String,val folder: String,val megabytes: Int,val bundled: Boolean=false,val backend: VoiceBackend=VoiceBackend.VOSK) {
    val url get()=if(backend==VoiceBackend.VIET_ASR)"https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/$folder.tar.bz2"else"https://alphacephei.com/vosk/models/$folder.zip"
    val requiredFiles get()=if(backend==VoiceBackend.VIET_ASR)listOf("encoder-epoch-12-avg-8.int8.onnx","decoder-epoch-12-avg-8.onnx","joiner-epoch-12-avg-8.int8.onnx","tokens.txt","silero_vad.onnx")else listOf("am/final.mdl","conf/model.conf")
}
/** Only fixed upstream mobile models; untrusted archive paths never escape a model staging folder. */
class VoiceModels(private val context: Context) {
    private val root=File(context.filesDir,"voice_models").apply { mkdirs() }
    fun installed(model: VoiceModel): File?=File(root,model.folder).takeIf { directory -> File(directory,".ready").isFile && model.requiredFiles.all { File(directory,it).isFile } }
    suspend fun prepare(model: VoiceModel,progress: (Int)->Unit={}): File = locks.withLock { withContext(Dispatchers.IO) {
        installed(model)?.let { return@withContext it }
        val cancellation=currentCoroutineContext()
        val archive=File(context.cacheDir,model.folder+".zip.part")
        val stage=File(root,model.folder+".part")
        check(stage.canonicalFile.parentFile==root.canonicalFile)
        stage.deleteRecursively();stage.mkdirs()
        try {
            val input=if(model.bundled)context.assets.open("voice/${model.folder}.zip")else URL(model.url).openConnection().apply { connectTimeout=15000;readTimeout=30000 }.getInputStream()
            var total=0L;var lastProgress=-1
            input.use { source -> archive.outputStream().use { output -> val buffer=ByteArray(65536)
                while(true) { cancellation.ensureActive();val n=source.read(buffer);if(n<0)break;total+=n;check(total<150L*1024*1024);output.write(buffer,0,n)
                    val percent=((total*80)/(model.megabytes*1024L*1024)).toInt().coerceIn(0,80);if(percent!=lastProgress){lastProgress=percent;progress(percent)}
                }
            } }
            if(model.bundled) {
                val digest=MessageDigest.getInstance("SHA-256")
                archive.inputStream().use { inputStream -> val bytes=ByteArray(65536);var n=inputStream.read(bytes);while(n>=0){digest.update(bytes,0,n);n=inputStream.read(bytes)} }
                check(digest.digest().joinToString(""){"%02x".format(it)}==VI_SHA)
            }
            var extracted=0L
            ZipInputStream(archive.inputStream().buffered()).use { zip ->
                while(true) {
                    cancellation.ensureActive();val entry=zip.nextEntry ?: break
                    check(entry.name.startsWith(model.folder+"/"))
                    val relative=entry.name.removePrefix(model.folder+"/")
                    if(relative.isBlank())continue
                    val target=safeTarget(stage,relative)
                    if(entry.isDirectory)target.mkdirs()else { target.parentFile?.mkdirs();target.outputStream().use { output -> val b=ByteArray(65536);while(true){cancellation.ensureActive();val n=zip.read(b);if(n<0)break;extracted+=n;check(extracted<=500L*1024*1024);output.write(b,0,n)} } }
                }
            }
            check(model.requiredFiles.all { File(stage,it).isFile })
            File(stage,".ready").writeText(model.folder)
            val target=File(root,model.folder);check(target.canonicalFile.parentFile==root.canonicalFile)
            if(target.exists())target.deleteRecursively()
            check(stage.renameTo(target));progress(100);target
        } finally { archive.delete();if(stage.exists())stage.deleteRecursively() }
    } }
    companion object {
        private val locks=Mutex()
        const val VI_SHA="0ce3a77d28a0cc9feea9dffaf97dd7b104a78195e1ad84feca157fe82bfb5352"
        val catalog=listOf(VoiceModel("vi","sherpa-onnx-zipformer-vi-int8-2025-04-20",56,true,VoiceBackend.VIET_ASR),VoiceModel("en","vosk-model-small-en-us-0.15",40),VoiceModel("zh","vosk-model-small-cn-0.22",42),VoiceModel("ja","vosk-model-small-ja-0.22",48),VoiceModel("ru","vosk-model-small-ru-0.22",45),VoiceModel("de","vosk-model-small-de-0.15",45),VoiceModel("fr","vosk-model-small-fr-0.22",41),VoiceModel("es","vosk-model-small-es-0.42",39),VoiceModel("pt","vosk-model-small-pt-0.3",31),VoiceModel("it","vosk-model-small-it-0.22",48),VoiceModel("nl","vosk-model-small-nl-0.22",39),VoiceModel("tr","vosk-model-small-tr-0.3",35),VoiceModel("pl","vosk-model-small-pl-0.22",50))
        fun forLanguage(language: InputLanguage)=catalog.firstOrNull { it.language==language.tag.substringBefore('-') }
        internal fun safeTarget(stage: File,relative: String): File {
            require(!relative.contains('\\') && !relative.startsWith('/') && !File(relative).isAbsolute)
            val target=File(stage,relative).canonicalFile
            require(target.path.startsWith(stage.canonicalPath+File.separator)) { "Archive path escapes model" }
            return target
        }
    }
}
