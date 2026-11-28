package com.saad.musicu

import android.content.ContentResolver
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.delay

private data class Song(val uri: String, val title: String)

private data class Palette(val name: String, val seed: Color)

private val palettes = listOf(
    Palette("Blue", Color(0xFF1769E8)),
    Palette("Ocean", Color(0xFF007C83)),
    Palette("Sage", Color(0xFF527A62)),
    Palette("Rose", Color(0xFFB94D78)),
    Palette("Amber", Color(0xFFB66A16)),
    Palette("Mono", Color(0xFF555B68))
)

class MainActivity : ComponentActivity() {
    private lateinit var player: ExoPlayer

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)

        player = ExoPlayer.Builder(this).build()

        val prefs = getSharedPreferences("musicu_v2", MODE_PRIVATE)
        val savedSongs = prefs.getStringSet("songs", emptySet()).orEmpty()
            .map { it.split("|", limit = 2) }
            .filter { it.size == 2 }
            .map { Song(it[0], it[1]) }

        setContent {
            MusicUApp(
                player = player,
                initialSongs = savedSongs,
                initialPalette = prefs.getString("palette", "Blue") ?: "Blue",
                initialDynamic = prefs.getBoolean("dynamic", true),
                onSaveSongs = { songs ->
                    prefs.edit().putStringSet(
                        "songs",
                        songs.map { "${it.uri}|${it.title}" }.toSet()
                    ).apply()
                },
                onSavePalette = { prefs.edit().putString("palette", it).apply() },
                onSaveDynamic = { prefs.edit().putBoolean("dynamic", it).apply() }
            )
        }
    }

    override fun onDestroy() {
        if (::player.isInitialized) player.release()
        super.onDestroy()
    }
}

private fun displayName(resolver: ContentResolver, uri: Uri): String {
    resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
            val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (index >= 0) return cursor.getString(index).substringBeforeLast('.', cursor.getString(index))
        }
    }
    return uri.lastPathSegment?.substringAfterLast('/') ?: "Unknown audio"
}

@Composable
private fun MusicUApp(
    player: ExoPlayer,
    initialSongs: List<Song>,
    initialPalette: String,
    initialDynamic: Boolean,
    onSaveSongs: (List<Song>) -> Unit,
    onSavePalette: (String) -> Unit,
    onSaveDynamic: (Boolean) -> Unit
) {
    val context = LocalContext.current
    var songs by remember { mutableStateOf(initialSongs) }
    var paletteName by remember { mutableStateOf(initialPalette) }
    var useDynamic by remember { mutableStateOf(initialDynamic) }
    var tab by remember { mutableIntStateOf(0) }
    var currentUri by remember { mutableStateOf<String?>(player.currentMediaItem?.localConfiguration?.uri?.toString()) }
    var playing by remember { mutableStateOf(player.isPlaying) }
    var duration by remember { mutableLongStateOf(0L) }
    var position by remember { mutableLongStateOf(0L) }
    var dragging by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        val additions = uris.mapNotNull { uri ->
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
                Song(uri.toString(), displayName(context.contentResolver, uri))
            }.getOrNull()
        }
        if (additions.isNotEmpty()) {
            val merged = (songs + additions).distinctBy { it.uri }
            songs = merged
            onSaveSongs(merged)
        }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                currentUri = mediaItem?.localConfiguration?.uri?.toString()
            }
            override fun onPlaybackStateChanged(playbackState: Int) {
                duration = player.duration.coerceAtLeast(0L)
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    LaunchedEffect(player) {
        while (true) {
            if (!dragging) position = player.currentPosition.coerceAtLeast(0L)
            duration = player.duration.coerceAtLeast(0L)
            delay(400)
        }
    }

    val seed = palettes.firstOrNull { it.name == paletteName }?.seed ?: palettes.first().seed
    val dark = androidx.compose.foundation.isSystemInDarkTheme()
    val scheme = when {
        useDynamic && android.os.Build.VERSION.SDK_INT >= 31 ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> darkColorScheme(primary = seed, secondary = seed.copy(alpha = 0.82f))
        else -> lightColorScheme(primary = seed, secondary = seed.copy(alpha = 0.82f))
    }

    MaterialTheme(colorScheme = scheme, typography = Typography()) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                NavigationBar {
                    NavigationBarItem(
                        selected = tab == 0,
                        onClick = { tab = 0 },
                        icon = { Icon(Icons.Default.Home, contentDescription = "Home") },
                        label = { Text("Home") }
                    )
                    NavigationBarItem(
                        selected = tab == 1,
                        onClick = { tab = 1 },
                        icon = { Icon(Icons.Default.LibraryMusic, contentDescription = "Library") },
                        label = { Text("Library") }
                    )
                    NavigationBarItem(
                        selected = tab == 2,
                        onClick = { tab = 2 },
                        icon = { Icon(Icons.Default.Settings, contentDescription = "Settings") },
                        label = { Text("Settings") }
                    )
                }
            }
        ) { padding ->
            when (tab) {
                0 -> HomeScreen(
                    modifier = Modifier.padding(padding),
                    songs = songs,
                    currentUri = currentUri,
                    playing = playing,
                    position = position,
                    duration = duration,
                    onAdd = { picker.launch(arrayOf("audio/*")) },
                    onPlay = { song -> playSong(player, song, songs); currentUri = song.uri },
                    onToggle = { if (player.isPlaying) player.pause() else player.play() },
                    onSeek = { player.seekTo(it); position = it },
                    onNext = { if (player.hasNextMediaItem()) player.seekToNextMediaItem() },
                    onPrevious = { if (player.hasPreviousMediaItem()) player.seekToPreviousMediaItem() }
                )
                1 -> LibraryScreen(
                    modifier = Modifier.padding(padding),
                    songs = songs,
                    currentUri = currentUri,
                    playing = playing,
                    onAdd = { picker.launch(arrayOf("audio/*")) },
                    onPlay = { song -> playSong(player, song, songs); currentUri = song.uri },
                    onRemove = { song ->
                        songs = songs.filterNot { it.uri == song.uri }
                        onSaveSongs(songs)
                    }
                )
                else -> SettingsScreen(
                    modifier = Modifier.padding(padding),
                    selectedPalette = paletteName,
                    useDynamic = useDynamic,
                    onPalette = { paletteName = it; onSavePalette(it) },
                    onDynamic = { useDynamic = it; onSaveDynamic(it) }
                )
            }
        }
    }
}

