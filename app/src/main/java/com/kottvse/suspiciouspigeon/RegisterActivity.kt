package com.kottvse.suspiciouspigeon

import android.content.Intent
import android.os.Bundle
import android.app.DatePickerDialog
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Spinner
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.kottvse.suspiciouspigeon.ui.applySystemAndImeInsets
import com.kottvse.suspiciouspigeon.wall.WallActivity

class RegisterActivity : AppCompatActivity() {
    private lateinit var title: TextView
    private lateinit var accountStep: View
    private lateinit var verifyStep: View
    private lateinit var profileStep: View
    private lateinit var securityStep: View
    private lateinit var nextButton: Button
    private lateinit var countrySpinner: Spinner
    private lateinit var phoneCodeSpinner: Spinner

    // Страны и телефонные коды поддерживаются одной таблицей.
    private val countries = listOf(
        Country("Россия", "+7"), Country("Казахстан", "+7"), Country("Беларусь", "+375"),
        Country("Украина", "+380"), Country("Армения", "+374"), Country("Азербайджан", "+994"),
        Country("Грузия", "+995"), Country("Узбекистан", "+998"), Country("Кыргызстан", "+996"),
        Country("Таджикистан", "+992"), Country("Туркменистан", "+993"), Country("Молдова", "+373"),
        Country("Германия", "+49"), Country("Франция", "+33"), Country("Италия", "+39"),
        Country("Испания", "+34"), Country("Польша", "+48"), Country("Великобритания", "+44"),
        Country("США", "+1"), Country("Канада", "+1"), Country("Турция", "+90"),
        Country("Китай", "+86"), Country("Индия", "+91"), Country("Япония", "+81"),
        Country("Другая страна", "+")
    )

    private data class Country(val name: String, val callingCode: String)

    private var currentStep = Step.ACCOUNT

