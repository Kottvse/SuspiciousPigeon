package com.kottvse.suspiciouspigeon

import android.app.Activity
import android.app.Application
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import androidx.core.graphics.ColorUtils
import com.kottvse.suspiciouspigeon.settings.Motion
import com.kottvse.suspiciouspigeon.settings.motion

internal val Context.design get() = getSharedPreferences("design_v21", 0)
internal val Context.modern get() = design.getBoolean("modern", false)
internal val Context.blackMode get() = modern && design.getBoolean("black", false) &&
    (resources.configuration.uiMode and 48) == 32

internal fun Context.glass(radius: Int, alpha: Int = 207) = GradientDrawable().apply {
    val unit = resources.displayMetrics.density
    cornerRadius = radius * unit
    setColor(ColorUtils.setAlphaComponent(if (blackMode) 0xff101015.toInt() else getColor(R.color.background), alpha))
    setStroke(unit.toInt().coerceAtLeast(1), ColorUtils.setAlphaComponent(getColor(R.color.text_primary), 22))
}

internal class Design : Application.ActivityLifecycleCallbacks {
    private val versions = java.util.WeakHashMap<Activity, Int>()
    override fun onActivityCreated(a: Activity, state: Bundle?) {
        versions[a] = a.design.getInt("revision", 0)
    }
    override fun onActivityPostCreated(a: Activity, state: Bundle?) {
        val bar = a.findViewById<ViewGroup>(R.id.bottomNavigation)
        if (bar != null && a.design.contains("nav23")) {
            val ids = listOf(R.id.navWall,R.id.navChats,R.id.navProfile,R.id.navMenu)
            val items = ids.map { bar.findViewById<View>(it) }
            val order = a.design.getString("nav23","0123").orEmpty().map { it.digitToInt() }
            if (items.all { it != null } && order.toSet().size == 4) {
                items.forEach { bar.removeView(it) }
                order.forEach { index ->
                    val item = items[index]
                    item.visibility = if (a.design.getBoolean("showNav$index",true)) View.VISIBLE else View.GONE
                    if (!a.design.getBoolean("labels23",true)) {
                        val group = item as? ViewGroup
                        if (group != null) for (i in 0 until group.childCount) {
                            if (group.getChildAt(i) is android.widget.TextView) group.getChildAt(i).visibility = View.GONE
                        }
                    }
                    bar.addView(item)
                }
            }
        }
        if (!a.modern) return
        val root = a.findViewById<ViewGroup>(android.R.id.content)?.getChildAt(0) ?: return
        val base = a.getColor(R.color.background)
        val accent = a.design.getInt("custom22",intArrayOf(0xff7098ff.toInt(),0xff21b793.toInt(),0xffcb70bd.toInt(),0xffff9a43.toInt())[a.design.getInt("palette",0)])
        root.background = if (a.blackMode) android.graphics.drawable.ColorDrawable(Color.BLACK)
            else GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(
                ColorUtils.blendARGB(base,accent,.26f), ColorUtils.blendARGB(base,accent,.05f),
                ColorUtils.blendARGB(base,0xff8a78ef.toInt(),.19f)))
        if (a.design.getBoolean("moving22",false) && !a.blackMode && a.motion == Motion.ALL &&
            android.animation.ValueAnimator.areAnimatorsEnabled()) {
            val bg = root.background as GradientDrawable
            val animator = android.animation.ValueAnimator.ofFloat(0f,1f).apply {
                duration = 8500
                repeatCount = android.animation.ValueAnimator.INFINITE
                repeatMode = android.animation.ValueAnimator.REVERSE
                addUpdateListener {
                    val x = it.animatedValue as Float
                    bg.colors = intArrayOf(ColorUtils.blendARGB(base,accent,.09f + .32f*x),
                        ColorUtils.blendARGB(base,accent,.05f),
                        ColorUtils.blendARGB(base,0xff8a78ef.toInt(),.41f - .32f*x))
                }
            }
            (a as? androidx.lifecycle.LifecycleOwner)?.lifecycle?.addObserver(object: androidx.lifecycle.DefaultLifecycleObserver {
                override fun onStart(owner: androidx.lifecycle.LifecycleOwner) = animator.start()
                override fun onStop(owner: androidx.lifecycle.LifecycleOwner) = animator.cancel()
            })
        }
        val unit = a.resources.displayMetrics.density
        fun view(id: Int) = a.findViewById<View>(id)
        view(R.id.chatsHeader)?.setBackgroundColor(Color.TRANSPARENT)
        view(R.id.chatSearch)?.background = a.glass(26)
        view(R.id.conversationHeader)?.background = a.glass(0,218)
        view(R.id.messageComposer)?.background = a.glass(24,225)
        view(R.id.bottomNavigation)?.apply {
            background = a.glass(36,240)
            elevation = 9 * unit
            (layoutParams as? ViewGroup.MarginLayoutParams)?.let {
                it.marginStart = (21 * unit).toInt()
                it.marginEnd = it.marginStart
                layoutParams = it
            }
        }
        view(R.id.createChatButton)?.apply {
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(accent,0xff8774ee.toInt())).apply { shape = GradientDrawable.OVAL }
            elevation = 6 * unit
        }
        if (state == null && a.motion == Motion.ALL) {
            root.translationY = 12 * unit
            root.alpha = .65f
            root.animate().alpha(1f).translationY(0f).setDuration(230).start()
        }
    }
    override fun onActivityResumed(a: Activity) {
        if (versions[a] != a.design.getInt("revision",0) && !a.isFinishing) a.recreate()
    }
    override fun onActivityStarted(a: Activity) {}
    override fun onActivityStopped(a: Activity) {}
    override fun onActivityPaused(a: Activity) {}
    override fun onActivitySaveInstanceState(a: Activity, state: Bundle) {}
    override fun onActivityDestroyed(a: Activity) { versions.remove(a) }
}
