package com.lgremote

import android.app.Activity
import android.os.Build
import android.os.VibrationEffect
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.VolumeDown
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.lgremote.data.tv.SsdpDiscovery
import com.lgremote.data.tv.DiscoveredTv
import com.lgremote.domain.ConnectionState
import com.lgremote.domain.ControlMode
import com.lgremote.domain.LaunchPoint
import com.lgremote.domain.QuickApp
import com.lgremote.domain.RemoteButton
import com.lgremote.domain.TvProfile
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import java.util.UUID

@Composable
fun AppRoot(app: LgTvApplication) {
    val initialProfile = remember { app.tvProfiles.active() }
    val connectionState by app.controller.connectionState.collectAsState()
    var screen by remember {
        mutableStateOf(if (initialProfile != null && initialProfile.autoConnect) "connecting" else "find")
    }
    var mode by remember { mutableStateOf(ControlMode.REMOTE) }
    var manualDialog by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        app.settings.lastMode.collect { mode = it }
    }

    LaunchedEffect(connectionState, screen) {
        if (screen == "connecting" && connectionState == ConnectionState.Connected) {
            screen = "mode"
        }
    }

    LaunchedEffect(screen) {
        if (screen == "connecting" && initialProfile != null) {
            val ok = app.controller.connect(initialProfile)
            if (ok) screen = "mode"
            else screen = "find"
        }
    }

    if (screen == "find") {
        FindTvScreen(app, initialProfile,
            onSelected = { tv ->
                val selected = TvProfile(
                    UUID.randomUUID().toString(),
                    tv.name,
                    tv.ip,
                    uuid = tv.uuid
                )
                app.tvProfiles.save(selected)
                screen = "pairing"
                scope.launch {
                    val ok = app.controller.connect(selected)
                    screen = if (ok) "mode" else "find"
                }
            },
            onManual = { manualDialog = true },
            onUseSaved = { tv ->
                val saved = app.tvProfiles.active()
                if (saved != null) {
                    val selected = saved.copy(
                        ip = tv.ip,
                        name = tv.name,
                        uuid = tv.uuid ?: saved.uuid,
                        autoConnect = true
                    )
                    app.tvProfiles.save(selected)
                    screen = "connecting"
                    scope.launch {
                        val ok = app.controller.connect(selected)
                        screen = if (ok) "mode" else "find"
                    }
                }
            },
            onRetrySaved = { saved ->
                screen = "connecting"
                scope.launch {
                    val ok = app.controller.connect(saved)
                    screen = if (ok) "mode" else "find"
                }
            })
    } else if (screen == "pairing") {
        PairingScreen(connectionState) { pin ->
            scope.launch { app.controller.submitPairingPin(pin) }
        }
    } else if (screen == "connecting") {
        LoadingScreen(initialProfile?.name ?: "LG webOS TV")
    } else {
        ModeScaffold(app, mode,
            onMode = { newMode ->
                mode = newMode
                scope.launch { app.settings.setLastMode(newMode) }
            },
            onDisconnect = {
                app.controller.disconnect()
                val saved = app.tvProfiles.active()?.copy(autoConnect = false)
                if (saved != null) app.tvProfiles.save(saved)
                screen = "find"
            })
    }

    if (manualDialog) {
        var ip by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { manualDialog = false },
            title = { Text("Enter TV IP address") },
            text = { OutlinedTextField(ip, { ip = it }, label = { Text("IP address") }) },
            confirmButton = {
                TextButton(onClick = {
                    manualDialog = false
                    val selected = TvProfile(UUID.randomUUID().toString(), "LG webOS TV", ip.trim())
                    app.tvProfiles.save(selected)
                    screen = "pairing"
                    scope.launch {
                        val ok = app.controller.connect(selected)
                        screen = if (ok) "mode" else "find"
                    }
                }) { Text("Connect") }
            },
            dismissButton = { TextButton(onClick = { manualDialog = false }) { Text("Cancel") } })
    }
}

@Composable
fun LoadingScreen(name: String) {
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
            Text(name)
            Spacer(Modifier.height(16.dp))
            Text("Connecting...")
        }
    }
}

