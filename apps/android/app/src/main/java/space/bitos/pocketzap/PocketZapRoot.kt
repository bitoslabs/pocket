package space.bitos.pocketzap

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import space.bitos.pocketzap.core.rustbridge.PocketZapRepository
import space.bitos.pocketzap.core.ui.LocalPzBottomBarOverlay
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
    val bottomBarVisible = showBottomBar && !useRail
    val bottomBarOverlayInset = if (bottomBarVisible) {
        (if (windowPosture.isCoverCompact) 56.dp else 64.dp) +
            (if (windowPosture.isCoverCompact) 6.dp else 8.dp)
    } else {
        0.dp
    }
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
    ) { padding ->
        CompositionLocalProvider(LocalPzBottomBarOverlay provides bottomBarOverlayInset) {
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
    }

    AnimatedVisibility(
        visible = bottomBarVisible,
        enter = PocketZapMotion.bottomBarEnter,
        exit = PocketZapMotion.bottomBarExit,
        modifier = Modifier.align(Alignment.BottomCenter),
    ) {
        PocketZapBottomBar(
            selectedRoute = selectedTab,
            onSelect = selectDestination,
            onAdd = triggerAdd,
            addLabel = addLabel,
            compactBar = windowPosture.isCoverCompact,
        )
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
                modifier = Modifier.fillMaxWidth(),
                onClick = { onSelect(destination.route) },
            )
        }
    }
}

/**
 * Phone bottom bar: a floating, fully-rounded surface capsule overlaid on top of
 * full-bleed content, with icon-only slots and a rounded active background behind
 * the selected icon. Scrollable screens reserve [LocalPzBottomBarOverlay] so
 * content can clear the capsule. Tablets and foldables in two-pane posture use
 * [PocketZapNavigationRail], which keeps the icon + label treatment.
 */
@Composable
private fun PocketZapBottomBar(
    selectedRoute: String?,
    onSelect: (String) -> Unit,
    onAdd: () -> Unit,
    addLabel: String,
    compactBar: Boolean = false,
) {
    val shape = RoundedCornerShape(percent = 50)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(
                start = if (compactBar) 8.dp else 14.dp,
                end = if (compactBar) 8.dp else 14.dp,
                bottom = if (compactBar) 6.dp else 8.dp,
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (compactBar) 56.dp else 64.dp)
                .background(PzColors.surface, shape)
                .border(1.dp, PzColors.borderSoft, shape)
                .padding(horizontal = if (compactBar) 4.dp else 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            destinations.take(2).forEach { destination ->
                BottomBarItem(
                    destination = destination,
                    selected = selectedRoute == destination.route,
                    showLabel = false,
                    modifier = Modifier.weight(1f),
                    onClick = { onSelect(destination.route) },
                )
            }

            BottomBarAddItem(
                label = addLabel,
                showLabel = false,
                compactBar = compactBar,
                modifier = Modifier.weight(1f),
                onClick = onAdd,
            )

            destinations.drop(2).forEach { destination ->
                BottomBarItem(
                    destination = destination,
                    selected = selectedRoute == destination.route,
                    showLabel = false,
                    modifier = Modifier.weight(1f),
                    onClick = { onSelect(destination.route) },
                )
            }
        }
    }
}

@Composable
private fun BottomBarAddItem(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showLabel: Boolean = true,
    compactBar: Boolean = false,
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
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
            .then(if (showLabel) Modifier.padding(horizontal = 4.dp, vertical = 2.dp) else Modifier.fillMaxHeight())
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
            )
            .padding(vertical = if (showLabel) 6.dp else 0.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = if (showLabel) Arrangement.spacedBy(2.dp) else Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(
                    width = if (compactBar) 40.dp else 44.dp,
                    height = if (compactBar) 32.dp else 34.dp,
                )
                .clip(CircleShape)
                .background(PzColors.accent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = label,
                tint = Color.White,
                modifier = Modifier.size(if (compactBar) 21.dp else 20.dp),
            )
        }
        if (showLabel) {
            Text(
                text = pzString("common.add"),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = PzColors.accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun BottomBarItem(
    destination: Destination,
    selected: Boolean,
    modifier: Modifier = Modifier,
    showLabel: Boolean = true,
    showActiveIndicator: Boolean = true,
    onClick: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val shape = RoundedCornerShape(16.dp)
    val pillColor by animateColorAsState(
        targetValue = if (selected && showActiveIndicator) PzColors.accent.copy(alpha = 0.14f) else Color.Transparent,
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
            selected -> if (showLabel) 1.03f else 1.05f
            else -> 1f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "bottomBarItemScale",
    )
    val localizedLabel = pzString(destination.label)

    Column(
        modifier = modifier
            .then(if (showLabel) Modifier.padding(horizontal = 4.dp, vertical = 2.dp) else Modifier.fillMaxHeight())
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = {
                    if (!selected) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onClick()
                },
            )
            .semantics { if (!showLabel) contentDescription = localizedLabel }
            .padding(vertical = if (showLabel) 6.dp else 0.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = if (showLabel) Arrangement.spacedBy(2.dp) else Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(
                    width = if (showLabel) 44.dp else 52.dp,
                    height = if (showLabel) 30.dp else 40.dp,
                )
                .then(
                    if (showActiveIndicator) {
                        Modifier
                            .clip(RoundedCornerShape(if (showLabel) 12.dp else 18.dp))
                            .background(pillColor)
                    } else {
                        Modifier
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = destination.icon,
                contentDescription = if (showLabel) localizedLabel else null,
                tint = tint,
                modifier = Modifier.size(if (showLabel) 20.dp else 24.dp),
            )
        }
        if (showLabel) {
            Text(
                text = localizedLabel,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = tint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

