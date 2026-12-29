package com.kottvse.suspiciouspigeon

import android.content.Intent
import android.view.WindowManager
import android.widget.EditText
import android.widget.LinearLayout
import androidx.test.platform.app.InstrumentationRegistry
import com.kottvse.suspiciouspigeon.chats.ChatConversationActivity
import com.kottvse.suspiciouspigeon.chats.LocalChats
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class Features22Test {
    @Test fun draftTrashAndPrivacy() {
        val runner = InstrumentationRegistry.getInstrumentation()
        val app = runner.targetContext
        val id = LocalChats.newId()
        val storage = LocalChats(app)
        storage.save(id,JSONObject("""{"messages":[{"id":"a","body":"первое"},{"id":"b","body":"в корзине","deletedIndex":1}]}"""))
        val prefs = app.getSharedPreferences("screen_flags",0)
        prefs.edit().putBoolean(id,true).apply()
        val intent = Intent(app,ChatConversationActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra("local_chat_id",id).putExtra("chat_title","Проверка 2.2")
        val chat = runner.startActivitySync(intent)
        try {
            runner.runOnMainSync {
                assertTrue(chat.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0)
                assertEquals(1,chat.findViewById<LinearLayout>(R.id.messageList).childCount)
                chat.findViewById<EditText>(R.id.messageInput).setText("не отправлено")
            }
            Thread.sleep(2000)
            runner.waitForIdleSync()
            val state = requireNotNull(storage.load(id))
            assertEquals("не отправлено",state.getString("draft"))
            assertEquals(1,state.getJSONArray("messages").getJSONObject(1).getInt("deletedIndex"))
            assertFalse(storage.match(id,"корзине"))
        } finally {
            runner.runOnMainSync { chat.finish() }
            runner.waitForIdleSync()
            prefs.edit().remove(id).apply()
            storage.delete(id)
        }
    }
}
