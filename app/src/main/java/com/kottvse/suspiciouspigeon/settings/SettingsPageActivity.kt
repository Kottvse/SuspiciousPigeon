package com.kottvse.suspiciouspigeon.settings

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.annotation.StringRes
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.ColorUtils
import androidx.core.view.setPadding
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.radiobutton.MaterialRadioButton
import com.google.android.material.switchmaterial.SwitchMaterial
import com.google.android.material.textfield.TextInputLayout
import com.kottvse.suspiciouspigeon.MainActivity
import com.kottvse.suspiciouspigeon.R
import com.kottvse.suspiciouspigeon.ui.applySystemAndImeInsets
import com.kottvse.suspiciouspigeon.ui.showProfileContent
import kotlin.math.roundToInt

abstract class SettingsPageActivity(@param:StringRes private val heading: Int) : com.kottvse.suspiciouspigeon.PigeonActivity() {
    protected lateinit var body: LinearLayout
    protected lateinit var primary: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_settings_page)
        findViewById<View>(R.id.settingsPage).applySystemAndImeInsets()
        findViewById<View>(R.id.settingsPageBack).setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }
        findViewById<TextView>(R.id.settingsPageTitle).setText(heading)
        body = findViewById(R.id.settingsPageContent)
        primary = findViewById(R.id.settingsPageAction)
        title = getString(heading)
    }

    protected fun primaryAction(@StringRes label: Int, action: () -> Unit) {
        primary.setText(label)
        primary.visibility = View.VISIBLE
        primary.setOnClickListener { action() }
    }
}

internal fun Context.returnToLogin() {
    startActivity(Intent(this, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
    })
}

internal fun Context.notifyUser(@StringRes message: Int) =
    Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

internal fun Context.confirm(title: String, @StringRes action: Int, @StringRes message: Int? = null,
                             onConfirm: () -> Unit) {
    AlertDialog.Builder(this).setTitle(title).apply {
        if (message != null) setMessage(message)
    }.setNegativeButton(R.string.pref_cancel, null)
        .setPositiveButton(action) { _, _ -> onConfirm() }.show()
}

internal fun Context.dp(size: Int) = (size * resources.displayMetrics.density).roundToInt()

internal fun Context.column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

internal fun Context.label(value: CharSequence, size: Float, color: Int, bold: Boolean = false) =
    TextView(this).apply {
        text = value
        textSize = size
        setTextColor(context.getColor(color))
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

internal fun LinearLayout.note(@StringRes message: Int): TextView =
    context.label(context.getString(message), 13f, R.color.text_secondary).also {
        it.setPadding(context.dp(8), context.dp(10), context.dp(8), context.dp(2))
        addView(it)
    }

internal fun LinearLayout.section(@StringRes title: Int? = null): LinearLayout {
    if (title != null) {
        val heading = context.label(context.getString(title), 15f, R.color.text_primary, true)
        heading.isAccessibilityHeading = true
        heading.setPadding(context.dp(6), context.dp(20), context.dp(6), context.dp(8))
        addView(heading)
    }
    return context.column().also {
        it.setBackgroundResource(R.drawable.bg_styled_dialog)
        it.clipToOutline = true
        it.setPadding(0, context.dp(3), 0, context.dp(3))
        addView(it, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
            if (title == null) topMargin = context.dp(12)
        })
    }
}

internal fun LinearLayout.divider(inset: Int = 16) {
    addView(View(context).apply { setBackgroundColor(context.getColor(R.color.outline)) },
        LinearLayout.LayoutParams(MATCH_PARENT, context.dp(1)).apply {
            marginStart = context.dp(inset)
            marginEnd = context.dp(16)
        })
}

