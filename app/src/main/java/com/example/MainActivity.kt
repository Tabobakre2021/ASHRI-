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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AccountCircle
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
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.entity.AppPermission
import com.example.data.repository.ExportPrintUtils
import com.example.data.repository.SecurityUtils
import com.example.ui.components.AshriOfficialLogoBadge
import com.example.ui.components.EmptyGlassState
import com.example.ui.components.GlassBadge
import com.example.ui.components.LiquidGlassBackground
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.ToastOverlayBanner
import com.example.ui.i18n.stringsFor
import com.example.ui.screens.CashRegisterScreen
import com.example.ui.screens.CategoriesScreen
import com.example.ui.screens.CustomersScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.ExpensesScreen
import com.example.ui.screens.InventoryScreen
import com.example.ui.screens.InvoiceReceiptDialog
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.PosScreen
import com.example.ui.screens.ProductsScreen
import com.example.ui.screens.PurchasesScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.ReturnsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SuppliersScreen
import com.example.ui.screens.UsersScreen
import com.example.ui.theme.AshriBoutiqueTheme
import com.example.ui.theme.AshriChampagneGold
import com.example.ui.theme.LocalAshriGlass
import com.example.ui.theme.StatusCrimson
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
    val icon: ImageVector
)

@Composable
fun AshriBoutiqueApp(viewModel: AshriViewModel) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val currentDest by viewModel.currentDestination.collectAsStateWithLifecycle()
    val activeUser by viewModel.activeUser.collectAsStateWithLifecycle()
    val isAuthReady by viewModel.isAuthReady.collectAsStateWithLifecycle()
    val isAuthenticating by viewModel.isAuthenticating.collectAsStateWithLifecycle()
    val authError by viewModel.authError.collectAsStateWithLifecycle()
    val notifications by viewModel.notifications.collectAsStateWithLifecycle()
    val toast by viewModel.toast.collectAsStateWithLifecycle()
    val completedInvoice by viewModel.completedInvoiceDialog.collectAsStateWithLifecycle()
    val isPrinting by viewModel.isPrinting.collectAsStateWithLifecycle()

    val strings = remember(settings.language) { stringsFor(settings.language) }
    val layoutDir = if (strings.isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr

    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            nowMs = System.currentTimeMillis()
        }
    }

    AshriBoutiqueTheme(darkTheme = settings.isDarkMode) {
        CompositionLocalProvider(LocalLayoutDirection provides layoutDir) {
            val palette = LocalAshriGlass.current

            if (!isAuthReady) {
                LiquidGlassBackground {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            AshriOfficialLogoBadge(cornerRadius = 22, modifier = Modifier.size(96.dp))
                            CircularProgressIndicator(color = palette.accentPrimary)
                        }
                    }
                }
                return@CompositionLocalProvider
            }

            val loggedInUser = activeUser
            if (loggedInUser == null || !loggedInUser.isActive) {
                Box(modifier = Modifier.fillMaxSize()) {
                    LoginScreen(
                        strings = strings,
                        storeNameAr = settings.storeNameAr,
                        storeNameEn = settings.storeNameEn,
                        isLoading = isAuthenticating,
                        errorMessage = authError,
                        onLogin = { u, p -> viewModel.login(u, p) },
                        onClearError = { viewModel.clearAuthError() }
                    )
                    ToastOverlayBanner(
                        message = toast?.text,
                        isError = toast?.isError == true,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 24.dp)
                    )
                }
                return@CompositionLocalProvider
            }

            val navEntries = remember(strings) {
                listOf(
                    NavEntry(AppDestination.DASHBOARD, strings.navDashboard, Icons.Default.Dashboard),
                    NavEntry(AppDestination.POS, strings.navPos, Icons.Default.PointOfSale),
                    NavEntry(AppDestination.PRODUCTS, strings.navProducts, Icons.Default.ShoppingBag),
                    NavEntry(AppDestination.INVENTORY, strings.navInventory, Icons.Default.Inventory2),
                    NavEntry(AppDestination.CATEGORIES, strings.navCategories, Icons.Default.Category),
                    NavEntry(AppDestination.PURCHASES, strings.navPurchases, Icons.Default.ReceiptLong),
                    NavEntry(AppDestination.SUPPLIERS, strings.navSuppliers, Icons.Default.LocalShipping),
                    NavEntry(AppDestination.CUSTOMERS, strings.navCustomers, Icons.Default.People),
                    NavEntry(AppDestination.RETURNS, strings.navReturns, Icons.Default.AssignmentReturn),
                    NavEntry(AppDestination.EXPENSES, strings.navExpenses, Icons.Default.AccountBalanceWallet),
                    NavEntry(AppDestination.CASH_REGISTER, strings.navCashRegister, Icons.Default.Storefront),
                    NavEntry(AppDestination.REPORTS, strings.navReports, Icons.Default.Assessment),
                    NavEntry(AppDestination.USERS, strings.navUsers, Icons.Default.Badge),
                    NavEntry(AppDestination.SETTINGS, strings.navSettings, Icons.Default.Settings)
                )
            }

            val firstAllowedDest = remember(loggedInUser) { viewModel.firstPermittedDestinationFor(loggedInUser) }
            val safeDest = if (viewModel.isDestinationAllowed(loggedInUser, currentDest)) currentDest else firstAllowedDest

            BackHandler(enabled = safeDest != firstAllowedDest) {
                viewModel.navigate(firstAllowedDest)
            }

            val drawerState = rememberDrawerState(DrawerValue.Closed)
            val scope = rememberCoroutineScope()
            var showNotifications by remember { mutableStateOf(false) }
            var showProfileMenu by remember { mutableStateOf(false) }
            var showLogoutConfirm by remember { mutableStateOf(false) }

            val currentTitle = navEntries.firstOrNull { it.dest == safeDest }?.label ?: strings.navDashboard

            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val showPermanentSidebar = maxWidth >= 880.dp

                val sidebarContent: @Composable (Boolean) -> Unit = { closeDrawerOnSelect ->
                    LiquidGlassCard(
                        modifier = Modifier
                            .width(256.dp)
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
                                    .height(96.dp)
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
                                val allowed = viewModel.isDestinationAllowed(loggedInUser, entry.dest)
                                if (allowed) {
                                    val selected = safeDest == entry.dest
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

                        HorizontalDivider(color = palette.glassBorderSubtle.copy(alpha = 0.45f))
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { showLogoutConfirm = true },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusCrimson),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("sidebar_logout_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = strings.logoutButton)
                            Spacer(Modifier.width(8.dp))
                            Text(strings.logoutButton, fontWeight = FontWeight.Bold)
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
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.weight(1f)
                                            ) {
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
                                                    Text(
                                                        currentTitle,
                                                        style = MaterialTheme.typography.titleLarge,
                                                        color = palette.textPrimary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        "${loggedInUser.fullName} (${SecurityUtils.roleLabel(loggedInUser.role, strings.isArabic)}) • ${ExportPrintUtils.formatDateTime(nowMs)}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = palette.textSecondary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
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
                                                                        val target = if (note.id == "no_shift") AppDestination.CASH_REGISTER else AppDestination.INVENTORY
                                                                        if (viewModel.isDestinationAllowed(loggedInUser, target)) {
                                                                            viewModel.navigate(target)
                                                                        }
                                                                    }
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                                Box {
                                                    IconButton(
                                                        onClick = { showProfileMenu = !showProfileMenu },
                                                        modifier = Modifier.minimumInteractiveComponentSize().testTag("top_profile_menu_button")
                                                    ) {
                                                        Icon(Icons.Default.AccountCircle, contentDescription = loggedInUser.fullName)
                                                    }
                                                    DropdownMenu(
                                                        expanded = showProfileMenu,
                                                        onDismissRequest = { showProfileMenu = false }
                                                    ) {
                                                        DropdownMenuItem(
                                                            text = {
                                                                Column {
                                                                    Text(loggedInUser.fullName, fontWeight = FontWeight.Bold)
                                                                    Text(
                                                                        "@${loggedInUser.username} • ${SecurityUtils.roleLabel(loggedInUser.role, strings.isArabic)}",
                                                                        style = MaterialTheme.typography.bodySmall,
                                                                        color = palette.textSecondary
                                                                    )
                                                                }
                                                            },
                                                            onClick = { showProfileMenu = false }
                                                        )
                                                        HorizontalDivider()
                                                        DropdownMenuItem(
                                                            text = { Text(strings.logoutButton, color = StatusCrimson, fontWeight = FontWeight.Bold) },
                                                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = StatusCrimson) },
                                                            onClick = {
                                                                showProfileMenu = false
                                                                showLogoutConfirm = true
                                                            },
                                                            modifier = Modifier.testTag("profile_logout_menu_item")
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                        AnimatedContent(
                                            targetState = safeDest,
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
                                            if (!viewModel.isDestinationAllowed(loggedInUser, dest)) {
                                                Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                                                    EmptyGlassState(
                                                        icon = Icons.Default.Badge,
                                                        title = "غير مصرح بالوصول / Access Denied",
                                                        subtitle = "لا يملك حسابك الصلاحية المطلوبة لعرض هذه الواجهة"
                                                    )
                                                }
                                            } else {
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

            if (showLogoutConfirm) {
                AlertDialog(
                    onDismissRequest = { showLogoutConfirm = false },
                    title = { Text(strings.logoutConfirmTitle) },
                    text = { Text(strings.logoutConfirmMessage) },
                    confirmButton = {
                        Button(
                            onClick = {
                                showLogoutConfirm = false
                                viewModel.logout()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = StatusCrimson),
                            modifier = Modifier.testTag("confirm_logout_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(strings.logoutButton)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showLogoutConfirm = false }) {
                            Text(strings.cancel)
                        }
                    }
                )
            }

            if (completedInvoice != null) {
                val (invoice, items) = completedInvoice!!
                InvoiceReceiptDialog(
                    invoice = invoice,
                    items = items,
                    settings = settings,
                    strings = strings,
                    isPrinting = isPrinting,
                    onSetPrinting = { viewModel.setPrintingBusy(it) },
                    onNotify = { msg, isErr -> viewModel.showToast(msg, isErr) },
                    onDismiss = { viewModel.dismissCompletedInvoice() }
                )
            }
        }
    }
}
