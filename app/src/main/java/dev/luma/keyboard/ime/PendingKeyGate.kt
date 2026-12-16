package dev.luma.keyboard.ime

/**
 * Holds taps while an asynchronous word decision is pending (auto-correction on Space, a pinyin pick), so keys typed
 * meanwhile keep their order. Every hold must end: the job releases it on every path (stale or cancelled ones
 * too); field changes [clear] it; and a hold older than [timeoutMs] opens by itself, so a lost job can never leave
 * Delete/Space/letters swallowed until the user leaves the field. Keeps only key tokens, never editor text.
 */
internal class PendingKeyGate(private val timeoutMs: Long=1500L,private val capacity: Int=128) {
    private var counter=0
    private var owner=0
    private var since=0L
    private val queue=ArrayDeque<String>()
    private var fallback: (() -> Unit)?=null
    val holding get()=owner!=0
    val queued get()=queue.size
    /**
     * Closes the gate for a new pending decision; returns its token for [release]. [fallback] is what to do if the
     * decision never arrives in time (e.g. commit the Space without correction), run before the queued keys.
     */
    fun hold(now: Long,fallback: (() -> Unit)?=null): Int { counter=if(counter==Int.MAX_VALUE)1 else counter+1;owner=counter;since=now;this.fallback=fallback;return owner }
    /** True while [token]'s decision still owns the gate; a late job must do nothing once this is false. */
    fun owns(token: Int)=token!=0 && token==owner
    /**
     * While holding: queues [key] and returns null (caller stops). When the hold has outlived [timeoutMs] it opens
     * and returns the keys queued so far (caller processes them, then [key]). When open: returns an empty list.
     */
    fun offer(key: String,now: Long): List<String>? {
        if(!holding)return emptyList()
        if(now-since<timeoutMs) { if(queue.size<capacity)queue.addLast(key);return null }
        val late=fallback;val keys=open();late?.invoke();return keys
    }
    /** Opens the gate if [token] still owns it and returns the queued keys; a stale token gets nothing. */
    fun release(token: Int): List<String> = if(token!=0 && token==owner)open() else emptyList()
    fun clear() { owner=0;queue.clear();fallback=null }
    private fun open(): List<String> { val keys=queue.toList();queue.clear();owner=0;fallback=null;return keys }
}
