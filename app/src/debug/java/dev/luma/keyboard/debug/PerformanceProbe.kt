package dev.luma.keyboard.debug

import android.app.Activity
import android.graphics.Rect
import android.os.*
import android.view.*
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.TextView
import dev.luma.keyboard.diagnostics.ImePerformance
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.ceil

/** Fixed synthetic touch replay through the real IME view and InputConnection. Never opens a mic. */
class PerformanceProbe(private val activity: Activity,private val editor: EditText,private val status: TextView): AutoCloseable {
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main)
    private val callbackThread=HandlerThread("Luma-frame-probe").apply {start()}
    private val callback=Handler(callbackThread.looper)
    private val frames=ArrayList<Triple<Window,FrameMetrics,Int>>()
    private val owners=ArrayList<Window>()
    private var tracing=false
    @Volatile private var collecting=false
    private val listener=Window.OnFrameMetricsAvailableListener { window,metrics,dropped ->
        if(collecting)synchronized(frames){frames.add(Triple(window,FrameMetrics(metrics),dropped))}
    }
    init { scope.launch {
        try {
            status.text="WAITING_FOR_IME"
            withTimeout(10000){while(ImePerformance.keyboard.get()?.isShown!=true)delay(100)}
            val view=ImePerformance.keyboard.get()!!;val ime=ImePerformance.window.get() ?: error("IME window missing")
            owners.add(ime);owners.add(activity.window);owners.forEach {it.addOnFrameMetricsAvailableListener(listener,callback)}
            if(activity.intent.getBooleanExtra("sampleMethods",false)) {
                val folder=File(activity.filesDir,"perf").apply {mkdirs()}
                Debug.startMethodTracingSampling(File(folder,"methods.trace").absolutePath,32*1024*1024,500);tracing=true
            }
            val rows=JSONArray()
            val sequence="xin chaof bajn ".repeat(8)
            val expected="Xin chào bạn "+"xin chào bạn ".repeat(7)
            val repeats=activity.intent.getIntExtra("perfRuns",3).coerceIn(1,5)
            val interval=activity.intent.getIntExtra("perfInterval",80).coerceIn(35,200)
            for(run in 0 until repeats) {
                editor.setText("");editor.setSelection(0)
                activity.getSystemService(InputMethodManager::class.java).restartInput(editor)
                delay(1400)
                check(view.isShown && !activity.isFinishing)
                val centers=HashMap<Char,Pair<Float,Float>>()
                val root=view.accessibilityNodeProvider.createAccessibilityNodeInfo(View.NO_ID)!!
                for(i in 0 until root.childCount) {
                    val node=view.accessibilityNodeProvider.createAccessibilityNodeInfo(i) ?: continue
                    val label=node.text?.toString().orEmpty();val b=Rect();node.getBoundsInParent(b)
                    if(label.length==1)centers[label[0].lowercaseChar()]=b.exactCenterX() to b.exactCenterY()
                    if(label.startsWith("Dấu cách"))centers[' ']=b.exactCenterX() to b.exactCenterY()
                }
                check(sequence.all {it in centers})
                status.text="RUNNING ${run+1}/$repeats"
                delay(250);synchronized(frames){frames.clear()};ImePerformance.reset()
                val beforeGc=Debug.getRuntimeStat("art.gc.gc-count")?.toLongOrNull() ?: 0
                collecting=true;ImePerformance.active=true
                val start=SystemClock.uptimeMillis()
                for((index,key)in sequence.withIndex()) {
                    check(activity.hasWindowFocus() && view.isShown){"Fixture lost focus"}
                    val wait=start+index*interval-SystemClock.uptimeMillis();if(wait>0)delay(wait)
                    val (x,y)=centers.getValue(key);val now=SystemClock.uptimeMillis()
                    fun send(action: Int) { val e=MotionEvent.obtain(now,SystemClock.uptimeMillis(),action,x,y,0);try {view.dispatchTouchEvent(e)}finally {e.recycle()} }
                    send(MotionEvent.ACTION_DOWN);delay(12);send(MotionEvent.ACTION_UP)
                }
                delay(450);ImePerformance.active=false;collecting=false
                val snapshot=ImePerformance.snapshot();val captured=synchronized(frames){frames.toList()}
                val sections=ImePerformance.sectionSnapshot()
                val correct=editor.text.toString()==expected
                val row=JSONObject().put("run",run+1).put("intervalMs",interval).put("textCorrect",correct)
                    .put("keys",snapshot.first.size).put("keyP50Ms",percentile(snapshot.first,.5)).put("keyP95Ms",percentile(snapshot.first,.95)).put("keyMaxMs",snapshot.first.maxOrNull()?.div(1e6) ?: 0.0)
                    .put("draws",snapshot.second[0]).put("rebuilds",snapshot.second[1]).put("stateUpdates",snapshot.second[2]).put("bodyCacheRecords",snapshot.second[3])
                    .put("sectionsP95Ms",JSONArray(sections.map {percentile(it,.95)})).put("sectionsP50Ms",JSONArray(sections.map {percentile(it,.5)}))
                    .put("gcCount",(Debug.getRuntimeStat("art.gc.gc-count")?.toLongOrNull() ?: 0)-beforeGc)
                    .put("ime",summary(captured.filter {it.first===ime})).put("editor",summary(captured.filter {it.first===activity.window}))
                rows.put(row)
                val report=JSONObject().put("version",activity.packageManager.getPackageInfo(activity.packageName,0).versionName)
                    .put("method","Debug synthetic view touches with real InputConnection; FrameMetrics by window; no finger-to-editor latency or voice test")
                    .put("runs",rows)
                withContext(Dispatchers.IO){File(activity.filesDir,"perf").mkdirs();File(activity.filesDir,"perf/report.json").writeText(report.toString(2))}
                check(correct){"Synthetic typing mismatch"}
            }
            status.text="PASS · $repeats controlled runs · no microphone"
        }catch(e: CancellationException){throw e}
        catch(e: Exception){status.text="FAIL · ${e.javaClass.simpleName}: ${e.message}"}
        finally {if(tracing){Debug.stopMethodTracing();tracing=false};ImePerformance.active=false;collecting=false;owners.forEach {it.removeOnFrameMetricsAvailableListener(listener)};owners.clear();callbackThread.quitSafely()}
    } }
    private fun summary(rows: List<Triple<Window,FrameMetrics,Int>>): JSONObject {
        val usable=rows.filter {it.second.getMetric(FrameMetrics.FIRST_DRAW_FRAME)==0L}
        fun metric(id: Int)=usable.map {it.second.getMetric(id)}.filter {it>=0}
        val total=metric(FrameMetrics.TOTAL_DURATION)
        val missed=if(Build.VERSION.SDK_INT>=31)usable.count {it.second.getMetric(FrameMetrics.TOTAL_DURATION)>=it.second.getMetric(FrameMetrics.DEADLINE)}else 0
        return JSONObject().put("frames",usable.size).put("droppedReports",rows.sumOf {it.third}).put("missedDeadline",missed)
            .put("deadlineP50Ms",if(Build.VERSION.SDK_INT>=31)percentile(metric(FrameMetrics.DEADLINE),.5)else 0.0).put("totalP50Ms",percentile(total,.5)).put("totalP95Ms",percentile(total,.95)).put("drawP95Ms",percentile(metric(FrameMetrics.DRAW_DURATION),.95))
            .put("layoutP95Ms",percentile(metric(FrameMetrics.LAYOUT_MEASURE_DURATION),.95)).put("unknownDelayP95Ms",percentile(metric(FrameMetrics.UNKNOWN_DELAY_DURATION),.95))
    }
    private fun percentile(values: List<Long>,p: Double)=values.sorted().let {if(it.isEmpty())0.0 else it[(ceil(it.size*p).toInt()-1).coerceIn(0,it.lastIndex)]/1e6}
    override fun close(){scope.cancel();ImePerformance.active=false;collecting=false}
}
