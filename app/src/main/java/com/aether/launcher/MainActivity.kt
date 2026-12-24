package com.aether.launcher

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Bundle
import android.graphics.BitmapFactory
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.viewinterop.AndroidView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class AppEntry(val label: String, val packageName: String, val icon: Drawable)
private data class AppFolder(val id: String, val name: String, val packages: Set<String>, val tint: Long)

private val defaultCategories = listOf(
    "All Apps", "Social Media", "Messengers", "Gaming", "Banking",
    "VPN", "AI", "Productivity", "Entertainment", "Utilities", "Unsorted"
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(17, 18, 27)
        window.navigationBarColor = android.graphics.Color.rgb(17, 18, 27)
        setContent { AetherApp() }
    }
}

@Composable
private fun AetherApp() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("aether_full", Context.MODE_PRIVATE) }
    var apps by remember { mutableStateOf(loadApps(context)) }
    var selectedCategory by remember { mutableStateOf("All Apps") }
    var query by remember { mutableStateOf("") }
    var tab by remember { mutableStateOf("Home") }
    var showCategoryDialog by remember { mutableStateOf(false) }
    var showFolderDialog by remember { mutableStateOf(false) }
    var editingApp by remember { mutableStateOf<AppEntry?>(null) }
    var editingFolder by remember { mutableStateOf<AppFolder?>(null) }
    var customCategories by remember {
        mutableStateOf(prefs.getStringSet("categories", emptySet())?.toList() ?: emptyList())
    }
    var folders by remember { mutableStateOf(readFolders(prefs)) }
    var adaptive by remember { mutableStateOf(prefs.getBoolean("adaptive", true)) }
    var darkManual by remember { mutableStateOf(prefs.getBoolean("dark", true)) }

    val isDark = if (adaptive) {
        val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        hour < 7 || hour >= 19
    } else darkManual
    val bg = if (isDark) Color(0xFF10111B) else Color(0xFFF2F3FA)
    val surface = if (isDark) Color(0xFF202236) else Color.White
    val surface2 = if (isDark) Color(0xFF292B43) else Color(0xFFE7E9F4)
    val fg = if (isDark) Color(0xFFF5F4FF) else Color(0xFF191A29)
    val muted = if (isDark) Color(0xFFAAAAC2) else Color(0xFF686A7C)
    val accent = Color(0xFFA99BFF)

    val iconPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        val app = editingApp
        if (uri != null && app != null) {
            try {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) { }
            prefs.edit().putString("icon:${app.packageName}", uri.toString()).apply()
            editingApp = null
        }
    }

    MaterialTheme(colorScheme = if (isDark) darkColorScheme(
        background = bg, surface = surface, onSurface = fg, primary = accent
    ) else lightColorScheme(background = bg, surface = surface, onSurface = fg, primary = Color(0xFF6254B8))) {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(bg, if (isDark) Color(0xFF1A1B2B) else Color(0xFFE9EAF5))))) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 18.dp)) {
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("A E T H E R", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                        Text(if (tab == "Home") "Your space, reimagined." else "App universe", color = fg, fontSize = 25.sp, fontWeight = FontWeight.SemiBold)
                    }
                    IconButton(onClick = { apps = loadApps(context) }) {
                        Icon(Icons.Default.Refresh, null, tint = muted)
                    }
                    IconButton(onClick = { tab = "Settings" }) {
                        Icon(Icons.Default.Tune, null, tint = muted)
                    }
                }

                AnimatedContent(targetState = tab, label = "main-tabs") { current ->
                    when (current) {
                        "Home" -> HomePage(
                            apps, folders, prefs, surface, surface2, fg, muted, accent,
                            onOpen = { launchApp(context, it.packageName) },
                            onFolder = { editingFolder = it },
                            onCreateFolder = { showFolderDialog = true },
                            onAllApps = { tab = "Apps" }
                        )
                        "Apps" -> AppsPage(
                            apps, selectedCategory, customCategories, query, prefs, surface, surface2, fg, muted, accent,
                            onCategory = { selectedCategory = it },
                            onQuery = { query = it },
                            onApp = { editingApp = it },
                            onOpen = { launchApp(context, it.packageName) },
                            onAddCategory = { showCategoryDialog = true }
                        )
                        else -> SettingsPage(
                            adaptive, darkManual, surface, surface2, fg, muted, accent,
                            onAdaptive = { adaptive = it; prefs.edit().putBoolean("adaptive", it).apply() },
                            onDark = { darkManual = it; prefs.edit().putBoolean("dark", it).apply() },
                            onRefresh = { apps = loadApps(context) }
                        )
                    }
                }

                Spacer(Modifier.weight(1f))
                NavigationBar(containerColor = surface.copy(alpha = .94f), tonalElevation = 0.dp) {
                    listOf("Home" to Icons.Default.Home, "Apps" to Icons.Default.Apps, "Settings" to Icons.Default.Settings).forEach { (name, icon) ->
                        NavigationBarItem(
                            selected = tab == name,
                            onClick = { tab = name },
                            icon = { Icon(icon, null) },
                            label = { Text(name, fontSize = 10.sp) },
                            colors = NavigationBarItemDefaults.colors(selectedIconColor = accent, indicatorColor = surface2, unselectedIconColor = muted, selectedTextColor = fg, unselectedTextColor = muted)
                        )
                    }
                }
            }

            if (showCategoryDialog) {
                NameDialog("Create category", "Category name", onDismiss = { showCategoryDialog = false }) { name ->
                    customCategories = (customCategories + name).distinct()
                    prefs.edit().putStringSet("categories", customCategories.toSet()).apply()
                    selectedCategory = name
                    showCategoryDialog = false
                }
            }
            if (showFolderDialog) {
                FolderCreateDialog(apps, surface, fg, accent, onDismiss = { showFolderDialog = false }) { name, selected ->
                    val folder = AppFolder(System.currentTimeMillis().toString(), name, selected, 0xFF7466C8)
                    folders = folders + folder
                    writeFolders(prefs, folders)
                    showFolderDialog = false
                }
            }
            editingApp?.let { app ->
                AppOptionsDialog(
                    app, (defaultCategories.drop(1) + customCategories).distinct(), prefs, surface, fg, muted, accent,
                    onDismiss = { editingApp = null },
                    onCategoryChanged = { cat ->
                        prefs.edit().putString("cat:${app.packageName}", cat).apply()
                        editingApp = null
                    },
                    onChangeIcon = { iconPicker.launch(arrayOf("image/png", "image/jpeg", "image/webp")) },
                    onResetIcon = {
                        prefs.edit().remove("icon:${app.packageName}").apply()
                        editingApp = null
                    }
                )
            }
            editingFolder?.let { folder ->
                FolderDialog(folder, apps, surface, fg, muted, accent,
                    onDismiss = { editingFolder = null },
                    onSave = { updated ->
                        folders = folders.map { if (it.id == updated.id) updated else it }
                        writeFolders(prefs, folders)
                        editingFolder = null
                    },
                    onDelete = {
                        folders = folders.filterNot { it.id == folder.id }
                        writeFolders(prefs, folders)
                        editingFolder = null
                    },
                    onLaunch = { launchApp(context, it) }
                )
            }
        }
    }
}

