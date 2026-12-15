package app.slopeam.ui

import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.*
import app.slopeam.data.EasterEggs
import app.slopeam.engine.MAX_DURATION_SEC
import app.slopeam.engine.MIN_DURATION_SEC
import app.slopeam.engine.Quality

@Composable
fun SlopeamApp(vm: SlopeamViewModel = viewModel()) {
    val nav = rememberNavController()
    val current by nav.currentBackStackEntryAsState()
    val route = current?.destination?.route

    val ctx = LocalContext.current
    val dark = androidx.compose.foundation.isSystemInDarkTheme()
    val colors = when {
        android.os.Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        dark -> darkColorScheme()
        else -> lightColorScheme()
    }
    MaterialTheme(colorScheme = colors) {
        CrashReport()
        Scaffold(bottomBar = {
            NavigationBar {
                listOf(
                    Triple("create", "Create", Icons.Default.AutoAwesome),
                    Triple("gallery", "Gallery", Icons.Default.VideoLibrary),
                    Triple("settings", "Settings", Icons.Default.Settings),
                ).forEach { (r, label, icon) ->
                    NavigationBarItem(
                        selected = route == r,
                        onClick = { nav.navigate(r) { launchSingleTop = true; popUpTo("create") } },
                        icon = { Icon(icon, null) },
                        label = { Text(label) },
                    )
                }
            }
        }) { pad ->
            NavHost(nav, "create", Modifier.padding(pad)) {
                composable("create") { CreateScreen(vm) }
                composable("gallery") { GalleryScreen(vm) }
                composable("settings") { SettingsScreen(vm) }
            }
        }
    }
}

@Composable
fun CreateScreen(vm: SlopeamViewModel) {
    val gen by vm.gen.collectAsState()
    val maxSlop by vm.maxSlop.collectAsState()
    val ctx = LocalContext.current
    var prompt by remember { mutableStateOf("") }
    var quality by remember { mutableStateOf(Quality.STANDARD) }
    var duration by remember { mutableFloatStateOf(3f) }
    var inputVideo by remember { mutableStateOf<Uri?>(null) }
    val pickVideo = rememberLauncherForActivityResult(PickVisualMedia()) { uri -> if (uri != null) inputVideo = uri }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            if (maxSlop) "Slopeam · Maximum Slop" else "Slopeam",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.clickable {
                if (vm.onLogoTap()) Toast.makeText(ctx, "Maximum Slop unlocked", Toast.LENGTH_SHORT).show()
            },
        )
        OutlinedTextField(
            value = prompt, onValueChange = { prompt = it },
            label = { Text(if (inputVideo == null) "Describe a clip" else "Describe what happens next (optional)") },
            modifier = Modifier.fillMaxWidth(), minLines = 3,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                pickVideo.launch(PickVisualMediaRequest(PickVisualMedia.VideoOnly))
            }) {
                Icon(Icons.Default.VideoFile, null)
                Spacer(Modifier.width(8.dp))
                Text(if (inputVideo == null) "Start from a video" else "Video added")
            }
            if (inputVideo != null) TextButton(onClick = { inputVideo = null }) { Text("Remove") }
        }
        Text("Length: ${duration.toInt()} s", style = MaterialTheme.typography.labelLarge)
        Slider(
            value = duration, onValueChange = { duration = it },
            valueRange = MIN_DURATION_SEC.toFloat()..MAX_DURATION_SEC.toFloat(),
            steps = MAX_DURATION_SEC - MIN_DURATION_SEC - 1,
        )
        if (duration > 10f) Text(
            "Longer clips drift further from your prompt as they go.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text("Quality", style = MaterialTheme.typography.labelLarge)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            Quality.entries.forEachIndexed { i, q ->
                SegmentedButton(
                    selected = quality == q, onClick = { quality = q },
                    shape = SegmentedButtonDefaults.itemShape(i, Quality.entries.size),
                ) { Text(q.label) }
            }
        }
        Button(
            onClick = { vm.generate(prompt, quality, duration.toInt(), inputVideo) },
            enabled = !gen.running && (prompt.isNotBlank() || inputVideo != null),
            modifier = Modifier.fillMaxWidth().height(56.dp),
        ) { Text("Generate") }

        if (gen.running) {
            LinearProgressIndicator({ gen.progress }, Modifier.fillMaxWidth())
            Text(gen.status, style = MaterialTheme.typography.bodyMedium)
        }
        gen.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        gen.lastClip?.let { clip ->
            Button(onClick = { openClip(ctx, clip) }, modifier = Modifier.fillMaxWidth()) { Text("Watch it") }
        }
    }
}

@Composable
fun GalleryScreen(vm: SlopeamViewModel) {
    val clips by vm.clips.collectAsState()
    val swearing by vm.swearing.collectAsState()
    Box(Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
        if (clips.isEmpty()) Text(EasterEggs.emptyGallery(swearing))
        else {
            val ctx = LocalContext.current
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                clips.forEach { clip ->
                    ListItem(
                        headlineContent = { Text(clip.nameWithoutExtension) },
                        supportingContent = { Text("${clip.length() / 1024} KB") },
                        leadingContent = { Icon(Icons.Default.PlayCircle, null) },
                        trailingContent = {
                            IconButton(onClick = { shareClip(ctx, clip) }) { Icon(Icons.Default.Share, "Share") }
                        },
                        modifier = Modifier.clickable { openClip(ctx, clip) },
                    )
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(vm: SlopeamViewModel) {
    val swearing by vm.swearing.collectAsState()
    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Text("Settings", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(16.dp))
        ListItem(
            headlineContent = { Text("Swearing") },
            supportingContent = { Text("Lets the app swear in the odd joke line") },
            trailingContent = { Switch(swearing, { vm.setSwearing(it) }) },
        )
    }
}

private fun clipUri(ctx: android.content.Context, clip: File): Uri =
    FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", clip)

fun openClip(ctx: android.content.Context, clip: File) {
    val intent = Intent(Intent.ACTION_VIEW).setDataAndType(clipUri(ctx, clip), "video/mp4")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    ctx.startActivity(Intent.createChooser(intent, "Watch with"))
}

fun shareClip(ctx: android.content.Context, clip: File) {
    val intent = Intent(Intent.ACTION_SEND).setType("video/mp4")
        .putExtra(Intent.EXTRA_STREAM, clipUri(ctx, clip))
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    ctx.startActivity(Intent.createChooser(intent, "Share slop"))
}

@Composable
private fun CrashReport() {
    val ctx = LocalContext.current
    val file = remember { File(ctx.filesDir, "last_crash.txt") }
    var text by remember { mutableStateOf(file.takeIf { it.exists() }?.readText()) }
    val report = text ?: return
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    AlertDialog(
        onDismissRequest = { file.delete(); text = null },
        title = { Text("Slopeam crashed last time") },
        text = {
            Text(report.take(1500), style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.verticalScroll(rememberScrollState()))
        },
        confirmButton = {
            TextButton(onClick = {
                clipboard.setText(androidx.compose.ui.text.AnnotatedString(report))
                file.delete(); text = null
            }) { Text("Copy and close") }
        },
        dismissButton = { TextButton(onClick = { file.delete(); text = null }) { Text("Close") } },
    )
}
