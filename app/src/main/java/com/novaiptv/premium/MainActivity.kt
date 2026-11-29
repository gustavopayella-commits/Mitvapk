package com.novaiptv.premium

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import com.novaiptv.premium.data.Channel
import com.novaiptv.premium.data.EpgParser
import com.novaiptv.premium.data.M3uParser
import com.novaiptv.premium.data.XtreamClient
import com.novaiptv.premium.data.XtreamCredentials
import com.novaiptv.premium.playback.PlayerCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private val Black = Color(0xFF050806)
private val Panel = Color(0xFF101A13)
private val Neon = Color(0xFF39FF14)
private val Muted = Color(0xFF9BA99D)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(5, 8, 6)
        window.navigationBarColor = android.graphics.Color.rgb(5, 8, 6)
        setContent { NovaApp() }
    }
}

@Composable
private fun NovaApp() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("nova_data", android.content.Context.MODE_PRIVATE) }
    var channels by remember { mutableStateOf(loadChannels(prefs)) }
    var favorites by remember { mutableStateOf(prefs.getStringSet("favorites", emptySet())?.toSet() ?: emptySet()) }
    var query by remember { mutableStateOf("") }
    var selectedGroup by remember { mutableStateOf("Todos") }
    var streamUrl by remember { mutableStateOf("") }
    var currentUrl by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Listo para reproducir") }
    var selectedTab by remember { mutableStateOf("INICIO") }
    var showXtream by remember { mutableStateOf(false) }
    var server by remember { mutableStateOf("http://") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var epgMessage by remember { mutableStateOf("EPG no importada") }

    val player = remember {
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(15000, 60000, 1500, 3000)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()
        ExoPlayer.Builder(context)
            .setLoadControl(loadControl)
            .setMediaSourceFactory(DefaultMediaSourceFactory(PlayerCache.dataSourceFactory(context)))
            .build()
    }

    fun persist(list: List<Channel>) {
        val array = JSONArray()
        list.forEach { c ->
            array.put(JSONObject().put("name", c.name).put("url", c.url).put("group", c.group)
                .put("logo", c.logo).put("tvgId", c.tvgId))
        }
        prefs.edit().putString("channels", array.toString()).apply()
    }

    fun play(url: String) {
        if (!url.startsWith("http://", true) && !url.startsWith("https://", true)) {
            status = "URL no válida. Usá HTTP o HTTPS."
            return
        }
        currentUrl = url
        val clean = url.substringBefore('?')
        val item = MediaItem.Builder().setUri(url).apply {
            if (clean.endsWith(".m3u8", true)) setMimeType(MimeTypes.APPLICATION_M3U8)
        }.build()
        player.setMediaItem(item)
        player.prepare()
        player.playWhenReady = true
        status = "Conectando con la transmisión…"
    }

    val m3uPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                val imported = M3uParser.parse(text)
                if (imported.isNotEmpty()) {
                    channels = (channels + imported).distinctBy { it.url }
                    persist(channels)
                    status = "Importados ${imported.size} canales M3U"
                } else status = "No se encontraron canales válidos en la lista"
            } catch (e: Exception) { status = "Error al importar M3U: ${e.message}" }
        }
    }

    val epgPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                val programs = context.contentResolver.openInputStream(uri)?.use { EpgParser.parse(it) }.orEmpty()
                epgMessage = "EPG cargada: ${programs.size} programas"
                status = epgMessage
            } catch (e: Exception) { epgMessage = "No se pudo leer el XMLTV"; status = epgMessage }
        }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) { status = "Error: ${error.errorCodeName}" }
            override fun onPlaybackStateChanged(state: Int) {
                status = when (state) {
                    Player.STATE_BUFFERING -> "Bufferizando transmisión…"
                    Player.STATE_READY -> "Reproduciendo"
                    Player.STATE_ENDED -> "Transmisión finalizada"
                    else -> status
                }
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener); player.release() }
    }

    MaterialTheme(colorScheme = darkColorScheme(primary = Neon, background = Black, surface = Panel, onPrimary = Black, onBackground = Color.White, onSurface = Color.White)) {
        Column(Modifier.fillMaxSize().background(Black)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 15.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("◈", color = Neon, fontSize = 31.sp, fontWeight = FontWeight.Black)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("NOVA IPTV", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                    Text("PREMIUM  •  LIVE EXPERIENCE", color = Neon, fontSize = 9.sp, letterSpacing = 2.sp)
                }
                Text("● ONLINE", color = Neon, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("INICIO", "EN VIVO", "LISTAS", "AJUSTES").forEach { tab ->
                    Box(Modifier.weight(1f).background(if (selectedTab == tab) Neon.copy(alpha = .15f) else Panel, RoundedCornerShape(11.dp))
                        .border(1.dp, if (selectedTab == tab) Neon.copy(alpha = .7f) else Color(0xFF26352A), RoundedCornerShape(11.dp))
                        .clickable { selectedTab = tab }.padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                        Text(tab, color = if (selectedTab == tab) Neon else Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            LazyColumn(Modifier.weight(1f).padding(horizontal = 13.dp)) {
                item {
                    Spacer(Modifier.height(15.dp))
                    Text(when (selectedTab) { "EN VIVO" -> "CANALES EN VIVO"; "LISTAS" -> "GESTIÓN DE LISTAS"; "AJUSTES" -> "CONFIGURACIÓN"; else -> "TU TELEVISIÓN, SIN LÍMITES" },
                        color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Experiencia IPTV avanzada • negro + verde neón", color = Muted, fontSize = 11.sp)
                    Spacer(Modifier.height(13.dp))
                    Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(17.dp)).border(1.dp, Neon.copy(alpha = .35f), RoundedCornerShape(17.dp)).padding(12.dp)) {
                        Text("NOVA PLAYER", color = Neon, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                        Spacer(Modifier.height(8.dp))
                        Box(Modifier.fillMaxWidth().height(190.dp).background(Color.Black, RoundedCornerShape(10.dp))) {
                            AndroidView(factory = { ctx -> PlayerView(ctx).apply { this.player = player; useController = true } },
                                update = { it.player = player }, modifier = Modifier.fillMaxSize())
                            if (currentUrl.isBlank()) Text("NOVA  •  PLAYER", color = Neon.copy(alpha = .75f), modifier = Modifier.align(Alignment.Center), fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(7.dp))
                        Text(status, color = Muted, fontSize = 10.sp)
                        Spacer(Modifier.height(9.dp))
                        BasicTextField(value = streamUrl, onValueChange = { streamUrl = it }, modifier = Modifier.fillMaxWidth()
                            .background(Color(0xFF07100A), RoundedCornerShape(9.dp)).border(1.dp, Color(0xFF31543A), RoundedCornerShape(9.dp)).padding(12.dp),
                            singleLine = true, textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 12.sp),
                            decorationBox = { inner -> if (streamUrl.isEmpty()) Text("http://IP:PUERTO/canal.m3u8 o URL del canal", color = Muted, fontSize = 11.sp); inner() })
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = { play(streamUrl.trim()) }, modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Neon, contentColor = Black), shape = RoundedCornerShape(9.dp)) {
                            Text("▶  REPRODUCIR URL", fontWeight = FontWeight.Black)
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Text("IMPORTAR CONTENIDO", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        ActionChip("＋ M3U / M3U8") { m3uPicker.launch(arrayOf("*/*")) }
                        ActionChip("＋ XTREAM") { showXtream = true }
                    }
                    Spacer(Modifier.height(7.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        ActionChip("＋ EPG XMLTV") { epgPicker.launch(arrayOf("*/*")) }
                        ActionChip("★ FAVORITOS") { selectedTab = "EN VIVO"; selectedGroup = "Favoritos" }
                    }
                    Text(epgMessage, color = Muted, fontSize = 10.sp, modifier = Modifier.padding(top = 6.dp))
                    Spacer(Modifier.height(14.dp))
                    Text("CANALES  •  ${channels.size}", color = Neon, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(7.dp))
                    BasicTextField(value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth()
                        .background(Panel, RoundedCornerShape(9.dp)).padding(11.dp), singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 12.sp),
                        decorationBox = { inner -> if (query.isEmpty()) Text("Buscar canal…", color = Muted, fontSize = 12.sp); inner() })
                    Spacer(Modifier.height(8.dp))
                    val groups = listOf("Todos", "Favoritos") + channels.map { it.group }.distinct().filter { it.isNotBlank() }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        groups.take(5).forEach { group ->
                            Text(group, color = if (selectedGroup == group) Neon else Muted, fontSize = 10.sp,
                                modifier = Modifier.clickable { selectedGroup = group }.background(Panel, RoundedCornerShape(7.dp)).padding(8.dp))
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
                val visible = channels.filter { c ->
                    (selectedGroup == "Todos" || (selectedGroup == "Favoritos" && c.url in favorites) || c.group == selectedGroup) &&
                        (query.isBlank() || c.name.contains(query, true) || c.group.contains(query, true))
                }
                items(visible, key = { it.url }) { channel ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).background(Panel, RoundedCornerShape(11.dp))
                        .clickable { play(channel.url) }.padding(11.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("▶", color = Neon, fontSize = 15.sp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(channel.name, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Text(channel.group, color = Muted, fontSize = 9.sp)
                        }
                        Text(if (channel.url in favorites) "★" else "☆", color = Neon, fontSize = 20.sp,
                            modifier = Modifier.clickable {
                                favorites = if (channel.url in favorites) favorites - channel.url else favorites + channel.url
                                prefs.edit().putStringSet("favorites", favorites).apply()
                            }.padding(horizontal = 8.dp))
                    }
                }
                if (visible.isEmpty()) item {
                    Text("Todavía no hay canales. Importá una lista M3U o conectá Xtream Codes.", color = Muted, fontSize = 11.sp, modifier = Modifier.padding(vertical = 18.dp))
                }
                item { Spacer(Modifier.height(20.dp)) }
            }
        }

        if (showXtream) {
            AlertDialog(onDismissRequest = { showXtream = false }, containerColor = Panel,
                title = { Text("Conectar Xtream Codes", color = Neon, fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        FormField("Servidor (http://IP:PUERTO)", server) { server = it }
                        FormField("Usuario", username) { username = it }
                        FormField("Contraseña", password) { password = it }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        showXtream = false
                        scope.launch {
                            status = "Conectando a Xtream Codes…"
                            try {
                                val result = withContext(Dispatchers.IO) {
                                    XtreamClient.loadLive(XtreamCredentials(server, username, password))
                                }
                                channels = (channels + result).distinctBy { it.url }
                                persist(channels)
                                status = "Xtream: ${result.size} canales importados"
                            } catch (e: Exception) { status = "Error Xtream: ${e.message}" }
                        }
                    }) { Text("CONECTAR", color = Neon) }
                },
                dismissButton = { TextButton(onClick = { showXtream = false }) { Text("CANCELAR", color = Muted) } }
            )
        }
    }
}

@Composable
private fun ActionChip(label: String, onClick: () -> Unit) {
    Text(label, color = Neon, fontSize = 10.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.background(Color(0xFF142219), RoundedCornerShape(9.dp))
            .border(1.dp, Color(0xFF31543A), RoundedCornerShape(9.dp))
            .clickable(onClick = onClick).padding(horizontal = 11.dp, vertical = 10.dp))
}

@Composable
private fun FormField(label: String, value: String, onValue: (String) -> Unit) {
    Column {
        Text(label, color = Muted, fontSize = 10.sp)
        BasicTextField(value = value, onValueChange = onValue, singleLine = true,
            modifier = Modifier.fillMaxWidth().background(Color(0xFF07100A), RoundedCornerShape(8.dp)).padding(10.dp),
            textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 12.sp))
    }
}

private fun loadChannels(prefs: android.content.SharedPreferences): List<Channel> {
    return try {
        val array = JSONArray(prefs.getString("channels", "[]"))
        buildList {
            for (i in 0 until array.length()) {
                val o = array.getJSONObject(i)
                add(Channel(o.optString("name"), o.optString("url"), o.optString("group", "General"),
                    o.optString("logo"), o.optString("tvgId")))
            }
        }
    } catch (_: Exception) { emptyList() }
}