private fun playSong(player: ExoPlayer, song: Song, queue: List<Song>) {
    val index = queue.indexOfFirst { it.uri == song.uri }.coerceAtLeast(0)
    player.setMediaItems(queue.map { MediaItem.fromUri(it.uri) }, index, 0L)
    player.prepare()
    player.play()
}

@Composable
private fun HomeScreen(
    modifier: Modifier,
    songs: List<Song>,
    currentUri: String?,
    playing: Boolean,
    position: Long,
    duration: Long,
    onAdd: () -> Unit,
    onPlay: (Song) -> Unit,
    onToggle: () -> Unit,
    onSeek: (Long) -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit
) {
    val current = songs.firstOrNull { it.uri == currentUri }
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("MusicU", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Text("Your music. Your mood.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                FilledTonalIconButton(onClick = onAdd) {
                    Icon(Icons.Default.Add, contentDescription = "Add songs")
                }
            }
        }
        item {
            Card(
                shape = RoundedCornerShape(30.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        Modifier.fillMaxWidth().height(164.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)),
                        contentAlignment = Alignment.Center
                    ) {
                        // Small blurred ambient shapes use the platform RenderEffect on Android 12+.
                        // The blur modifier gracefully falls back on older Android versions.
                        Box(
                            Modifier.align(Alignment.CenterStart).offset(x = 24.dp, y = (-24).dp)
                                .size(104.dp).blur(22.dp)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.24f), CircleShape)
                        )
                        Box(
                            Modifier.align(Alignment.BottomEnd).offset(x = (-22).dp, y = 18.dp)
                                .size(90.dp).blur(20.dp)
                                .background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.22f), CircleShape)
                        )
                        Icon(Icons.Default.GraphicEq, null, modifier = Modifier.size(84.dp),
                            tint = MaterialTheme.colorScheme.primary)
                    }
                    Text("NOW PLAYING", style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Text(current?.title ?: "Nothing playing yet",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(if (current == null) "Add audio files from your device" else "From your library",
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f))
                    Slider(
                        value = if (duration > 0) position.coerceIn(0, duration).toFloat() else 0f,
                        onValueChange = { onSeek(it.toLong()) },
                        valueRange = 0f..(duration.coerceAtLeast(1L).toFloat()),
                        enabled = current != null
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(formatTime(position), style = MaterialTheme.typography.labelSmall)
                        Text(formatTime(duration), style = MaterialTheme.typography.labelSmall)
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onPrevious, enabled = current != null) {
                            Icon(Icons.Default.SkipPrevious, "Previous")
                        }
                        FilledIconButton(
                            onClick = { if (current == null && songs.isNotEmpty()) onPlay(songs.first()) else onToggle() },
                            modifier = Modifier.size(62.dp)
                        ) {
                            Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                                if (playing) "Pause" else "Play", modifier = Modifier.size(32.dp))
                        }
                        IconButton(onClick = onNext, enabled = current != null) {
                            Icon(Icons.Default.SkipNext, "Next")
                        }
                    }
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Your library", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f))
                TextButton(onClick = onAdd) { Text("Add songs") }
            }
        }
        if (songs.isEmpty()) {
            item {
                EmptyLibrary(onAdd)
            }
        } else {
            items(songs.take(5), key = { it.uri }) { song ->
                SongRow(song, selected = song.uri == currentUri, onClick = { onPlay(song) })
            }
        }
    }
}

