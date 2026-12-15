package dev.luma.keyboard.ui.rgb

import android.graphics.*
import kotlin.math.*

/**
 * Detailed koi drawn once per variety into a texture (self-made procedural art: shaded body, scales,
 * soft-edged pattern, eyes, barbels, dorsal ridge, rayed tail), then bent along the swimming body each frame with
 * one drawBitmapMesh. Fins are separate small sprites that paddle. Per frame: no allocation, no path building,
 * no clipping; just a few mesh/bitmap draws per fish.
 *
 * Texture layout (design units 320x80, centre line y=0): slender body nose x=8 → peduncle x≈246, tail to x≈318.
 */
internal class KoiArt {
    private val textures=arrayOfNulls<Bitmap>(VARIETIES.size)
    private val finTextures=arrayOfNulls<Bitmap>(VARIETIES.size)
    private val verts=FloatArray((COLUMNS+1)*3*2)
    private val cx=FloatArray(COLUMNS+1);private val cy=FloatArray(COLUMNS+1)
    private val ux=FloatArray(COLUMNS+1);private val uy=FloatArray(COLUMNS+1)
    private val body=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val shadow=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val finPaint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val matrix=Matrix()
    private var shadowFilterDark: ColorFilter?=null
    private var shadowFilterLight: ColorFilter?=null

    fun texture(variety: Int)=textures[variety] ?: bodyTexture(VARIETIES[variety]).also {textures[variety]=it}
    private fun fin(variety: Int)=finTextures[variety] ?: finTexture(VARIETIES[variety]).also {finTextures[variety]=it}

    /**
     * Draws one fish. [headX]/[headY] is the nose in pixels, [heading] radians, [bend] how far the tail trails
     * round a turn (radians), [phase] the tail-beat phase, [length] the full length in pixels incl. tail.
     */
    fun draw(canvas: Canvas,variety: Int,headX: Float,headY: Float,heading: Float,bend: Float,phase: Float,length: Float,depth: Float,alpha: Float,dark: Boolean) {
        val tex=texture(variety)
        val half=length*TEX_H/TEX_W/2f
        val seg=length/COLUMNS
        // Front half nearly rigid; bend and the swimming wave grow toward the tail, like a real koi.
        var x=headX;var y=headY
        for(c in 0..COLUMNS) {
            val u=c/COLUMNS.toFloat()
            val theta=heading+bend*u.pow(1.6f)+.38f*sin(phase-u*4.2f)*u*u
            ux[c]=cos(theta);uy[c]=sin(theta)
            if(c>0){x-=(ux[c]+ux[c-1])*.5f*seg;y-=(uy[c]+uy[c-1])*.5f*seg}
            cx[c]=x;cy[c]=y
        }
        // Shadow on the pond floor: same mesh, offset, tinted dark. Deeper fish sit closer to the floor.
        val off=length*(.035f+.06f*(1.1f-depth))
        fillMesh(half,off*.55f,off)
        shadow.colorFilter=if(dark)(shadowFilterDark ?: PorterDuffColorFilter(Color.argb(120,0,8,16),PorterDuff.Mode.SRC_IN).also {shadowFilterDark=it})
            else (shadowFilterLight ?: PorterDuffColorFilter(Color.argb(70,10,40,60),PorterDuff.Mode.SRC_IN).also {shadowFilterLight=it})
        shadow.alpha=(255*alpha).roundToInt()
        canvas.drawBitmapMesh(tex,COLUMNS,2,verts,0,null,0,shadow)
        // Fins under the body: pectorals near the head paddle, pelvics behind them.
        val finTex=fin(variety);finPaint.alpha=(235*alpha).roundToInt()
        val paddle=sin(phase*.55f)*14f
        drawFin(canvas,finTex,.2f,half*.66f,length*.14f,1f,heading,122f+paddle)
        drawFin(canvas,finTex,.2f,half*.66f,length*.14f,-1f,heading,122f-paddle)
        drawFin(canvas,finTex,.5f,half*.5f,length*.08f,1f,heading,145f+paddle*.5f)
        drawFin(canvas,finTex,.5f,half*.5f,length*.08f,-1f,heading,145f-paddle*.5f)
        fillMesh(half,0f,0f)
        body.alpha=(255*alpha).roundToInt()
        canvas.drawBitmapMesh(tex,COLUMNS,2,verts,0,null,0,body)
    }
    private fun fillMesh(half: Float,dx: Float,dy: Float) {
        var i=0
        for(row in 0..2) {
            val side=1f-row // +1 top, 0 middle, -1 bottom of the texture
            for(c in 0..COLUMNS) {
                verts[i++]=cx[c]+dx-uy[c]*half*side
                verts[i++]=cy[c]+dy+ux[c]*half*side
            }
        }
    }
    private fun drawFin(canvas: Canvas,tex: Bitmap,at: Float,out: Float,size: Float,side: Float,heading: Float,angle: Float) {
        val c=(at*COLUMNS).roundToInt().coerceIn(0,COLUMNS)
        val rootX=cx[c]-uy[c]*out*side;val rootY=cy[c]+ux[c]*out*side
        val scale=size/tex.width
        matrix.reset()
        matrix.postTranslate(0f,-tex.height/2f)
        matrix.postScale(scale,scale*side)
        matrix.postRotate(Math.toDegrees(atan2(uy[c],ux[c]).toDouble()).toFloat()+side*angle)
        matrix.postTranslate(rootX,rootY)
        canvas.drawBitmap(tex,matrix,finPaint)
    }