@Composable
private fun HomePage(
    apps: List<AppEntry>, folders: List<AppFolder>, prefs: android.content.SharedPreferences,
    surface: Color, surface2: Color, fg: Color, muted: Color, accent: Color,
    onOpen: (AppEntry) -> Unit, onFolder: (AppFolder) -> Unit, onCreateFolder: () -> Unit, onAllApps: () -> Unit
) {
    val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
    val greeting = when (hour) { in 5..11 -> "Good morning"; in 12..17 -> "Good afternoon"; else -> "Good evening" }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 22.dp)) {
        Surface(shape = RoundedCornerShape(28.dp), color = surface.copy(alpha = .92f), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp)) {
                Text(greeting.uppercase(), color = accent, fontSize = 10.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
                Text(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date()), color = fg, fontSize = 48.sp, fontWeight = FontWeight.Light)
                Text(SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(Date()), color = muted, fontSize = 13.sp)
                Spacer(Modifier.height(18.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${apps.size} apps in your universe", color = fg, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Text("OPEN APP LIBRARY  ↗", color = accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { onAllApps() })
                }
            }
        }
        Spacer(Modifier.height(22.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("YOUR SPACES", color = fg, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, modifier = Modifier.weight(1f))
            Text("+ NEW FOLDER", color = accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { onCreateFolder() })
        }
        Spacer(Modifier.height(12.dp))
        if (folders.isEmpty()) {
            Surface(color = surface.copy(alpha = .7f), shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth().clickable { onCreateFolder() }) {
                Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.CreateNewFolder, null, tint = accent, modifier = Modifier.size(28.dp))
                    Spacer(Modifier.height(8.dp))
                    Text("Create your first spatial folder", color = fg, fontSize = 13.sp)
                    Text("Group your favorite apps into custom spaces", color = muted, fontSize = 11.sp)
                }
            }
        } else {
            folders.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEach { folder ->
                        Surface(color = surface, shape = RoundedCornerShape(22.dp), modifier = Modifier.weight(1f).clickable { onFolder(folder) }.animateContentSize()) {
                            Column(Modifier.padding(14.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.FolderSpecial, null, tint = Color(folder.tint), modifier = Modifier.size(22.dp))
                                    Spacer(Modifier.weight(1f))
                                    Text("${folder.packages.size}", color = muted, fontSize = 10.sp)
                                }
                                Spacer(Modifier.height(12.dp))
                                Text(folder.name, color = fg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("Tap to open space", color = muted, fontSize = 10.sp)
                            }
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
                Spacer(Modifier.height(10.dp))
            }
        }
        Spacer(Modifier.height(12.dp))
        Text("FAVORITES", color = fg, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        Spacer(Modifier.height(10.dp))
        val favorites = apps.filter { prefs.getBoolean("fav:${it.packageName}", false) }.take(8)
        if (favorites.isEmpty()) {
            Text("Long-press any app in App Library to customize it and mark favorites.", color = muted, fontSize = 11.sp)
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                favorites.take(4).forEach { app ->
                    Column(Modifier.weight(1f).clickable { onOpen(app) }, horizontalAlignment = Alignment.CenterHorizontally) {
                        AppIcon(app, prefs, 34.dp)
                        Spacer(Modifier.height(5.dp))
                        Text(app.label, color = fg, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun AppsPage(
    apps: List<AppEntry>, selected: String, custom: List<String>, query: String,
    prefs: android.content.SharedPreferences, surface: Color, surface2: Color, fg: Color, muted: Color, accent: Color,
    onCategory: (String) -> Unit, onQuery: (String) -> Unit, onApp: (AppEntry) -> Unit, onOpen: (AppEntry) -> Unit, onAddCategory: () -> Unit
) {
    val categories = (defaultCategories + custom).distinct()
    val visible = apps.filter { app ->
        val q = query.isBlank() || app.label.contains(query, true) || app.packageName.contains(query, true)
        val cat = prefs.getString("cat:${app.packageName}", null) ?: guessCategory(app)
        q && (selected == "All Apps" || cat == selected)
    }
    Column(Modifier.fillMaxWidth().padding(top = 16.dp)) {
        Surface(color = surface, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(horizontal = 14.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Search, null, tint = muted)
                Spacer(Modifier.width(10.dp))
                BasicTextField(value = query, onValueChange = onQuery, singleLine = true,
                    modifier = Modifier.weight(1f).padding(vertical = 13.dp),
                    textStyle = androidx.compose.ui.text.TextStyle(color = fg, fontSize = 14.sp),
                    decorationBox = { inner ->
                        if (query.isEmpty()) Text("Search apps...", color = muted, fontSize = 14.sp)
                        inner()
                    })
                if (query.isNotEmpty()) IconButton(onClick = { onQuery("") }) { Icon(Icons.Default.Close, null, tint = muted) }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                categories.forEach { category ->
                    FilterChip(selected = selected == category, onClick = { onCategory(category) }, label = { Text(category, fontSize = 10.sp) })
                }
            }
            IconButton(onClick = onAddCategory) { Icon(Icons.Default.AddCircle, null, tint = accent) }
        }
        Spacer(Modifier.height(8.dp))
        Text("${visible.size} APPLICATIONS", color = muted, fontSize = 10.sp, letterSpacing = 1.5.sp)
        Spacer(Modifier.height(8.dp))
        LazyVerticalGrid(columns = GridCells.Adaptive(104.dp), contentPadding = PaddingValues(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
            items(visible, key = { it.packageName }) { app ->
                AppTile(app, prefs, surface, fg, muted, onOpen = { onOpen(app) }, onLong = { onApp(app) })
            }
        }
    }
}

@Composable
private fun AppTile(app: AppEntry, prefs: android.content.SharedPreferences, surface: Color, fg: Color, muted: Color, onOpen: () -> Unit, onLong: () -> Unit) {
    Surface(color = surface, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth().height(91.dp).animateContentSize().pointerInput(app.packageName) {
        detectTapGestures(onTap = { onOpen() }, onLongPress = { onLong() })
    }) {
        Column(Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            AppIcon(app, prefs, 31.dp)
            Spacer(Modifier.height(7.dp))
            Text(app.label, color = fg, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun AppIcon(app: AppEntry, prefs: android.content.SharedPreferences, size: androidx.compose.ui.unit.Dp) {
    val context = LocalContext.current
    val uri = prefs.getString("icon:${app.packageName}", null)?.let { Uri.parse(it) }
    val bitmap = remember(uri) {
        try {
            uri?.let { selected ->
                context.contentResolver.openInputStream(selected)?.use { stream ->
                    BitmapFactory.decodeStream(stream)
                }
            }
        } catch (_: Exception) { null }
    }
    if (bitmap != null) {
        androidx.compose.foundation.Image(bitmap.asImageBitmap(), null, Modifier.size(size).clip(RoundedCornerShape(10.dp)))
    } else {
        AndroidView(factory = { ctx ->
            android.widget.ImageView(ctx).apply { setImageDrawable(app.icon); scaleType = android.widget.ImageView.ScaleType.FIT_CENTER }
        }, modifier = Modifier.size(size))
    }
}

@Composable
private fun AppOptionsDialog(
    app: AppEntry, categories: List<String>, prefs: android.content.SharedPreferences,
    surface: Color, fg: Color, muted: Color, accent: Color,
    onDismiss: () -> Unit, onCategoryChanged: (String) -> Unit, onChangeIcon: () -> Unit, onResetIcon: () -> Unit
) {
    var favorite by remember { mutableStateOf(prefs.getBoolean("fav:${app.packageName}", false)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = surface,
        title = { Text(app.label, color = fg) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("APP CUSTOMIZATION", color = accent, fontSize = 10.sp, letterSpacing = 1.5.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Favorite on Home", color = fg, modifier = Modifier.weight(1f), fontSize = 13.sp)
                    Switch(checked = favorite, onCheckedChange = {
                        favorite = it; prefs.edit().putBoolean("fav:${app.packageName}", it).apply()
                    })
                }
                Text("MOVE TO CATEGORY", color = muted, fontSize = 10.sp)
                categories.forEach { category ->
                    Text(category, color = fg, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { onCategoryChanged(category) }.padding(9.dp), fontSize = 12.sp)
                }
            }
        },
        confirmButton = { TextButton(onClick = onChangeIcon) { Text("Change icon") } },
        dismissButton = {
            Row {
                TextButton(onClick = onResetIcon) { Text("Reset icon") }
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        }
    )
}

@Composable
private fun FolderCreateDialog(apps: List<AppEntry>, surface: Color, fg: Color, accent: Color, onDismiss: () -> Unit, onCreate: (String, Set<String>) -> Unit) {
    var name by remember { mutableStateOf("") }
    val selected = remember { mutableStateListOf<String>() }
    Dialog(onDismissRequest = onDismiss) {
        Surface(color = surface, shape = RoundedCornerShape(26.dp), modifier = Modifier.fillMaxWidth().heightIn(max = 600.dp)) {
            Column(Modifier.padding(18.dp)) {
                Text("Create spatial folder", color = fg, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Folder name") }, singleLine = true)
                Spacer(Modifier.height(8.dp))
                Text("ADD APPLICATIONS", color = accent, fontSize = 10.sp, letterSpacing = 1.sp)
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    apps.forEach { app ->
                        Row(Modifier.fillMaxWidth().clickable {
                            if (selected.contains(app.packageName)) selected.remove(app.packageName) else selected.add(app.packageName)
                        }.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = selected.contains(app.packageName), onCheckedChange = {
                                if (it) selected.add(app.packageName) else selected.remove(app.packageName)
                            })
                            Text(app.label, color = fg, fontSize = 12.sp)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Button(onClick = { if (name.isNotBlank()) onCreate(name.trim(), selected.toSet()) }, enabled = name.isNotBlank()) { Text("Create") }
                }
            }
        }
    }
}

@Composable
private fun FolderDialog(folder: AppFolder, apps: List<AppEntry>, surface: Color, fg: Color, muted: Color, accent: Color, onDismiss: () -> Unit, onSave: (AppFolder) -> Unit, onDelete: () -> Unit, onLaunch: (String) -> Unit) {
    var name by remember(folder.id) { mutableStateOf(folder.name) }
    val selected = remember(folder.id) { mutableStateListOf<String>().also { it.addAll(folder.packages) } }
    Dialog(onDismissRequest = onDismiss) {
        Surface(color = surface, shape = RoundedCornerShape(26.dp), modifier = Modifier.fillMaxWidth().heightIn(max = 620.dp)) {
            Column(Modifier.padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.FolderSpecial, null, tint = accent)
                    Spacer(Modifier.width(8.dp))
                    Text("Spatial folder", color = fg, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Folder name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                Text("TAP AN APP TO OPEN · CHECK TO ADD/REMOVE", color = muted, fontSize = 9.sp)
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    apps.forEach { app ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = selected.contains(app.packageName), onCheckedChange = {
                                if (it) selected.add(app.packageName) else selected.remove(app.packageName)
                            })
                            Text(app.label, color = fg, fontSize = 12.sp, modifier = Modifier.weight(1f).clickable { onLaunch(app.packageName) })
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = onDelete) { Text("Delete", color = Color(0xFFE68191)) }
                    Row {
                        TextButton(onClick = onDismiss) { Text("Cancel") }
                        Button(onClick = { onSave(folder.copy(name = name.ifBlank { folder.name }, packages = selected.toSet())) }) { Text("Save") }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsPage(adaptive: Boolean, dark: Boolean, surface: Color, surface2: Color, fg: Color, muted: Color, accent: Color, onAdaptive: (Boolean) -> Unit, onDark: (Boolean) -> Unit, onRefresh: () -> Unit) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("PERSONALIZATION", color = accent, fontSize = 11.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
        Surface(color = surface, shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Adaptive appearance", color = fg, fontWeight = FontWeight.SemiBold)
                        Text("Automatically switch between day and night palettes", color = muted, fontSize = 11.sp)
                    }
                    Switch(checked = adaptive, onCheckedChange = onAdaptive)
                }
                AnimatedVisibility(!adaptive) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Dark theme", color = fg, modifier = Modifier.weight(1f))
                        Switch(checked = dark, onCheckedChange = onDark)
                    }
                }
            }
        }
        Surface(color = surface, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth().clickable { onRefresh() }) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Refresh, null, tint = accent)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("Refresh app library", color = fg, fontWeight = FontWeight.SemiBold)
                    Text("Rescan installed launchable applications", color = muted, fontSize = 11.sp)
                }
            }
        }
        Surface(color = surface, shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.padding(16.dp)) {
                Text("AETHER LAUNCHER", color = fg, fontWeight = FontWeight.Bold)
                Text("Version 1.0.0", color = muted, fontSize = 11.sp)
                Text("Spatial folders · Custom categories · Per-app icons · Adaptive theme · Compact app grid", color = muted, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun NameDialog(title: String, hint: String, onDismiss: () -> Unit, onCreate: (String) -> Unit) {
    var value by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(value = value, onValueChange = { value = it }, label = { Text(hint) }, singleLine = true) },
        confirmButton = { TextButton(onClick = { if (value.isNotBlank()) onCreate(value.trim()) }, enabled = value.isNotBlank()) { Text("Create") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

private fun loadApps(context: Context): List<AppEntry> {
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return context.packageManager.queryIntentActivities(intent, PackageManager.MATCH_ALL)
        .mapNotNull { info ->
            val pkg = info.activityInfo.packageName
            if (pkg == context.packageName) null else AppEntry(
                info.loadLabel(context.packageManager).toString(), pkg, info.loadIcon(context.packageManager)
            )
        }.distinctBy { it.packageName }.sortedBy { it.label.lowercase(Locale.getDefault()) }
}

private fun guessCategory(app: AppEntry): String {
    val p = app.packageName.lowercase()
    val n = app.label.lowercase()
    return when {
        listOf("instagram", "facebook", "tiktok", "snapchat", "pinterest", "twitter").any { p.contains(it) || n.contains(it) } -> "Social Media"
        listOf("telegram", "whatsapp", "signal", "messenger", "discord").any { p.contains(it) || n.contains(it) } -> "Messengers"
        p.contains("game") || n.contains("game") -> "Gaming"
        listOf("bank", "wallet", "payment").any { p.contains(it) || n.contains(it) } -> "Banking"
        listOf("vpn", "wireguard", "openvpn").any { p.contains(it) || n.contains(it) } -> "VPN"
        listOf("chatgpt", "gemini", "copilot", "claude").any { p.contains(it) || n.contains(it) } -> "AI"
        listOf("youtube", "netflix", "spotify", "video", "music").any { p.contains(it) || n.contains(it) } -> "Entertainment"
        else -> "Unsorted"
    }
}

private fun launchApp(context: Context, packageName: String) {
    val intent = context.packageManager.getLaunchIntentForPackage(packageName)
    if (intent != null) context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

private fun readFolders(prefs: android.content.SharedPreferences): List<AppFolder> {
    val raw = prefs.getStringSet("folders", emptySet()) ?: emptySet()
    return raw.mapNotNull { entry ->
        val parts = entry.split("|")
        if (parts.size < 4) null else AppFolder(parts[0], parts[1], parts[3].split(",").filter { it.isNotBlank() }.toSet(), parts[2].toLongOrNull() ?: 0xFF7466C8)
    }
}

private fun writeFolders(prefs: android.content.SharedPreferences, folders: List<AppFolder>) {
    val raw = folders.map { "${it.id}|${it.name.replace("|", "")}|${it.tint}|${it.packages.joinToString(",")}" }.toSet()
    prefs.edit().putStringSet("folders", raw).apply()
}
