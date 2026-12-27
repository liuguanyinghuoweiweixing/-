package com.family.tutor

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.graphics.*
import android.graphics.drawable.Drawable
import android.view.View
import kotlin.math.hypot

/** Keep the old frame visible outside the expanding circle while Compose applies the theme. */
fun changeAppearance(view:View, apply:()->Unit) {
    if (!ValueAnimator.areAnimatorsEnabled() || view.width==0 || view.height==0 ||
        view.width.toLong()*view.height>6_000_000) { apply();return }
    val bitmap=Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888)
    view.draw(Canvas(bitmap))
    val path=Path()
    val layer=object:Drawable(){
        override fun draw(canvas:Canvas) {
            val state=canvas.save()
            canvas.clipOutPath(path)
            canvas.drawBitmap(bitmap,0f,0f,null)
            canvas.restoreToCount(state)
        }
        override fun setAlpha(alpha:Int){}
        override fun setColorFilter(filter:ColorFilter?){}
        @Deprecated("Deprecated in Java")
        override fun getOpacity()=PixelFormat.TRANSLUCENT
    }
    layer.setBounds(0,0,view.width,view.height)
    view.overlay.add(layer)
    apply()
    val animation=ValueAnimator.ofFloat(0f,hypot(view.width.toFloat(),view.height.toFloat())).apply {
        duration=460
        addUpdateListener {
            path.reset()
            path.addCircle(view.width-40*view.resources.displayMetrics.density,50*view.resources.displayMetrics.density,
                it.animatedValue as Float,Path.Direction.CW)
            layer.invalidateSelf()
        }
        addListener(object:AnimatorListenerAdapter(){
            override fun onAnimationEnd(animation:Animator) { view.overlay.remove(layer) }
        })
    }
    animation.start()
}
