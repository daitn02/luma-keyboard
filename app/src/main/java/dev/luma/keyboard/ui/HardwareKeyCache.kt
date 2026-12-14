package dev.luma.keyboard.ui

import android.annotation.TargetApi
import android.graphics.Canvas
import android.graphics.RenderNode

/**
 * Display lists only; no bitmap textures, editor content or touch state retained.
 *
 * Never discard a recorded list: the view's last frame still references these nodes, and any frame drawn before the
 * view re-records (IME window animation, glass blur, another panel redrawing) would then show an empty key area —
 * the "keyboard comes up with only the suggestion row" report. A stale layer is only marked dirty and re-recorded
 * in place at the next onDraw, so the worst case is one frame of the previous key faces.
 */
@TargetApi(29)
internal class HardwareKeyCache {
    private val layers=Array(3){RenderNode("Luma key faces $it")}
    private val dirty=BooleanArray(3){true}
    private var width=0
    private var height=0
    fun resize(w: Int,h: Int){width=w;height=h;layers.forEach {it.setPosition(0,0,w,h)};invalidate()}
    fun invalidate(){dirty.fill(true)}
    fun hasLayer(index: Int)=!dirty[index] && layers[index].hasDisplayList()
    fun record(index: Int,draw: (Canvas)->Unit){
        val node=layers[index]
        val canvas=node.beginRecording(width,height)
        try {draw(canvas)} finally {node.endRecording();dirty[index]=false}
    }
    fun draw(canvas: Canvas,index: Int){canvas.drawRenderNode(layers[index])}
}
