package com.kottvse.suspiciouspigeon.profille

import android.app.DatePickerDialog
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.activity.addCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import com.kottvse.suspiciouspigeon.R
import com.kottvse.suspiciouspigeon.settings.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter

class EditProfileActivity : SettingsPageActivity(R.string.menu_edit) {
    private lateinit var first: EditText
    private lateinit var last: EditText
    private lateinit var tag: EditText
    private lateinit var about: EditText
    private lateinit var phone: EditText
    private lateinit var birthLabel: TextView
    private val format = DateTimeFormatter.ofPattern("dd.MM.yyyy")
    private var birthday = ""
    private var gender = 0
    private var adult = 0
    private var avatar: String? = null
    private var cover: String? = null
    private var pickingAvatar = true
    private var busy = false
    private val staged = mutableSetOf<String>()

    private val picker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@registerForActivityResult
        busy = true
        primary.isEnabled = false
        lifecycleScope.launch {
            val file = withContext(Dispatchers.IO) { importProfileImage(uri) }
            if (file != null) {
                staged.add(file)
                if (pickingAvatar) avatar = file else cover = file
                preview()
            } else notifyUser(R.string.pref_media_error)
            busy = false
            primary.isEnabled = true
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = profilePrefs
        val state = savedInstanceState
        val name = prefs.getString("name", "Александр Воронов").orEmpty()
        avatar = prefs.getString("avatar", null)
        cover = prefs.getString("cover", null)
        gender = prefs.getInt("gender", 0)
        adult = prefs.getInt("adult", 0)
        birthday = prefs.getString("birth", "").orEmpty()

        layoutInflater.inflate(R.layout.activity_edit_profile, body.section(R.string.pref_style), true)
        val profile = body.section(R.string.nav_profile)
        val nameType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PERSON_NAME or InputType.TYPE_TEXT_FLAG_CAP_WORDS
        first = profile.field(R.id.editProfileName, R.string.pref_first,
            prefs.getString("first", name.substringBefore(' ')).orEmpty(), nameType)
        last = profile.field(R.id.editProfileSurname, R.string.pref_last,
            prefs.getString("last", name.substringAfter(' ', "")).orEmpty(), nameType)
        tag = profile.field(R.id.editProfileTag, R.string.pref_tag,
            prefs.getString("tag", "@voronov").orEmpty(), InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS)
        about = profile.field(R.id.editProfileAbout, R.string.pref_about,
            prefs.getString("about", "Люблю городские прогулки, книги и хорошие разговоры.").orEmpty(),
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, 1000)
        about.minLines = 3
        about.gravity = Gravity.TOP or Gravity.START
        phone = profile.field(R.id.editProfilePhone, R.string.pref_phone,
            prefs.getString("phone", "").orEmpty(), InputType.TYPE_CLASS_PHONE, 28)
        profile.setPadding(0, dp(2), 0, dp(16))
        original = snapshot()
        if (state != null) {
            avatar = state.getString("avatar")
            cover = state.getString("cover")
            pickingAvatar = state.getBoolean("pickingAvatar", true)
            staged.addAll(state.getStringArrayList("staged").orEmpty())
            gender = state.getInt("gender")
            adult = state.getInt("adult")
            birthday = state.getString("birth").orEmpty()
        }
        first.doAfterTextChanged { updateInitials() }
        last.doAfterTextChanged { updateInitials() }

        listOf(R.id.editProfileAvatar, R.id.editProfileChangeAvatar).forEach { id ->
            findViewById<View>(id).setOnClickListener { selectImage(true) }
        }
        listOf(R.id.editProfileCover, R.id.editProfileChangeCover).forEach { id ->
            findViewById<View>(id).setOnClickListener { selectImage(false) }
        }
        findViewById<Button>(R.id.editProfileRemoveAvatar).setOnClickListener { avatar = null; preview() }
        findViewById<Button>(R.id.editProfileRemoveCover).setOnClickListener { cover = null; preview() }
        preview()

        with(body.section(R.string.pref_personal)) {
            birthLabel = row(getString(R.string.pref_birthday), birthdayLabel()) { chooseBirthday() }
            divider()
            choice(R.string.pref_gender, listOf(R.string.pref_unspecified, R.string.pref_male, R.string.pref_female)
                .map { getString(it) }, gender) { gender = it }
        }
        body.section(R.string.pref_adult).options(
            listOf(R.string.pref_hidden, R.string.pref_visible, R.string.pref_adult_only).map { getString(it) },
            adult
        ) { adult = it }
        body.action(R.string.pref_delete_account, danger = true) {
            confirm(getString(R.string.pref_delete_title), R.string.pref_delete, R.string.pref_delete_message) {
                deleteLocalAccount()
            }
        }
        primaryAction(R.string.pref_save) { save() }
        onBackPressedDispatcher.addCallback(this) {
            if (busy) return@addCallback
            if (snapshot() == original) finish()
            else confirm(getString(R.string.pref_discard), R.string.pref_discard_yes, R.string.pref_discard_message) {
                finish()
            }
        }
    }

