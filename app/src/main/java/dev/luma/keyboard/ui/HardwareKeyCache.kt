package dev.luma.keyboard.ui

import android.annotation.TargetApi
import android.graphics.Canvas
import android.graphics.RenderNode

/** Display lists only; no bitmap textures, editor content or touch state retained. */
@TargetApi(29)
internal class HardwareKeyCache {
    private val layers=Array(3){RenderNode("Luma key faces $it")}
    private var width=0
    private var height=0
    fun resize(w: Int,h: Int){width=w;height=h;layers.forEach {it.setPosition(0,0,w,h)};invalidate()}
    fun invalidate(){layers.forEach {it.discardDisplayList()}}
    fun hasLayer(index: Int)=layers[index].hasDisplayList()
    fun record(index: Int,draw: (Canvas)->Unit){
        val node=layers[index]
        val canvas=node.beginRecording(width,height)
        try {draw(canvas)} finally {node.endRecording()}
    }
    fun draw(canvas: Canvas,index: Int){canvas.drawRenderNode(layers[index])}
}
