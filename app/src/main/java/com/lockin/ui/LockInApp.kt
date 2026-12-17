package com.lockin.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.lockin.blocking.DomainVpnService
import com.lockin.data.FocusRepository
import com.lockin.data.SessionRecord
import com.lockin.data.UserSettings
import com.lockin.focus.FocusViewModel
import com.lockin.focus.formatRemaining
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Ink = Color(0xFF101411)
private val Surface = Color(0xFF1A211D)
private val SurfaceRaised = Color(0xFF222B26)
private val Emerald = Color(0xFF55D6A0)
private val Muted = Color(0xFF9BA9A0)
private val TextPrimary = Color(0xFFF2F6F3)

@Composable
fun LockInTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Emerald,
            onPrimary = Ink,
            background = Ink,
            onBackground = TextPrimary,
            surface = Surface,
            onSurface = TextPrimary,
            secondary = Emerald,
            outline = Color(0xFF354139)
        ),
        content = content
    )
}

private enum class Page { HOME, SETTINGS, HISTORY }

@Composable
fun LockInApp(
    viewModel: FocusViewModel,
    accessibilityEnabled: Boolean,
    vpnRunning: Boolean,
    onEnableAccessibility: () -> Unit,
    onToggleVpn: (Boolean) -> Unit
) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var page by remember { mutableStateOf(Page.HOME) }
    var accessibility by remember { mutableStateOf(accessibilityEnabled) }
    var vpnActive by remember { mutableStateOf(vpnRunning) }
    var vpnError by remember {
        mutableStateOf(context.getSharedPreferences("lock_in", 0).getString(DomainVpnService.KEY_VPN_ERROR, null))
    }
    var showOnboarding by remember {
        mutableStateOf(!context.getSharedPreferences("lock_in", 0).getBoolean("onboarding_seen", false))
    }

    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                accessibility = isAccessibilityEnabled(context)
                vpnActive = isVpnRunning(context)
                vpnError = context.getSharedPreferences("lock_in", 0)
                    .getString(DomainVpnService.KEY_VPN_ERROR, null)
                viewModel.refreshFromSystem()
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    Scaffold(
        containerColor = Ink,
        bottomBar = {
            NavigationBar(containerColor = Surface) {
                NavigationBarItem(selected = page == Page.HOME, onClick = { page = Page.HOME },
                    icon = { Icon(Icons.Default.Home, null) }, label = { Text("Focus") })
                NavigationBarItem(selected = page == Page.HISTORY, onClick = { page = Page.HISTORY },
                    icon = { Icon(Icons.Default.History, null) }, label = { Text("History") })
                NavigationBarItem(selected = page == Page.SETTINGS, onClick = { page = Page.SETTINGS },
                    icon = { Icon(Icons.Default.Settings, null) }, label = { Text("Settings") })
            }
        }
    ) { padding ->
        when (page) {
            Page.HOME -> HomeScreen(
                state.settings, state.active, state.remainingMillis, state.todayMinutes, state.streak,
                onStart = viewModel::startSession, onEnd = viewModel::endSession,
                modifier = Modifier.padding(padding)
            )
            Page.SETTINGS -> SettingsScreen(
                settings = state.settings,
                accessibilityEnabled = accessibility,
                vpnRunning = vpnActive,
                vpnError = vpnError,
                onSettingsChange = viewModel::updateSettings,
                onEnableAccessibility = onEnableAccessibility,
                onToggleVpn = {
                    onToggleVpn(vpnActive)
                    if (vpnActive) vpnActive = false
                },
                modifier = Modifier.padding(padding)
            )
            Page.HISTORY -> HistoryScreen(state.history, Modifier.padding(padding))
        }
    }

    if (showOnboarding) {
        AlertDialog(
            onDismissRequest = {},
            containerColor = Surface,
            title = { Text("Make space to focus", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "LOCK IN works offline. Optional app blocking uses Android Accessibility; " +
                        "website filtering uses Android's VPN consent and your network's configured DNS resolver. " +
                        "Both features can be turned off in Settings. Device controls can be bypassed."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    context.getSharedPreferences("lock_in", 0).edit().putBoolean("onboarding_seen", true).apply()
                    showOnboarding = false
                }) { Text("Continue") }
            }
        )
    }
}

