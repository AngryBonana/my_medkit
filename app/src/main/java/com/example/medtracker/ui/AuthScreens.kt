package com.example.medtracker.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.medtracker.data.isValidEmail
import com.example.medtracker.R

@Composable
fun AuthScreen(
    isRegister: Boolean,
    busy: Boolean,
    error: String?,
    onSubmit: (email: String, password: String) -> Unit,
    onSwitchMode: () -> Unit,
) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var submitted by remember { mutableStateOf(false) }

    val validEmail = isValidEmail(email.trim())
    val validPassword = password.toByteArray(Charsets.UTF_8).size in 8..72
    val emailError = submitted && !validEmail
    val passError = submitted && !validPassword
    val confirmError = submitted && isRegister && confirm != password
    BackHandler(enabled = busy) {}

    Column(
        Modifier.fillMaxSize().systemBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(if (isRegister) "Регистрация" else "Вход", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(24.dp))

        OutlinedTextField(
            value = email, onValueChange = { email = it },
            label = { Text("Email") }, singleLine = true, isError = emailError,
            supportingText = { if (emailError) Text("Введите корректный email") },
            enabled = !busy,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            colors = fieldColors(), modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = password, onValueChange = { password = it },
            label = { Text("Пароль") }, singleLine = true, isError = passError,
            supportingText = { if (passError) Text(stringResource(R.string.account_password_length)) },
            enabled = !busy,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            colors = fieldColors(), modifier = Modifier.fillMaxWidth(),
        )
        if (isRegister) {
            OutlinedTextField(
                value = confirm, onValueChange = { confirm = it },
                label = { Text("Повторите пароль") }, singleLine = true, isError = confirmError,
                supportingText = { if (confirmError) Text("Пароли не совпадают") },
                enabled = !busy,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                colors = fieldColors(), modifier = Modifier.fillMaxWidth(),
            )
        }
        Text(stringResource(R.string.account_guest_import), style = MaterialTheme.typography.bodySmall)
        if (error != null) Text(error, color = MaterialTheme.colorScheme.error)
        Spacer(Modifier.height(16.dp))
        Button(
            enabled = !busy,
            onClick = {
                submitted = true
                if (validEmail && validPassword && (!isRegister || confirm == password)) {
                    onSubmit(email, password)
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (busy) stringResource(R.string.account_connecting) else if (isRegister) "Зарегистрироваться" else "Войти")
        }
        if (!busy) {
            AppTextButton(onClick = onSwitchMode) {
                Text(if (isRegister) "Уже есть аккаунт? Войти" else "Нет аккаунта? Зарегистрироваться")
            }
        }
    }
}
