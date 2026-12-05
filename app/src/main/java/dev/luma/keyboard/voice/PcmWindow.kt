package dev.luma.keyboard.voice

/** Bounded, in-memory PCM history. Reset overwrites retained audio. Single worker only. */
internal class PcmWindow(private val capacity: Int) {
    private val samples=FloatArray(capacity)
    private var end=0
    var size=0;private set
    init { require(capacity>0) }
    fun append(values: FloatArray) { for(value in values){samples[end]=value;end=(end+1)%capacity;size=minOf(size+1,capacity)} }
    fun snapshot(last: Int=size): FloatArray {
        val count=minOf(last.coerceAtLeast(0),size)
        return FloatArray(count){samples[(end-count+it+capacity)%capacity]}
    }
    fun clear(){samples.fill(0f);end=0;size=0}
}
