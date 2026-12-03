package dev.imhamid.period.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import com.styropyr0.prismal.components.PrismalGlassBottomTab
import com.styropyr0.prismal.sources.prismalGlassLayer
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Cottage
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private class TabDef(val label: String, val icon: ImageVector)

private val tabs = listOf(
    TabDef("خانه", Icons.Rounded.Home),
    TabDef("تقویم", Icons.Rounded.CalendarMonth),
    TabDef("خونه‌مون", Icons.Rounded.Cottage),
    TabDef("ترکر", Icons.Rounded.Insights),
    TabDef("حساب", Icons.Rounded.Person),
)

/** Backdrop of the tab content: the glass bottom bar and glass menus sample it. */
val LocalGlassBackdrop = androidx.compose.runtime.compositionLocalOf<com.styropyr0.prismal.PrismalBackdrop?> { null }

/** Space the floating glass bar takes at the bottom, so scrolling content can end above it. */
val LocalBarSpace = androidx.compose.runtime.compositionLocalOf { 0.dp }

/** The app is light-only, so the glass components (which follow the system theme) must render their light variant. */
@Composable
fun HomeScreen(vm: AppVM) {
    val cfg = androidx.compose.ui.platform.LocalConfiguration.current
    val lightCfg = remember(cfg) {
        android.content.res.Configuration(cfg).apply {
            uiMode = (uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK.inv()) or android.content.res.Configuration.UI_MODE_NIGHT_NO
        }
    }
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalConfiguration provides lightCfg) {
        HomeScreenContent(vm)
    }
}

@Composable
private fun HomeScreenContent(vm: AppVM) {
    BackHandler(enabled = vm.stack.isNotEmpty() || vm.tab != 0) {
        if (!vm.pop()) vm.tab = 0
    }
    val backdrop = com.styropyr0.prismal.sources.rememberPrismalGlassLayer()
    val navInset = androidx.compose.foundation.layout.WindowInsets.Companion.navigationBars.asPaddingValues().calculateBottomPadding()
    val barSpace = 84.dp + navInset
    Box(Modifier.fillMaxSize().background(C.Paper)) {
        androidx.compose.runtime.CompositionLocalProvider(LocalGlassBackdrop provides backdrop, LocalBarSpace provides barSpace) {
            Box(Modifier.fillMaxSize().background(C.Paper).prismalGlassLayer(backdrop)) {
                // The home scene is drawn natively; it is shown without a tab transition so touch handling stays simple.
                if (vm.tab == 2) {
                    Box(Modifier.fillMaxSize().padding(bottom = barSpace)) { HouseTab(vm) }
                } else {
                    AnimatedContent(
                        targetState = vm.tab,
                        transitionSpec = {
                            val dir = if (targetState > initialState) 1 else -1
                            (fadeIn(tween(280, delayMillis = 60)) + slideInHorizontally(tween(380, easing = FastOutSlowInEasing)) { dir * (it / 14) }) togetherWith
                                (fadeOut(tween(160)) + slideOutHorizontally(tween(300, easing = FastOutSlowInEasing)) { -dir * (it / 20) })
                        },
                        label = "tab",
                    ) { t ->
                        when (t) {
                            0 -> HomeTab(vm)
                            1 -> CalendarTab(vm)
                            3 -> TrackerTab(vm)
                            else -> AccountTab(vm)
                        }
                    }
                }
            }
            BottomBar(vm, backdrop, Modifier.align(Alignment.BottomCenter))
        }

        // pages on top of the tabs
        val top = vm.stack.lastOrNull()
        AnimatedContent(
            targetState = top,
            transitionSpec = {
                val ease = FastOutSlowInEasing
                if (targetState != null && initialState == null || (targetState != null && vm.stack.size >= 2)) {
                    (slideInHorizontally(tween(320, easing = ease)) { -it / 3 } + fadeIn(tween(260))) togetherWith
                        (fadeOut(tween(160)))
                } else {
                    fadeIn(tween(120)) togetherWith (slideOutHorizontally(tween(260, easing = ease)) { -it / 3 } + fadeOut(tween(220)))
                }
            },
            label = "page",
        ) { sc ->
            if (sc != null) ScreenHost(vm, sc) else Box(Modifier.size(0.dp))
        }
    }
}

@Composable
private fun BottomBar(vm: AppVM, backdrop: com.styropyr0.prismal.PrismalBackdrop, modifier: Modifier) {
    com.styropyr0.prismal.components.PrismalGlassBottomTabs(
        selectedTabIndex = { vm.tab },
        onTabSelected = { vm.tab = it },
        backdrop = backdrop,
        tabsCount = tabs.size,
        modifier = modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 18.dp, vertical = 10.dp).height(64.dp),
        tintDropletContent = false,
    ) {
        tabs.forEachIndexed { i, t ->
            val sel = com.styropyr0.prismal.components.LocalPrismalBottomTabHighlightedIndex.current() == i
            val idle = if (C.dark) androidx.compose.ui.graphics.Color(0xFFD0D0D0) else androidx.compose.ui.graphics.Color(0xFF555555)
            PrismalGlassBottomTab(onClick = { vm.tab = i }) {
                Icon(t.icon, t.label, tint = if (sel) C.Pink else idle, modifier = Modifier.size(24.dp))
                Txt(t.label, 11.sp, if (sel) FontWeight.Bold else FontWeight.Medium, if (sel) C.Pink else idle)
            }
        }
    }
}

@Composable
private fun ScreenHost(vm: AppVM, sc: Screen) {
    when (sc) {
        is Screen.PhaseInfo -> PhaseScreen(vm, sc.index)
        Screen.EditPeriod -> EditPeriodScreen(vm)
        Screen.AddLog -> AddLogScreen(vm)
        Screen.LogWater -> WaterScreen(vm)
        Screen.LogWeight -> WeightScreen(vm)
        Screen.LogTemp -> TempScreen(vm)
        Screen.MyCycles -> MyCyclesScreen(vm)
        Screen.Partner -> PartnerScreen(vm)
        Screen.MessageHistory -> MessageHistoryScreen(vm)
        Screen.PersonalInfo -> PersonalInfoScreen(vm)
        Screen.Preferences -> PreferencesScreen(vm)
        Screen.CycleSettings -> CycleSettingsScreen(vm)
        Screen.Reminder -> ReminderScreen(vm)
        Screen.Notifications -> NotificationsScreen(vm)
        Screen.Security -> SecurityScreen(vm)
        Screen.ChangePassword -> ChangePasswordScreen(vm)
        Screen.Help -> HelpScreen(vm)
        Screen.Faq -> FaqScreen(vm)
        Screen.Privacy -> TextPageScreen(vm, "سیاست حریم خصوصی", Content.privacy)
        Screen.Terms -> TextPageScreen(vm, "شرایط استفاده", Content.terms)
        Screen.Admin -> AdminHomeScreen(vm)
        Screen.Game -> GameScreen(vm)
        Screen.AdminUsers -> AdminUsersScreen(vm)
        is Screen.AdminUser -> AdminUserScreen(vm, sc.id)
        is Screen.AdminNotify -> AdminNotifyScreen(vm, sc.toId, sc.toName)
        Screen.AdminErrors -> AdminErrorsScreen(vm)
    }
}
