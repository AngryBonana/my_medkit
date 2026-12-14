package com.example.medtracker.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.*
import com.example.medtracker.data.AuthViewModel
import com.example.medtracker.data.MedicineViewModel
import com.example.medtracker.data.SettingsViewModel
import com.example.medtracker.R
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

private object Route {
    const val LOGIN = "login"
    const val REGISTER = "register"
    const val PHARMACY = "pharmacy"
    const val CART = "cart"
    const val ADD = "add"
    const val SETTINGS = "settings"
}

@Composable
fun AppRoot() {
    val nav = rememberNavController()
    val auth: AuthViewModel = viewModel()
    val meds: MedicineViewModel = viewModel()
    val settings: SettingsViewModel = viewModel()
    val lightTheme by settings.lightTheme.collectAsStateWithLifecycle()
    val realism by settings.realism.collectAsStateWithLifecycle()
    val account by auth.account.collectAsStateWithLifecycle()
    val authBusy by auth.busy.collectAsStateWithLifecycle()
    val authError by auth.error.collectAsStateWithLifecycle()
    val saving by meds.saving.collectAsStateWithLifecycle()
    val cart by meds.cart.collectAsStateWithLifecycle()
    val cartCount = cart.sumOf { it.quantity }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val logoutError = stringResource(R.string.account_logout_error)
    LaunchedEffect(meds) { meds.messages.collect { snackbar.showSnackbar(it) } }

    val backStack by nav.currentBackStackEntryAsState()
    val current = backStack?.destination?.route
    val showBottomBar = current == Route.PHARMACY || current == Route.CART || current == Route.SETTINGS

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(containerColor = BarColor) {
                    NavigationBarItem(
                        colors = navItemColors(),
                        selected = current == Route.PHARMACY,
                        onClick = { nav.navigateTab(Route.PHARMACY) },
                        icon = { Icon(Icons.Filled.Home, null) }, label = { Text("Моя аптечка") },
                    )
                    NavigationBarItem(
                        colors = navItemColors(),
                        selected = current == Route.CART,
                        onClick = { nav.navigateTab(Route.CART) },
                        icon = {
                            BadgedBox(badge = { if (cartCount > 0) Badge { Text(cartCount.toString()) } }) {
                                Icon(Icons.Filled.ShoppingCart, null)
                            }
                        },
                        label = { Text("Корзина") },
                    )
                    NavigationBarItem(
                        colors = navItemColors(),
                        selected = current == Route.SETTINGS,
                        onClick = { nav.navigateTab(Route.SETTINGS) },
                        icon = { Icon(Icons.Filled.Settings, null) }, label = { Text("Настройки") },
                    )
                }
            }
        },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        NavHost(
            nav,
            startDestination = Route.PHARMACY,
            modifier = Modifier.padding(padding),
        ) {
            for (route in listOf(Route.LOGIN, Route.REGISTER)) {
                composable(route) {
                    val register = route == Route.REGISTER
                    AuthScreen(
                        isRegister = register,
                        busy = authBusy,
                        error = authError,
                        onSubmit = { email, password ->
                            auth.submit(email, password, register) {
                                val destination = nav.currentDestination?.route
                                if (destination == Route.LOGIN || destination == Route.REGISTER) {
                                    nav.popBackStack(Route.SETTINGS, inclusive = false)
                                }
                            }
                        },
                        onSwitchMode = {
                            auth.dismissError()
                            if (register) nav.popBackStack() else nav.navigate(Route.REGISTER)
                        },
                    )
                }
            }
            composable(Route.PHARMACY) {
                MedicineListScreen(meds, onAddClick = { nav.navigate(Route.ADD) })
            }
            composable(Route.CART) { CartScreen(meds) }
            composable(Route.ADD) {
                AddMedicineScreen(
                    saving = saving,
                    onSave = { n, p, m, e ->
                        meds.add(n, p, m, e) {
                            if (nav.currentDestination?.route == Route.ADD) nav.popBackStack()
                        }
                    },
                    onBack = { nav.popBackStack() },
                )
            }
            composable(Route.SETTINGS) {
                SettingsScreen(
                    account = account,
                    accountBusy = authBusy,
                    lightTheme = lightTheme,
                    onLightThemeChange = settings::setLightTheme,
                    realism = realism,
                    onRealismChange = settings::setRealism,
                    onLogin = {
                        auth.dismissError()
                        nav.navigate(Route.LOGIN)
                    },
                    onLogout = { auth.logout { scope.launch { snackbar.showSnackbar(logoutError) } } },
                )
            }
        }
    }
}

private fun NavController.navigateTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
