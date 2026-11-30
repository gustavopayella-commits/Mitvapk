package com.pampatv.app

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.PlayerView
import com.pampatv.app.data.database.PampaDatabase
import com.pampatv.app.data.model.Channel
import com.pampatv.app.data.repository.IPTVRepository
import com.pampatv.app.parser.M3UParser
import com.pampatv.app.parser.EPGParser
import com.pampatv.app.data.model.EpgProgram
import com.pampatv.app.player.PlayerManager
import com.pampatv.app.ui.theme.PampaTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            PampaTheme {
                PampaApp()
            }
        }
    }
}

@Composable
private fun PampaApp() {

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val repository = remember {
        IPTVRepository(PampaDatabase.get(context).channelDao())
    }

    var channels by remember { mutableStateOf(listOf<Channel>()) }
    var selected by remember { mutableStateOf<Channel?>(null) }
    var search by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Todos") }
    var error by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var showXtream by remember { mutableStateOf(false) }

    var server by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    var favoriteIds by remember { mutableStateOf(setOf<String>()) }
    var favoritesOnly by remember { mutableStateOf(false) }

    var epgPrograms by remember {
        mutableStateOf(listOf<EpgProgram>())
    }

    // Reproductor Media3. No se utiliza VLC.
    val playerManager = remember {
        PlayerManager(context) { }
    }

    val epgPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->

        if (uri != null) {
            scope.launch {
                try {
                    val xml = withContext(Dispatchers.IO) {
                        context.contentResolver
                            .openInputStream(uri)
                            ?.bufferedReader()
                            ?.use { it.readText() } ?: ""
                    }

                    epgPrograms = withContext(Dispatchers.Default) {
                        EPGParser.parse(xml)
                    }

                    error = if (epgPrograms.isEmpty()) {
                        "No se encontraron programas en el XMLTV."
                    } else {
                        "EPG cargada: ${epgPrograms.size} programas."
                    }

                } catch (e: Exception) {
                    error = e.message ?: "No se pudo leer el EPG"
                }
            }
        }
    }

    val playlistPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->

        if (uri != null) {
            loading = true
            error = ""

            scope.launch {
                try {
                    val text = withContext(Dispatchers.IO) {
                        context.contentResolver
                            .openInputStream(uri)
                            ?.bufferedReader()
                            ?.use { it.readText() } ?: ""
                    }

                    val parsed = withContext(Dispatchers.Default) {
                        M3UParser.parse(text)
                    }

                    channels = parsed

                    if (parsed.isEmpty()) {
                        error = "No se encontraron canales en la lista."
                    }

                } catch (e: Exception) {
                    error = e.message ?: "No se pudo leer la lista"
                }

                loading = false
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            playerManager.release()
        }
    }

    val groups = listOf("Todos") +
            channels.map { it.group }.distinct().sorted()

    val visible = channels.filter {
        (category == "Todos" || it.group == category) &&
        it.name.contains(search, true) &&
        (!favoritesOnly || favoriteIds.contains(it.id))
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF080D18))
            .padding(16.dp)
    ) {

        // ENCABEZADO

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {

            Column {
                Text(
                    "PAMPA TV",
                    color = Color(0xFF35B8FF),
                    fontSize = 27.sp,
                    fontWeight = FontWeight.Black
                )

                Text(
                    "TELEVISIÓN EN VIVO",
                    color = Color(0xFF9AAAC2),
                    fontSize = 10.sp,
                    letterSpacing = 2.sp
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {

                IconButton(
                    onClick = {
                        playlistPicker.launch(arrayOf("*/*"))
                    }
                ) {
                    Icon(
                        Icons.Default.PlaylistAdd,
                        "Importar M3U",
                        tint = Color(0xFF35B8FF)
                    )
                }

                IconButton(
                    onClick = {
                        showXtream = true
                    }
                ) {
                    Icon(
                        Icons.Default.Cloud,
                        "Xtream",
                        tint = Color(0xFF9B7BFF)
                    )
                }

                IconButton(
                    onClick = {
                        epgPicker.launch(arrayOf("*/*"))
                    }
                ) {
                    Icon(
                        Icons.Default.Event,
                        "Importar EPG XMLTV",
                        tint = Color(0xFF35B8FF)
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // REPRODUCTOR

        if (selected != null) {

            Text(
                selected!!.name,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )

            Text(
                "Reproductor Media3",
                color = Color(0xFF35B8FF),
                fontSize = 12.sp
            )

            Box(
                Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .background(
                        Color.Black,
                        RoundedCornerShape(14.dp)
                    )
            ) {

                AndroidView(
                    factory = { viewContext ->
                        PlayerView(viewContext).apply {
                            player = playerManager.exo.player
                            useController = true
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                    update = { view ->
                        view.player = playerManager.exo.player
                    }
                )
            }

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {

                TextButton(
                    onClick = {
                        selected?.let {
                            playerManager.play(it)
                        }
                    }
                ) {
                    Text("RECONECTAR")
                }

                TextButton(
                    onClick = {
                        selected = null
                        playerManager.exo.player.stop()
                    }
                ) {
                    Text("CERRAR")
                }
            }

        } else {

            Box(
                Modifier
                    .fillMaxWidth()
                    .height(145.dp)
                    .background(
                        Color(0xFF111B2B),
                        RoundedCornerShape(18.dp)
                    )
                    .padding(18.dp),
                contentAlignment = Alignment.CenterStart
            ) {

                Column {

                    Text(
                        "Tu televisión, en un solo lugar",
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        "Importá una lista M3U o conectá tu cuenta Xtream",
                        color = Color(0xFF9AAAC2),
                        fontSize = 13.sp
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // BUSCADOR

        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = {
                Text("Buscar canal")
            },
            leadingIcon = {
                Icon(Icons.Default.Search, null)
            }
        )

        Spacer(Modifier.height(8.dp))

        // FILTROS

        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth()
        ) {

            FilterChip(
                selected = !favoritesOnly,
                onClick = {
                    favoritesOnly = false
                },
                label = {
                    Text("Todos")
                }
            )

            FilterChip(
                selected = favoritesOnly,
                onClick = {
                    favoritesOnly = true
                },
                label = {
                    Text("Favoritos")
                }
            )

            groups.drop(1).take(4).forEach { group ->

                FilterChip(
                    selected = category == group,
                    onClick = {
                        category = group
                        favoritesOnly = false
                    },
                    label = {
                        Text(group, maxLines = 1)
                    }
                )
            }
        }

        if (epgPrograms.isNotEmpty()) {
            Text(
                "GUÍA EPG · ${epgPrograms.size} programas cargados",
                color = Color(0xFF9B7BFF),
                fontSize = 11.sp,
                modifier = Modifier.padding(top = 5.dp)
            )
        }

        if (loading) {
            LinearProgressIndicator(
                Modifier.fillMaxWidth()
            )
        }

        if (error.isNotBlank()) {
            Text(
                error,
                color = Color(0xFFFF7777),
                modifier = Modifier.padding(8.dp)
            )
        }

        Text(
            "CANALES  ·  ${visible.size}",
            color = Color(0xFF35B8FF),
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(vertical = 8.dp)
        )

        // LISTA DE CANALES

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {

            items(
                visible,
                key = { it.id }
            ) { channel ->

                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(
                            Color(0xFF111B2B),
                            RoundedCornerShape(12.dp)
                        )
                        .clickable {
                            selected = channel
                            error = ""

                            playerManager.play(channel)
                        }
                        .padding(13.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {

                    Icon(
                        Icons.Default.LiveTv,
                        null,
                        tint = Color(0xFF35B8FF)
                    )

                    Spacer(Modifier.width(12.dp))

                    Column(
                        Modifier.weight(1f)
                    ) {

                        Text(
                            channel.name,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )

                        Text(
                            channel.group,
                            color = Color(0xFF9AAAC2),
                            fontSize = 11.sp
                        )
                    }

                    IconButton(
                        onClick = {
                            favoriteIds =
                                if (favoriteIds.contains(channel.id)) {
                                    favoriteIds - channel.id
                                } else {
                                    favoriteIds + channel.id
                                }
                        }
                    ) {

                        Icon(
                            if (favoriteIds.contains(channel.id))
                                Icons.Default.Favorite
                            else
                                Icons.Default.FavoriteBorder,
                            "Favorito",
                            tint = Color(0xFFFF6B9A)
                        )
                    }

                    Icon(
                        Icons.Default.PlayCircle,
                        null,
                        tint = Color(0xFF35B8FF)
                    )
                }
            }
        }
    }

    // CONEXIÓN XTREAM

    if (showXtream) {

        AlertDialog(
            onDismissRequest = {
                showXtream = false
            },

            title = {
                Text("Conectar Xtream Codes")
            },

            text = {

                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {

                    OutlinedTextField(
                        server,
                        { server = it },
                        label = {
                            Text("Servidor (http://dominio:8080)")
                        },
                        singleLine = true
                    )

                    OutlinedTextField(
                        username,
                        { username = it },
                        label = {
                            Text("Usuario")
                        },
                        singleLine = true
                    )

                    OutlinedTextField(
                        password,
                        { password = it },
                        label = {
                            Text("Contraseña")
                        },
                        singleLine = true
                    )
                }
            },

            confirmButton = {

                TextButton(
                    onClick = {

                        showXtream = false
                        loading = true
                        error = ""

                        scope.launch {
                            try {

                                channels = repository.importXtream(
                                    server,
                                    username,
                                    password
                                )

                                if (channels.isEmpty()) {
                                    error = "La cuenta no devolvió canales."
                                }

                            } catch (e: Exception) {
                                error = e.message ?: "Error al conectar"
                            }

                            loading = false
                        }
                    }
                ) {
                    Text("CONECTAR")
                }
            },

            dismissButton = {

                TextButton(
                    onClick = {
                        showXtream = false
                    }
                ) {
                    Text("CANCELAR")
                }
            }
        )
    }
}