    /** body, pattern, sumi (black), fin colours, metallic flag, pattern blobs (x,y,r in design units, colour index 1=pattern 2=sumi 3=white). */
    class Variety(val base: Int,val pattern: Int,val sumi: Int,val fin: Int,val metallic: Boolean,val blobs: FloatArray)
    companion object {
        const val COLUMNS=16
        const val TEX_W=576;const val TEX_H=144
        private const val K=TEX_W/320f
        val VARIETIES=arrayOf(
            // Kohaku: white with long red patches.
            Variety(0xFFF6F2EA.toInt(),0xFFE0461C.toInt(),0xFF1C1C20.toInt(),0xFFFFFFFF.toInt(),false,
                floatArrayOf(40f,-2f,12f,1f, 70f,4f,13f,1f, 96f,-6f,14f,1f, 120f,7f,11f,1f, 150f,-4f,13f,1f, 176f,5f,9f,1f, 200f,-2f,7f,1f)),
            // Orange (kigoi/benigoi-like) with pale fins.
            Variety(0xFFF07A22.toInt(),0xFFFF9A40.toInt(),0xFF2A1A10.toInt(),0xFFFFEBD8.toInt(),true,floatArrayOf()),
            // Yamabuki ogon: metallic yellow.
            Variety(0xFFF2D46A.toInt(),0xFFFFEDA0.toInt(),0xFF3A2A10.toInt(),0xFFFFF2C8.toInt(),true,floatArrayOf()),
            // Platinum/silver with a darker back.
            Variety(0xFF9EA2A6.toInt(),0xFF5E6268.toInt(),0xFF2A2C30.toInt(),0xFFD8DADC.toInt(),true,
                floatArrayOf(110f,0f,12f,1f, 150f,0f,10f,1f, 80f,0f,10f,1f)),
            // Orange with black spots (kujaku/showa-like).
            Variety(0xFFF39A2C.toInt(),0xFFF6C24A.toInt(),0xFF141416.toInt(),0xFFFFE7C8.toInt(),false,
                floatArrayOf(58f,-8f,7f,2f, 86f,9f,8f,2f, 112f,-5f,9f,2f, 140f,8f,6f,2f, 160f,-9f,7f,2f, 190f,3f,6f,2f)))
        /** Top edge of the body silhouette (design units, nose → peduncle). */
        private val OUTLINE=floatArrayOf(8f,0f, 11f,-12f, 22f,-23f, 42f,-31f, 70f,-34f, 104f,-33f, 140f,-28f, 176f,-20f, 208f,-12f, 232f,-7f, 248f,-3f)
        private fun bodyPath(scale: Float=1f): Path {
            val p=Path();val n=OUTLINE.size/2
            p.moveTo(OUTLINE[0],0f)
            for(i in 1 until n){val mx=(OUTLINE[i*2-2]+OUTLINE[i*2])/2f;val my=(OUTLINE[i*2-1]+OUTLINE[i*2+1])/2f*scale;p.quadTo(OUTLINE[i*2-2],OUTLINE[i*2-1]*scale,mx,my)}
            p.lineTo(OUTLINE[n*2-2],OUTLINE[n*2-1]*scale);p.lineTo(OUTLINE[n*2-2],-OUTLINE[n*2-1]*scale)
            for(i in n-1 downTo 1){val mx=(OUTLINE[i*2-2]+OUTLINE[i*2])/2f;val my=-(OUTLINE[i*2-1]+OUTLINE[i*2+1])/2f*scale;p.quadTo(OUTLINE[i*2],-OUTLINE[i*2+1]*scale,mx,my)}
            p.close();return p
        }
        fun bodyTexture(v: Variety): Bitmap {
            val bitmap=Bitmap.createBitmap(TEX_W,TEX_H,Bitmap.Config.ARGB_8888)
            val c=Canvas(bitmap);c.scale(K,K);c.translate(0f,40f)
            val p=Paint(Paint.ANTI_ALIAS_FLAG)
            // Tail fan behind the body: translucent, rayed, a touch of body colour at the root.
            val tail=Path().apply {
                moveTo(236f,-6f);cubicTo(258f,-12f,280f,-30f,302f,-36f);quadTo(318f,-36f,316f,-26f)
                quadTo(298f,-10f,294f,0f);quadTo(298f,10f,316f,26f);quadTo(318f,36f,302f,36f);cubicTo(280f,30f,258f,12f,236f,6f);close()
            }
            p.shader=LinearGradient(236f,0f,318f,0f,intArrayOf(withA(v.fin,210),withA(v.fin,150),withA(v.fin,70)),floatArrayOf(0f,.5f,1f),Shader.TileMode.CLAMP)
            c.drawPath(tail,p);p.shader=null
            p.style=Paint.Style.STROKE;p.strokeWidth=.9f;p.color=withA(darker(v.fin,.75f),90)
            for(r in -6..6){val a=r/6f;c.drawLine(240f,a*4f,300f+abs(a)*12f,a*33f,p)}
            p.strokeWidth=1.4f;p.color=withA(Color.WHITE,70);c.drawPath(tail,p)
            p.style=Paint.Style.FILL
            // Body.
            val shape=bodyPath()
            c.save();c.clipPath(shape)
            p.color=v.base;c.drawRect(0f,-40f,250f,40f,p)
            // Pattern blobs with soft edges.
            p.maskFilter=BlurMaskFilter(2.2f,BlurMaskFilter.Blur.NORMAL)
            var i=0
            while(i<v.blobs.size) {
                p.color=when(v.blobs[i+3].toInt()){1->v.pattern;2->v.sumi;else->0xFFF4F2EC.toInt()}
                c.drawOval(v.blobs[i]-v.blobs[i+2]*1.6f,v.blobs[i+1]-v.blobs[i+2],v.blobs[i]+v.blobs[i+2]*1.6f,v.blobs[i+1]+v.blobs[i+2],p)
                // A smaller lobe makes each patch irregular rather than a perfect ellipse.
                c.drawCircle(v.blobs[i]+v.blobs[i+2]*.7f,v.blobs[i+1]-v.blobs[i+2]*.35f,v.blobs[i+2]*.7f,p)
                i+=4
            }
            p.maskFilter=null
            // Scales: offset rows of small arcs, light rim + dark shadow.
            p.style=Paint.Style.STROKE;p.strokeWidth=.8f
            val rim=withA(Color.WHITE,if(v.metallic)46 else 22);val shade=withA(Color.BLACK,14)
            var row=0
            var sy=-32f
            while(sy<=32f) {
                var sx=46f+(row%2)*4f
                while(sx<226f){p.color=shade;c.drawArc(sx-4.5f,sy-4f,sx+4.5f,sy+4f,-70f,140f,false,p);p.color=rim;c.drawArc(sx-5f,sy-4.4f,sx+4f,sy+4.4f,-60f,120f,false,p);sx+=8f}
                sy+=6f;row++
            }
            p.style=Paint.Style.FILL
            // Cylinder shading across the body: dark flanks, bright back.
            p.shader=LinearGradient(0f,-34f,0f,34f,intArrayOf(withA(Color.BLACK,130),withA(Color.BLACK,0),withA(Color.WHITE,if(v.metallic)140 else 90),withA(Color.BLACK,0),withA(Color.BLACK,150)),
                floatArrayOf(0f,.28f,.47f,.66f,1f),Shader.TileMode.CLAMP)
            c.drawRect(0f,-40f,250f,40f,p)
            // Head a little darker and smoother; fades into the body.
            p.shader=LinearGradient(10f,0f,60f,0f,intArrayOf(withA(Color.BLACK,40),withA(Color.BLACK,0)),null,Shader.TileMode.CLAMP);c.drawRect(0f,-40f,60f,40f,p)
            p.shader=null
            // Specular streak along the back.
            p.maskFilter=BlurMaskFilter(2.4f,BlurMaskFilter.Blur.NORMAL);p.color=withA(Color.WHITE,if(v.metallic)170 else 120)
            c.drawOval(30f,-7f,190f,-1f,p);p.color=withA(Color.WHITE,60);c.drawOval(20f,4f,120f,8f,p);p.maskFilter=null
            c.restore()
            // Dorsal fin ridge along the spine.
            p.color=withA(v.fin,120);c.drawOval(76f,-3f,176f,3f,p)
            p.style=Paint.Style.STROKE;p.strokeWidth=.7f;p.color=withA(darker(v.fin,.6f),110)
            var dx=80f;while(dx<172f){c.drawLine(dx,-2.6f,dx+4f,2.6f,p);dx+=6f}
            // Outline.
            p.strokeWidth=1.2f;p.color=withA(Color.BLACK,70);c.drawPath(shape,p)
            p.style=Paint.Style.FILL
            // Eyes with a glint, nostrils and barbels.
            for(s in intArrayOf(-1,1)) {
                p.color=0xFF141416.toInt();c.drawCircle(26f,s*14f,3.6f,p)
                p.color=withA(Color.WHITE,220);c.drawCircle(25f,s*14f-1.2f,1.2f,p)
                p.color=withA(Color.BLACK,120);c.drawCircle(14f,s*5f,1.1f,p)
                p.style=Paint.Style.STROKE;p.strokeWidth=1.1f;p.color=withA(darker(v.base,.7f),170)
                c.drawPath(Path().apply {moveTo(12f,s*7f);quadTo(5f,s*11f,3f,s*17f)},p)
                p.style=Paint.Style.FILL
            }
            return bitmap
        }
        /** Pectoral fin: rounded fan, root at left centre, translucent with rays. */
        fun finTexture(v: Variety): Bitmap {
            val w=160;val h=110
            val bitmap=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);val c=Canvas(bitmap);val p=Paint(Paint.ANTI_ALIAS_FLAG)
            val fan=Path().apply {moveTo(4f,h/2f-10f);cubicTo(50f,4f,130f,0f,154f,30f);quadTo(160f,h/2f,150f,h-22f);cubicTo(120f,h-6f,50f,h-14f,4f,h/2f+10f);close()}
            p.shader=LinearGradient(0f,0f,w.toFloat(),0f,intArrayOf(withA(v.fin,220),withA(v.fin,150),withA(v.fin,60)),floatArrayOf(0f,.55f,1f),Shader.TileMode.CLAMP)
            c.drawPath(fan,p);p.shader=null
            p.style=Paint.Style.STROKE;p.strokeWidth=1.6f;p.color=withA(darker(v.fin,.7f),90)
            for(r in -5..5){val a=r/5f;c.drawLine(6f,h/2f,148f-abs(a)*14f,h/2f+a*44f,p)}
            p.strokeWidth=2f;p.color=withA(Color.WHITE,90);c.drawPath(fan,p)
            return bitmap
        }
        private fun withA(color: Int,a: Int)=(color and 0xFFFFFF) or (a.coerceIn(0,255) shl 24)
        private fun darker(color: Int,f: Float)=Color.rgb((Color.red(color)*f).roundToInt(),(Color.green(color)*f).roundToInt(),(Color.blue(color)*f).roundToInt())
        private fun Int.luminance()=(.2126f*Color.red(this)+.7152f*Color.green(this)+.0722f*Color.blue(this))/255f
    }
}