@Composable
fun PairingScreen(state: ConnectionState, onSubmitPin: (String) -> Unit) {
    var pin by remember { mutableStateOf("") }
    val text = when (state) {
        is ConnectionState.AwaitingApproval -> "Check your TV for the pairing code"
        ConnectionState.AwaitingPin -> "Enter the PIN shown on your TV"
        is ConnectionState.Connecting -> "Connecting..."
        is ConnectionState.Connected -> "Connected"
        is ConnectionState.Failed -> state.reason
        else -> "Pairing..."
    }
    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(text)
            if (state == ConnectionState.AwaitingPin) {
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = pin,
                    onValueChange = { value -> pin = value.filter(Char::isDigit).take(12) },
                    label = { Text("TV pairing PIN") },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        keyboardType = KeyboardType.Number
                    ),
                    singleLine = true
                )
                Spacer(Modifier.height(12.dp))
                Button(onClick = { onSubmitPin(pin) }, enabled = pin.isNotBlank()) {
                    Text("Pair")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FindTvScreen(
    app: LgTvApplication,
    saved: TvProfile?,
    onSelected: (DiscoveredTv) -> Unit,
    onManual: () -> Unit,
    onUseSaved: (DiscoveredTv) -> Unit,
    onRetrySaved: (TvProfile) -> Unit
) {
    val context = LocalContext.current
    val discovered = remember { mutableStateListOf<DiscoveredTv>() }
    var scanning by remember { mutableStateOf(true) }
    var refresh by remember { mutableStateOf(0) }
    var savedProfile by remember(saved) { mutableStateOf(saved) }

    LaunchedEffect(refresh) {
        discovered.clear()
        scanning = true
        savedProfile = app.tvProfiles.active()
        SsdpDiscovery(context).discover(4000).collect { tv ->
            if (discovered.none { it.ip == tv.ip }) discovered.add(tv)
        }
        scanning = false
    }

    Scaffold(topBar = { TopAppBar(title = { Text("Find LG TV") }) }) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (savedProfile != null) {
                item {
                    Card(Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Saved TV")
                                Text(savedProfile!!.name)
                                Text(savedProfile!!.ip)
                            }
                            TextButton(onClick = {
                                val reenabled = savedProfile!!.copy(autoConnect = true)
                                app.tvProfiles.save(reenabled)
                                onRetrySaved(reenabled)
                            }) { Text("Retry") }
                        }
                    }
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                    Text(if (scanning) "Scanning..." else "TVs found")
                    TextButton(onClick = { refresh++ }) { Text("Scan again") }
                }
            }
            items(discovered) { tv ->
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(tv.name)
                            Text(tv.ip)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            TextButton(onClick = { onSelected(tv) }) { Text("Pair") }
                            if (savedProfile != null) {
                                TextButton(onClick = { onUseSaved(tv) }) { Text("Use saved") }
                            }
                        }
                    }
                }
            }
            item {
                TextButton(onClick = onManual) { Text("Enter IP manually") }
                Spacer(Modifier.height(12.dp))
                Text("Can't find your TV?")
                Text("Use the same Wi-Fi network, enable LG Connect Apps / Mobile TV On, and avoid guest or isolated networks.")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModeScaffold(app: LgTvApplication, mode: ControlMode, onMode: (ControlMode) -> Unit, onDisconnect: () -> Unit) {
    val profile = app.tvProfiles.active()
    val state by app.controller.connectionState.collectAsState()
    var menuOpen by remember { mutableStateOf(false) }
    var quickOpen by remember { mutableStateOf(false) }
    var settingsOpen by remember { mutableStateOf(false) }
    var keyboardOpen by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Column { Text(profile?.name ?: "LG webOS TV"); Text(profile?.ip ?: "", style = androidx.compose.material3.MaterialTheme.typography.labelSmall) } },
                actions = {
                    IconButton(onClick = { keyboardOpen = true }) {
                        Icon(Icons.Default.Keyboard, "Keyboard")
                    }
                    val dot = if (state is ConnectionState.Connected) Color(0xFF4CAF50)
                    else if (state is ConnectionState.Connecting || state is ConnectionState.Reconnecting) Color(0xFFFFC107)
                    else Color(0xFFF44336)
                    Box(Modifier.padding(end = 4.dp).size(10.dp).background(dot, RoundedCornerShape(50)))
                    IconButton(onClick = { menuOpen = true }) { Icon(Icons.Default.MoreVert, "Menu") }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(text = { Text("Remote") }, onClick = { onMode(ControlMode.REMOTE); menuOpen = false })
                        DropdownMenuItem(text = { Text("Media Remote") }, onClick = { onMode(ControlMode.MEDIA); menuOpen = false })
                        DropdownMenuItem(text = { Text("Trackpad") }, onClick = { onMode(ControlMode.TRACKPAD); menuOpen = false })
                        DropdownMenuItem(text = { Text("Quick Apps") }, onClick = { quickOpen = true; menuOpen = false })
                        DropdownMenuItem(text = { Text("Settings") }, onClick = { settingsOpen = true; menuOpen = false })
                        DropdownMenuItem(text = { Text("Disconnect") }, onClick = onDisconnect)
                    }
                })
        },
        bottomBar = {
            NavigationBar(containerColor = Color.White) {
                NavigationBarItem(selected = mode == ControlMode.REMOTE, onClick = { onMode(ControlMode.REMOTE) },
                    icon = { Icon(Icons.Default.Tv, null) }, label = { Text("Remote") })
                NavigationBarItem(selected = mode == ControlMode.MEDIA, onClick = { onMode(ControlMode.MEDIA) },
                    icon = { Icon(Icons.Default.PlayArrow, null) }, label = { Text("Media") })
                NavigationBarItem(selected = mode == ControlMode.TRACKPAD, onClick = { onMode(ControlMode.TRACKPAD) },
                    icon = { Icon(Icons.Default.TouchApp, null) }, label = { Text("Trackpad") })
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (state !is ConnectionState.Connected) {
                Row(
                    Modifier.fillMaxWidth().background(Color(0xFFF5F5F5)).padding(8.dp),
                    horizontalArrangement = Arrangement.Center
                ) { Text("Disconnected - reconnecting", color = Color.Black) }
            }
            when (mode) {
                ControlMode.REMOTE -> RemoteScreen(app, Modifier.weight(1f), profile)
                ControlMode.MEDIA -> MediaScreen(app, Modifier.weight(1f))
                ControlMode.TRACKPAD -> TrackpadScreen(app, Modifier.weight(1f))
            }
        }
    }

    if (quickOpen) QuickAppsDialog(app) { quickOpen = false }
    if (settingsOpen) SettingsDialog(app) { settingsOpen = false }
    if (keyboardOpen) KeyboardDialog(app) { keyboardOpen = false }
}

