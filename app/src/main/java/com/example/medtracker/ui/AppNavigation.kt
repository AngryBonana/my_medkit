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
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.*
import com.example.medtracker.data.AuthViewModel
import com.example.medtracker.data.MedicineViewModel
import com.example.medtracker.data.SettingsViewModel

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
    val lightTheme by settings.lightTheme.collectAsState()
    val realism by settings.realism.collectAsState()
    val email by auth.email.collectAsState()
    val cart by meds.cart.collectAsState()
    val cartCount = cart.sumOf { it.quantity }

    val backStack by nav.currentBackStackEntryAsState()
    val current = backStack?.destination?.route
    val showBottomBar = current == Route.PHARMACY || current == Route.CART || current == Route.SETTINGS

    Scaffold(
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
            startDestination = if (auth.isLoggedIn) Route.PHARMACY else Route.LOGIN,
            modifier = Modifier.padding(padding),
        ) {
            composable(Route.LOGIN) {
                AuthScreen(false,
                    onSubmit = { auth.login(it); nav.navigate(Route.PHARMACY) { popUpTo(Route.LOGIN) { inclusive = true } } },
                    onSwitchMode = { nav.navigate(Route.REGISTER) })
            }
            composable(Route.REGISTER) {
                AuthScreen(true,
                    onSubmit = { auth.register(it); nav.navigate(Route.PHARMACY) { popUpTo(Route.LOGIN) { inclusive = true } } },
                    onSwitchMode = { nav.popBackStack() })
            }
            composable(Route.PHARMACY) {
                MedicineListScreen(meds, onAddClick = { nav.navigate(Route.ADD) })
            }
            composable(Route.CART) { CartScreen(meds) }
            composable(Route.ADD) {
                AddMedicineScreen(
                    onSave = { n, p, m, e -> meds.add(n, p, m, e); nav.popBackStack() },
                    onBack = { nav.popBackStack() },
                )
            }
            composable(Route.SETTINGS) {
                SettingsScreen(
                    email, lightTheme, settings::setLightTheme, realism, settings::setRealism,
                    onLogout = {
                        auth.logout()
                        nav.navigate(Route.LOGIN) { popUpTo(0) { inclusive = true } }
                    },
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
