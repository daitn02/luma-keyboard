package dev.luma.keyboard.voice

import org.vosk.android.RecognitionListener
import java.util.concurrent.atomic.AtomicBoolean

/** All methods run on an IO thread; cancellation is visible before a microphone is opened. */
interface VoiceEngine : AutoCloseable {
    fun start(listener: RecognitionListener, alive: AtomicBoolean): Boolean
    fun stop(cancel: Boolean)
}
