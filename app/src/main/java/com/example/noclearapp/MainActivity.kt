package com.example.noclearapp

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.widget.ImageView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private val isPermissionGranted = mutableStateOf(false)
    private val isServiceActive = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFF3DDB85),
                    onPrimary = Color(0xFF121212),
                    surface = Color(0xFF1E1E1E),
                    background = Color(0xFF121212),
                    onBackground = Color(0xFFFFFFFF),
                    onSurface = Color(0xFFFFFFFF)
                )
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AppScreen(
                        isPermissionGranted = isPermissionGranted.value,
                        isServiceActive = isServiceActive.value,
                        onOpenSettings = { openNotificationAccessSettings() }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        isPermissionGranted.value = isNotificationServiceEnabled(this)
        isServiceActive.value = AutoClearNotificationListenerService.isServiceConnected
        AppLog.log("Main UI Resumed. Permission Granted = ${isPermissionGranted.value}, Service Active = ${isServiceActive.value}")
    }

    private fun isNotificationServiceEnabled(context: Context): Boolean {
        val pkgName = context.packageName
        val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
        if (!flat.isNullOrEmpty()) {
            val names = flat.split(":")
            for (name in names) {
                val cn = ComponentName.unflattenFromString(name)
                if (cn != null && cn.packageName == pkgName) {
                    return true
                }
            }
        }
        return false
    }

    private fun openNotificationAccessSettings() {
        try {
            AppLog.log("Directing user to Android Notification Access Settings screen...")
            val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
        } catch (e: Exception) {
            AppLog.log("ERROR opening notification settings: ${e.message}")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppScreen(
    isPermissionGranted: Boolean,
    isServiceActive: Boolean,
    onOpenSettings: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var searchQuery by remember { mutableStateOf("") }
    var appsList by remember { mutableStateOf<List<AppItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    // Reload list of apps
    fun reloadApps() {
        coroutineScope.launch {
            isLoading = true
            AppLog.log("Loading user-installed applications...")
            val loaded = withContext(Dispatchers.IO) {
                AppHelper.loadUserInstalledApps(context)
            }
            appsList = loaded
            AppLog.log("Successfully loaded ${loaded.size} user-installed apps.")
            isLoading = false
        }
    }

    // Load initial list
    LaunchedEffect(Unit) {
        reloadApps()
    }

    // Filter apps based on search query
    val filteredApps = remember(searchQuery, appsList) {
        if (searchQuery.isBlank()) {
            appsList
        } else {
            appsList.filter {
                it.appName.contains(searchQuery, ignoreCase = true) ||
                        it.packageName.contains(searchQuery, ignoreCase = true)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "NoClearApp",
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                },
                actions = {
                    IconButton(onClick = { reloadApps() }) {
                        Text("🔄", fontSize = 20.sp)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Permission Banner (if not granted)
            if (!isPermissionGranted) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = Color(0xFFD32F2F)
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Notification Access Required",
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "NoClearApp needs Notification Access to automatically scan and clear background alerts after your specified delay.",
                            color = Color.White.copy(alpha = 0.9f),
                            fontSize = 13.sp
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = onOpenSettings,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.White,
                                contentColor = Color(0xFFD32F2F)
                            ),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp)
                        ) {
                            Text("Grant Access", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                }
            }

            // Search Bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("Search user-installed apps...") },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                shape = RoundedCornerShape(12.dp),
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = Color.Gray
                )
            )

            // Content List or Loading State
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                if (isLoading) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                } else if (filteredApps.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (searchQuery.isBlank()) "No user-installed apps found." else "No matching apps found.",
                            color = Color.Gray,
                            fontSize = 15.sp
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(filteredApps, key = { it.packageName }) { appItem ->
                            AppRow(
                                appItem = appItem,
                                onToggleEnabled = { enabled ->
                                    AppHelper.saveAppEnabled(context, appItem.packageName, enabled)
                                    AppLog.log("App '${appItem.appName}' clearing toggled to: ${if (enabled) "ENABLED" else "DISABLED"}")
                                    appsList = appsList.map {
                                        if (it.packageName == appItem.packageName) it.copy(isEnabled = enabled) else it
                                    }
                                },
                                onChangeDelay = { delayValue ->
                                    AppHelper.saveAppDelay(context, appItem.packageName, delayValue)
                                    AppLog.log("App '${appItem.appName}' clearing delay updated to: $delayValue min")
                                    appsList = appsList.map {
                                        if (it.packageName == appItem.packageName) it.copy(delayMinutes = delayValue) else it
                                    }
                                }
                            )
                        }
                    }
                }
            }

            // Live Event Log Console Panel
            LiveLogConsole(
                isPermissionGranted = isPermissionGranted,
                isServiceActive = isServiceActive
            )
        }
    }
}

