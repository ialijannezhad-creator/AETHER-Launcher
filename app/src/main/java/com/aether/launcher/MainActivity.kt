package com.aether.launcher

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import android.app.role.RoleManager
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private data class AppEntry(val label: String, val packageName: String, val icon: Drawable)
private data class DockItem(val label: String, val packageName: String)

private val ink = Color(0xFFF7F5FF)
private val muted = Color(0xFFCBC7D8)
private val accent = Color(0xFFC5B5FF)
private val glass = Color(0xAA171521)
private val glassStrong = Color(0xE8171521)

private data class IconCacheKey(val packageName: String, val uri: String?)
private val iconCache = object : LruCache<IconCacheKey, Bitmap>(6 * 1024) {
    override fun sizeOf(key: IconCacheKey, value: Bitmap): Int = value.byteCount / 1024
}

class MainActivity : ComponentActivity() {
    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawableResource(android.R.color.transparent)
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        window.decorView.systemUiVisibility =
            android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            android.view.View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        setContent { AetherHome() }
    }
}

@Composable
private fun AetherHome() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("aether_home", Context.MODE_PRIVATE) }
    var apps by remember { mutableStateOf<List<AppEntry>>(emptyList()) }
    var reloadToken by remember { mutableStateOf(0) }
    LaunchedEffect(reloadToken) { apps = withContext(Dispatchers.IO) { loadApps(context) } }
    var drawer by remember { mutableStateOf(false) }
    var setupDone by rememberSaveable { mutableStateOf(prefs.getBoolean("setup_done", false)) }
    var defaultHome by remember { mutableStateOf(isAetherDefault(context)) }
    val defaultHomeLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        defaultHome = isAetherDefault(context)
        if (defaultHome) { setupDone = true; prefs.edit().putBoolean("setup_done", true).apply() }
    }
    fun askForDefaultHome() {
        try {
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                val manager = context.getSystemService(RoleManager::class.java)
                if (manager != null && manager.isRoleAvailable(RoleManager.ROLE_HOME)) defaultHomeLauncher.launch(manager.createRequestRoleIntent(RoleManager.ROLE_HOME))
                else defaultHomeLauncher.launch(Intent(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
            } else defaultHomeLauncher.launch(Intent(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
        } catch (_: Exception) {
            try { context.startActivity(Intent(android.provider.Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
        }
    }
    var settings by remember { mutableStateOf(false) }
    var folderDialog by remember { mutableStateOf(false) }
    var editingApp by remember { mutableStateOf<AppEntry?>(null) }
    var search by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("All") }
    var folderName by remember { mutableStateOf("") }
    var folderApps by remember { mutableStateOf(setOf<String>()) }
    var folders by remember { mutableStateOf(prefs.getStringSet("folders", emptySet())?.toList() ?: emptyList()) }
    var customCategories by remember { mutableStateOf(prefs.getStringSet("categories", emptySet())?.toList() ?: emptyList()) }

    val iconPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        val app = editingApp
        if (uri != null && app != null) {
            try { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {}
            prefs.edit().putString("icon:${app.packageName}", uri.toString()).apply()
        }
        editingApp = null
    }

    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    val time = remember { mutableStateOf(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())) }
    LaunchedEffect(Unit) {
        while (true) {
            time.value = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
            kotlinx.coroutines.delay(15000)
        }
    }

    Box(
        Modifier.fillMaxSize()
            .background(Color.Transparent)
            .pointerInput(drawer) {
                var total = 0f
                detectVerticalDragGestures(
                    onDragStart = { total = 0f },
                    onVerticalDrag = { change, amount -> total += amount; if (kotlin.math.abs(total) > 65f) { if (total < 0) drawer = true else if (drawer) drawer = false; total = 0f; change.consume() } }
                )
            }
    ) {
        // Only a subtle scrim: the Android system wallpaper remains the actual background.
        Box(Modifier.fillMaxSize().background(Color(0x18000000)))
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                .padding(horizontal = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(Date()).uppercase(Locale.getDefault()),
                        color = muted, fontSize = 11.sp, letterSpacing = 1.4.sp, fontWeight = FontWeight.Medium)
                    Text(time.value, color = ink, fontSize = 58.sp, fontWeight = FontWeight.ExtraLight, letterSpacing = (-2).sp)
                }
                IconButton(onClick = { settings = true }, modifier = Modifier.size(46.dp).background(glass, CircleShape)) {
                    Icon(Icons.Default.Tune, null, tint = ink)
                }
            }

            Spacer(Modifier.height(30.dp))
            Text("FAVORITES", Modifier.fillMaxWidth(), color = muted, fontSize = 10.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(14.dp))
            val favorites = apps.filter { prefs.getBoolean("fav:${it.packageName}", false) }.take(8)
            if (favorites.isNotEmpty()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    favorites.take(4).forEach { app ->
                        HomeApp(app, prefs, Modifier.weight(1f)) { launch(context, app.packageName) }
                    }
                }
            } else {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(glass).clickable { drawer = true }.padding(17.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.AddCircleOutline, null, tint = accent)
                    Spacer(Modifier.width(12.dp))
                    Text("Add apps to your home screen", color = ink, fontSize = 13.sp)
                }
            }

            Spacer(Modifier.height(24.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("FOLDERS", color = muted, fontSize = 10.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text("+ CREATE", color = accent, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(30.dp)).clickable { folderDialog = true }.padding(8.dp))
            }
            Spacer(Modifier.height(10.dp))
            if (folders.isNotEmpty()) {
                folders.take(6).chunked(2).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { raw ->
                            val parts = raw.split("|")
                            val name = parts.firstOrNull() ?: "Folder"
                            val pkgs = parts.getOrNull(1)?.split(",")?.filter { it.isNotBlank() } ?: emptyList()
                            Row(Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).background(glass).clickable { folderName = name; folderApps = pkgs.toSet(); folderDialog = true }.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Folder, null, tint = accent, modifier = Modifier.size(25.dp))
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(name, color = ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                    Text("${pkgs.size} apps", color = muted, fontSize = 10.sp)
                                }
                            }
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(9.dp))
                }
            } else {
                Text("Your app spaces will appear here", color = muted, fontSize = 12.sp, modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp))
            }

            Spacer(Modifier.weight(1f))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(glassStrong).padding(horizontal = 14.dp, vertical = 13.dp),
                horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                val dock = apps.filter { prefs.getBoolean("dock:${it.packageName}", false) }.take(4)
                if (dock.isNotEmpty()) dock.forEach { app ->
                    Box(Modifier.size(48.dp).clickable { launch(context, app.packageName) }, contentAlignment = Alignment.Center) {
                        AppIcon(app, prefs, 34.dp)
                    }
                } else {
                    IconButton(onClick = { drawer = true }) { Icon(Icons.Default.Apps, null, tint = ink, modifier = Modifier.size(25.dp)) }
                    IconButton(onClick = { settings = true }) { Icon(Icons.Default.Settings, null, tint = ink, modifier = Modifier.size(24.dp)) }
                    IconButton(onClick = { drawer = true }) { Icon(Icons.Default.Search, null, tint = ink, modifier = Modifier.size(24.dp)) }
                }
                Box(Modifier.size(48.dp).clip(CircleShape).background(Color(0x33C5B5FF)).clickable { drawer = !drawer }, contentAlignment = Alignment.Center) {
                    Icon(if (drawer) Icons.Default.Close else Icons.Default.KeyboardArrowUp, null, tint = accent, modifier = Modifier.size(27.dp))
                }
            }
            Spacer(Modifier.height(10.dp))
            Text("SWIPE UP FOR APPS", color = Color(0xBFFFFFFF), fontSize = 9.sp, letterSpacing = 2.sp)
            Spacer(Modifier.height(8.dp))
        }

        AnimatedVisibility(
            visible = drawer,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(tween(300, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(180)),
            exit = slideOutVertically(tween(240, easing = FastOutSlowInEasing)) { it } + fadeOut(tween(150))
        ) {
            Column(
                Modifier.fillMaxWidth().fillMaxHeight(.88f)
                    .clip(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp))
                    .background(Color(0xF2171622))
                    .padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 8.dp)
            ) {
                Box(Modifier.width(38.dp).height(4.dp).clip(CircleShape).background(Color(0x66FFFFFF)).align(Alignment.CenterHorizontally))
                Spacer(Modifier.height(17.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("APP LIBRARY", color = accent, fontSize = 10.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
                        Text("${apps.size} apps", color = ink, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                    }
                    IconButton(onClick = { reloadToken++ }) { Icon(Icons.Default.Refresh, null, tint = muted) }
                    IconButton(onClick = { drawer = false }) { Icon(Icons.Default.Close, null, tint = muted) }
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFF2A2837)).padding(horizontal = 13.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Search, null, tint = muted)
                    Spacer(Modifier.width(9.dp))
                    BasicTextField(search, { search = it }, Modifier.weight(1f), singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(color = ink, fontSize = 14.sp),
                        decorationBox = { inner -> if (search.isEmpty()) Text("Search all apps", color = muted, fontSize = 14.sp); inner() })
                    if (search.isNotEmpty()) Icon(Icons.Default.Close, null, tint = muted, modifier = Modifier.clickable { search = "" })
                }
                Spacer(Modifier.height(11.dp))
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    (listOf("All", "Social", "Games", "Media", "Tools") + customCategories).forEach { cat ->
                        FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(cat, fontSize = 11.sp) })
                    }
                    Text("+", color = accent, fontSize = 20.sp, modifier = Modifier.clickable {
                        customCategories = (customCategories + "New").distinct()
                        prefs.edit().putStringSet("categories", customCategories.toSet()).apply()
                    }.padding(horizontal = 8.dp))
                }
                Spacer(Modifier.height(8.dp))
                val shown = apps.filter { app ->
                    val q = search.isBlank() || app.label.contains(search, true)
                    val cat = prefs.getString("cat:${app.packageName}", null) ?: categoryGuess(app)
                    q && (category == "All" || cat == category)
                }
                LazyVerticalGrid(columns = GridCells.Adaptive(76.dp), modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 20.dp), horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(shown, key = { it.packageName }) { app ->
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                            .clickable { launch(context, app.packageName) }
                            .pointerInput(app.packageName) { detectTapGestures(onLongPress = { editingApp = app }) }
                            .padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            AppIcon(app, prefs, 39.dp)
                            Spacer(Modifier.height(6.dp))
                            Text(app.label, color = ink, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                Text("Long press an app to customize it", color = muted, fontSize = 10.sp, modifier = Modifier.align(Alignment.CenterHorizontally).padding(5.dp))
            }
        }

        if (settings) {
            Dialog(onDismissRequest = { settings = false }) {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(glassStrong).padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("AETHER SETTINGS", color = accent, fontSize = 12.sp, letterSpacing = 2.sp, modifier = Modifier.weight(1f))
                        IconButton(onClick = { settings = false }) { Icon(Icons.Default.Close, null, tint = ink) }
                    }
                    Text("Home screen", color = ink, fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(14.dp))
                    SettingRow("Refresh installed apps", "Update the app library") { reloadToken++; settings = false }
                    SettingRow("Choose dock apps", "Long-press an app in the library to customize") { settings = false; drawer = true }
                    SettingRow(if (defaultHome) "AETHER is the default launcher" else "Set AETHER as default", "Choose which app opens when you press Home") { askForDefaultHome() }
                    SettingRow("Change default launcher", "Switch back to One UI Home or another launcher") { try { context.startActivity(Intent(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)) } catch (_: Exception) { askForDefaultHome() } }
                    SettingRow("Wallpaper", "Uses your current Android wallpaper") { settings = false }
                    SettingRow("About AETHER", "AETHER Launcher · Android") { }
                }
            }
        }

        if (!setupDone) {
            Box(Modifier.fillMaxSize().background(Color(0xF20C0B12)).padding(24.dp), contentAlignment = Alignment.Center) {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(Color(0xFF1B1927)).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(86.dp).clip(RoundedCornerShape(26.dp)).background(Color(0xFF302747)), contentAlignment = Alignment.Center) { Icon(Icons.Default.Layers, null, tint = accent, modifier = Modifier.size(48.dp)) }
                    Spacer(Modifier.height(20.dp))
                    Text("WELCOME TO AETHER", color = accent, fontSize = 11.sp, letterSpacing = 2.2.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(9.dp))
                    Text("Your home. Reimagined.", color = ink, fontSize = 25.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(10.dp))
                    Text("Set AETHER as your default home app to use your wallpaper, app spaces, folders and dock whenever you press Home.", color = muted, fontSize = 13.sp, lineHeight = 20.sp)
                    Spacer(Modifier.height(22.dp))
                    Button(onClick = { askForDefaultHome() }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) { Text("SET AS DEFAULT LAUNCHER") }
                    TextButton(onClick = { setupDone = true; prefs.edit().putBoolean("setup_done", true).apply() }) { Text("Explore first", color = muted) }
                }
            }
        }

        if (folderDialog) {
            Dialog(onDismissRequest = { folderDialog = false }) {
                Column(Modifier.fillMaxWidth().heightIn(max = 570.dp).clip(RoundedCornerShape(26.dp)).background(glassStrong).padding(18.dp)) {
                    Text(if (folderName.isBlank()) "Create folder" else "Edit folder", color = ink, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(folderName, { folderName = it }, label = { Text("Folder name") }, singleLine = true)
                    Text("Choose apps", color = accent, fontSize = 11.sp, modifier = Modifier.padding(vertical = 8.dp))
                    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                        apps.forEach { app ->
                            Row(Modifier.fillMaxWidth().clickable { folderApps = if (folderApps.contains(app.packageName)) folderApps - app.packageName else folderApps + app.packageName }.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(folderApps.contains(app.packageName), { checked -> folderApps = if (checked) folderApps + app.packageName else folderApps - app.packageName })
                                Text(app.label, color = ink, fontSize = 12.sp)
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { folderDialog = false; folderName = ""; folderApps = emptySet() }) { Text("Cancel") }
                        Button(onClick = {
                            if (folderName.isNotBlank()) {
                                val raw = "${folderName.trim()}|${folderApps.joinToString(",")}"
                                folders = (folders.filterNot { it.substringBefore("|") == folderName } + raw).take(8)
                                prefs.edit().putStringSet("folders", folders.toSet()).apply()
                            }
                            folderDialog = false; folderName = ""; folderApps = emptySet()
                        }) { Text("Save") }
                    }
                }
            }
        }

        editingApp?.let { app ->
            AlertDialog(onDismissRequest = { editingApp = null }, containerColor = Color(0xFF242231),
                title = { Text(app.label, color = ink) },
                text = { Column {
                    Text("Choose an action", color = muted, fontSize = 12.sp)
                    Text("Add to favorites", color = ink, modifier = Modifier.fillMaxWidth().clickable { prefs.edit().putBoolean("fav:${app.packageName}", true).apply(); editingApp = null }.padding(vertical = 12.dp))
                    Text("Add to dock", color = ink, modifier = Modifier.fillMaxWidth().clickable { prefs.edit().putBoolean("dock:${app.packageName}", true).apply(); editingApp = null }.padding(vertical = 12.dp))
                    Text("Change icon", color = accent, modifier = Modifier.fillMaxWidth().clickable { iconPicker.launch(arrayOf("image/*")) }.padding(vertical = 12.dp))
                    Text("Remove from favorites/dock", color = ink, modifier = Modifier.fillMaxWidth().clickable { prefs.edit().remove("fav:${app.packageName}").remove("dock:${app.packageName}").apply(); editingApp = null }.padding(vertical = 12.dp))
                } },
                confirmButton = { TextButton(onClick = { editingApp = null }) { Text("Done") } })
        }
    }
}

