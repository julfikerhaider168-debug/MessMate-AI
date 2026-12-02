package com.messmate.ai.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.messmate.ai.ui.screens.*

enum class MainTab(val label: String) {
    HOME("Home"), MEALS("Meals"), MARKET("Market"), MESSAGES("Messages"), MORE("More")
}

@Composable
fun MessMateApp(vm: AppViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, state.isSignedIn, state.profileComplete) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && state.isSignedIn && state.profileComplete) {
                vm.refreshData()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    when {
        !state.isSignedIn -> AuthScreen(state, vm)
        state.loading && state.profile == null -> LoadingScreen()
        !state.profileComplete -> ProfileScreen(state, vm)
        else -> MainShell(state, vm)
    }
    if (state.error.isNotBlank()) {
        AlertDialog(onDismissRequest = vm::clearMessages, title = { Text("Something needs attention") },
            text = { Text(state.error) }, confirmButton = { TextButton(onClick = vm::clearMessages) { Text("OK") } })
    }
    if (state.notice.isNotBlank()) {
        LaunchedEffect(state.notice) { kotlinx.coroutines.delay(2400); vm.clearMessages() }
    }
}


@Composable
private fun LoadingScreen() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            CircularProgressIndicator()
            Text("Loading your mess workspace…", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainShell(state: AppUiState, vm: AppViewModel) {
    var tab by remember { mutableStateOf(MainTab.HOME) }
    var morePage by remember { mutableStateOf("Overview") }
    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("MessMate AI", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(state.config.currentMonthId, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                actions = {
                    if (state.pendingSyncCount > 0) Badge { Text(state.pendingSyncCount.toString()) }
                    IconButton(onClick = { vm.syncNow() }, enabled = !state.working) { Icon(Icons.Default.Sync, "Sync") }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                MainTab.entries.forEach { item ->
                    val unread = if (item == MainTab.MESSAGES) {
                        if (state.isAdmin) state.unreadCounts.values.sum()
                        else state.unreadCounts[state.profile?.memberId] ?: 0
                    } else 0
                    NavigationBarItem(selected = tab == item, onClick = { tab = item },
                        icon = {
                            if (unread > 0) {
                                BadgedBox(badge = { Badge { Text(if (unread > 99) "99+" else unread.toString()) } }) {
                                    Icon(when(item) {
                                        MainTab.HOME -> Icons.Default.Home
                                        MainTab.MEALS -> Icons.Default.Restaurant
                                        MainTab.MARKET -> Icons.Default.ShoppingBasket
                                        MainTab.MESSAGES -> Icons.Default.ChatBubbleOutline
                                        MainTab.MORE -> Icons.Default.GridView
                                    }, contentDescription = item.label)
                                }
                            } else {
                                Icon(when(item) {
                                    MainTab.HOME -> Icons.Default.Home
                                    MainTab.MEALS -> Icons.Default.Restaurant
                                    MainTab.MARKET -> Icons.Default.ShoppingBasket
                                    MainTab.MESSAGES -> Icons.Default.ChatBubbleOutline
                                    MainTab.MORE -> Icons.Default.GridView
                                }, contentDescription = item.label)
                            }
                        }, label = { Text(item.label) })
                }
            }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            AnimatedContent(
                targetState = tab,
                label = "main-tab-transition",
                transitionSpec = {
                    if (state.reduceMotion) EnterTransition.None togetherWith ExitTransition.None
                    else fadeIn(animationSpec = tween(180)) togetherWith fadeOut(animationSpec = tween(120))
                }
            ) { targetTab ->
                when (targetTab) {
                    MainTab.HOME -> HomeScreen(state, vm, onGo = { name -> tab = runCatching { MainTab.valueOf(name) }.getOrDefault(MainTab.MORE); morePage = name })
                    MainTab.MEALS -> AttendanceScreen(state, vm)
                    MainTab.MARKET -> MarketScreen(state, vm)
                    MainTab.MESSAGES -> MessagesScreen(state, vm)
                    MainTab.MORE -> MoreScreen(state, vm, morePage, onPage = { morePage = it })
                }
            }
        }
    }
}

@Composable
fun PageColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp), content = content)
}

@Composable
fun SectionTitle(title: String, subtitle: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun GlassCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(modifier = modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.82f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

@Composable
fun MetricTile(title: String, value: String, hint: String, modifier: Modifier = Modifier) {
    GlassCard(modifier) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(hint, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun NoticeCard(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector = Icons.Default.Info) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer), shape = MaterialTheme.shapes.large) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
            Text(text, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
