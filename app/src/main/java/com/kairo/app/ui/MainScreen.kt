package com.kairo.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kairo.app.ui.components.LocalHideCalendarButton
import com.kairo.app.ui.components.LocalOpenCalendar
import com.kairo.app.ui.navigation.BottomNavBar
import com.kairo.app.ui.navigation.Screen
import com.kairo.app.ui.navigation.bottomNavItems
import com.kairo.app.ui.screens.AnalyticsScreen
import com.kairo.app.feature.calendar.ui.CalendarScreen
import com.kairo.app.feature.habits.ui.HabitsScreen
import com.kairo.app.feature.manage.ui.ManageScreen
import com.kairo.app.ui.screens.ListsScreen
import com.kairo.app.ui.screens.TasksScreen
import com.kairo.app.ui.theme.KairoBackground
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun MainScreen() {
    val pagerState = rememberPagerState(initialPage = 0) { bottomNavItems.size }
    val coroutineScope = rememberCoroutineScope()
    val currentRoute = bottomNavItems.getOrNull(pagerState.currentPage)?.route ?: Screen.Tasks.route

    var tasksResetTrigger by remember { mutableIntStateOf(0) }
    var listsResetTrigger by remember { mutableIntStateOf(0) }
    var habitsResetTrigger by remember { mutableIntStateOf(0) }
    var manageResetTrigger by remember { mutableIntStateOf(0) }
    var analyticsResetTrigger by remember { mutableIntStateOf(0) }

    var showCalendarDialog by remember { mutableStateOf(false) }
    var isPagerSwipeLocked by remember { mutableStateOf(false) }

    // Warm up remaining tabs right after first frame so tab switching never disposes or re-composes screens
    var beyondPages by remember { mutableIntStateOf(1) }
    LaunchedEffect(Unit) {
        delay(120L)
        beyondPages = (bottomNavItems.size - 1).coerceAtLeast(1)
    }

    BackHandler(enabled = pagerState.currentPage != 0 && !showCalendarDialog) {
        coroutineScope.launch {
            if (pagerState.currentPage > 1) {
                pagerState.scrollToPage(0)
            } else {
                pagerState.animateScrollToPage(
                    page = 0,
                    animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)
                )
            }
        }
    }

    CompositionLocalProvider(LocalOpenCalendar provides { showCalendarDialog = true }) {
        Scaffold(
            containerColor = KairoBackground,
            bottomBar = {
                BottomNavBar(
                    currentRoute = currentRoute,
                    onNavigateToRoute = { route ->
                        val targetIndex = bottomNavItems.indexOfFirst { it.route == route }
                        if (targetIndex != -1) {
                            when (route) {
                                Screen.Tasks.route -> tasksResetTrigger++
                                Screen.Lists.route -> listsResetTrigger++
                                Screen.Habits.route -> habitsResetTrigger++
                                Screen.Manage.route -> manageResetTrigger++
                                Screen.Analytics.route -> analyticsResetTrigger++
                            }
                            if (targetIndex != pagerState.currentPage) {
                                coroutineScope.launch {
                                    val distance = kotlin.math.abs(targetIndex - pagerState.currentPage)
                                    if (distance > 1) {
                                        pagerState.scrollToPage(targetIndex)
                                    } else {
                                        pagerState.animateScrollToPage(
                                            page = targetIndex,
                                            animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing)
                                        )
                                    }
                                }
                            }
                        }
                    }
                )
            }
        ) { innerPadding ->
            HorizontalPager(
                state = pagerState,
                key = { page -> bottomNavItems[page].route },
                userScrollEnabled = !isPagerSwipeLocked,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                beyondViewportPageCount = beyondPages
            ) { page ->
                when (page) {
                    0 -> TasksScreen(resetTrigger = tasksResetTrigger)
                    1 -> ListsScreen(resetTrigger = listsResetTrigger)
                    2 -> HabitsScreen(resetTrigger = habitsResetTrigger)
                    3 -> ManageScreen(
                        resetTrigger = manageResetTrigger,
                        onDragActiveChange = { isPagerSwipeLocked = it }
                    )
                    4 -> AnalyticsScreen(resetTrigger = analyticsResetTrigger)
                }
            }
        }

        if (showCalendarDialog) {
            Dialog(
                onDismissRequest = { showCalendarDialog = false },
                properties = DialogProperties(
                    usePlatformDefaultWidth = false,
                    decorFitsSystemWindows = false
                )
            ) {
                BackHandler { showCalendarDialog = false }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(KairoBackground)
                ) {
                    Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = { showCalendarDialog = false }) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Text(
                                text = "Calendar",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        CompositionLocalProvider(LocalHideCalendarButton provides true) {
                            CalendarScreen(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}
