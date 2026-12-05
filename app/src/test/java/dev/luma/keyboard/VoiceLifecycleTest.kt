package dev.luma.keyboard

import android.Manifest
import android.app.Application
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import dev.luma.keyboard.engine.InputLanguage
import dev.luma.keyboard.voice.*
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.vosk.android.RecognitionListener
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35])
class VoiceLifecycleTest {
    private class FakeEngine: VoiceEngine {
        val closed=AtomicBoolean();val started=AtomicBoolean();var listener: RecognitionListener?=null
        var waitStart: CountDownLatch?=null
        val enteringStart=CountDownLatch(1)
        override fun start(listener: RecognitionListener,alive: AtomicBoolean): Boolean {
            this.listener=listener;enteringStart.countDown();waitStart?.await(3,TimeUnit.SECONDS)
            if(!alive.get())return false
            started.set(true);return true
        }
        override fun stop(cancel: Boolean){started.set(false)}
        override fun close(){stop(true);closed.set(true)}
    }
    private fun prepare(): Application {
        val app=RuntimeEnvironment.getApplication();shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)
        val model=VoiceModels.catalog.first();val root=File(app.filesDir,"voice_models/${model.folder}");root.mkdirs()
        for(path in model.requiredFiles)File(root,path).writeText("fixture-only")
        File(root,".ready").writeText("fixture-only");return app
    }
    private fun until(condition: ()->Boolean){
        val limit=System.nanoTime()+TimeUnit.SECONDS.toNanos(5)
        while(!condition() && System.nanoTime()<limit){shadowOf(Looper.getMainLooper()).idle();Thread.sleep(5)}
        assertTrue("Async lifecycle did not settle",condition())
    }
    private fun primary(v: View): Button?=if(v is Button && v.text=="Bắt đầu nghe")v else if(v is ViewGroup)(0 until v.childCount).firstNotNullOfOrNull {primary(v.getChildAt(it))}else null
    @Test fun hidingWhileModelLoadsReleasesPendingEngineAndNeverStartsMicrophone(){
        val app=prepare();val gate=CountDownLatch(1);val entered=CountDownLatch(1);val fake=FakeEngine();val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main)
        val controller=VoiceController(app,scope,{1},{true},{_,_->fail("No text may commit")},{},{_,_->entered.countDown();gate.await(3,TimeUnit.SECONDS);fake})
        try {
            controller.open(InputLanguage.TELEX);shadowOf(Looper.getMainLooper()).idle();assertTrue(entered.await(2,TimeUnit.SECONDS))
            controller.close();scope.cancel();gate.countDown();until {fake.closed.get()};assertFalse(fake.started.get());assertFalse(controller.showing)
        }finally {gate.countDown();controller.close();scope.cancel()}
    }
    @Test fun delayedStartCannotRecordAfterHideAndOldCallbacksCannotCommit(){
        val app=prepare();val fake=FakeEngine();val gate=CountDownLatch(1);fake.waitStart=gate
        val commits=ArrayList<String>();val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main)
        val controller=VoiceController(app,scope,{1},{true},{text,_->commits.add(text)},{},{_,_->fake})
        try {
            controller.open(InputLanguage.TELEX);until {primary(controller.view)!=null};primary(controller.view)!!.performClick()
            shadowOf(Looper.getMainLooper()).idle();assertTrue(fake.enteringStart.await(2,TimeUnit.SECONDS))
            controller.close();scope.cancel();gate.countDown();until {fake.closed.get()}
            fake.listener!!.onResult("{\"text\":\"stale text\"}");fake.listener!!.onFinalResult("{\"text\":\"stale final\"}")
            assertFalse(fake.started.get());assertTrue(commits.isEmpty())
        }finally {gate.countDown();controller.close();scope.cancel()}
    }
}
