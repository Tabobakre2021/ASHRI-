package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.AssignmentReturn
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.entity.AppPermission
import com.example.data.repository.ExportPrintUtils
import com.example.ui.components.AshriOfficialLogoBadge
import com.example.ui.components.EmptyGlassState
import com.example.ui.components.GlassBadge
import com.example.ui.components.LiquidGlassBackground
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.ToastOverlayBanner
import com.example.ui.i18n.AppStrings
import com.example.ui.i18n.stringsFor
import com.example.ui.screens.CashRegisterScreen
import com.example.ui.screens.CategoriesScreen
import com.example.ui.screens.CustomersScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.ExpensesScreen
import com.example.ui.screens.InventoryScreen
import com.example.ui.screens.PosScreen
import com.example.ui.screens.ProductsScreen
import com.example.ui.screens.PurchasesScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.ReturnsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SuppliersScreen
import com.example.ui.screens.UsersScreen
import com.example.ui.theme.AshriBoutiqueTheme
import com.example.ui.theme.AshriBurgundy
import com.example.ui.theme.AshriChampagneGold
import com.example.ui.theme.LocalAshriGlass
import com.example.ui.viewmodel.AppDestination
import com.example.ui.viewmodel.AshriViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: AshriViewModel = viewModel()
            AshriBoutiqueApp(viewModel = vm)
        }
    }
}

private data class NavEntry(
    val dest: AppDestination,
    val label: String,
    val icon: ImageVector,
    val permission: AppPermission? = null
)