@Composable
fun AppRow(
    appItem: AppItem,
    onToggleEnabled: (Boolean) -> Unit,
    onChangeDelay: (Float) -> Unit
) {
    var delayText by remember(appItem.delayMinutes) {
        mutableStateOf(appItem.delayMinutes.toString())
    }
    var isError by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                // App Icon using robust wrapping ImageView
                if (appItem.icon != null) {
                    AndroidView(
                        factory = { context -> ImageView(context) },
                        update = { imageView -> imageView.setImageDrawable(appItem.icon) },
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(Color.DarkGray)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = appItem.appName.firstOrNull()?.uppercase() ?: "?",
                            color = MaterialTheme.colorScheme.onPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.width(14.dp))

                // App Title and Package Name
                Column(
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = appItem.appName,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = Color.White
                    )
                    Text(
                        text = appItem.packageName,
                        fontSize = 11.sp,
                        color = Color.LightGray
                    )
                }

                // Switch Toggle to Enable/Disable clearing
                Switch(
                    checked = appItem.isEnabled,
                    onCheckedChange = onToggleEnabled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MaterialTheme.colorScheme.primary,
                        checkedTrackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                    )
                )
            }

            // Only show delay inputs if enabled
            if (appItem.isEnabled) {
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = Color.Gray.copy(alpha = 0.3f))
                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Delay (min):",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f)
                    )

                    OutlinedTextField(
                        value = delayText,
                        onValueChange = { newValue ->
                            delayText = newValue
                            val parsed = newValue.toFloatOrNull()
                            if (parsed != null && parsed >= 0f) {
                                isError = false
                                onChangeDelay(parsed)
                            } else {
                                isError = true
                            }
                        },
                        isError = isError,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .width(90.dp)
                            .height(52.dp),
                        singleLine = true,
                        shape = RoundedCornerShape(8.dp)
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Pre-sets chips for instant verification
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Presets:",
                        fontSize = 11.sp,
                        color = Color.LightGray,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )

                    val presets = listOf(0.1f, 1.0f, 5.0f, 10.0f)
                    presets.forEach { preset ->
                        val label = if (preset == 0.1f) "6 sec" else "${preset.toInt()} min"
                        InputChip(
                            selected = appItem.delayMinutes == preset,
                            onClick = {
                                delayText = preset.toString()
                                isError = false
                                onChangeDelay(preset)
                            },
                            label = { Text(label, fontSize = 10.sp) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun LiveLogConsole(
    isPermissionGranted: Boolean,
    isServiceActive: Boolean
) {
    val logs = AppLog.logs
    val listState = rememberLazyListState()
    var enableLogs by remember { mutableStateOf(AppLog.isLoggingEnabled) }

    // Automatically scroll to the top when a new log arrives
    LaunchedEffect(logs.size) {
        if (logs.isNotEmpty()) {
            listState.animateScrollToItem(0)
        }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(230.dp)
            .padding(8.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color(0xFF0F0F0F)
        ),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, Color.Gray.copy(alpha = 0.3f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp)
        ) {
            // Log Header Row
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
            ) {
                Text(
                    text = "🖥️ Live System Logs",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.weight(1f)
                )

                // Logging Enable Switch
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(end = 8.dp)
                ) {
                    Checkbox(
                        checked = enableLogs,
                        onCheckedChange = { checked ->
                            enableLogs = checked
                            AppLog.isLoggingEnabled = checked
                            if (checked) {
                                AppLog.log("Logging enabled. Real-time background events will be captured.")
                            } else {
                                AppLog.clear()
                            }
                        },
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Enable", fontSize = 11.sp, color = Color.LightGray)
                }

                // Service Status Indicator
                Box(
                    modifier = Modifier
                        .padding(horizontal = 6.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(
                            if (isPermissionGranted && isServiceActive) Color(0x333DDB85) else Color(0x33D32F2F)
                        )
                        .border(
                            1.dp,
                            if (isPermissionGranted && isServiceActive) Color(0xFF3DDB85) else Color(0xFFD32F2F),
                            RoundedCornerShape(4.dp)
                        )
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = if (isPermissionGranted && isServiceActive) "Active" else "Inactive",
                        color = if (isPermissionGranted && isServiceActive) Color(0xFF3DDB85) else Color(0xFFD32F2F),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Clear button
                TextButton(
                    onClick = { AppLog.clear() },
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.height(28.dp)
                ) {
                    Text("Clear Logs", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                }
            }

            HorizontalDivider(color = Color.Gray.copy(alpha = 0.2f))

            // Log output console
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f)
                    .background(Color.Black)
                    .padding(4.dp)
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    items(logs) { logLine ->
                        val color = remember(logLine) {
                            when {
                                logLine.contains("SUCCESS:") || logLine.contains("CONNECTED") -> Color(0xFF3DDB85)
                                logLine.contains("ERROR:") || logLine.contains("DISCONNECTED") -> Color(0xFFD32F2F)
                                logLine.contains("Timer started") || logLine.contains("Scheduling") -> Color(0xFFE0A82E)
                                else -> Color(0xFFD3D3D3)
                            }
                        }
                        Text(
                            text = logLine,
                            color = color,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            lineHeight = 12.sp
                        )
                    }
                }

                if (!enableLogs) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Logging is disabled to eliminate runtime costs. Toggle 'Enable' above to inspect background event states.",
                            color = Color.Gray,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                } else if (logs.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Logging is active. Toggle any app or post notifications to inspect events.",
                            color = Color.Gray,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }
    }
}
