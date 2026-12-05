package space.bitos.pocketzap

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import space.bitos.pocketzap.core.rustbridge.PocketZapRepository
import space.bitos.pocketzap.core.ui.LocalPzLocalization
import space.bitos.pocketzap.core.ui.LocalPzWindowPosture
import space.bitos.pocketzap.core.ui.PzColors
import space.bitos.pocketzap.core.ui.PzLanguage
import space.bitos.pocketzap.core.ui.pzString
import space.bitos.pocketzap.feature.assistant.AssistantScreen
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
    Destination("dashboard", "nav.home", Icons.Filled.Dashboard),
    Destination("ledger", "nav.ledger", Icons.Filled.AccountBalanceWallet),
    Destination("budgets", "nav.goals", Icons.Filled.Savings),
    Destination("journal", "nav.journal", Icons.AutoMirrored.Filled.MenuBook),
)

@Composable
fun PocketZapRoot(onLoggedOut: () -> Unit = {}) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    var quickAdd by remember { mutableStateOf(false) }
    var ledgerQuickAdd by remember { mutableStateOf(false) }
    var quickAddType by remember { mutableStateOf<String?>(null) }
    var budgetQuickAdd by remember { mutableStateOf(false) }
    var journalQuickAdd by remember { mutableStateOf(false) }
    var journalInitialMood by remember { mutableStateOf("") }
    var journalEditorOpen by remember { mutableStateOf(false) }
    var settingsInitialPage by remember { mutableStateOf<String?>(null) }
    var selectedTab by rememberSaveable { mutableStateOf("dashboard") }
    val context = LocalContext.current
    val localization = LocalPzLocalization.current
    val repository = remember { PocketZapRepository() }
    var showOnboarding by remember { mutableStateOf(false) }
    var onboardingOwner by remember { mutableStateOf("guest") }

    LaunchedEffect(Unit) {
        if (!repository.isCoreAvailable) return@LaunchedEffect
        runCatching {
            val prefs = repository.getPreferences()
            if (prefs.updatedAt > 0L) {
                PzLanguage.fromCode(prefs.appLang)?.let { localization.setLanguage(it) }
                prefs.hideBalances?.let { hidden ->
                    context.getSharedPreferences("pocketzap.ui", android.content.Context.MODE_PRIVATE)
                        .edit()
                        .putBoolean("hide_balances", hidden)
                        .apply()
                }
            }
            val owner = repository.authInfo().npub.orEmpty().ifBlank { "guest" }
            onboardingOwner = owner
            if (!OnboardingPrefs.isCompleted(context, owner)) {
                val existing = repository.accounts()
                if (existing.isEmpty()) {
                    showOnboarding = true
                } else {
                    OnboardingPrefs.markCompleted(context, owner)
                }
            }
        }
    }
    val openAssistant: () -> Unit = {
        navController.navigate("assistant") { launchSingleTop = true }
    }
    val openProfile: () -> Unit = {
        settingsInitialPage = null
        navController.navigate("settings") { launchSingleTop = true }
    }
    val openAccounts: () -> Unit = {
        settingsInitialPage = "accounts"
        navController.navigate("settings") { launchSingleTop = true }
    }

    LaunchedEffect(currentRoute) {
        if (currentRoute != null && destinations.any { it.route == currentRoute }) {
            selectedTab = currentRoute
        }
    }

    val windowPosture = LocalPzWindowPosture.current
    val showBottomBar = currentRoute != "assistant" && currentRoute != "settings" && !journalEditorOpen && !showOnboarding
    val useRail = windowPosture.isTwoPane && showBottomBar
    val triggerAdd: () -> Unit = {
        val target = when (selectedTab) {
            "budgets" -> "budgets"
            "journal" -> "journal"
            else -> "ledger"
        }
        when (target) {
            "budgets" -> budgetQuickAdd = true
            "journal" -> {
                journalInitialMood = ""
                journalQuickAdd = true
            }
            else -> ledgerQuickAdd = true
        }
        selectedTab = target
        navController.navigate(target) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }
    val selectDestination: (String) -> Unit = { route ->
        selectedTab = route
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }
    val addLabel = when (selectedTab) {
        "budgets" -> "Add budget"
        "journal" -> "Add journal entry"
        else -> "Add transaction"
    }

    Box(modifier = Modifier.fillMaxSize()) {
    Row(modifier = Modifier.fillMaxSize()) {
        if (useRail) {
            PocketZapNavigationRail(
                selectedRoute = selectedTab,
                onSelect = selectDestination,
                onAdd = triggerAdd,
                addLabel = addLabel,
            )
        }
    Scaffold(
        modifier = Modifier.weight(1f),
        containerColor = PzColors.bg,
        bottomBar = {
            AnimatedVisibility(
                visible = showBottomBar && !useRail,
                enter = PocketZapMotion.bottomBarEnter,
                exit = PocketZapMotion.bottomBarExit,
            ) {
                PocketZapBottomBar(
                    selectedRoute = selectedTab,
                    onSelect = selectDestination,
                    onAdd = triggerAdd,
                    addLabel = addLabel,
                    compactBar = windowPosture.isCoverCompact,
                )
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = "dashboard",
            enterTransition = PocketZapMotion::enterTransition,
            exitTransition = PocketZapMotion::exitTransition,
            popEnterTransition = PocketZapMotion::popEnterTransition,
            popExitTransition = PocketZapMotion::popExitTransition,
            modifier = Modifier
                .padding(padding)
                .consumeWindowInsets(padding),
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
                    onNewTransaction = { type ->
                        quickAddType = type
                        quickAdd = true
                        selectedTab = "ledger"
                        navController.navigate("ledger") {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onNewJournal = { mood ->
                        journalInitialMood = mood
                        journalQuickAdd = true
                        selectedTab = "journal"
                        navController.navigate("journal") {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onOpenAssistant = openAssistant,
                )
            }
            composable("ledger") {
                TransactionsScreen(
                    openCreate = quickAdd,
                    initialCreateType = quickAddType,
                    openQuickAdd = ledgerQuickAdd,
                    onConsumed = {
                        quickAdd = false
                        quickAddType = null
                    },
                    onQuickAddConsumed = { ledgerQuickAdd = false },
                    onNewJournal = {
                        journalInitialMood = ""
                        journalQuickAdd = true
                        selectedTab = "journal"
                        navController.navigate("journal") {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onManageAccounts = openAccounts,
                    onOpenAssistant = openAssistant,
                    onOpenProfile = openProfile,
                )
            }
            composable("journal") {
                JournalScreen(
                    openCreate = journalQuickAdd,
                    initialMood = journalInitialMood,
                    onConsumed = {
                        journalQuickAdd = false
                        journalInitialMood = ""
                    },
                    onOpenAssistant = openAssistant,
                    onOpenProfile = openProfile,
                    onEditorOpenChanged = { journalEditorOpen = it },
                )
            }
            composable("budgets") {
                BudgetsScreen(
                    openCreate = budgetQuickAdd,
                    onConsumed = { budgetQuickAdd = false },
                    onOpenAssistant = openAssistant,
                    onOpenProfile = openProfile,
                )
            }
            composable("assistant") {
                AssistantScreen(onBack = { navController.popBackStack() })
            }
            composable("settings") {
                SettingsScreen(
                    onLoggedOut = onLoggedOut,
                    onOpenAssistant = openAssistant,
                    onBack = { navController.popBackStack() },
                    initialPage = settingsInitialPage,
                    onInitialPageConsumed = { settingsInitialPage = null },
                )
            }
        }
    }
    }

    AnimatedVisibility(
        visible = showOnboarding,
        enter = fadeIn(tween(220)),
        exit = fadeOut(tween(180)),
    ) {
        LedgerOnboardingOverlay(
            owner = onboardingOwner,
            repository = repository,
            onCompleted = { showOnboarding = false },
            onSkipped = { showOnboarding = false },
        )
    }
    }
}


@Composable
private fun PocketZapNavigationRail(
    selectedRoute: String?,
    onSelect: (String) -> Unit,
    onAdd: () -> Unit,
    addLabel: String,
) {
    Column(
        modifier = Modifier
            .width(80.dp)
            .fillMaxHeight()
            .background(PzColors.surface)
            .border(1.dp, PzColors.borderSoft)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(vertical = 12.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        BottomBarAddItem(
            label = addLabel,
            onClick = onAdd,
            compactBar = false,
            modifier = Modifier.fillMaxWidth(),
        )
        destinations.forEach { destination ->
            BottomBarItem(
                destination = destination,
                selected = selectedRoute == destination.route,
                compactBar = false,
                modifier = Modifier.fillMaxWidth(),
                onClick = { onSelect(destination.route) },
            )
        }
    }
}

@Composable
private fun PocketZapBottomBar(
    selectedRoute: String?,
    onSelect: (String) -> Unit,
    onAdd: () -> Unit,
    addLabel: String,
    compactBar: Boolean = false,
) {
    val shape = RoundedCornerShape(topStart = if (compactBar) 16.dp else 24.dp, topEnd = if (compactBar) 16.dp else 24.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(PzColors.surface, shape)
            .border(1.dp, PzColors.borderSoft, shape)
            .navigationBarsPadding()
            .padding(top = if (compactBar) 4.dp else 8.dp, bottom = if (compactBar) 4.dp else 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        destinations.take(2).forEach { destination ->
            BottomBarItem(
                destination = destination,
                selected = selectedRoute == destination.route,
                compactBar = compactBar,
                modifier = Modifier.weight(1f),
                onClick = { onSelect(destination.route) },
            )
        }

        BottomBarAddItem(
            label = addLabel,
            compactBar = compactBar,
            modifier = Modifier.weight(1f),
            onClick = onAdd,
        )

        destinations.drop(2).forEach { destination ->
            BottomBarItem(
                destination = destination,
                selected = selectedRoute == destination.route,
                compactBar = compactBar,
                modifier = Modifier.weight(1f),
                onClick = { onSelect(destination.route) },
            )
        }
    }
}

@Composable
private fun BottomBarAddItem(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    compactBar: Boolean = false,
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val fill by animateColorAsState(
        targetValue = if (pressed) PzColors.surface2 else Color.Transparent,
        label = "bottomBarAddPressFill",
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.93f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "bottomBarAddScale",
    )
    val shape = RoundedCornerShape(16.dp)

    Column(
        modifier = modifier
            .padding(horizontal = 4.dp, vertical = 2.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(fill)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
            )
            .padding(vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Box(
            modifier = Modifier
                .size(width = 44.dp, height = 30.dp)
                .clip(CircleShape)
                .background(PzColors.accent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = label,
                tint = Color.White,
                modifier = Modifier.size(20.dp),
            )
        }
        if (!compactBar) {
            Text(
                text = pzString("common.add"),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = PzColors.accent,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun BottomBarItem(
    destination: Destination,
    selected: Boolean,
    modifier: Modifier = Modifier,
    compactBar: Boolean = false,
    onClick: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val shape = RoundedCornerShape(16.dp)
    val fill by animateColorAsState(
        targetValue = if (!selected && pressed) PzColors.surface2 else Color.Transparent,
        label = "bottomBarItemPressFill",
    )
    val pillColor by animateColorAsState(
        targetValue = if (selected) PzColors.accent.copy(alpha = 0.14f) else Color.Transparent,
        animationSpec = tween(220, easing = PocketZapMotion.EmphasizedDecelerate),
        label = "bottomBarPillColor",
    )
    val tint by animateColorAsState(
        targetValue = if (selected) PzColors.accent else PzColors.text2,
        animationSpec = tween(200),
        label = "bottomBarTint",
    )
    val scale by animateFloatAsState(
        targetValue = when {
            pressed -> 0.94f
            selected -> 1.03f
            else -> 1f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "bottomBarItemScale",
    )

    Column(
        modifier = modifier
            .padding(horizontal = 4.dp, vertical = 2.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(fill)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = {
                    if (!selected) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onClick()
                },
            )
            .padding(vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        val localizedLabel = pzString(destination.label)
        Box(
            modifier = Modifier
                .size(width = 44.dp, height = 30.dp)
                .clip(CircleShape)
                .background(pillColor),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = destination.icon,
                contentDescription = localizedLabel,
                tint = tint,
                modifier = Modifier.size(20.dp),
            )
        }
        if (!compactBar) {
            Text(
                text = localizedLabel,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = tint,
                maxLines = 1,
            )
        }
    }
}

