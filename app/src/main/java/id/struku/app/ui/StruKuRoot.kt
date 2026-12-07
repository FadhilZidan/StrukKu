package id.struku.app.ui

import androidx.compose.foundation.layout.width
import id.struku.app.ui.theme.Mono
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.ripple
import androidx.compose.ui.semantics.selected
import id.struku.app.ui.components.pressScale
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import id.struku.app.ui.components.BigButton
import id.struku.app.ui.components.PaperBackground
import id.struku.app.ui.components.ToastHost
import id.struku.app.ui.screens.AssistantScreen
import id.struku.app.ui.screens.BudgetScreen
import id.struku.app.ui.screens.EditScreen
import id.struku.app.ui.screens.SplitItemsScreen
import id.struku.app.ui.screens.HistoryScreen
import id.struku.app.ui.screens.HomeScreen
import id.struku.app.ui.screens.PremiumScreen
import id.struku.app.ui.screens.SubscriptionsScreen
import id.struku.app.ui.screens.WrappedScreen
import id.struku.app.ui.screens.InboxScreen
import id.struku.app.ui.screens.OnboardingScreen
import id.struku.app.ui.screens.PrivacyScreen
import id.struku.app.ui.screens.ResultScreen
import id.struku.app.ui.screens.ScanScreen
import id.struku.app.ui.screens.TypeScreen
import id.struku.app.ui.theme.Sk
import id.struku.app.ui.components.bottomBarSpace
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.WindowInsets
import id.struku.app.security.findActivity
import androidx.core.view.WindowCompat
import androidx.compose.ui.platform.LocalView
import androidx.compose.runtime.SideEffect

@Composable
fun StruKuRoot(vm: MainViewModel, onUnlock: () -> Unit = {}) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val s = settings ?: run {
        PaperBackground {}
        return
    }
    val nav = rememberNavController()
    // Tujuan awal ditetapkan sekali, supaya graf navigasi tidak dibuat ulang saat pengaturan berubah.
    val start = remember { if (s.onboarded) Routes.HOME else Routes.ONBOARDING }
    LaunchedEffect(Unit) { vm.navigate.collect { nav.navigate(it) { launchSingleTop = true } } }
    // Rute dari widget / tile / notifikasi; diabaikan selama onboarding belum selesai.
    val pending by vm.pendingRoute.collectAsStateWithLifecycle()
    LaunchedEffect(pending, s.onboarded) {
        val r = pending ?: return@LaunchedEffect
        if (!s.onboarded) return@LaunchedEffect
        vm.consumeRoute()
        if (r in setOf(Routes.HOME, Routes.INBOX, Routes.BUDGET, Routes.PRIVACY)) nav.goTab(r)
        else nav.navigate(r) { launchSingleTop = true }
    }

    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val showBar = route in setOf(Routes.HOME, Routes.INBOX, Routes.BUDGET, Routes.PRIVACY)
    val drafts by vm.drafts.collectAsStateWithLifecycle()
    val locked by vm.locked.collectAsStateWithLifecycle()

    // Beranda dan Scan berkepala nila: bilah status ikut nila dan ikonnya terang.
    val inkTop = route == Routes.HOME || route == Routes.SCAN
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !inkTop
        }
    }
    PaperBackground {
        if (inkTop) {
            Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(if (route == Routes.SCAN) Sk.Camera else Sk.Ink))
        }
        Box(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            NavHost(
                navController = nav,
                startDestination = start,
                modifier = Modifier.fillMaxSize(),
                // Perpindahan layar singkat dan tenang; tidak ada animasi dekoratif.
                enterTransition = { fadeIn(tween(160)) },
                exitTransition = { fadeOut(tween(110)) },
                popEnterTransition = { fadeIn(tween(160)) },
                popExitTransition = { fadeOut(tween(110)) },
            ) {
                composable(Routes.ONBOARDING) {
                    OnboardingScreen(vm, onDone = { tryScan ->
                        nav.navigate(Routes.HOME) { popUpTo(Routes.ONBOARDING) { inclusive = true } }
                        if (tryScan) nav.navigate(Routes.SCAN)
                    })
                }
                composable(Routes.HOME) { HomeScreen(vm, nav) }
                composable(Routes.INBOX) { InboxScreen(vm, nav) }
                composable(Routes.SCAN) { ScanScreen(vm, nav) }
                composable(Routes.RESULT) { ResultScreen(vm, nav) }
                composable(Routes.TYPE) { TypeScreen(vm, nav) }
                composable(Routes.BUDGET) { BudgetScreen(vm, nav) }
                composable(Routes.ASSISTANT) { AssistantScreen(vm, nav) }
                composable(Routes.HISTORY) { HistoryScreen(vm, nav) }
                composable(Routes.PREMIUM) { PremiumScreen(vm, nav) }
                composable(Routes.WRAPPED) { WrappedScreen(vm, nav) }
                composable(Routes.SUBSCRIPTIONS) { SubscriptionsScreen(vm, nav) }
                composable(Routes.PRIVACY) { PrivacyScreen(vm, nav) }
                composable(Routes.EDIT, arguments = listOf(navArgument("id") { type = NavType.LongType })) { e ->
                    EditScreen(vm, nav, e.arguments?.getLong("id") ?: 0L)
                }
                composable(Routes.SPLIT, arguments = listOf(navArgument("id") { type = NavType.LongType })) { e ->
                    SplitItemsScreen(vm, nav, e.arguments?.getLong("id") ?: 0L)
                }
            }
            ToastHost(vm, Modifier.align(Alignment.BottomCenter).padding(bottom = if (showBar) bottomBarSpace() - 8.dp else 24.dp))
            if (showBar) {
                BottomBar(
                    route = route,
                    badge = drafts.size,
                    onGo = { r -> nav.goTab(r) },
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }
        // Layar kunci menutupi semua isi selama terkunci (atau selama status kunci belum dimuat).
        if (locked != false) LockScreen(showButton = locked == true, onUnlock = onUnlock)
    }
}

