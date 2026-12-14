package com.example.medtracker.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.medtracker.R
import com.example.medtracker.data.AccountState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    account: AccountState,
    accountBusy: Boolean,
    lightTheme: Boolean,
    onLightThemeChange: (Boolean) -> Unit,
    realism: Boolean,
    onRealismChange: (Boolean) -> Unit,
    onLogin: () -> Unit,
    onLogout: () -> Unit,
) {
    var notifications by remember { mutableStateOf(true) } // TODO: сохранять в DataStore
    Scaffold(
        topBar = { TopAppBar(title = { Text("Настройки") }, colors = appTopBarColors()) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        Column(Modifier.padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("Аккаунт", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
            Text(account.email ?: stringResource(R.string.account_local_mode), style = MaterialTheme.typography.bodyLarge)
            if (account.needsSignIn) Text(stringResource(R.string.account_expired))
            if (!accountBusy && (account.email == null || account.needsSignIn)) {
                AppOutlinedButton(onClick = onLogin, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.account_sign_in))
                }
            }
            HorizontalDivider(color = CardColor)

            SettingSwitch("Уведомления о сроке годности", notifications) { notifications = it }
            SettingSwitch("Светлая тема", lightTheme, onLightThemeChange)
            SettingSwitch("Включить реализм", realism, onRealismChange)

            HorizontalDivider(color = CardColor)
            Text("Версия приложения 0.1", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            Spacer(Modifier.weight(1f))
            if (!accountBusy && account.email != null) {
                AppOutlinedButton(onClick = onLogout, modifier = Modifier.fillMaxWidth()) { Text("Выйти") }
            }
        }
    }
}

@Composable
private fun SettingSwitch(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