    private lateinit var original: List<Any?>
    private fun snapshot() = listOf(first.text.toString(), last.text.toString(), tag.text.toString(),
        about.text.toString(), phone.text.toString(), birthday, gender, adult, avatar, cover)

    private fun selectImage(isAvatar: Boolean) {
        if (busy) return
        pickingAvatar = isAvatar
        picker.launch("image/*")
    }

    private fun fullName() = "${first.text.toString().trim()} ${last.text.toString().trim()}".trim()

    private fun updateInitials() {
        if (avatar == null) findViewById<TextView>(R.id.editProfileAvatar).text = initials(fullName())
    }

    private fun preview() {
        findViewById<TextView>(R.id.editProfileAvatar).bindAvatar(this, fullName(), avatar)
        findViewById<View>(R.id.editProfileCover).bindProfileImage(this, cover)
        listOf(R.id.editProfileRemoveAvatar to avatar, R.id.editProfileRemoveCover to cover).forEach { (id, photo) ->
            findViewById<Button>(id).apply {
                isEnabled = photo != null
                alpha = if (isEnabled) 1f else 0.45f
            }
        }
    }

    private fun birthdayLabel() = birthday.ifBlank { getString(R.string.pref_unspecified) }

    private fun chooseBirthday() {
        val initial = runCatching { LocalDate.parse(birthday, format) }.getOrNull() ?: LocalDate.now().minusYears(18)
        DatePickerDialog(this, { _, y, m, d ->
            birthday = LocalDate.of(y, m + 1, d).format(format)
            birthLabel.text = birthday
        }, initial.year, initial.monthValue - 1, initial.dayOfMonth).apply {
            datePicker.maxDate = System.currentTimeMillis()
            setButton(DatePickerDialog.BUTTON_NEUTRAL, getString(R.string.pref_delete)) { _, _ ->
                birthday = ""
                birthLabel.text = birthdayLabel()
            }
        }.show()
    }

    private fun save() {
        if (first.text.isBlank()) return first.invalid(R.string.pref_first_error)
        val normalized = SettingsValidation.tag(tag.text.toString()) ?: return tag.invalid(R.string.pref_tag_error)
        val number = phone.text.toString().trim()
        if (!SettingsValidation.phone(number)) return phone.invalid(R.string.pref_phone_error)
        val oldPhotos = listOfNotNull(profilePrefs.getString("avatar", null), profilePrefs.getString("cover", null))
        profilePrefs.edit()
            .putString("name", fullName())
            .putString("first", first.text.toString().trim())
            .putString("last", last.text.toString().trim())
            .putString("tag", "@$normalized")
            .putString("about", about.text.toString().trim())
            .putString("phone", number)
            .putString("birth", birthday)
            .putInt("gender", gender)
            .putInt("adult", adult)
            .putString("avatar", avatar)
            .putString("cover", cover)
            .apply()
        staged.addAll(oldPhotos)
        notifyUser(R.string.pref_saved)
        finish()
    }

    private fun deleteLocalAccount() {
        profilePrefs.edit().clear().apply()
        securityPrefs.edit().clear().apply()
        getSharedPreferences("profile_relationships", MODE_PRIVATE).edit().clear().apply()
        getSharedPreferences("support_demo", MODE_PRIVATE).edit().clear().apply()
        getSharedPreferences("local_chats", MODE_PRIVATE).edit().clear().apply()
        getSharedPreferences("chat_picker", MODE_PRIVATE).edit().clear().apply()
        java.io.File(filesDir, "local_chats").deleteRecursively()
        getSharedPreferences("vpn_demo", MODE_PRIVATE).edit().clear().apply()
        profileDirectory.deleteRecursively()
        returnToLogin()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("avatar", avatar)
        outState.putString("cover", cover)
        outState.putStringArrayList("staged", ArrayList(staged))
        outState.putString("birth", birthday)
        outState.putBoolean("pickingAvatar", pickingAvatar)
        outState.putInt("gender", gender)
        outState.putInt("adult", adult)
    }

    override fun onDestroy() {
        if (isFinishing) {
            val kept = listOf(profilePrefs.getString("avatar", null), profilePrefs.getString("cover", null))
            staged.filterNot { it in kept }.forEach { File(profileDirectory, it).delete() }
        }
        super.onDestroy()
    }
}
