package space.bitos.pocketzap

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.FabPosition
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import space.bitos.pocketzap.core.ui.PzColors
import space.bitos.pocketzap.feature.budgets.BudgetsScreen
import space.bitos.pocketzap.feature.dashboard.DashboardScreen
import space.bitos.pocketzap.feature.journal.JournalScreen
import space.bitos.pocketzap.feature.settings.SettingsScreen
import space.bitos.pocketzap.feature.transactions.TransactionsScreen

private data class Destination(
    val route: String,
    val label: String,
    val icon: ImageVector,
)

private val destinations = listOf(
    Destination("dashboard", "Dashboard", Icons.Filled.Dashboard),
    Destination("ledger", "Ledger", Icons.Filled.AccountBalanceWallet),
    Destination("journal", "Journal", Icons.Filled.Book),
    Destination("budgets", "Budgets", Icons.Filled.Savings),
    Destination("settings", "Settings", Icons.Filled.Settings),
)

@Composable
fun PocketZapRoot(onLoggedOut: () -> Unit = {}) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    Scaffold(
        containerColor = PzColors.bg,
        floatingActionButtonPosition = FabPosition.Center,
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    navController.navigate("ledger") {
                        popUpTo(navController.graph.findStartDestination().id) {
                            saveState = true
                        }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                containerColor = PzColors.accent,
                contentColor = Color.White,
                shape = RoundedCornerShape(18.dp),
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Add transaction")
            }
        },
        bottomBar = {
            NavigationBar(
                containerColor = PzColors.surface,
                contentColor = PzColors.text,
                tonalElevation = 0.dp,
            ) {
                destinations.forEach { destination ->
                    NavigationBarItem(
                        selected = currentRoute == destination.route,
                        onClick = {
                            navController.navigate(destination.route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(destination.icon, contentDescription = destination.label) },
                        label = { Text(destination.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = PzColors.accent,
                            selectedTextColor = PzColors.accent,
                            indicatorColor = PzColors.accent.copy(alpha = 0.16f),
                            unselectedIconColor = PzColors.muted,
                            unselectedTextColor = PzColors.muted,
                        ),
                    )
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = "dashboard",
            modifier = Modifier.padding(padding),
        ) {
            composable("dashboard") {
                DashboardScreen(
                    onNavigate = { route ->
                        navController.navigate(route) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                )
            }
            composable("ledger") { TransactionsScreen() }
            composable("journal") { JournalScreen() }
            composable("budgets") { BudgetsScreen() }
            composable("settings") { SettingsScreen(onLoggedOut = onLoggedOut) }
        }
    }
}
