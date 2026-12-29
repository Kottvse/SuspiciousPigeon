package com.kottvse.suspiciouspigeon

import android.content.Intent
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import androidx.test.platform.app.InstrumentationRegistry
import com.kottvse.suspiciouspigeon.chats.ChatConversationActivity
import com.kottvse.suspiciouspigeon.chats.RoomActivity
import org.junit.Assert.*
import org.junit.Test

class ConversationTest {
    private val runner = InstrumentationRegistry.getInstrumentation()
    private val context = runner.targetContext

    @Test fun reopenAfterSending() {
        val intent = Intent(context, ChatConversationActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra("local_chat_id", java.util.UUID.randomUUID().toString())
            .putExtra("local_empty_chat", true)
            .putExtra("chat_title", "Тест")
            .putExtra("chat_type", "Личные")
        val chat = runner.startActivitySync(intent)
        runner.runOnMainSync {
            chat.findViewById<EditText>(R.id.messageInput).setText("Тест 2.0")
            chat.findViewById<View>(R.id.messageSend).performClick()
            assertEquals(1, chat.findViewById<LinearLayout>(R.id.messageList).childCount)
            chat.finish()
        }
        runner.waitForIdleSync()
        val restored = runner.startActivitySync(intent)
        runner.runOnMainSync {
            assertEquals(1, restored.findViewById<LinearLayout>(R.id.messageList).childCount)
            restored.finish()
        }
    }

    @Test fun roomLaunch() {
        val room = runner.startActivitySync(Intent(context, RoomActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        runner.runOnMainSync {
            assertFalse(room.isFinishing)
            room.finish()
        }
    }
}
