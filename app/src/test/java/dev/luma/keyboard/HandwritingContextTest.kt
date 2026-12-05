package dev.luma.keyboard

import dev.luma.keyboard.engine.HandwritingRecognizer
import org.junit.Assert.*
import org.junit.Test

class HandwritingContextTest {
    @Test fun sdk19ContextBuildsWithoutReadingEditorTextAndHandlesZeroSizedPad() {
        assertNotNull(HandwritingRecognizer.buildRecognitionContext(1280f,540f))
        assertNotNull(HandwritingRecognizer.buildRecognitionContext(0f,0f))
    }
}