@Composable
private fun HomeScreen(
    settings: UserSettings,
    active: Boolean,
    remainingMillis: Long,
    todayMinutes: Int,
    streak: Int,
    onStart: (Int) -> Unit,
    onEnd: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showCustom by remember { mutableStateOf(false) }
    var showEnd by remember { mutableStateOf(false) }
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = 24.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            Column {
                Text("LOCK IN", color = Emerald, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                Text(if (active) "Stay with it." else "Own your attention.", fontSize = 28.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Surface), shape = RoundedCornerShape(28.dp)) {
                Column(
                    Modifier.fillMaxWidth().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(if (active) "FOCUS IN PROGRESS" else "YOUR NEXT SESSION", color = Muted, fontSize = 11.sp, letterSpacing = 2.sp)
                    Spacer(Modifier.height(18.dp))
                    Text(if (active) formatRemaining(remainingMillis) else "25:00", fontSize = 54.sp, fontWeight = FontWeight.Light)
                    Spacer(Modifier.height(18.dp))
                    if (active) {
                        Text("Blocking is ${if (settings.blockedPackages.isNotEmpty() || settings.blockShorts || settings.blockReels) "configured" else "not configured"}",
                            color = Muted, fontSize = 13.sp)
                        Spacer(Modifier.height(14.dp))
                        Button(onClick = { showEnd = true }, shape = RoundedCornerShape(14.dp)) {
                            Text("End session")
                        }
                    } else {
                        Text("Choose a session", color = Muted)
                        Spacer(Modifier.height(16.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(25, 45, 60, 90).forEach { minutes ->
                                FilterChip(
                                    selected = false,
                                    onClick = { onStart(minutes) },
                                    label = { Text("${minutes}m") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = Emerald,
                                        selectedLabelColor = Ink
                                    )
                                )
                            }
                            IconButton(onClick = { showCustom = true }) {
                                Icon(Icons.Default.Add, "Custom duration", tint = Emerald)
                            }
                        }
                    }
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCard("TODAY", "${todayMinutes}m", "focused", Modifier.weight(1f))
                StatCard("STREAK", "$streak", if (streak == 1) "day" else "days", Modifier.weight(1f))
            }
        }
        item {
            Text("FOCUS GUARD", color = Muted, fontSize = 11.sp, letterSpacing = 2.sp)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusLine("App blocking", if (settings.blockedPackages.isNotEmpty()) "Configured" else "Add apps in Settings")
                StatusLine("Shorts & Reels", if (settings.blockShorts || settings.blockReels) "Label checks on" else "Off")
                StatusLine("Website filter", if (settings.blockedDomains.isNotEmpty()) "${settings.blockedDomains.size} domains" else "Add domains in Settings")
            }
        }
    }
    if (showCustom) CustomDurationDialog(onDismiss = { showCustom = false }, onStart = {
        onStart(it)
        showCustom = false
    })
    if (showEnd) {
        AlertDialog(
            onDismissRequest = { showEnd = false },
            containerColor = Surface,
            title = { Text(if (settings.strictMode) "End strict session?" else "End focus session?") },
            text = { Text(if (settings.strictMode) "Your focus commitment is active. Confirm again to stop now." else "Your current session will end and won't be counted as complete.") },
            confirmButton = {
                TextButton(onClick = {
                    if (settings.strictMode) showEnd = false else {
                        onEnd()
                        showEnd = false
                    }
                }) { Text(if (settings.strictMode) "Keep focusing" else "End session") }
            },
            dismissButton = {
                if (settings.strictMode) TextButton(onClick = { onEnd(); showEnd = false }) { Text("End anyway") }
                else TextButton(onClick = { showEnd = false }) { Text("Keep going") }
            }
        )
    }
}