    private enum class Step { ACCOUNT, VERIFY_EMAIL, PROFILE, SECURITY }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_register)
        findViewById<android.view.View>(R.id.main).applySystemAndImeInsets()

        title = findViewById(R.id.appNameLogin)
        accountStep = findViewById(R.id.registrationAccountStep)
        verifyStep = findViewById(R.id.registrationVerifyStep)
        profileStep = findViewById(R.id.registrationProfileStep)
        securityStep = findViewById(R.id.registrationSecurityStep)
        nextButton = findViewById(R.id.regButtonBack)
        countrySpinner = findViewById(R.id.textInputCountry)
        phoneCodeSpinner = findViewById(R.id.phoneCountryCode)
        setupCountryPickers()
        setupBirthDatePicker()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when (currentStep) {
                    Step.ACCOUNT -> finish()
                    Step.VERIFY_EMAIL -> showStep(Step.ACCOUNT)
                    Step.PROFILE -> showStep(Step.VERIFY_EMAIL)
                    Step.SECURITY -> showStep(Step.PROFILE)
                }
            }
        })
        nextButton.setOnClickListener { advance() }
        findViewById<Button>(R.id.resendVerificationCode).setOnClickListener {
            toast("Тестовый код для прототипа: 123456")
        }
        showStep(Step.ACCOUNT)
    }

    private fun advance() {
        when (currentStep) {
            Step.ACCOUNT -> {
                val firstName = findViewById<EditText>(R.id.textInputName).text.toString().trim()
                val lastName = findViewById<EditText>(R.id.textInputFamilia).text.toString().trim()
                val email = findViewById<EditText>(R.id.textInputGmail).text.toString().trim()
                val password = findViewById<EditText>(R.id.textInputPassword).text.toString()
                val repeatedPassword = findViewById<EditText>(R.id.textInputPassword2).text.toString()
                val accepted = findViewById<CheckBox>(R.id.acceptPrivacy).isChecked

                when {
                    firstName.isBlank() || lastName.isBlank() -> toast("Введите имя и фамилию")
                    !android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches() -> toast("Введите корректный адрес почты")
                    password.length < 6 -> toast("Пароль должен содержать не менее 6 символов")
                    password != repeatedPassword -> toast("Пароли не совпадают")
                    !accepted -> toast("Подтвердите согласие с условиями")
                    else -> showStep(Step.VERIFY_EMAIL)
                }
            }
            Step.VERIFY_EMAIL -> {
                val code = findViewById<EditText>(R.id.textInputVerificationCode).text.toString().trim()
                if (code != "123456") {
                    toast("Для прототипа используйте код 123456")
                } else {
                    showStep(Step.PROFILE)
                }
            }
            Step.PROFILE -> {
                val birthDate = findViewById<EditText>(R.id.textInputBirthDate).text.toString().trim()
                if (birthDate.isBlank()) {
                    toast("Укажите дату рождения")
                } else {
                    showStep(Step.SECURITY)
                }
            }
            Step.SECURITY -> {
                startActivity(Intent(this, WallActivity::class.java))
                finish()
            }
        }
    }

    // Список стран задаёт начальное значение и варианты телефонного кода.
    private fun setupCountryPickers() {
        val countryAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, countries.map { it.name })
        countryAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        countrySpinner.adapter = countryAdapter

        val codes = countries.map { it.callingCode }.distinct()
        val codeAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, codes)
        codeAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        phoneCodeSpinner.adapter = codeAdapter

        countrySpinner.setSelection(countries.indexOfFirst { it.name == "Россия" })
        countrySpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                val callingCode = countries[position].callingCode
                phoneCodeSpinner.setSelection(codes.indexOf(callingCode).coerceAtLeast(0))
            }

            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }
    }

    // ������������ �������� ���� ��������� ��������� ��������� Android.
    private fun setupBirthDatePicker() {
        val birthDateInput = findViewById<EditText>(R.id.textInputBirthDate)
        birthDateInput.setOnClickListener {
            val today = Calendar.getInstance()
            DatePickerDialog(
                this,
                { _, year, month, day ->
                    val date = Calendar.getInstance().apply { set(year, month, day) }
                    birthDateInput.setText(
                        SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(date.time)
                    )
                },
                today.get(Calendar.YEAR),
                today.get(Calendar.MONTH),
                today.get(Calendar.DAY_OF_MONTH)
            ).apply {
                datePicker.maxDate = today.timeInMillis
            }.show()
        }
    }

    private fun showStep(step: Step) {
        currentStep = step
        accountStep.visibility = if (step == Step.ACCOUNT) View.VISIBLE else View.GONE
        verifyStep.visibility = if (step == Step.VERIFY_EMAIL) View.VISIBLE else View.GONE
        profileStep.visibility = if (step == Step.PROFILE) View.VISIBLE else View.GONE
        securityStep.visibility = if (step == Step.SECURITY) View.VISIBLE else View.GONE

        title.text = when (step) {
            Step.ACCOUNT -> "Создать аккаунт"
            Step.VERIFY_EMAIL -> "Подтверждение почты"
            Step.PROFILE -> "Данные профиля"
            Step.SECURITY -> "Защита аккаунта"
        }
        findViewById<TextView>(R.id.registrationStepLabel).text =
            "Шаг ${step.ordinal + 1} из ${Step.entries.size}"
        findViewById<TextView>(R.id.registrationSubtitle).text = when (step) {
            Step.ACCOUNT -> "Заполните основные данные. Это займёт меньше минуты."
            Step.VERIFY_EMAIL -> "Подтвердите почту, чтобы защитить аккаунт."
            Step.PROFILE -> "Расскажите немного о себе — это можно изменить позже."
            Step.SECURITY -> "Последний шаг. Дополнительную защиту можно настроить позже."
        }
        nextButton.text = when (step) {
            Step.ACCOUNT -> "Зарегистрироваться"
            Step.VERIFY_EMAIL -> "Подтвердить почту"
            Step.PROFILE -> "Продолжить"
            Step.SECURITY -> "Войти в мессенджер"
        }
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }
}
