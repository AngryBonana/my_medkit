package com.example.medtracker.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.medtracker.data.isValidEmail

@Composable
fun AuthScreen(
    isRegister: Boolean,
    onSubmit: (email: String) -> Unit,
    onSwitchMode: () -> Unit,
) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var submitted by remember { mutableStateOf(false) }

    val emailError = submitted && !isValidEmail(email)
    val passError = submitted && password.length < 6
    val confirmError = submitted && isRegister && confirm != password

    Column(
        Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(if (isRegister) "Регистрация" else "Вход", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(24.dp))

        OutlinedTextField(
            value = email, onValueChange = { email = it },
            label = { Text("Email") }, singleLine = true, isError = emailError,
            supportingText = { if (emailError) Text("Введите корректный email") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            colors = fieldColors(), modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = password, onValueChange = { password = it },
            label = { Text("Пароль") }, singleLine = true, isError = passError,
            supportingText = { if (passError) Text("Минимум 6 символов") },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            colors = fieldColors(), modifier = Modifier.fillMaxWidth(),
        )
        if (isRegister) {
            OutlinedTextField(
                value = confirm, onValueChange = { confirm = it },
                label = { Text("Повторите пароль") }, singleLine = true, isError = confirmError,
                supportingText = { if (confirmError) Text("Пароли не совпадают") },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                colors = fieldColors(), modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = {
                submitted = true
                if (isValidEmail(email) && password.length >= 6 && (!isRegister || confirm == password)) {
                    onSubmit(email)
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (isRegister) "Зарегистрироваться" else "Войти") }

        AppTextButton(onClick = onSwitchMode) {
            Text(if (isRegister) "Уже есть аккаунт? Войти" else "Нет аккаунта? Зарегистрироваться")
        }
    }
}