@Composable
private fun LibraryScreen(
    modifier: Modifier,
    songs: List<Song>,
    currentUri: String?,
    playing: Boolean,
    onAdd: () -> Unit,
    onPlay: (Song) -> Unit,
    onRemove: (Song) -> Unit
) {
    Column(modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 24.dp)) {
        Text("Your library", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text("${songs.size} songs saved on this device", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(18.dp))
        Button(onClick = onAdd, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Add, null)
            Spacer(Modifier.width(8.dp))
            Text("Add songs from device")
        }
        Spacer(Modifier.height(14.dp))
        if (songs.isEmpty()) {
            EmptyLibrary(onAdd)
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(songs, key = { it.uri }) { song ->
                    SongRow(song, selected = song.uri == currentUri, onClick = { onPlay(song) },
                        trailing = {
                            IconButton(onClick = { onRemove(song) }) {
                                Icon(Icons.Default.Close, contentDescription = "Remove ${song.title}")
                            }
                        })
                }
            }
        }
    }
}

@Composable
private fun EmptyLibrary(onAdd: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(Icons.Default.LibraryMusic, null, modifier = Modifier.size(42.dp),
                tint = MaterialTheme.colorScheme.primary)
            Text("Your library is waiting", style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold)
            Text("Choose audio files from your phone to start listening.",
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton(onClick = onAdd) { Text("Choose music") }
        }
    }
}

@Composable
private fun SongRow(
    song: Song,
    selected: Boolean,
    onClick: () -> Unit,
    trailing: @Composable (() -> Unit)? = null
) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
            .clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(48.dp).clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.MusicNote, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
        }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(song.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(if (selected) "Selected track" else "Audio file",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (trailing != null) trailing() else {
            IconButton(onClick = onClick) { Icon(Icons.Default.PlayArrow, "Play ${song.title}") }
        }
    }
}

@Composable
private fun SettingsScreen(
    modifier: Modifier,
    selectedPalette: String,
    useDynamic: Boolean,
    onPalette: (String) -> Unit,
    onDynamic: (Boolean) -> Unit
) {
    val dynamicSupported = android.os.Build.VERSION.SDK_INT >= 31
    Column(
        modifier.fillMaxSize().padding(20.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text("Personalize your MusicU experience.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Card(shape = RoundedCornerShape(24.dp)) {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Wallpaper, null, tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp))
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text("Dynamic color", fontWeight = FontWeight.SemiBold)
                    Text(
                        if (dynamicSupported) "Use colors from your wallpaper" else "Available on Android 12 and newer",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = useDynamic && dynamicSupported, onCheckedChange = onDynamic,
                    enabled = dynamicSupported)
            }
        }
        Text("Color theme", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        palettes.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { palette ->
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(18.dp))
                            .clickable { onPalette(palette.name) }.padding(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            Modifier.size(54.dp).clip(CircleShape).background(palette.seed),
                            contentAlignment = Alignment.Center
                        ) {
                            if (selectedPalette == palette.name && !useDynamic) {
                                Icon(Icons.Default.Check, null, tint = Color.White)
                            }
                        }
                        Spacer(Modifier.height(7.dp))
                        Text(palette.name, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
        Text("Turn off Dynamic color to use a MusicU palette.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Text("About", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f)
            )
        ) {
            Column(
                Modifier.fillMaxWidth().padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("MusicU", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("Version 1.0 beta", style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("~✨made by Saad ✨~", style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

private fun formatTime(ms: Long): String {
    val seconds = (ms.coerceAtLeast(0L) / 1000L).toInt()
    return "%d:%02d".format(seconds / 60, seconds % 60)
}