@Composable
fun RemoteScreen(app: LgTvApplication, modifier: Modifier, profile: TvProfile?) {
    val scope = rememberCoroutineScope()
    val quickApps by app.settings.quickApps.collectAsState(initial = emptyList())
    val haptics by app.settings.haptics.collectAsState(initial = true)
    var numbers by remember { mutableStateOf(false) }
    var inputOpen by remember { mutableStateOf(false) }

    fun haptic() {
        if (haptics) Haptic(app).tick()
    }

    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Row(
                Modifier.widthIn(max = 420.dp).fillMaxWidth()
                    .wrapContentWidth(Alignment.CenterHorizontally),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                IconActionButton(Icons.Default.PowerSettingsNew, "Power", Modifier.weight(1f)) {
                    scope.launch {
                        app.controller.powerOff()
                        profile?.let { app.controller.wake(it) }
                    }
                }
                MuteButton(app, Modifier.weight(1f), ::haptic)
                IconActionButton(Icons.Default.Tv, "Input", Modifier.weight(1f)) { inputOpen = true }
            }
        }
        item {
            Column(
                Modifier.widthIn(max = 420.dp).fillMaxWidth()
                    .wrapContentWidth(Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Volume")
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        IconActionButton(Icons.Default.VolumeDown, "Volume down", Modifier.weight(1f)) {
                            scope.launch { app.controller.volumeDown() }
                        }
                        IconActionButton(Icons.Default.VolumeUp, "Volume up", Modifier.weight(1f)) {
                            scope.launch { app.controller.volumeUp() }
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Channel")
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        IconActionButton(Icons.Default.KeyboardArrowDown, "Channel down", Modifier.weight(1f)) {
                            scope.launch { app.controller.press(RemoteButton.CHANNEL_DOWN) }
                        }
                        IconActionButton(Icons.Default.KeyboardArrowUp, "Channel up", Modifier.weight(1f)) {
                            scope.launch { app.controller.press(RemoteButton.CHANNEL_UP) }
                        }
                    }
                }
            }
        }
        item {
            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconActionButton(Icons.Default.KeyboardArrowUp, "Up", Modifier.width(76.dp)) {
                    scope.launch { app.controller.press(RemoteButton.UP) }
                }
                Row(
                    Modifier.widthIn(max = 360.dp).fillMaxWidth().align(Alignment.CenterHorizontally),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconActionButton(Icons.Default.KeyboardArrowLeft, "Left", Modifier.weight(1f)) {
                        scope.launch { app.controller.press(RemoteButton.LEFT) }
                    }
                    ActionButton("OK", Icons.Default.Check, Modifier.weight(1f)) {
                        scope.launch { app.controller.press(RemoteButton.ENTER) }
                    }
                    IconActionButton(Icons.Default.KeyboardArrowRight, "Right", Modifier.weight(1f)) {
                        scope.launch { app.controller.press(RemoteButton.RIGHT) }
                    }
                }
                IconActionButton(Icons.Default.KeyboardArrowDown, "Down", Modifier.width(76.dp)) {
                    scope.launch { app.controller.press(RemoteButton.DOWN) }
                }
            }
        }
        item {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val controlWidth = Modifier.widthIn(max = 420.dp).fillMaxWidth().align(Alignment.Center)
                if (maxWidth < 360.dp) {
                    Column(
                        controlWidth,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            IconActionButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", Modifier.weight(1f)) {
                                scope.launch { app.controller.press(RemoteButton.BACK) }
                            }
                            IconActionButton(Icons.Default.Home, "Home", Modifier.weight(1f)) {
                                scope.launch { app.controller.press(RemoteButton.HOME) }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            IconActionButton(Icons.Default.MoreHoriz, "Menu", Modifier.weight(1f)) {
                                scope.launch { app.controller.press(RemoteButton.MENU) }
                            }
                            IconActionButton(Icons.Default.Close, "Exit", Modifier.weight(1f)) {
                                scope.launch { app.controller.press(RemoteButton.EXIT) }
                            }
                        }
                    }
                } else {
                    Row(controlWidth, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        IconActionButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", Modifier.weight(1f)) {
                            scope.launch { app.controller.press(RemoteButton.BACK) }
                        }
                        IconActionButton(Icons.Default.Home, "Home", Modifier.weight(1f)) {
                            scope.launch { app.controller.press(RemoteButton.HOME) }
                        }
                        IconActionButton(Icons.Default.MoreHoriz, "Menu", Modifier.weight(1f)) {
                            scope.launch { app.controller.press(RemoteButton.MENU) }
                        }
                        IconActionButton(Icons.Default.Close, "Exit", Modifier.weight(1f)) {
                            scope.launch { app.controller.press(RemoteButton.EXIT) }
                        }
                    }
                }
            }
        }
        item {
            OutlinedButton(
                onClick = { numbers = !numbers },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.Black)
            ) {
                Icon(Icons.Default.Keyboard, "Number keypad", Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (numbers) "Hide keypad" else "Number keypad")
            }
            if (numbers) {
                for (row in 0..2) {
                    Row(
                        Modifier.fillMaxWidth().padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        for (n in 1..3) {
                            val value = row * 3 + n
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        app.controller.press(
                                            RemoteButton.entries.first { it.wireName == value.toString() }
                                        )
                                    }
                                },
                                modifier = Modifier.weight(1f).height(52.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.Black)
                            ) { Text(value.toString()) }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    OutlinedButton(
                        onClick = { scope.launch { app.controller.press(RemoteButton.ZERO) } },
                        modifier = Modifier.width(76.dp).height(52.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.Black)
                    ) { Text("0") }
                }
            }
        }
        item {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(quickApps) { quick ->
                    OutlinedButton(
                        onClick = { scope.launch { app.controller.launchApp(quick.appId) } },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.Black)
                    ) { Text(quick.title) }
                }
                item {
                    OutlinedButton(onClick = {}, colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.Black)) {
                        Icon(Icons.Default.Add, null)
                        Spacer(Modifier.width(6.dp))
                        Text("Edit")
                    }
                }
            }
        }
    }

    if (inputOpen) InputDialog(app) { inputOpen = false }
}

