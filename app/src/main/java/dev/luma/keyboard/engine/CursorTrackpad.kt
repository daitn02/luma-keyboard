package dev.luma.keyboard.engine

import android.icu.text.BreakIterator
import java.util.Locale
import kotlin.math.abs

/** User-perceived character navigation: Vietnamese combining marks, emoji ZWJ sequences, flags and surrogates move as one. */
object Graphemes {
    fun move(text: CharSequence,index: Int,steps: Int): Int {
        if(text.isEmpty())return 0
        val iterator=BreakIterator.getCharacterInstance(Locale.ROOT);iterator.setText(text.toString())
        var position=index.coerceIn(0,text.length)
        if(!iterator.isBoundary(position))position=if(steps<0)iterator.preceding(position).coerceAtLeast(0) else iterator.following(position).let {if(it==BreakIterator.DONE)text.length else it}
        repeat(abs(steps)) {
            val next=if(steps<0)iterator.preceding(position) else iterator.following(position)
            if(next==BreakIterator.DONE)return position
            position=next
        }
        return position
    }
}

/**
 * Converts horizontal finger travel into character steps. Slow movement is precise (one grapheme per [baseDp]);
 * faster movement is amplified up to [maxGain]x so a long paragraph can be crossed in one swipe.
 */
class TrackpadMotion(private val baseDp: Float=9f,private val maxGain: Float=4f) {
    private var remainder=0f
    /** @param dxDp signed travel since the previous event, in dp. @param dtMs time since the previous event. */
    fun steps(dxDp: Float,dtMs: Long): Int {
        val speed=abs(dxDp)/dtMs.coerceAtLeast(1)
        // 0.12 dp/ms ≈ slow deliberate drag (no gain); ≥0.6 dp/ms ≈ flick (full gain).
        val gain=1f+((speed-.12f)/.48f).coerceIn(0f,1f)*(maxGain-1f)
        remainder+=dxDp/baseDp*gain
        val whole=remainder.toInt();remainder-=whole
        return whole
    }
}

/**
 * Cursor model for one trackpad gesture over a snapshot of the editor text around the selection.
 * Text never changes during the gesture, so moves are computed locally and applied with setSelection.
 */
class TrackpadCursor(private val text: String,val base: Int,selectionStart: Int,selectionEnd: Int) {
    private val startRelative=(minOf(selectionStart,selectionEnd)-base).coerceIn(0,text.length)
    private var index=(maxOf(selectionStart,selectionEnd)-base).coerceIn(0,text.length)
    private var collapsing=selectionStart!=selectionEnd
    val position get()=base+index
    /** True when the cursor reached the end of the snapshot but the editor may have more text beyond it. */
    var atSnapshotEdge=false;private set
    private var column=-1
    /**
     * Line moves on the snapshot itself (hard line breaks): never leave the field the way arrow keys do at the
     * first/last line, where Android moves focus to another view and the caret "disappears". Stops at the ends.
     */
    fun moveLines(lines: Int): Int {
        if(lines==0)return position
        if(collapsing){collapsing=false;if(lines<0)index=startRelative}
        fun lineStart(i: Int)=if(i<=0)0 else text.lastIndexOf('\n',i-1)+1
        fun lineEnd(i: Int)=text.indexOf('\n',i).let { if(it<0)text.length else it }
        if(column<0)column=index-lineStart(index)
        var i=index
        repeat(kotlin.math.abs(lines)) {
            if(lines<0) {
                val start=lineStart(i);if(start==0)return@repeat
                val previous=lineStart(start-1);i=minOf(previous+column,start-1)
            } else {
                val end=lineEnd(i);if(end>=text.length)return@repeat
                val next=end+1;i=minOf(next+column,lineEnd(next))
            }
        }
        index=Graphemes.move(text,i,0)
        atSnapshotEdge=false
        return position
    }
    fun move(steps: Int): Int {
        if(steps==0)return position
        column=-1
        if(collapsing){collapsing=false;if(steps<0)index=startRelative}
        index=Graphemes.move(text,index,steps)
        atSnapshotEdge=index==0 && base>0 || index==text.length
        return position
    }
}
