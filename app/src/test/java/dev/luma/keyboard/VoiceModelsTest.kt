package dev.luma.keyboard

import dev.luma.keyboard.voice.VoiceModels
import dev.luma.keyboard.engine.InputLanguage
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35])
class VoiceModelsTest {
    @Test fun bundledVietnameseArchiveVerifiesExtractsAndReusesCompletedModel() = runBlocking {
        val models=VoiceModels(RuntimeEnvironment.getApplication())
        val vi=VoiceModels.forLanguage(InputLanguage.TELEX)!!
        assertTrue(vi.bundled)
        val ready=models.prepare(vi)
        assertEquals(dev.luma.keyboard.voice.VoiceBackend.VIET_ASR,vi.backend)
        assertTrue(File(ready,"encoder-epoch-12-avg-8.int8.onnx").length()>1000000);assertTrue(vi.requiredFiles.all { File(ready,it).isFile })
        assertEquals(ready,models.installed(vi));assertEquals(ready,models.prepare(vi))
    }
    @Test fun archivesCannotEscapeStagingAndModesShareLanguageModels() {
        val root=File(RuntimeEnvironment.getApplication().cacheDir,"voice-test").apply {mkdirs()}
        for(path in listOf("../escape","/absolute","conf/../../escape","C:\\escape"))assertThrows(IllegalArgumentException::class.java){VoiceModels.safeTarget(root,path)}
        assertTrue(VoiceModels.safeTarget(root,"conf/model.conf").path.startsWith(root.canonicalPath))
        assertEquals(VoiceModels.forLanguage(InputLanguage.TELEX),VoiceModels.forLanguage(InputLanguage.VNI))
        assertEquals(VoiceModels.forLanguage(InputLanguage.JAPANESE_HIRAGANA),VoiceModels.forLanguage(InputLanguage.JAPANESE_KATAKANA))
        assertNotNull(VoiceModels.forLanguage(InputLanguage.CHINESE_PINYIN));assertNull(VoiceModels.forLanguage(InputLanguage.HEBREW))
    }
}
