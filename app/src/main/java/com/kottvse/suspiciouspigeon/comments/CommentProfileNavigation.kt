package com.kottvse.suspiciouspigeon.comments

import android.app.Activity
import android.content.Intent
import com.kottvse.suspiciouspigeon.profille.ProfileActivity
import kotlin.math.absoluteValue

internal object CommentProfileNavigation {
    fun open(activity: Activity, authorName: String) {
        val preferences = activity.getSharedPreferences("profile", Activity.MODE_PRIVATE)
        val currentName = preferences.getString("name", "Александр Воронов") ?: "Александр Воронов"
        if (authorName.equals(currentName, ignoreCase = true)) {
            activity.startActivity(Intent(activity, ProfileActivity::class.java))
            return
        }

        val initials = authorName.trim().split(Regex("\\s+"))
            .take(2)
            .mapNotNull { it.firstOrNull()?.toString() }
            .joinToString("")
            .ifBlank { authorName.take(1) }
        val tag = when (authorName) {
            "Мария Лебедева" -> "@marialebedeva"
            "Илья Петров" -> "@ilyapetrov"
            "Анна Смирнова" -> "@annasmirnova"
            "Дмитрий Орлов" -> "@d_orlov"
            else -> "@" + authorName.lowercase().filter { it.isLetterOrDigit() }
        }
        val id = authorName.hashCode().toLong().absoluteValue.toString()
        activity.startActivity(Intent(activity, ProfileActivity::class.java).apply {
            putExtra(ProfileActivity.EXTRA_PROFILE_NAME, authorName)
            putExtra(ProfileActivity.EXTRA_PROFILE_TAG, tag)
            putExtra(ProfileActivity.EXTRA_PROFILE_AVATAR, initials)
            putExtra(ProfileActivity.EXTRA_PROFILE_ID, id)
        })
    }
}
