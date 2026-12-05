package dev.luma.keyboard.diagnostics

import android.view.Window
import dev.luma.keyboard.ui.IosKeyboardView
import java.lang.ref.WeakReference

/** Debug-only counters: no key values, editor contents, audio or permanent listeners. */
object ImePerformance {
    var keyboard=WeakReference<IosKeyboardView>(null);private set
    var window=WeakReference<Window>(null);private set
    @Volatile var active=false
    private val timings=ArrayList<Long>()
    private val events=LongArray(4)
    private val sections=Array(5){ArrayList<Long>()}
    fun attach(view: IosKeyboardView,owner: Window?) { keyboard=WeakReference(view);window=WeakReference(owner) }
    fun beginKey()=if(active)System.nanoTime()else 0L
    @Synchronized fun endKey(start: Long){if(start!=0L && active)timings.add(System.nanoTime()-start)}
    @Synchronized fun endSection(index: Int,start: Long){if(start!=0L && active)sections[index].add(System.nanoTime()-start)}
    @Synchronized fun sectionSnapshot()=sections.map {it.toList()}
    @Synchronized fun event(index: Int){if(active)events[index]++}
    @Synchronized fun reset(){active=false;timings.clear();events.fill(0);sections.forEach {it.clear()}}
    @Synchronized fun snapshot()=Pair(timings.toList(),events.toList())
}
