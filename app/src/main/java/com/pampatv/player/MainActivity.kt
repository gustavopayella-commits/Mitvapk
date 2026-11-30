package com.pampatv.player

import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

class MainActivity : AppCompatActivity() {
    private lateinit var root: LinearLayout
    private lateinit var playerFrame: FrameLayout
    private lateinit var playerView: PlayerView
    private lateinit var channelList: ListView
    private lateinit var urlInput: EditText
    private lateinit var status: TextView
    private var exo: ExoPlayer? = null
    private var channels: List<Channel> = emptyList()
    private var currentChannel: Channel? = null

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(8, 13, 24)
        window.navigationBarColor = Color.rgb(8, 13, 24)
        buildUi()
        initExo()
    }

    private fun buildUi() {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(11, 18, 32))
            setPadding(dp(14), dp(12), dp(14), dp(8))
        }
        root.addView(TextView(this).apply {
            text = "✦  PAMPA TV"; textSize = 25f; setTextColor(Color.rgb(70, 220, 205))
            gravity = Gravity.CENTER_VERTICAL; typeface = android.graphics.Typeface.DEFAULT_BOLD
        }, LinearLayout.LayoutParams(-1, dp(45)))
        root.addView(TextView(this).apply {
            text = "TU TELEVISIÓN, EN UN SOLO LUGAR"; textSize = 10f
            letterSpacing = .16f; setTextColor(Color.LTGRAY)
        })
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        urlInput = EditText(this).apply {
            hint = "Pegá la URL de tu lista M3U"; setHintTextColor(Color.GRAY)
            setTextColor(Color.WHITE); textSize = 13f; setSingleLine(true)
            setPadding(dp(12), 0, dp(8), 0); setBackgroundColor(Color.rgb(25, 36, 54))
        }
        row.addView(urlInput, LinearLayout.LayoutParams(0, dp(48), 1f))
        row.addView(Button(this).apply {
            text = "CARGAR"; setTextColor(Color.WHITE)
            backgroundTintList = android.content.res.ColorStateList.valueOf(Color.rgb(10, 150, 140))
            setOnClickListener { loadPlaylist(urlInput.text.toString().trim()) }
        }, LinearLayout.LayoutParams(dp(104), dp(48)))
        root.addView(row, LinearLayout.LayoutParams(-1, dp(52)).apply { topMargin = dp(10) })
        status = TextView(this).apply {
            text = "Ingresá una lista M3U para comenzar"; setTextColor(Color.LTGRAY)
            textSize = 12f; setPadding(2, dp(7), 2, dp(7))
        }
        root.addView(status)
        playerFrame = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        playerView = PlayerView(this).apply { useController = true; controllerAutoShow = true }
        playerFrame.addView(playerView, FrameLayout.LayoutParams(-1, -1))
        root.addView(playerFrame, LinearLayout.LayoutParams(-1, 0, 1.15f).apply { topMargin = dp(4) })
        root.addView(TextView(this).apply {
            text = "CANALES"; textSize = 14f; setTextColor(Color.rgb(70, 220, 205))
            typeface = android.graphics.Typeface.DEFAULT_BOLD; setPadding(2, dp(10), 2, dp(6))
        })
        channelList = ListView(this).apply {
            divider = android.graphics.drawable.ColorDrawable(Color.rgb(35, 49, 68)); dividerHeight = dp(1)
            setBackgroundColor(Color.rgb(15, 24, 39))
            setOnItemClickListener { _, _, position, _ -> play(channels[position]) }
        }
        root.addView(channelList, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
    }

    private fun initExo() {
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(1000, 20000, 1000, 1500).build()
        exo = ExoPlayer.Builder(this).setLoadControl(loadControl).build().also { player ->
            playerView.player = player
            player.addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_BUFFERING && currentChannel != null) {
                        status.text = "Conectando: ${currentChannel?.name}"
                    } else if (playbackState == Player.STATE_READY && currentChannel != null) {
                        status.text = "Reproduciendo: ${currentChannel?.name}"
                    }
                }

                override fun onPlayerError(error: PlaybackException) {
                    val detail = error.cause?.message ?: error.message ?: "formato o enlace no compatible"
                    status.text = "No se pudo reproducir ${currentChannel?.name ?: "el canal"}: $detail"
                }
            })
        }
    }

    private fun loadPlaylist(url: String) {
        if (url.isBlank()) { status.text = "Pegá primero la dirección de tu lista M3U."; return }
        status.text = "Descargando lista..."
        lifecycleScope.launch {
            try {
                val content = withContext(Dispatchers.IO) {
                    val client = OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS)
                        .readTimeout(60, TimeUnit.SECONDS).followRedirects(true).build()
                    val request = Request.Builder().url(url).header("User-Agent", "PampaTV/1.0").build()
                    client.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) error("HTTP ${response.code}")
                        response.body?.string() ?: error("Lista vacía")
                    }
                }
                channels = withContext(Dispatchers.Default) { M3uParser.parse(content) }
                channelList.adapter = object : ArrayAdapter<Channel>(
                    this@MainActivity, android.R.layout.simple_list_item_2, android.R.id.text1, channels
                ) {
                    override fun getView(position: Int, convertView: View?, parent: android.view.ViewGroup): View {
                        val view = super.getView(position, convertView, parent)
                        val item = channels[position]
                        view.findViewById<TextView>(android.R.id.text1).apply {
                            text = item.name; setTextColor(Color.WHITE); textSize = 14f
                        }
                        view.findViewById<TextView>(android.R.id.text2).apply {
                            text = item.group; setTextColor(Color.LTGRAY); textSize = 11f
                        }
                        view.setBackgroundColor(Color.rgb(15, 24, 39))
                        return view
                    }
                }
                status.text = "Lista cargada: ${channels.size} canales"
                if (channels.isNotEmpty()) play(channels.first())
            } catch (e: Exception) {
                status.text = "No se pudo cargar la lista: ${e.message ?: "revisá el enlace"}"
            }
        }
    }

    private fun play(channel: Channel) {
        currentChannel = channel
        status.text = "Conectando: ${channel.name}"
        playerView.visibility = View.VISIBLE
        val headers = mutableMapOf("User-Agent" to (channel.userAgent ?: "PampaTV/1.0 (Android)"))
        channel.referer?.let { headers["Referer"] = it }
        try {
            val dataSource = OkHttpDataSource.Factory(OkHttpClient.Builder().followRedirects(true).build())
                .setDefaultRequestProperties(headers)
            val source = DefaultMediaSourceFactory(this).setDataSourceFactory(dataSource)
            exo?.stop()
            exo?.setMediaSource(source.createMediaSource(MediaItem.fromUri(Uri.parse(channel.url))))
            exo?.prepare()
            exo?.playWhenReady = true
        } catch (e: Exception) {
            status.text = "Error al iniciar ${channel.name}: ${e.message ?: "enlace inválido"}"
        }
    }

    override fun onStop() {
        exo?.pause()
        super.onStop()
    }

    override fun onDestroy() {
        playerView.player = null
        exo?.release()
        exo = null
        super.onDestroy()
    }
}
