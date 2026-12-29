package com.kottvse.suspiciouspigeon.chats

import android.app.PendingIntent
import android.appwidget.*
import android.content.*
import android.widget.RemoteViews
import com.kottvse.suspiciouspigeon.R
import com.kottvse.suspiciouspigeon.design

class FavoritesWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, manager: AppWidgetManager, ids: IntArray) {
        val locked = c.design.getBoolean("lock22", false)
        val hidden = c.getSharedPreferences("private_chats",0)
        val rows = if (locked) emptyList() else LocalChats(c).entries()
            .filter { it.optBoolean("favorite") && !it.optBoolean("removed") && !hidden.contains(it.optString("id")) }
            .sortedByDescending { it.optLong("lastActivity") }.take(3)
        val v = RemoteViews(c.packageName, R.layout.favorites_widget)
        fun open(index: Int): PendingIntent {
            val intent = Intent(c,ChatsActivity::class.java).apply {
                putExtra("favorite_id",rows.getOrNull(index)?.optString("id"))
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return PendingIntent.getActivity(c,800+index,intent,PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }
        v.setOnClickPendingIntent(R.id.favTitle,open(-1))
        listOf(R.id.fav1,R.id.fav2,R.id.fav3).forEachIndexed { index,id ->
            v.setTextViewText(id,rows.getOrNull(index)?.optString("title") ?: if (index != 0) "" else
                if (locked) "Открыть приложение" else "Добавьте чат в избранное")
            v.setOnClickPendingIntent(id,open(index))
        }
        manager.updateAppWidget(ids,v)
    }
    companion object {
        fun refresh(c: Context) {
            val manager = AppWidgetManager.getInstance(c)
            val ids = manager.getAppWidgetIds(ComponentName(c,FavoritesWidget::class.java))
            if (ids.isNotEmpty()) FavoritesWidget().onUpdate(c,manager,ids)
        }
    }
}