@Composable
fun ActionButton(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        modifier = modifier.heightIn(min = 48.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.Black),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFBDBDBD)),
        shape = RoundedCornerShape(12.dp)
    ) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text)
    }
}

@Composable
fun IconActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 52.dp),
        contentPadding = PaddingValues(8.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.Black),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFBDBDBD)),
        shape = RoundedCornerShape(12.dp)
    ) {
        Icon(icon, contentDescription = description, modifier = Modifier.size(22.dp))
    }
}

@Composable
fun MuteButton(app: LgTvApplication, modifier: Modifier = Modifier, onHaptic: () -> Unit = {}) {
    var muted by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        muted = app.controller.getMuteStatus() ?: false
    }

    IconActionButton(
        icon = if (muted) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
        description = if (muted) "Unmute" else "Mute",
        modifier = modifier
    ) {
        onHaptic()
        scope.launch {
            val current = app.controller.getMuteStatus() ?: muted
            val next = !current
            if (app.controller.setMute(next)) muted = next
        }
    }
}

@Composable
fun MediaScreen(app: LgTvApplication, modifier: Modifier) {
    val scope = rememberCoroutineScope()
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            Modifier.widthIn(max = 420.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            IconActionButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", Modifier.weight(1f)) {
                scope.launch { app.controller.press(RemoteButton.BACK) }
            }
            IconActionButton(Icons.Default.Home, "Home", Modifier.weight(1f)) {
                scope.launch { app.controller.press(RemoteButton.HOME) }
            }
        }
        Row(
            Modifier.widthIn(max = 360.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            IconActionButton(Icons.Default.KeyboardArrowLeft, "Previous", Modifier.weight(1f)) {
                scope.launch { app.controller.press(RemoteButton.LEFT) }
            }
            IconActionButton(Icons.Default.Check, "Select", Modifier.weight(1f)) {
                scope.launch { app.controller.press(RemoteButton.ENTER) }
            }
            IconActionButton(Icons.Default.KeyboardArrowRight, "Next", Modifier.weight(1f)) {
                scope.launch { app.controller.press(RemoteButton.RIGHT) }
            }
        }
        Row(
            Modifier.widthIn(max = 420.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            IconActionButton(Icons.Default.SkipPrevious, "Skip back", Modifier.weight(1f)) {
                scope.launch { app.controller.press(RemoteButton.LEFT) }
            }
            IconActionButton(Icons.Default.FastRewind, "Rewind", Modifier.weight(1f)) {
                scope.launch { app.controller.rewind() }
            }
            IconActionButton(Icons.Default.PlayArrow, "Play", Modifier.weight(1f)) {
                scope.launch { app.controller.play() }
            }
        }
        Row(
            Modifier.widthIn(max = 420.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            IconActionButton(Icons.Default.Pause, "Pause", Modifier.weight(1f)) {
                scope.launch { app.controller.pause() }
            }
            IconActionButton(Icons.Default.FastForward, "Fast forward", Modifier.weight(1f)) {
                scope.launch { app.controller.fastForward() }
            }
            IconActionButton(Icons.Default.SkipNext, "Skip forward", Modifier.weight(1f)) {
                scope.launch { app.controller.press(RemoteButton.RIGHT) }
            }
        }
        Row(
            Modifier.widthIn(max = 420.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            IconActionButton(Icons.Default.VolumeDown, "Volume down", Modifier.weight(1f)) {
                scope.launch { app.controller.volumeDown() }
            }
            MuteButton(app, Modifier.weight(1f))
            IconActionButton(Icons.Default.VolumeUp, "Volume up", Modifier.weight(1f)) {
                scope.launch { app.controller.volumeUp() }
            }
        }
    }
}

@Composable
fun TrackpadScreen(app: LgTvApplication, modifier: Modifier) {
    val scope = rememberCoroutineScope()
    val sensitivity by app.settings.sensitivity.collectAsState(initial = 1f)
    val naturalScroll by app.settings.naturalScroll.collectAsState(initial = true)
    var deltaX by remember { mutableStateOf(0f) }
    var deltaY by remember { mutableStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    var scrollMode by remember { mutableStateOf(false) }

    LaunchedEffect(scrollMode) {
        while (true) {
            delay(16)
            val dx = deltaX.toInt()
            val dy = deltaY.toInt()
            if (dx != 0 || dy != 0) {
                deltaX -= dx
                deltaY -= dy
                if (scrollMode) app.controller.scroll(dx, dy)
                else app.controller.move(dx, dy, dragging)
            }
        }
    }

    Column(
        modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(if (scrollMode) "Scroll pad" else "Touchpad")
            Spacer(Modifier.weight(1f))
            OutlinedButton(
                onClick = {
                    scrollMode = !scrollMode
                    deltaX = 0f
                    deltaY = 0f
                    dragging = false
                },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.Black),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFBDBDBD)),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.SwapVert, "Toggle scroll pad")
                Spacer(Modifier.width(8.dp))
                Text(if (scrollMode) "Close scroll" else "Scroll")
            }
        }
        Box(
            Modifier.fillMaxWidth().weight(1f)
                .background(Color.White, RoundedCornerShape(18.dp))
                .border(1.dp, Color(0xFFBDBDBD), RoundedCornerShape(18.dp))
                .pointerInput(scrollMode, sensitivity, naturalScroll) {
                    detectDragGestures(
                        onDragStart = { dragging = !scrollMode },
                        onDrag = { _, drag ->
                            val direction = if (scrollMode && !naturalScroll) -1f else 1f
                            deltaX += drag.x * sensitivity * direction
                            deltaY += drag.y * sensitivity * direction
                        },
                        onDragEnd = { dragging = false; deltaX = 0f; deltaY = 0f })
                }
                .pointerInput(scrollMode) {
                    detectTapGestures(onTap = {
                        if (!scrollMode) {
                            Haptic(app).tick()
                            scope.launch { app.controller.click() }
                        }
                    })
                },
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    if (scrollMode) Icons.Default.SwapVert else Icons.Default.TouchApp,
                    contentDescription = null,
                    modifier = Modifier.size(32.dp)
                )
                Spacer(Modifier.height(8.dp))
                Text(if (scrollMode) "Swipe to scroll the TV" else "Swipe to move - tap to select")
            }
        }
        Row(
            Modifier.widthIn(max = 420.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            IconActionButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", Modifier.weight(1f)) {
                scope.launch { app.controller.press(RemoteButton.BACK) }
            }
            IconActionButton(Icons.Default.Home, "Home", Modifier.weight(1f)) {
                scope.launch { app.controller.press(RemoteButton.HOME) }
            }
            IconActionButton(Icons.Default.Check, "Select", Modifier.weight(1f)) {
                scope.launch { app.controller.press(RemoteButton.ENTER) }
            }
        }
        Row(
            Modifier.widthIn(max = 420.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            IconActionButton(Icons.Default.VolumeDown, "Volume down", Modifier.weight(1f)) {
                scope.launch { app.controller.volumeDown() }
            }
            IconActionButton(Icons.Default.VolumeUp, "Volume up", Modifier.weight(1f)) {
                scope.launch { app.controller.volumeUp() }
            }
        }
    }
}