@Composable
private fun StatCard(title: String, value: String, caption: String, modifier: Modifier = Modifier) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = Surface), shape = RoundedCornerShape(22.dp)) {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Text(title, color = Muted, fontSize = 10.sp, letterSpacing = 1.6.sp)
            Spacer(Modifier.height(8.dp))
            Text(value, fontSize = 27.sp, fontWeight = FontWeight.SemiBold)
            Text(caption, color = Muted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun StatusLine(title: String, status: String) {
    Row(
        Modifier.fillMaxWidth().background(Surface, RoundedCornerShape(14.dp)).padding(15.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(title, fontWeight = FontWeight.Medium)
        Text(status, color = Muted, fontSize = 13.sp)
    }
}

@Composable
private fun SettingsScreen(
    settings: UserSettings,
    accessibilityEnabled: Boolean,
    vpnRunning: Boolean,
    vpnError: String?,
    onSettingsChange: (UserSettings) -> Unit,
    onEnableAccessibility: () -> Unit,
    onToggleVpn: () -> Unit,
    modifier: Modifier = Modifier
) {
    var editing by remember { mutableStateOf<ListType?>(null) }
    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(22.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { Text("Settings", fontSize = 28.sp, fontWeight = FontWeight.SemiBold) }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Surface)) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("APP BLOCKING", color = Muted, fontSize = 11.sp, letterSpacing = 1.5.sp)
                    Text("Accessibility permission: ${if (accessibilityEnabled) "Enabled" else "Not enabled"}", color = if (accessibilityEnabled) Emerald else Muted)
                    Button(onClick = onEnableAccessibility) { Text(if (accessibilityEnabled) "Open accessibility settings" else "Enable app blocking") }
                    Text("Add exact app package names below. Accessibility text is inspected only on-device.",
                        color = Muted, fontSize = 12.sp)
                }
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Surface)) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("SHORT-FORM CONTENT", color = Muted, fontSize = 11.sp, letterSpacing = 1.5.sp)
                    SettingSwitch("YouTube Shorts", settings.blockShorts) {
                        onSettingsChange(settings.copy(blockShorts = it))
                    }
                    SettingSwitch("Instagram Reels", settings.blockReels) {
                        onSettingsChange(settings.copy(blockReels = it))
                    }
                    Text("Uses exact visible labels in the official app only. Labels vary by language/version and may miss or falsely match content.",
                        color = Muted, fontSize = 12.sp)
                }
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Surface)) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("WEBSITE FILTER", color = Muted, fontSize = 11.sp, letterSpacing = 1.5.sp)
                    Text("VPN status: ${if (vpnRunning) "Active" else "Off"}", color = if (vpnRunning) Emerald else Muted)
                    vpnError?.let { Text("VPN issue: $it", color = Color(0xFFFFB4AB), fontSize = 12.sp) }
                    Button(onClick = onToggleVpn) { Text(if (vpnRunning) "Stop domain filtering" else "Enable domain filtering") }
                    Text("Allowed DNS lookups use your network's configured resolver. LOCK IN keeps no query log; encrypted DNS and direct IP traffic may bypass filtering.",
                        color = Muted, fontSize = 12.sp)
                }
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Surface)) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("FOCUS CONTROLS", color = Muted, fontSize = 11.sp, letterSpacing = 1.5.sp)
                    SettingSwitch("Strict confirmation", settings.strictMode) {
                        onSettingsChange(settings.copy(strictMode = it))
                    }
                    Text("Adds an extra confirmation before ending a session; it is not impossible to bypass.",
                        color = Muted, fontSize = 12.sp)
                }
            }
        }
        item { ListRow("Blocked apps", settings.blockedPackages, "package.name", { editing = ListType.APPS }) }
        item { ListRow("Blocked websites", settings.blockedDomains, "example.com", { editing = ListType.DOMAINS }) }
        item {
            Text("No accounts or analytics. Blocklists and session records are stored on this device.",
                color = Muted, fontSize = 12.sp, modifier = Modifier.padding(vertical = 8.dp))
        }
    }
    editing?.let { type ->
        EditListDialog(
            type = type,
            values = if (type == ListType.APPS) settings.blockedPackages else settings.blockedDomains,
            onDismiss = { editing = null },
            onSave = { values ->
                val updated = if (type == ListType.APPS) settings.copy(blockedPackages = values)
                else settings.copy(blockedDomains = values)
                onSettingsChange(updated)
                editing = null
            }
        )
    }
}

private enum class ListType { APPS, DOMAINS }

@Composable
private fun SettingSwitch(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, fontWeight = FontWeight.Medium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun ListRow(title: String, values: Set<String>, placeholder: String, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = Surface),
        shape = RoundedCornerShape(18.dp)
    ) {
        Row(Modifier.padding(18.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold)
                Text(values.take(3).joinToString().ifBlank { "None added · e.g. $placeholder" }, color = Muted, fontSize = 12.sp)
            }
            Icon(Icons.Default.Add, "Edit $title", tint = Emerald)
        }
    }
}

