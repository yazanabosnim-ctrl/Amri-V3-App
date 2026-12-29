package com.amri.app

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.*
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo as Node

class AmriService : AccessibilityService() {
    companion object { var instance: AmriService? = null }
    override fun onServiceConnected() { instance = this; Assistant.init(this) }

    fun find(label: String, norm: (String) -> String): Node? {
        val want = norm(label)
        val all = mutableListOf<Node>()
        fun walk(n: Node?) {
            if (n == null) return
            if (n.isVisibleToUser) all.add(n)
            for (i in 0 until n.childCount) walk(n.getChild(i))
        }
        walk(rootInActiveWindow)
        fun name(n: Node) = norm((n.text ?: n.contentDescription ?: "").toString())
        return all.firstOrNull { name(it) == want } ?: all.firstOrNull { name(it).contains(want) }
    }

    fun bounds(n: Node) = Rect().also { n.getBoundsInScreen(it) }

    fun click(n: Node): Boolean {
        var c: Node? = n
        while (c != null && !c.isClickable) c = c.parent
        return c?.performAction(Node.ACTION_CLICK) == true
    }

    fun field(): Node? = rootInActiveWindow?.findFocus(Node.FOCUS_INPUT)?.takeIf { it.isEditable && !it.isPassword }

    /** Types word by word using ACTION_SET_TEXT */
    fun type(node: Node, text: String, done: (Boolean) -> Unit) {
        val old = if (node.isShowingHintText) "" else node.text?.toString().orEmpty()
        val words = text.split(" ")
        val h = Handler(Looper.getMainLooper())
        fun step(i: Int) {
            val args = Bundle()
            args.putCharSequence(Node.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, "$old ${words.take(i).joinToString(" ")}".trim())
            val ok = node.performAction(Node.ACTION_SET_TEXT, args)
            if (ok && i < words.size) h.postDelayed({ step(i + 1) }, 90) else done(ok)
        }
        step(1)
    }

    fun scroll(down: Boolean): Boolean {
        val m = resources.displayMetrics
        val x = m.widthPixels / 2f
        val a = m.heightPixels * 0.75f
        val b = m.heightPixels * 0.25f
        val path = Path().apply { moveTo(x, if (down) a else b); lineTo(x, if (down) b else a) }
        return dispatchGesture(GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 300)).build(), null, null)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}
    override fun onDestroy() { instance = null; super.onDestroy() }
}
