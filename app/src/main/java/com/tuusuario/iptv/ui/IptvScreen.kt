@file:OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalLayoutApi::class,
    UnstableApi::class
)

package com.tuusuario.iptv.ui

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FormatListBulleted
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import com.tuusuario.iptv.data.AppSettingsEntity
import com.tuusuario.iptv.data.ChannelEntity
import com.tuusuario.iptv.data.EpgProgram
import com.tuusuario.iptv.data.IptvDatabase
import com.tuusuario.iptv.data.RemoteSource
import com.tuusuario.iptv.data.ServerEntity
import com.tuusuario.iptv.parser.XmlTvParser
import com.tuusuario.iptv.player.IptvPlayerFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun IptvScreen() {
    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

    val db = remember { IptvDatabase.getInstance(context.applicationContext) }
    val dao = remember { db.iptvDao() }

    val autoSyncPrefs = remember {
        context.applicationContext.getSharedPreferences(
            "iptv_auto_sync",
            Context.MODE_PRIVATE
        )
    }

    val savedChannels by dao.observeChannels().collectAsState(initial = emptyList())
    val savedServers by db.serverDao().observeServers().collectAsState(initial = emptyList())

    var playlistUrl by remember { mutableStateOf("") }
    var epgUrl by remember { mutableStateOf("") }
    val epgPrograms = remember { mutableStateMapOf<String, EpgProgram>() }

    var showSearchBar by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedTab by remember { mutableStateOf("TODOS") }
    var onlyFavorites by remember { mutableStateOf(false) }
    var darkTheme by remember { mutableStateOf(true) }

    var showAddListDialog by remember { mutableStateOf(false) }
    var showPasteDialog by remember { mutableStateOf(false) }
    var pastedM3uText by remember { mutableStateOf("") }
    var showListsDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showServersDialog by remember { mutableStateOf(false) }

    var serverDiagnostic by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var activeChannel by remember { mutableStateOf<ChannelEntity?>(null) }
    var isFullscreen by remember { mutableStateOf(false) }
    var useVlc by remember { mutableStateOf(false) }
    var hasAttemptedAutoSync by remember { mutableStateOf(false) }

    val headerBlue = Color(0xFF0277BD)
    val darkHeaderBlue = Color(0xFF01579B)

    val colorScheme = remember(darkTheme) {
        if (darkTheme) {
            darkColorScheme(primary = headerBlue)
        } else {
            lightColorScheme(primary = headerBlue)
        }
    }

    val categories: List<String> = remember(savedChannels) {
        val dynamicGroups = savedChannels
            .map { it.groupName.trim().uppercase() }
            .filter { it.isNotBlank() && it != "GENERAL" }
            .distinct()

        val defaults = listOf(
            "TODOS",
            "CANALES HD",
            "CINE Y SERIES",
            "DEPORTES",
            "ANIME"
        )

        (defaults + dynamicGroups).distinct()
    }

    val exoPlayer = remember {
        IptvPlayerFactory.create(context.applicationContext).apply {
            playWhenReady = true
        }
    }

    // Instancia única de PlayerView para evitar re-crear superficies entre ventana y fullscreen
    val exoPlayerView = remember {
        PlayerView(context).apply {
            player = exoPlayer
            useController = true
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
    }

    suspend fun persistImportedChannels(
        rawChannels: List<ChannelEntity>,
        newPlaylistUrl: String,
        newEpgUrl: String
    ): Int {
        val favoriteIds = savedChannels
            .asSequence()
            .filter { it.isFavorite }
            .map { it.id }
            .toSet()

        val merged = rawChannels.map { channel ->
            channel.copy(isFavorite = channel.id in favoriteIds)
        }

        dao.deleteNonFavorites()
        dao.insertChannels(merged)
        dao.saveSettings(
            AppSettingsEntity(
                lastPlaylistUrl = newPlaylistUrl,
                lastEpgUrl = newEpgUrl
            )
        )
        autoSyncPrefs.edit()
            .putBoolean("user_cleared_list", false)
            .apply()

        return merged.size
    }

    fun importM3uText(content: String, sourceName: String) {
        if (content.isBlank()) {
            statusMsg = "La lista está vacía."
            return
        }

        scope.launch {
            isLoading = true
            statusMsg = "Procesando $sourceName..."
            try {
                val result = withContext(Dispatchers.IO) {
                    RemoteSource.parseText(content)
                }

                if (result.channels.isEmpty()) {
                    statusMsg = result.message
                    serverDiagnostic = result.bodyPreview
                } else {
                    val count = persistImportedChannels(
                        rawChannels = result.channels,
                        newPlaylistUrl = playlistUrl,
                        newEpgUrl = epgUrl
                    )
                    activeChannel = null
                    useVlc = false
                    exoPlayer.stop()
                    statusMsg = "¡Lista importada! $count canales agregados."
                }
            } catch (e: Exception) {
                statusMsg = "Error al importar: ${e.message ?: e.javaClass.simpleName}"
            } finally {
                isLoading = false
            }
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isLoading = true
                statusMsg = "Leyendo archivo..."
                try {
                    val content = withContext(Dispatchers.IO) {
                        context.contentResolver
                            .openInputStream(uri)
                            ?.bufferedReader(Charsets.UTF_8)
                            ?.use { it.readText() }
                            ?: throw IllegalStateException("No se pudo abrir el archivo")
                    }
                    importM3uText(content = content, sourceName = "archivo seleccionado")
                } catch (e: Exception) {
                    statusMsg = "Error al leer archivo: ${e.message ?: "desconocido"}"
                    isLoading = false
                }
            }
        }
    }

    fun triggerSync(m3u: String, epg: String) {
        val cleanM3u = m3u.trim()
        val cleanEpg = epg.trim()
        if (cleanM3u.isBlank()) {
            statusMsg = "Ingresá una URL de lista M3U válida."
            return
        }

        scope.launch {
            isLoading = true
            statusMsg = "Descargando lista M3U..."
            try {
                val result = withContext(Dispatchers.IO) {
                    RemoteSource.fetch(cleanM3u, "M3U")
                }

                if (result.channels.isEmpty()) {
                    statusMsg = result.message
                    serverDiagnostic = buildString {
                        appendLine(result.message)
                        appendLine("HTTP: ${result.httpCode}")
                        appendLine("Tipo: ${result.contentType}")
                        append("Vista previa:\n${result.bodyPreview}")
                    }
                } else {
                    val count = persistImportedChannels(
                        rawChannels = result.channels,
                        newPlaylistUrl = cleanM3u,
                        newEpgUrl = cleanEpg
                    )
                    playlistUrl = cleanM3u
                    epgUrl = cleanEpg

                    if (cleanEpg.isNotBlank()) {
                        val programs = withContext(Dispatchers.IO) {
                            XmlTvParser.fetchCurrentPrograms(cleanEpg)
                        }
                        epgPrograms.clear()
                        epgPrograms.putAll(programs)
                    }

                    statusMsg = "¡Listo! $count canales importados."
                }
            } catch (e: Exception) {
                statusMsg = "Error al importar: ${e.message ?: e.javaClass.simpleName}"
            } finally {
                isLoading = false
            }
        }
    }

    fun syncServer(server: ServerEntity) {
        scope.launch {
            isLoading = true
            statusMsg = "Sincronizando ${server.name}..."
            serverDiagnostic = ""
            try {
                val result = withContext(Dispatchers.IO) {
                    RemoteSource.fetch(server.url, server.format)
                }

                serverDiagnostic = buildString {
                    appendLine(result.message)
                    appendLine("Tipo: ${result.contentType}")
                    append("Vista previa:\n${result.bodyPreview}")
                }

                if (result.channels.isEmpty()) {
                    statusMsg = "Servidor respondió HTTP ${result.httpCode}: ${result.message}"
                } else {
                    val tagged = result.channels.map { it.copy(serverId = server.id) }
                    val count = persistImportedChannels(
                        rawChannels = tagged,
                        newPlaylistUrl = server.url,
                        newEpgUrl = epgUrl
                    )
                    playlistUrl = server.url
                    statusMsg = "${server.name}: $count canales importados."
                }
            } catch (e: Exception) {
                serverDiagnostic = "Error de conexión: ${e.message ?: e.javaClass.simpleName}"
                statusMsg = "No se pudo sincronizar ${server.name}."
            } finally {
                isLoading = false
            }
        }
    }

    fun diagnoseServer(server: ServerEntity) {
        scope.launch {
            isLoading = true
            serverDiagnostic = "Probando conexión..."
            try {
                val result = withContext(Dispatchers.IO) {
                    RemoteSource.fetch(server.url, server.format)
                }

                serverDiagnostic = buildString {
                    appendLine(result.message)
                    appendLine("Tipo: ${result.contentType}")
                    append("Vista previa:\n${result.bodyPreview}")
                }
                statusMsg = "Diagnóstico: HTTP ${result.httpCode}, ${result.channels.size} canales detectados."
            } catch (e: Exception) {
                serverDiagnostic = "Fallo: ${e.message ?: e.javaClass.simpleName}"
                statusMsg = "No se pudo probar el servidor."
            } finally {
                isLoading = false
            }
        }
    }

    // Cargar configuración inicial una sola vez
    LaunchedEffect(Unit) {
        val settings = dao.getSettings()
        if (settings != null) {
            playlistUrl = settings.lastPlaylistUrl
            epgUrl = settings.lastEpgUrl
            if (settings.lastEpgUrl.isNotBlank()) {
                runCatching {
                    val programs = withContext(Dispatchers.IO) {
                        XmlTvParser.fetchCurrentPrograms(settings.lastEpgUrl)
                    }
                    epgPrograms.clear()
                    epgPrograms.putAll(programs)
                }
            }
        }
    }

    // Auto-sincronización única si no hay canales y el usuario no borró la lista manualmente
    LaunchedEffect(savedChannels.isEmpty(), savedServers.isNotEmpty(), hasAttemptedAutoSync) {
        if (hasAttemptedAutoSync) return@LaunchedEffect
        val autoSyncBlocked = autoSyncPrefs.getBoolean("user_cleared_list", false)
        if (savedChannels.isEmpty() && !autoSyncBlocked && savedServers.isNotEmpty()) {
            hasAttemptedAutoSync = true
            savedServers.firstOrNull { it.enabled }?.let { server ->
                syncServer(server)
            }
        }
    }

    // Orientación y barras del sistema en pantalla completa
    LaunchedEffect(isFullscreen) {
        activity?.let { act ->
            val window = act.window
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            if (isFullscreen) {
                act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
                controller.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            } else {
                act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    BackHandler(enabled = isFullscreen || showSearchBar) {
        if (isFullscreen) {
            isFullscreen = false
        } else if (showSearchBar) {
            showSearchBar = false
            searchQuery = ""
        }
    }

    // Liberación de recursos al salir
    DisposableEffect(Unit) {
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            exoPlayerView.player = null
            exoPlayer.release()
        }
    }

    // Eventos de ExoPlayer con fallback automático a VLC
    DisposableEffect(exoPlayer) {
        val playerListener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (useVlc) return
                statusMsg = when (playbackState) {
                    Player.STATE_BUFFERING -> "ExoPlayer: cargando transmisión..."
                    Player.STATE_READY -> "ExoPlayer: reproduciendo"
                    Player.STATE_ENDED -> "Reproducción finalizada"
                    else -> statusMsg
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                val httpError = IptvPlayerFactory.findHttpError(error)
                val details = if (httpError != null) {
                    IptvPlayerFactory.describeHttpError(httpError)
                } else {
                    val causeDetails = generateSequence(error as Throwable?) { it.cause }
                        .take(6)
                        .joinToString(" → ") { cause ->
                            "${cause.javaClass.simpleName}: ${cause.message ?: "sin detalle"}"
                        }
                    "Error ${error.errorCodeName}. $causeDetails"
                }

                exoPlayer.pause()
                useVlc = true
                statusMsg = "ExoPlayer falló. Probando VLC... ($details)"
            }
        }

        exoPlayer.addListener(playerListener)
        onDispose {
            exoPlayer.removeListener(playerListener)
        }
    }

    // Reproducir canal activo
    LaunchedEffect(activeChannel?.id, activeChannel?.url) {
        val channel = activeChannel ?: return@LaunchedEffect
        useVlc = false
        statusMsg = "Cargando ${channel.name}..."
        try {
            exoPlayer.stop()
            exoPlayer.setMediaItem(IptvPlayerFactory.createMediaItem(channel.url))
            exoPlayer.prepare()
            exoPlayer.play()
        } catch (_: Exception) {
            exoPlayer.pause()
            useVlc = true
            statusMsg = "ExoPlayer no pudo abrir el canal. Intentando VLC..."
        }
    }

    val filteredChannels: List<ChannelEntity> = remember(
        savedChannels,
        selectedTab,
        onlyFavorites,
        searchQuery
    ) {
        savedChannels.filter { channel ->
            val matchesFav = !onlyFavorites || channel.isFavorite
            val matchesGroup = selectedTab == "TODOS" ||
                channel.groupName.equals(selectedTab, ignoreCase = true) ||
                channel.groupName.contains(selectedTab, ignoreCase = true)
            val matchesSearch = searchQuery.isBlank() ||
                channel.name.contains(searchQuery, ignoreCase = true) ||
                channel.groupName.contains(searchQuery, ignoreCase = true)

            matchesFav && matchesGroup && matchesSearch
        }
    }

    MaterialTheme(colorScheme = colorScheme) {
        if (isFullscreen && activeChannel != null) {
            val currentChannel = activeChannel!!
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            ) {
                if (useVlc) {
                    VlcPlayerView(
                        url = currentChannel.url,
                        modifier = Modifier.fillMaxSize(),
                        onError = { message -> statusMsg = message }
                    )
                } else {
                    AndroidView(
                        factory = {
                            (exoPlayerView.parent as? ViewGroup)?.removeView(exoPlayerView)
                            exoPlayerView
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                IconButton(
                    onClick = { isFullscreen = false },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.FullscreenExit,
                        contentDescription = "Salir de pantalla completa",
                        tint = Color.White
                    )
                }
            }
            return@MaterialTheme
        }

        ModalNavigationDrawer(
            drawerState = drawerState,
            drawerContent = {
                ModalDrawerSheet(modifier = Modifier.width(290.dp)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(darkHeaderBlue)
                            .padding(horizontal = 20.dp, vertical = 28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.LiveTv,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "NOVA IPTV",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = "Reproductor sin anuncios",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    NavigationDrawerItem(
                        label = { Text("Inicio / Canales") },
                        selected = !onlyFavorites && selectedTab == "TODOS",
                        icon = { Icon(Icons.Default.Home, contentDescription = null) },
                        onClick = {
                            onlyFavorites = false
                            selectedTab = "TODOS"
                            scope.launch { drawerState.close() }
                        }
                    )

                    NavigationDrawerItem(
                        label = { Text("Favoritos") },
                        selected = onlyFavorites,
                        icon = { Icon(Icons.Default.Favorite, contentDescription = null) },
                        onClick = {
                            onlyFavorites = !onlyFavorites
                            scope.launch { drawerState.close() }
                        }
                    )

                    NavigationDrawerItem(
                        label = { Text("Agregar lista") },
                        selected = false,
                        icon = { Icon(Icons.Default.AddBox, contentDescription = null) },
                        onClick = {
                            scope.launch { drawerState.close() }
                            showAddListDialog = true
                        }
                    )

                    NavigationDrawerItem(
                        label = { Text("Servidores remotos") },
                        selected = false,
                        icon = { Icon(Icons.Default.LiveTv, contentDescription = null) },
                        onClick = {
                            scope.launch { drawerState.close() }
                            showServersDialog = true
                        }
                    )

                    NavigationDrawerItem(
                        label = { Text("Ver listas") },
                        selected = false,
                        icon = { Icon(Icons.Default.FormatListBulleted, contentDescription = null) },
                        onClick = {
                            scope.launch { drawerState.close() }
                            showListsDialog = true
                        }
                    )

                    NavigationDrawerItem(
                        label = { Text("Eliminar listas") },
                        selected = false,
                        icon = { Icon(Icons.Default.Delete, contentDescription = null) },
                        onClick = {
                            scope.launch { drawerState.close() }
                            showDeleteDialog = true
                        }
                    )

                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Modo oscuro",
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Switch(
                            checked = darkTheme,
                            onCheckedChange = { darkTheme = it }
                        )
                    }
                }
            }
        ) {
            Scaffold(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding(),
                topBar = {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = headerBlue,
                            titleContentColor = Color.White,
                            navigationIconContentColor = Color.White,
                            actionIconContentColor = Color.White
                        ),
                        navigationIcon = {
                            IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                Icon(Icons.Default.Menu, contentDescription = "Menu")
                            }
                        },
                        title = {
                            Text(
                                text = if (onlyFavorites) "Favoritos" else "Nova IPTV",
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        actions = {
                            IconButton(
                                onClick = {
                                    if (playlistUrl.isNotBlank()) {
                                        triggerSync(playlistUrl, epgUrl)
                                    } else {
                                        showAddListDialog = true
                                    }
                                }
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = "Actualizar lista")
                            }

                            IconButton(
                                onClick = {
                                    showSearchBar = !showSearchBar
                                    if (!showSearchBar) searchQuery = ""
                                }
                            ) {
                                Icon(
                                    imageVector = if (showSearchBar) Icons.Default.Close else Icons.Default.Search,
                                    contentDescription = "Buscar"
                                )
                            }
                        }
                    )
                }
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    val currentChannel = activeChannel
                    if (currentChannel != null) {
                        val program: EpgProgram? = currentChannel.tvgId?.let { id -> epgPrograms[id] }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(210.dp)
                                .background(Color.Black)
                        ) {
                            if (useVlc) {
                                VlcPlayerView(
                                    url = currentChannel.url,
                                    modifier = Modifier.fillMaxSize(),
                                    onError = { message -> statusMsg = message }
                                )
                            } else {
                                AndroidView(
                                    factory = {
                                        (exoPlayerView.parent as? ViewGroup)?.removeView(exoPlayerView)
                                        exoPlayerView
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }

                            Column(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .background(Color.Black.copy(alpha = 0.55f))
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                    .fillMaxWidth(0.75f)
                            ) {
                                Text(
                                    text = currentChannel.name,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (program != null && program.title.isNotBlank()) {
                                    Text(
                                        text = "Ahora: ${program.title}",
                                        color = Color.White.copy(alpha = 0.9f),
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            IconButton(
                                onClick = { isFullscreen = true },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Fullscreen,
                                    contentDescription = "Pantalla completa",
                                    tint = Color.White
                                )
                            }
                        }
                    }

                    if (showSearchBar) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Buscar canal o categoria...") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }

                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(categories) { category ->
                            val isChipSelected = selectedTab == category && !onlyFavorites
                            Surface(
                                modifier = Modifier.clickable {
                                    onlyFavorites = false
                                    selectedTab = category
                                },
                                shape = RoundedCornerShape(20.dp),
                                color = if (isChipSelected) {
                                    headerBlue
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                                contentColor = if (isChipSelected) {
                                    Color.White
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            ) {
                                Text(
                                    text = category,
                                    maxLines = 1,
                                    softWrap = false,
                                    fontWeight = if (isChipSelected) FontWeight.Bold else FontWeight.Medium,
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }

                    statusMsg?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = headerBlue,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp)
                        )
                    }

                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filteredChannels, key = { it.id }) { channel ->
                            val isSelected = activeChannel?.id == channel.id
                            val nowProgram: EpgProgram? = channel.tvgId?.let { id -> epgPrograms[id] }

                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { activeChannel = channel },
                                shape = RoundedCornerShape(10.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isSelected) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    }
                                )
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(16f / 10f)
                                            .background(
                                                color = MaterialTheme.colorScheme.surface,
                                                shape = RoundedCornerShape(8.dp)
                                            )
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.LiveTv,
                                            contentDescription = null,
                                            tint = headerBlue,
                                            modifier = Modifier
                                                .size(34.dp)
                                                .align(Alignment.Center)
                                        )

                                        IconButton(
                                            onClick = {
                                                scope.launch {
                                                    dao.setFavorite(channel.id, !channel.isFavorite)
                                                }
                                            },
                                            modifier = Modifier.align(Alignment.TopEnd)
                                        ) {
                                            Icon(
                                                imageVector = if (channel.isFavorite) {
                                                    Icons.Default.Favorite
                                                } else {
                                                    Icons.Default.FavoriteBorder
                                                },
                                                contentDescription = "Favorito",
                                                tint = if (channel.isFavorite) Color.Red else Color.Gray
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(6.dp))

                                    Text(
                                        text = channel.name,
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.bodyMedium,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    val subtitle = if (nowProgram != null && nowProgram.title.isNotBlank()) {
                                        nowProgram.title
                                    } else {
                                        channel.groupName
                                    }

                                    Text(
                                        text = subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showServersDialog) {
        ServerManagerDialog(
            servers = savedServers,
            diagnostic = serverDiagnostic,
            onAdd = { name, url, format ->
                scope.launch {
                    db.serverDao().insert(
                        ServerEntity(name = name, url = url, format = format)
                    )
                    statusMsg = "Servidor agregado."
                }
            },
            onToggle = { server, enabled ->
                scope.launch {
                    db.serverDao().update(server.copy(enabled = enabled))
                }
            },
            onDelete = { server ->
                scope.launch {
                    db.serverDao().delete(server.id)
                }
            },
            onTest = { diagnoseServer(it) },
            onSync = { syncServer(it) },
            onClose = { showServersDialog = false }
        )
    }

    if (showAddListDialog) {
        AlertDialog(
            onDismissRequest = { showAddListDialog = false },
            title = { Text("Agregar lista M3U / EPG") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = playlistUrl,
                        onValueChange = { playlistUrl = it },
                        placeholder = { Text("URL lista .m3u / .m3u8") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = epgUrl,
                        onValueChange = { epgUrl = it },
                        placeholder = { Text("URL guia EPG XMLTV (.xml)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    HorizontalDivider()
                    Text(
                        text = "También podés importar una lista sin URL:",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Button(
                        enabled = !isLoading,
                        onClick = {
                            showAddListDialog = false
                            filePickerLauncher.launch(
                                arrayOf(
                                    "application/vnd.apple.mpegurl",
                                    "audio/x-mpegurl",
                                    "application/x-mpegURL",
                                    "text/plain",
                                    "*/*"
                                )
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("📁 Cargar desde archivo M3U")
                    }
                    Button(
                        enabled = !isLoading,
                        onClick = {
                            showAddListDialog = false
                            showPasteDialog = true
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("📝 Pegar texto M3U")
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !isLoading && playlistUrl.isNotBlank(),
                    onClick = {
                        showAddListDialog = false
                        triggerSync(playlistUrl, epgUrl)
                    }
                ) {
                    Text(if (isLoading) "..." else "Guardar URL")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddListDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    if (showPasteDialog) {
        AlertDialog(
            onDismissRequest = { showPasteDialog = false },
            title = { Text("Importar lista desde texto") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Pegá aquí el contenido completo de tu lista M3U.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = pastedM3uText,
                        onValueChange = { pastedM3uText = it },
                        placeholder = { Text("#EXTM3U\n#EXTINF:-1,Canal...") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp),
                        minLines = 8,
                        maxLines = 12
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !isLoading && pastedM3uText.isNotBlank(),
                    onClick = {
                        val content = pastedM3uText
                        pastedM3uText = ""
                        showPasteDialog = false
                        importM3uText(content = content, sourceName = "texto pegado")
                    }
                ) {
                    Text("Importar canales")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPasteDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    if (showListsDialog) {
        AlertDialog(
            onDismissRequest = { showListsDialog = false },
            title = { Text("Listas configuradas") },
            text = {
                Text(
                    text = if (playlistUrl.isBlank()) {
                        "No hay lista remota guardada aún. Podés cargar un archivo, pegar texto o agregar un enlace M3U."
                    } else {
                        "Lista remota activa:\n$playlistUrl"
                    }
                )
            },
            confirmButton = {
                TextButton(onClick = { showListsDialog = false }) {
                    Text("Cerrar")
                }
            }
        )
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Eliminar lista") },
            text = { Text("¿Deseas borrar la lista guardada y la URL actual?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        scope.launch {
                            dao.deleteAllChannels()
                            autoSyncPrefs.edit()
                                .putBoolean("user_cleared_list", true)
                                .apply()
                            playlistUrl = ""
                            epgUrl = ""
                            epgPrograms.clear()
                            activeChannel = null
                            useVlc = false
                            exoPlayer.stop()
                            dao.saveSettings(
                                AppSettingsEntity(
                                    lastPlaylistUrl = "",
                                    lastEpgUrl = ""
                                )
                            )
                            statusMsg = "Lista eliminada."
                        }
                    }
                ) {
                    Text("Eliminar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ServerManagerDialog(
    servers: List<ServerEntity>,
    diagnostic: String,
    onAdd: (String, String, String) -> Unit,
    onToggle: (ServerEntity, Boolean) -> Unit,
    onDelete: (ServerEntity) -> Unit,
    onTest: (ServerEntity) -> Unit,
    onSync: (ServerEntity) -> Unit,
    onClose: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var format by remember { mutableStateOf("AUTO") }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Servidores remotos") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.height(520.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nombre del servidor") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("URL / endpoint") },
                    placeholder = { Text("https://servidor/lista.m3u") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("AUTO", "M3U", "JSON").forEach { option ->
                        FilterChip(
                            selected = format == option,
                            onClick = { format = option },
                            label = { Text(option) }
                        )
                    }
                }

                Button(
                    onClick = {
                        if (name.isNotBlank() && url.trim().startsWith("http")) {
                            onAdd(name.trim(), url.trim(), format)
                            name = ""
                            url = ""
                        }
                    },
                    enabled = name.isNotBlank() && url.trim().startsWith("http"),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Agregar servidor")
                }

                Text("Guardados", fontWeight = FontWeight.Bold)

                LazyColumn(modifier = Modifier.weight(1f)) {
                    items(servers, key = { it.id }) { server ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(server.name, fontWeight = FontWeight.Bold)
                                Text(
                                    server.url,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Switch(
                                        checked = server.enabled,
                                        onCheckedChange = { onToggle(server, it) }
                                    )
                                    Text(
                                        if (server.enabled) "Activo" else "Off",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    Spacer(Modifier.weight(1f))
                                    TextButton(onClick = { onTest(server) }) {
                                        Text("Probar")
                                    }
                                    TextButton(onClick = { onSync(server) }) {
                                        Text("Importar")
                                    }
                                    TextButton(onClick = { onDelete(server) }) {
                                        Text("Borrar")
                                    }
                                }
                            }
                        }
                    }
                }

                if (diagnostic.isNotBlank()) {
                    Text("Diagnóstico", fontWeight = FontWeight.Bold)
                    Text(
                        text = diagnostic,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier
                            .height(100.dp)
                            .verticalScroll(rememberScrollState())
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onClose) {
                Text("Cerrar")
            }
        }
    )
}