@Composable
private fun HomeApp(app: AppEntry, prefs: android.content.SharedPreferences, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(modifier.clip(RoundedCornerShape(20.dp)).clickable { onClick() }.padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        AppIcon(app, prefs, 43.dp)
        Spacer(Modifier.height(8.dp))
        Text(app.label, color = ink, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun AppIcon(app: AppEntry, prefs: android.content.SharedPreferences, size: androidx.compose.ui.unit.Dp) {
    val context = LocalContext.current
    val uriString = prefs.getString("icon:${app.packageName}", null)
    val uri = remember(uriString) { uriString?.let(Uri::parse) }
    val cacheKey = remember(app.packageName, uriString) { IconCacheKey(app.packageName, uriString) }
    val bitmap by produceState<Bitmap?>(initialValue = iconCache.get(cacheKey), key1 = cacheKey) {
        val cached = iconCache.get(cacheKey)
        if (cached != null) {
            value = cached
        } else {
            value = withContext(Dispatchers.IO) {
                try {
                    val decoded = if (uri != null) {
                        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                        val largest = maxOf(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
                        val sample = Integer.highestOneBit((largest / 192).coerceAtLeast(1))
                        context.contentResolver.openInputStream(uri)?.use {
                            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply {
                                inSampleSize = sample
                                inPreferredConfig = Bitmap.Config.RGB_565
                            })
                        }
                    } else {
                        val drawable = app.icon.constantState?.newDrawable()?.mutate() ?: app.icon
                        drawable.toBitmap(96, 96, Bitmap.Config.ARGB_8888)
                    }
                    decoded?.also { iconCache.put(cacheKey, it) }
                } catch (_: Exception) { null }
            }
        }
    }
    if (bitmap != null) Image(bitmap!!.asImageBitmap(), null, Modifier.size(size).clip(RoundedCornerShape(12.dp)))
    else Box(Modifier.size(size).clip(RoundedCornerShape(12.dp)).background(Color(0x332D293A)), contentAlignment = Alignment.Center) { Icon(Icons.Default.Apps, null, tint = muted, modifier = Modifier.size(size * 0.55f)) }
}

@Composable
private fun SettingRow(title: String, subtitle: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable { onClick() }.padding(vertical = 12.dp)) {
        Text(title, color = ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Text(subtitle, color = muted, fontSize = 11.sp)
    }
    HorizontalDivider(color = Color(0x22FFFFFF))
}

private fun loadApps(context: Context): List<AppEntry> {
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return context.packageManager.queryIntentActivities(intent, PackageManager.MATCH_ALL)
        .mapNotNull { info ->
            val pkg = info.activityInfo.packageName
            if (pkg == context.packageName) null else AppEntry(info.loadLabel(context.packageManager).toString(), pkg, info.loadIcon(context.packageManager))
        }.distinctBy { it.packageName }.sortedBy { it.label.lowercase(Locale.getDefault()) }
}

private fun categoryGuess(app: AppEntry): String {
    val p = app.packageName.lowercase()
    val n = app.label.lowercase()
    return when {
        listOf("instagram", "facebook", "tiktok", "snapchat").any { p.contains(it) || n.contains(it) } -> "Social"
        listOf("game").any { p.contains(it) || n.contains(it) } -> "Games"
        listOf("youtube", "netflix", "spotify", "video", "music").any { p.contains(it) || n.contains(it) } -> "Media"
        else -> "Tools"
    }
}

private fun launch(context: Context, packageName: String) {
    context.packageManager.getLaunchIntentForPackage(packageName)?.let {
        context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}


private fun isAetherDefault(context: Context): Boolean {
    return try {
        if (android.os.Build.VERSION.SDK_INT >= 29) context.getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_HOME) == true
        else {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName == context.packageName
        }
    } catch (_: Exception) { false }
}