class Haptic(private val app: LgTvApplication) {
    fun tick() {
        val vibrator = app.getSystemService(android.content.Context.VIBRATOR_SERVICE) as android.os.Vibrator
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createOneShot(12, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(12)
        }
    }
}

@Composable
fun QuickAppsDialog(app: LgTvApplication, onClose: () -> Unit) {
        val scope = rememberCoroutineScope()
        var installed by remember { mutableStateOf<List<LaunchPoint>>(emptyList()) }
        var search by remember { mutableStateOf("") }
        var quickApps by remember { mutableStateOf(emptyList<QuickApp>()) }
        LaunchedEffect(Unit) {
            installed = app.controller.listLaunchPoints()
            app.settings.quickApps.collect { quickApps = it }
        }
        AlertDialog(
            onDismissRequest = onClose,
            title = { Text("Quick Apps") },
            text = {
                Column(Modifier.height(420.dp)) {
                    OutlinedTextField(search, { search = it }, Modifier.fillMaxWidth(), label = { Text("Search") })
                    Spacer(Modifier.height(8.dp))
                    LazyColumn {
                        items(installed.filter { it.title.contains(search, ignoreCase = true) }) { launch ->
                            val selected = quickApps.any { it.appId == launch.id }
                            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                                Text(launch.title)
                                FilterChip(selected = selected, onClick = {
                                    val updated = if (selected) quickApps.filterNot { it.appId == launch.id }
                                    else if (quickApps.size < 8) quickApps + QuickApp(launch.id, launch.title, launch.iconUrl)
                                    else quickApps
                                    quickApps = updated
                                    scope.launch { app.settings.setQuickApps(updated) }
                                }, label = { Text(if (selected) "Added" else "Add") })
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = onClose) { Text("Done") } })
    }

    @Composable
    fun KeyboardDialog(app: LgTvApplication, onClose: () -> Unit) {
        var text by remember { mutableStateOf("") }
        val scope = rememberCoroutineScope()
        val syncMutex = remember { Mutex() }
        AlertDialog(
            onDismissRequest = onClose,
            title = { Text("TV keyboard") },
            text = {
                OutlinedTextField(text, { new ->
                    val old = text
                    text = new
                    val commonPrefixLength = old.indices.takeWhile { index ->
                        index < new.length && old[index] == new[index]
                    }.count()
                    val deleteCount = old.length - commonPrefixLength
                    val insertSuffix = new.substring(commonPrefixLength)
                    scope.launch {
                        syncMutex.lock()
                        try {
                            if (deleteCount > 0) app.controller.deleteCharacters(deleteCount)
                            if (insertSuffix.isNotEmpty()) app.controller.insertText(insertSuffix)
                        } finally {
                            syncMutex.unlock()
                        }
                    }
                }, Modifier.fillMaxWidth(), label = { Text("Text") })
            },
            confirmButton = {
                TextButton(onClick = { scope.launch { app.controller.enterText() }; onClose() }) { Text("Enter") }
            },
            dismissButton = { TextButton(onClick = onClose) { Text("Close") } })
    }

    @Composable
    fun InputDialog(app: LgTvApplication, onClose: () -> Unit) {
        var inputs by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
        val scope = rememberCoroutineScope()
        LaunchedEffect(Unit) { inputs = app.controller.listInputs() }
        AlertDialog(
            onDismissRequest = onClose,
            title = { Text("Switch input") },
            text = {
                LazyColumn {
                    items(inputs) { input ->
                        TextButton(onClick = { scope.launch { app.controller.switchInput(input.first) }; onClose() }) {
                            Text(input.second)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = onClose) { Text("Close") } })
    }

    @Composable
    fun SettingsDialog(app: LgTvApplication, onClose: () -> Unit) {
        val scope = rememberCoroutineScope()
        val haptics by app.settings.haptics.collectAsState(initial = true)
        val volumeKeys by app.settings.volumeKeys.collectAsState(initial = true)
        val keepOn by app.settings.keepScreenOn.collectAsState(initial = false)
        val autoConnect by app.settings.autoConnect.collectAsState(initial = true)
        val natural by app.settings.naturalScroll.collectAsState(initial = true)
        val profile = app.tvProfiles.active()
        var mac by remember(profile?.mac) { mutableStateOf(profile?.mac.orEmpty()) }
        val context = LocalContext.current

        LaunchedEffect(keepOn) {
            val activity = context as? Activity
            if (keepOn) activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            else activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }

        AlertDialog(
            onDismissRequest = onClose,
            title = { Text("Settings") },
            text = {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        SettingSwitch("Haptic feedback", haptics) { scope.launch { app.settings.setBoolean("haptics", it) } }
                        SettingSwitch("Phone volume keys", volumeKeys) { scope.launch { app.settings.setBoolean("volume_keys", it) } }
                        SettingSwitch("Keep screen on", keepOn) { scope.launch { app.settings.setBoolean("keep_screen_on", it) } }
                        SettingSwitch("Auto-connect", autoConnect) { scope.launch { app.settings.setBoolean("auto_connect", it) } }
                        SettingSwitch("Natural scroll", natural) { scope.launch { app.settings.setBoolean("natural_scroll", it) } }
                    }
                    item {
                        Text("TV details")
                        Text(profile?.name.orEmpty())
                        Text(profile?.ip.orEmpty())
                        OutlinedTextField(mac, { mac = it }, label = { Text("MAC address") })
                        Text("Protocol: ${if (profile?.secure == true) "WSS port 3001" else "WS port 3000"}")
                        Button(onClick = {
                            if (profile != null) app.tvProfiles.save(profile.copy(mac = mac.trim()))
                            scope.launch { app.controller.toast("LG Remote connected") }
                        }) { Text("Save MAC / Send test message") }
                        Spacer(Modifier.height(8.dp))
                        TextButton(onClick = {
                            app.controller.disconnect()
                            app.tvProfiles.forget()
                            onClose()
                        }) { Text("Forget TV") }
                    }
                }
            },
            confirmButton = { TextButton(onClick = onClose) { Text("Done") } })
    }

@Composable
fun SettingSwitch(label: String, checked: Boolean, onChecked: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text(label)
        Switch(checked = checked, onCheckedChange = onChecked)
    }
}