@Composable
private fun EditListDialog(
    type: ListType,
    values: Set<String>,
    onDismiss: () -> Unit,
    onSave: (Set<String>) -> Unit
) {
    var text by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val entries = remember(values) { values.toMutableList() }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Surface,
        title = { Text(if (type == ListType.APPS) "Blocked app packages" else "Blocked domains") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (type == ListType.APPS) "Enter a package name such as com.example.app."
                    else "Enter a domain such as example.com. Subdomains are included.",
                    color = Muted, fontSize = 12.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(text, { text = it }, modifier = Modifier.weight(1f), singleLine = true,
                        placeholder = { Text(if (type == ListType.APPS) "package.name" else "example.com") })
                    IconButton(onClick = {
                        val entered = text.trim()
                        val value = if (type == ListType.APPS) entered
                            else com.lockin.blocking.BlockingRules.normalizeDomain(entered)
                        val valid = if (type == ListType.APPS) entered.matches(Regex("[a-zA-Z0-9_]+(\\.[a-zA-Z0-9_]+)+"))
                            else value != null
                        if (valid && value != null && value !in entries) {
                            entries.add(value)
                            text = ""
                            error = null
                        } else {
                            error = if (!valid) "Enter a valid ${if (type == ListType.APPS) "package name" else "domain"}."
                                else "This entry is already on the list."
                        }
                    }) { Icon(Icons.Default.Add, "Add", tint = Emerald) }
                }
                error?.let { Text(it, color = Color(0xFFFFB4AB), fontSize = 12.sp) }
                entries.forEach { entry ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(entry, Modifier.weight(1f), fontSize = 13.sp)
                        TextButton(onClick = { entries.remove(entry) }) { Text("Remove") }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(entries.toSet()) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun CustomDurationDialog(onDismiss: () -> Unit, onStart: (Int) -> Unit) {
    var value by remember { mutableStateOf("30") }
    val minutes = value.toIntOrNull()
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Surface,
        title = { Text("Custom focus") },
        text = {
            Column {
                Text("Choose from 1 to 240 minutes.", color = Muted)
                OutlinedTextField(value, { value = it.filter(Char::isDigit).take(3) },
                    label = { Text("Minutes") }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(onClick = { minutes?.let(onStart) }, enabled = minutes != null && minutes in 1..240) { Text("Start") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun HistoryScreen(records: List<SessionRecord>, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().padding(22.dp)) {
        Text("Session history", fontSize = 28.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(16.dp))
        if (records.isEmpty()) {
            Text("Completed sessions will appear here.", color = Muted)
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(records) { record ->
                    Row(
                        Modifier.fillMaxWidth().background(Surface, RoundedCornerShape(16.dp)).padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(SimpleDateFormat("EEE, MMM d · h:mm a", Locale.getDefault()).format(Date(record.timestamp)))
                        Text("${record.durationMinutes} min", color = Emerald, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
fun BlockedScreen(reason: String, strict: Boolean, onReturn: () -> Unit, onEnd: () -> Unit) {
    var confirmEnd by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(Ink).padding(28.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(72.dp).background(SurfaceRaised, CircleShape), contentAlignment = Alignment.Center) {
                Text("✓", color = Emerald, fontSize = 32.sp)
            }
            Spacer(Modifier.height(24.dp))
            Text("Stay with your focus.", fontSize = 28.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            Spacer(Modifier.height(10.dp))
            Text(reason, color = Muted, textAlign = TextAlign.Center)
            Spacer(Modifier.height(28.dp))
            Button(onClick = onReturn) { Text("Return to focus") }
            TextButton(onClick = { confirmEnd = true }) { Text("End focus session", color = Muted) }
        }
    }
    if (confirmEnd) {
        AlertDialog(
            onDismissRequest = { confirmEnd = false },
            containerColor = Surface,
            title = { Text(if (strict) "End strict session?" else "End this session?") },
            text = { Text("Blocking will stop for the current session.") },
            confirmButton = { TextButton(onClick = { confirmEnd = false; onEnd() }) { Text("End session") } },
            dismissButton = { TextButton(onClick = { confirmEnd = false }) { Text("Keep focusing") } }
        )
    }
}

private fun isAccessibilityEnabled(context: android.content.Context): Boolean {
    val manager = context.getSystemService(android.content.Context.ACCESSIBILITY_SERVICE) as android.view.accessibility.AccessibilityManager
    val expected = android.content.ComponentName(context, com.lockin.blocking.LockInAccessibilityService::class.java)
    return manager.getEnabledAccessibilityServiceList(
        android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_ALL_MASK
    ).any { service ->
        val info = service.resolveInfo.serviceInfo
        android.content.ComponentName(info.packageName, info.name) == expected
    }
}

private fun isVpnRunning(context: android.content.Context): Boolean =
    (context.getSystemService(android.content.Context.ACTIVITY_SERVICE) as android.app.ActivityManager)
        .getRunningServices(Int.MAX_VALUE)
        .any { it.service.className == DomainVpnService::class.java.name }
