package dev.luma.keyboard

import android.content.ClipData
import android.graphics.Bitmap
import android.net.Uri
import android.os.PersistableBundle
import dev.luma.keyboard.clipboard.*
import dev.luma.keyboard.engine.ClipboardEntities
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35])
class ClipboardHistoryTest {
    @Test fun newCopyAppearsImmediatelyInAnAlreadyCollectingHistory() = runBlocking {
        val h=ClipboardHistory(RuntimeEnvironment.getApplication());h.clear()
        val observed=MutableStateFlow<List<ClipEntry>?>(null)
        val job=launch { h.entries.collect { observed.value=it } }
        try {
            withTimeout(3000){observed.filterNotNull().first()};delay(25)
            h.addText("new-after-clock-tick")
            withTimeout(3000){observed.filterNotNull().first { entries -> entries.any { it.text=="new-after-clock-tick" } }}
        } finally { job.cancelAndJoin();h.clear() }
        Unit
    }
    @Test fun sensitiveCopyIsExcludedAndPinnedEntrySurvivesRecopyAndCapacity() = runBlocking {
        val h=ClipboardHistory(RuntimeEnvironment.getApplication());h.clear()
        val sensitive=ClipData.newPlainText("sensitive","do-not-save").apply { description.extras=PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE",true) } }
        h.capture(sensitive);assertTrue(h.entries.first().isEmpty())
        h.addText("keep");val id=h.entries.first().first().id;assertTrue(h.pin(id));h.addText("keep")
        assertEquals(1,h.entries.first().size);assertTrue(h.entries.first().first().pinned)
        repeat(25){h.addText("copy-$it")};assertEquals(21,h.entries.first().size);assertTrue(h.entries.first().any { it.id==id && it.pinned })
        h.delete(id);assertFalse(h.entries.first().any { it.id==id });h.clear();assertTrue(h.entries.first().isEmpty())
    }
    @Test fun cachedImageKeepsMimeExtensionAndDeletionRemovesItsBytes() = runBlocking {
        val context=RuntimeEnvironment.getApplication();val h=ClipboardHistory(context);h.clear()
        val image=File(context.cacheDir,"test-clipboard.png")
        val bitmap=Bitmap.createBitmap(4,4,Bitmap.Config.ARGB_8888)
        image.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG,100,it) };bitmap.recycle()
        h.addImage(Uri.fromFile(image),"image/png")
        val entry=h.entries.first().single();assertTrue(entry.image)
        val cached=File(context.filesDir,"clipboard_images/${entry.id}.png")
        assertTrue(cached.isFile);assertEquals("image/png",entry.mime)
        assertArrayEquals(byteArrayOf(-119,80,78,71),cached.readBytes().take(4).toByteArray())
        // AndroidX FileProvider assumes '/' separators; exercise actual URI grants on Android,
        // not against Windows host paths under Robolectric.
        h.delete(entry.id);assertFalse(cached.exists());assertNull(h.imageUri(entry));image.delete();Unit
    }
    @Test fun entityExtractionFindsUsefulPartsWithoutChangingWholeCopiedText() {
        val text="Email: hi@example.com\nPhone: +84 912 345 678\nĐịa chỉ: 12 Main Street\nhttps://example.com/a."
        val parts=ClipboardEntities.extract(text)
        assertTrue(parts.contains("hi@example.com"));assertTrue(parts.contains("+84 912 345 678"));assertTrue(parts.contains("12 Main Street"));assertTrue(parts.contains("https://example.com/a"))
    }
    @Test fun expirationHidesOldUnpinnedCopiesAndRetainsExplicitlyPinnedOnes() {
        val e=ClipEntry("id","test","text/plain",1000)
        assertTrue(ClipboardHistory.visible(e,2000))
        assertFalse(ClipboardHistory.visible(e,1000+ClipboardHistory.TTL+1))
        assertTrue(ClipboardHistory.visible(e.copy(pinned=true),1000+ClipboardHistory.TTL*5))
        assertFalse(ClipboardHistory.visible(e,999))
    }
}