@Composable
fun AshriBoutiqueApp(viewModel: AshriViewModel) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val currentDest by viewModel.currentDestination.collectAsStateWithLifecycle()
    val activeUser by viewModel.activeUser.collectAsStateWithLifecycle()
    val notifications by viewModel.notifications.collectAsStateWithLifecycle()
    val toast by viewModel.toast.collectAsStateWithLifecycle()
    val globalQuery by viewModel.globalSearchQuery.collectAsStateWithLifecycle()

    val strings = remember(settings.language) { stringsFor(settings.language) }
    val layoutDir = if (strings.isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr

    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            nowMs = System.currentTimeMillis()
        }
    }

    val navEntries = remember(strings) {
        listOf(
            NavEntry(AppDestination.DASHBOARD, strings.navDashboard, Icons.Default.Dashboard),
            NavEntry(AppDestination.POS, strings.navPos, Icons.Default.PointOfSale, AppPermission.SALES),
            NavEntry(AppDestination.PRODUCTS, strings.navProducts, Icons.Default.ShoppingBag, AppPermission.PRODUCTS),
            NavEntry(AppDestination.INVENTORY, strings.navInventory, Icons.Default.Inventory2, AppPermission.INVENTORY),
            NavEntry(AppDestination.CATEGORIES, strings.navCategories, Icons.Default.Category, AppPermission.PRODUCTS),
            NavEntry(AppDestination.PURCHASES, strings.navPurchases, Icons.Default.ReceiptLong, AppPermission.PURCHASES),
            NavEntry(AppDestination.SUPPLIERS, strings.navSuppliers, Icons.Default.LocalShipping, AppPermission.PURCHASES),
            NavEntry(AppDestination.CUSTOMERS, strings.navCustomers, Icons.Default.People, AppPermission.SALES),
            NavEntry(AppDestination.RETURNS, strings.navReturns, Icons.Default.AssignmentReturn, AppPermission.SALES),
            NavEntry(AppDestination.EXPENSES, strings.navExpenses, Icons.Default.AccountBalanceWallet, AppPermission.EXPENSES),
            NavEntry(AppDestination.CASH_REGISTER, strings.navCashRegister, Icons.Default.Storefront, AppPermission.SALES),
            NavEntry(AppDestination.REPORTS, strings.navReports, Icons.Default.Assessment, AppPermission.REPORTS),
            NavEntry(AppDestination.USERS, strings.navUsers, Icons.Default.Badge, AppPermission.USER_MANAGEMENT),
            NavEntry(AppDestination.SETTINGS, strings.navSettings, Icons.Default.Settings, AppPermission.SETTINGS)
        )
    }

    // BackHandler returns from secondary destinations back to Dashboard
    BackHandler(enabled = currentDest != AppDestination.DASHBOARD) {
        viewModel.navigate(AppDestination.DASHBOARD)
    }

    AshriBoutiqueTheme(darkTheme = settings.isDarkMode) {
        CompositionLocalProvider(LocalLayoutDirection provides layoutDir) {
            val palette = LocalAshriGlass.current
            val drawerState = rememberDrawerState(DrawerValue.Closed)
            val scope = rememberCoroutineScope()
            var showNotifications by remember { mutableStateOf(false) }

            val currentTitle = navEntries.firstOrNull { it.dest == currentDest }?.label ?: strings.navDashboard

            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val showPermanentSidebar = maxWidth >= 880.dp

                val sidebarContent: @Composable (Boolean) -> Unit = { closeDrawerOnSelect ->
                    LiquidGlassCard(
                        modifier = Modifier
                            .width(248.dp)
                            .fillMaxHeight()
                            .padding(10.dp),
                        strong = true,
                        contentPadding = PaddingValues(12.dp)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 6.dp)
                        ) {
                            AshriOfficialLogoBadge(
                                cornerRadius = 20,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(104.dp)
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = settings.storeNameAr,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = palette.accentPrimary,
                                maxLines = 1
                            )
                            Text(
                                text = settings.storeNameEn,
                                style = MaterialTheme.typography.labelSmall,
                                color = AshriChampagneGold,
                                maxLines = 1
                            )
                        }
                        HorizontalDivider(color = palette.glassBorderSubtle.copy(alpha = 0.45f))
                        Spacer(Modifier.height(8.dp))

                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            items(navEntries) { entry ->
                                val allowed = entry.permission == null || viewModel.hasPermission(entry.permission)
                                if (allowed) {
                                    val selected = currentDest == entry.dest
                                    val pillBg by animateColorAsState(
                                        targetValue = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else Color.Transparent,
                                        animationSpec = tween(220),
                                        label = "navPillBg"
                                    )
                                    val fg by animateColorAsState(
                                        targetValue = if (selected) MaterialTheme.colorScheme.primary else palette.textPrimary,
                                        animationSpec = tween(220),
                                        label = "navPillFg"
                                    )
                                    val pillBorder = if (selected) palette.glassBorderHighlight.copy(alpha = 0.7f) else Color.Transparent
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .clip(RoundedCornerShape(50))
                                            .background(pillBg)
                                            .border(1.dp, pillBorder, RoundedCornerShape(50))
                                            .clickable {
                                                viewModel.navigate(entry.dest)
                                                if (closeDrawerOnSelect) scope.launch { drawerState.close() }
                                            }
                                            .padding(horizontal = 14.dp)
                                            .testTag("nav_${entry.dest.name.lowercase()}")
                                    ) {
                                        Icon(entry.icon, contentDescription = entry.label, tint = fg, modifier = Modifier.size(20.dp))
                                        Spacer(Modifier.width(10.dp))
                                        Text(
                                            text = entry.label,
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                            ),
                                            color = fg,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                val appScaffold: @Composable () -> Unit = {
                    LiquidGlassBackground {
                        Scaffold(
                            containerColor = Color.Transparent,
                            contentWindowInsets = WindowInsets.safeDrawing
                        ) { innerPadding ->
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(innerPadding)
                            ) {
                                if (showPermanentSidebar) {
                                    sidebarContent(false)
                                }

                                Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                    // Top Liquid Glass Floating Capsule Bar
                                    LiquidGlassCard(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        shape = RoundedCornerShape(28.dp),
                                        strong = true,
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                if (!showPermanentSidebar) {
                                                    IconButton(
                                                        onClick = { scope.launch { drawerState.open() } },
                                                        modifier = Modifier.minimumInteractiveComponentSize().testTag("top_menu_button")
                                                    ) {
                                                        Icon(Icons.Default.Menu, contentDescription = "Menu")
                                                    }
                                                    AshriOfficialLogoBadge(
                                                        cornerRadius = 12,
                                                        modifier = Modifier.size(40.dp)
                                                    )
                                                    Spacer(Modifier.width(10.dp))
                                                }
                                                Column {
                                                    Text(currentTitle, style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
                                                    Text(
                                                        "${activeUser?.fullName ?: ""} • ${ExportPrintUtils.formatDateTime(nowMs)}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = palette.textSecondary,
                                                        maxLines = 1
                                                    )
                                                }
                                            }

                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                if (settings.demoModeEnabled) {
                                                    GlassBadge(
                                                        text = if (strings.isArabic) "تجريبي" else "DEMO",
                                                        color = AshriChampagneGold
                                                    )
                                                    Spacer(Modifier.width(6.dp))
                                                }
                                                IconButton(
                                                    onClick = { viewModel.toggleLanguage() },
                                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("top_lang_toggle")
                                                ) {
                                                    Icon(Icons.Default.Language, contentDescription = "Language")
                                                }
                                                IconButton(
                                                    onClick = { viewModel.toggleDarkMode() },
                                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("top_theme_toggle")
                                                ) {
                                                    Icon(
                                                        if (settings.isDarkMode) Icons.Default.LightMode else Icons.Default.DarkMode,
                                                        contentDescription = "Theme"
                                                    )
                                                }
                                                Box {
                                                    IconButton(
                                                        onClick = { showNotifications = !showNotifications },
                                                        modifier = Modifier.minimumInteractiveComponentSize().testTag("top_notifications_button")
                                                    ) {
                                                        BadgedBox(badge = {
                                                            if (notifications.isNotEmpty()) {
                                                                Badge { Text("${notifications.size}") }
                                                            }
                                                        }) {
                                                            Icon(Icons.Default.Notifications, contentDescription = "Notifications")
                                                        }
                                                    }
                                                    DropdownMenu(
                                                        expanded = showNotifications,
                                                        onDismissRequest = { showNotifications = false }
                                                    ) {
                                                        if (notifications.isEmpty()) {
                                                            DropdownMenuItem(text = { Text(strings.noData) }, onClick = { showNotifications = false })
                                                        } else {
                                                            notifications.take(8).forEach { note ->
                                                                DropdownMenuItem(
                                                                    text = {
                                                                        Column {
                                                                            Text(note.title, fontWeight = FontWeight.Bold)
                                                                            Text(note.subtitle, style = MaterialTheme.typography.bodySmall)
                                                                        }
                                                                    },
                                                                    onClick = {
                                                                        showNotifications = false
                                                                        viewModel.navigate(if (note.id == "no_shift") AppDestination.CASH_REGISTER else AppDestination.INVENTORY)
                                                                    }
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    // Main Content Area with Apple-style fluid spring transition
                                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                        AnimatedContent(
                                            targetState = currentDest,
                                            transitionSpec = {
                                                (fadeIn(tween(240)) +
                                                    scaleIn(
                                                        initialScale = 0.965f,
                                                        animationSpec = spring(dampingRatio = 0.85f, stiffness = 360f)
                                                    ) +
                                                    slideInVertically(
                                                        initialOffsetY = { it / 28 },
                                                        animationSpec = spring(dampingRatio = 0.86f, stiffness = 360f)
                                                    )) togetherWith
                                                    (fadeOut(tween(160)) + scaleOut(targetScale = 0.985f))
                                            },
                                            label = "pageSwitch"
                                        ) { dest ->
                                            when (dest) {
                                                AppDestination.DASHBOARD -> DashboardScreen(viewModel, strings)
                                                AppDestination.POS -> PosScreen(viewModel, strings)
                                                AppDestination.PRODUCTS -> ProductsScreen(viewModel, strings)
                                                AppDestination.INVENTORY -> InventoryScreen(viewModel, strings)
                                                AppDestination.CATEGORIES -> CategoriesScreen(viewModel, strings)
                                                AppDestination.PURCHASES -> PurchasesScreen(viewModel, strings)
                                                AppDestination.SUPPLIERS -> SuppliersScreen(viewModel, strings)
                                                AppDestination.CUSTOMERS -> CustomersScreen(viewModel, strings)
                                                AppDestination.RETURNS -> ReturnsScreen(viewModel, strings)
                                                AppDestination.EXPENSES -> ExpensesScreen(viewModel, strings)
                                                AppDestination.CASH_REGISTER -> CashRegisterScreen(viewModel, strings)
                                                AppDestination.REPORTS -> ReportsScreen(viewModel, strings)
                                                AppDestination.USERS -> UsersScreen(viewModel, strings)
                                                AppDestination.SETTINGS -> SettingsScreen(viewModel, strings)
                                            }
                                        }

                                        ToastOverlayBanner(
                                            message = toast?.text,
                                            isError = toast?.isError == true,
                                            modifier = Modifier
                                                .align(Alignment.BottomCenter)
                                                .padding(bottom = 18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (showPermanentSidebar) {
                    appScaffold()
                } else {
                    ModalNavigationDrawer(
                        drawerState = drawerState,
                        drawerContent = {
                            ModalDrawerSheet(
                                drawerContainerColor = Color.Transparent,
                                modifier = Modifier.statusBarsPadding().navigationBarsPadding()
                            ) {
                                sidebarContent(true)
                            }
                        }
                    ) {
                        appScaffold()
                    }
                }
            }
        }
    }
}