@Composable
private fun LockScreen(showButton: Boolean, onUnlock: () -> Unit) {
    LaunchedEffect(showButton) { if (showButton) onUnlock() }
    Box(
        Modifier
            .fillMaxSize()
            .background(Sk.Paper)
            .pointerInput(Unit) { detectTapGestures { } },
        contentAlignment = Alignment.Center,
    ) {
        if (showButton) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
                Box(
                    Modifier.size(72.dp).clip(RoundedCornerShape(50)).background(Sk.Ink),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Lock, null, tint = Sk.Surface, modifier = Modifier.size(32.dp)) }
                Spacer(Modifier.height(20.dp))
                Text("StruKu terkunci", style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(6.dp))
                Text("Pakai sidik jari, wajah, atau PIN HP untuk membuka.", style = MaterialTheme.typography.bodyMedium, color = Sk.Ink2, textAlign = TextAlign.Center)
                Spacer(Modifier.height(24.dp))
                BigButton("Buka kunci", onClick = onUnlock)
            }
        }
    }
}

fun NavController.goTab(route: String) {
    if (route == Routes.SCAN) {
        navigate(Routes.SCAN); return
    }
    navigate(route) {
        popUpTo(Routes.HOME) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/** Navigasi bawah: lembar krem menempel di dasar layar, tombol Scan bulat soga yang menonjol di tengah. */
@Composable
private fun BottomBar(route: String?, badge: Int, onGo: (String) -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(top = 14.dp).background(Sk.Surface)) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(Sk.Rule))
            Row(
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NavItem(Icons.Rounded.Home, "Beranda", route == Routes.HOME) { onGo(Routes.HOME) }
                NavItem(Icons.Rounded.Inbox, "Masuk", route == Routes.INBOX, badge, a11y = "Kotak masuk") { onGo(Routes.INBOX) }
                // Slot tengah: label "Scan" di bawah tombol bulat (tombolnya digambar di atas, lihat ScanButton).
                Column(
                    Modifier.width(64.dp).clip(RoundedCornerShape(12.dp))
                        .clickable(role = Role.Button, onClickLabel = "Scan struk") { onGo(Routes.SCAN) }
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Spacer(Modifier.height(32.dp))
                    Text("Scan", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Sk.Pen, maxLines = 1)
                }
                NavItem(Icons.Rounded.AccountBalanceWallet, "Anggaran", route == Routes.BUDGET) { onGo(Routes.BUDGET) }
                NavItem(Icons.Rounded.Shield, "Privasi", route == Routes.PRIVACY, a11y = "Privasi dan data") { onGo(Routes.PRIVACY) }
            }
        }
        ScanButton(Modifier.align(Alignment.TopCenter).offset(y = (-8).dp)) { onGo(Routes.SCAN) }
    }
}

@Composable
private fun ScanButton(modifier: Modifier = Modifier, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    Box(
        modifier
            .pressScale(src, .94f)
            .size(62.dp)
            .clip(CircleShape)
            .background(Sk.Paper)
            .padding(5.dp)
            .clip(CircleShape)
            .background(Sk.Pen)
            .clickable(interactionSource = src, indication = ripple(color = Sk.Surface), role = Role.Button, onClickLabel = "Scan struk", onClick = onClick)
            .semantics { contentDescription = "Scan struk" },
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Rounded.DocumentScanner, null, tint = Sk.Surface, modifier = Modifier.size(26.dp)) }
}

@Composable
private fun NavItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    badge: Int = 0,
    a11y: String = label,
    onClick: () -> Unit,
) {
    val isSel = selected
    val tint by animateColorAsState(if (selected) Sk.Pen else Sk.Ink2, tween(150), label = "navTint")
    Column(
        Modifier
            .width(64.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Tab, onClickLabel = a11y, onClick = onClick)
            .semantics(mergeDescendants = true) {
                contentDescription = if (badge > 0) "$a11y, $badge draf" else a11y
                this.selected = isSel
            }
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(width = 48.dp, height = 32.dp), contentAlignment = Alignment.Center) {
            // Tab aktif: ikon soga di atas pil lembut.
            if (selected) Box(Modifier.size(width = 48.dp, height = 30.dp).clip(RoundedCornerShape(50)).background(Sk.PenBg))
            Icon(icon, null, tint = tint, modifier = Modifier.size(24.dp))
            if (badge > 0) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 1.dp, end = 4.dp)
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(Sk.Red),
                    contentAlignment = Alignment.Center,
                ) { Text(if (badge > 9) "9+" else "$badge", color = Sk.Surface, fontSize = 10.sp, fontWeight = FontWeight.Bold) }
            }
        }
        Text(label, fontSize = 11.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, color = tint, maxLines = 1)
    }
}
