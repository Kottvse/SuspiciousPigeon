package com.kottvse.suspiciouspigeon

import android.content.Intent
import android.view.View
import android.view.ViewGroup
import androidx.test.platform.app.InstrumentationRegistry
import com.kottvse.suspiciouspigeon.chats.ChatsActivity
import com.kottvse.suspiciouspigeon.settings.AppSettingsActivity
import org.junit.Assert.*
import org.junit.Test

class DesignTest {
    private val runner = InstrumentationRegistry.getInstrumentation()
    private val app = runner.targetContext
    private fun start(type: Class<*>) = runner.startActivitySync(Intent(app,type).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    private fun toggle() {
        var open: android.app.Activity? = null
        val deadline = android.os.SystemClock.elapsedRealtime() + 20000L
        do {
        runner.runOnMainSync {
            open = androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance()
                .getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED).filterIsInstance<AppSettingsActivity>().firstOrNull()
        }
        if (open == null) Thread.sleep(100)
        } while (open == null && android.os.SystemClock.elapsedRealtime() < deadline)
        val page = requireNotNull(open) { "Settings activity did not resume" }
        runner.runOnMainSync {
            val matches = arrayListOf<View>()
            page.window.decorView.findViewsWithText(matches,app.getString(R.string.new_design),View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION)
            matches.first().performClick()
        }
        runner.waitForIdleSync()
    }
    private fun capture(name: String) {
        val a = start(ChatsActivity::class.java)
        runner.waitForIdleSync()
        Thread.sleep(900)
        runner.runOnMainSync {
            val root = a.findViewById<ViewGroup>(R.id.main)
            assertEquals(name == "modern",root.background is android.graphics.drawable.GradientDrawable)
            val bitmap = android.graphics.Bitmap.createBitmap(root.width,root.height,android.graphics.Bitmap.Config.ARGB_8888)
            root.draw(android.graphics.Canvas(bitmap))
            java.io.File(app.getExternalFilesDir(null),"$name.png").outputStream().use {
                bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)
            }
            a.finish()
        }
        runner.waitForIdleSync()
    }
    @Test fun switchAndRestore() {
        start(AppSettingsActivity::class.java)
        if (app.modern) toggle()
        assertFalse(app.modern)
        capture("classic")
        toggle()
        assertTrue(app.modern)
        capture("modern")
        toggle()
        assertFalse(app.modern)
    }

    @Test fun archiveRoundTrip() {
        val storage = com.kottvse.suspiciouspigeon.chats.LocalChats(app)
        val id = java.util.UUID.randomUUID().toString()
        val state = org.json.JSONObject("""{"messages":[{"id":"42","body":"Привет"}]}""")
        storage.save(id,state)
        val uri = android.net.Uri.fromFile(java.io.File(app.cacheDir,"test.zip"))
        storage.exportChat(id,uri)
        val copy = storage.importChat(uri)
        assertNotEquals(id,copy)
        assertEquals(state.toString(),storage.load(copy).toString())
        assertEquals(state.toString(),storage.load(id).toString())
        storage.delete(id)
        storage.delete(copy)
    }
}