internal fun Context.symbol(icon: Int, tint: Int = R.color.navigation_active) =
    ImageView(this).apply {
        setImageResource(icon)
        imageTintList = ColorStateList.valueOf(context.getColor(tint))
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

/** Единая строка для пункта меню, текущего значения и переключателя. */
internal fun LinearLayout.row(
    title: CharSequence,
    subtitle: CharSequence? = null,
    icon: Int? = null,
    control: View? = null,
    onClick: (() -> Unit)? = null
): TextView {
    val ctx = context
    val line = LinearLayout(ctx).apply {
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = ctx.dp(56)
        setPadding(ctx.dp(14), ctx.dp(8), ctx.dp(14), ctx.dp(8))
        if (onClick != null) {
            isFocusable = true
            val ripple = android.util.TypedValue()
            ctx.theme.resolveAttribute(android.R.attr.selectableItemBackground, ripple, true)
            setBackgroundResource(ripple.resourceId)
            setOnClickListener { onClick() }
        }
    }
    if (icon != null) {
        val graphic = ctx.symbol(icon).apply {
            setBackgroundResource(R.drawable.bg_circle_surface)
            setPadding(ctx.dp(9))
        }
        line.addView(graphic, LinearLayout.LayoutParams(ctx.dp(40), ctx.dp(40)).apply {
            marginEnd = ctx.dp(12)
        })
    }
    val labels = ctx.column()
    labels.addView(ctx.label(title, 15f, R.color.text_primary, icon != null))
    val detail = ctx.label(subtitle ?: "", 13f, R.color.text_secondary)
    detail.setPadding(0, ctx.dp(3), 0, 0)
    detail.visibility = if (subtitle == null) View.GONE else View.VISIBLE
    labels.addView(detail)
    line.addView(labels, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply {
        marginEnd = ctx.dp(8)
    })
    if (control != null) line.addView(control)
    else if (onClick != null) line.addView(ctx.symbol(R.drawable.ic_menu_next, R.color.text_hint),
        LinearLayout.LayoutParams(ctx.dp(19), ctx.dp(19)))
    addView(line, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    return detail
}

internal fun LinearLayout.toggle(
    @StringRes title: Int,
    checked: Boolean,
    @StringRes hint: Int? = null,
    onChange: (Boolean) -> Unit
): SwitchMaterial {
    val control = SwitchMaterial(context).apply {
        val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        val accent = context.getColor(R.color.navigation_active)
        thumbTintList = ColorStateList(states, intArrayOf(accent, context.getColor(R.color.text_secondary)))
        trackTintList = ColorStateList(states, intArrayOf(
            ColorUtils.setAlphaComponent(accent, 88), context.getColor(R.color.outline)
        ))
        isChecked = checked
        contentDescription = context.getString(title)
        isSaveEnabled = false
        setOnCheckedChangeListener { _, value -> onChange(value) }
    }
    row(context.getString(title), hint?.let { context.getString(it) }, control = control) {
        if (control.isEnabled) control.toggle()
    }
    return control
}

internal fun LinearLayout.options(
    labels: List<String>,
    selected: Int,
    choose: (Int) -> Unit
): RadioGroup {
    val group = RadioGroup(context)
    labels.forEachIndexed { index, value ->
        group.addView(MaterialRadioButton(context).apply {
            id = View.generateViewId()
            isSaveEnabled = false
            text = value
            textSize = 15f
            setTextColor(context.getColor(R.color.text_primary))
            setPadding(context.dp(10), context.dp(8), context.dp(8), context.dp(8))
            minHeight = context.dp(50)
            isChecked = index == selected
        }, RadioGroup.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    }
    group.setOnCheckedChangeListener { parent, id ->
        if (id != View.NO_ID) choose(parent.indexOfChild(parent.findViewById<View>(id)))
    }
    addView(group, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
        marginStart = context.dp(10)
        marginEnd = context.dp(10)
    })
    return group
}

internal fun LinearLayout.choice(
    @StringRes title: Int,
    values: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit
) {
    var current = selected
    lateinit var detail: TextView
    detail = row(context.getString(title), values[current]) {
        val sheet = BottomSheetDialog(context)
        val content = context.column()
        content.setPadding(context.dp(4), 0, context.dp(4), context.dp(18))
        content.options(values, current) {
            current = it
            detail.text = values[it]
            sheet.dismiss()
            onSelect(it)
        }
        sheet.showProfileContent(context.getString(title), content)
    }
}

internal fun LinearLayout.field(
    fieldId: Int,
    @StringRes label: Int,
    value: String = "",
    type: Int = InputType.TYPE_CLASS_TEXT,
    limit: Int = 100
): EditText {
    val box = LayoutInflater.from(context).inflate(R.layout.settings_input, this, false) as TextInputLayout
    box.hint = context.getString(label)
    val input = requireNotNull(box.editText)
    input.id = fieldId
    input.inputType = type
    if (type and InputType.TYPE_TEXT_FLAG_MULTI_LINE == 0) input.setSingleLine(true)
    input.filters = arrayOf(android.text.InputFilter.LengthFilter(limit))
    input.setText(value)
    if (type == (InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)) {
        box.endIconMode = TextInputLayout.END_ICON_PASSWORD_TOGGLE
        input.isSaveEnabled = false
        input.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
    }
    input.doAfterTextChanged { box.error = null }
    addView(box)
    return input
}

internal fun EditText.invalid(@StringRes message: Int) {
    requestFocus()
    (parent.parent as? TextInputLayout)?.error = context.getString(message)
}

internal fun LinearLayout.action(@StringRes label: Int, danger: Boolean = false, onClick: () -> Unit) =
    MaterialButton(context).also { button ->
        button.setText(label)
        button.isAllCaps = false
        if (danger) {
            button.backgroundTintList = ColorStateList.valueOf(context.getColor(R.color.block))
            button.setTextColor(context.getColor(R.color.error))
        }
        button.setOnClickListener { onClick() }
        addView(button, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
            setMargins(context.dp(12), context.dp(10), context.dp(12), context.dp(8))
        })
    }
