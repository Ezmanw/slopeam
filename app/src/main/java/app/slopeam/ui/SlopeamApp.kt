package app.slopeam.ui

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import app.slopeam.engine.Quality

@Composable
fun SlopeamApp(vm: SlopeamViewModel = viewModel()) {
    val nav = rememberNavController()
    val current by nav.currentBackStackEntryAsState()
    val route = current?.destination?.route

    MaterialTheme(colorScheme = darkColorScheme()) {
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

    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            if (maxSlop) "Slopeam · Maximum Slop" else "Slopeam",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.clickable {
                if (vm.onLogoTap()) Toast.makeText(ctx, "Maximum Slop unlocked", Toast.LENGTH_SHORT).show()
            },
        )
        OutlinedTextField(
            value = prompt, onValueChange = { prompt = it },
            label = { Text("Describe a clip") },
            modifier = Modifier.fillMaxWidth(), minLines = 3,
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
            onClick = { vm.generate(prompt, quality) },
            enabled = !gen.running && prompt.isNotBlank(),
            modifier = Modifier.fillMaxWidth().height(56.dp),
        ) { Text("Generate") }

        if (gen.running) {
            LinearProgressIndicator({ gen.progress }, Modifier.fillMaxWidth())
            Text(gen.status, style = MaterialTheme.typography.bodyMedium)
        }
        gen.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}

@Composable
fun GalleryScreen(vm: SlopeamViewModel) {
    val clips by vm.clips.collectAsState()
    val swearing by vm.swearing.collectAsState()
    Box(Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
        if (clips.isEmpty()) Text(EasterEggs.emptyGallery(swearing))
        else Column { clips.forEach { Text(it.name) } } // TODO: thumbnail grid + player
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
