package com.kottvse.suspiciouspigeon.profille

import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.kottvse.suspiciouspigeon.R
import com.kottvse.suspiciouspigeon.ui.applySystemAndImeInsets

// Редактирование профиля вынесено на отдельную страницу.
class EditProfileActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_edit_profile)
        findViewById<android.view.View>(R.id.editProfileRoot).applySystemAndImeInsets()

        val preferences = getSharedPreferences("profile", MODE_PRIVATE)
        val nameInput = findViewById<EditText>(R.id.editProfileName)
        val tagInput = findViewById<EditText>(R.id.editProfileTag)
        val aboutInput = findViewById<EditText>(R.id.editProfileAbout)
        nameInput.setText(preferences.getString("name", "Александр Воронов"))
        tagInput.setText(preferences.getString("tag", "@voronov")?.removePrefix("@"))
        aboutInput.setText(preferences.getString("about", "Люблю городские прогулки, книги и хорошие разговоры."))
        findViewById<TextView>(R.id.editProfileAvatar).text = "АВ"
        findViewById<ImageButton>(R.id.editProfileBack).setOnClickListener { finish() }
        findViewById<Button>(R.id.editProfileChoosePhoto).setOnClickListener {
            Toast.makeText(this, "Выбор фотографии появится позже", Toast.LENGTH_SHORT).show()
        }
        findViewById<Button>(R.id.editProfileSave).setOnClickListener {
            val name = nameInput.text.toString().trim()
            val tag = tagInput.text.toString().trim().removePrefix("@")
            if (name.isBlank() || tag.isBlank()) {
                Toast.makeText(this, "Заполните имя и юзертег", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            preferences.edit()
                .putString("name", name)
                .putString("tag", "@$tag")
                .putString("about", aboutInput.text.toString().trim())
                .apply()
            finish()
        }
    }
}
