package com.ejemplo.iptvplayer

import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.ListView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private lateinit var player: ExoPlayer
    private lateinit var playerView: PlayerView
    private lateinit var etSourceUrl: EditText
    private lateinit var btnLoad: Button
    private lateinit var tvStatus: TextView
    private lateinit var lvChannels: ListView

    private val ioExecutor = Executors.newSingleThreadExecutor()
    private val channels = mutableListOf<ChannelItem>()
    private lateinit var adapter: ArrayAdapter<String>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        playerView = findViewById(R.id.playerView)
        etSourceUrl = findViewById(R.id.etSourceUrl)
        btnLoad = findViewById(R.id.btnLoad)
        tvStatus = findViewById(R.id.tvStatus)
        lvChannels = findViewById(R.id.lvChannels)

        adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, mutableListOf())
        lvChannels.adapter = adapter

        player = PlayerManager.createFastBufferedPlayer(this)
        playerView.player = player

        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                tvStatus.text = when (playbackState) {
                    Player.STATE_IDLE -> "Listo"
                    Player.STATE_BUFFERING -> "Cargando buffer..."
                    Player.STATE_READY -> "Reproduciendo"
                    Player.STATE_ENDED -> "Finalizado"
                    else -> "Estado: $playbackState"
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                tvStatus.text = "Error de reproducción: ${error.errorCodeName}"
            }
        })

        btnLoad.setOnClickListener {
            val url = etSourceUrl.text.toString().trim()
            if (url.isEmpty()) return@setOnClickListener
            loadSource(url)
        }

        lvChannels.setOnItemClickListener { _, _, position, _ ->
            val item = channels.getOrNull(position) ?: return@setOnItemClickListener
            playChannel(item)
        }
    }

    private fun loadSource(url: String) {
        tvStatus.text = "Cargando lista o stream..."
        ioExecutor.execute {
            val loaded = try {
                PlaylistParser.fetchFromHttp(url)
            } catch (_: Exception) {
                emptyList()
            }

            runOnUiThread {
                channels.clear()
                channels.addAll(loaded)
                adapter.clear()
                adapter.addAll(loaded.map { "[${it.group}] ${it.name}" })
                adapter.notifyDataSetChanged()

                if (loaded.isEmpty()) {
                    tvStatus.text = "No se encontraron canales o falló la conexión"
                } else {
                    tvStatus.text = "Canales cargados: ${loaded.size}"
                    playChannel(loaded.first())
                }
            }
        }
    }

    private fun playChannel(item: ChannelItem) {
        tvStatus.text = "Abriendo: ${item.name}"
        player.stop()
        player.clearMediaItems()
        player.setMediaItem(PlayerManager.buildMediaItem(item.url))
        player.prepare()
        player.playWhenReady = true
    }

    override fun onStop() {
        super.onStop()
        player.pause()
    }

    override fun onDestroy() {
        super.onDestroy()
        player.release()
        ioExecutor.shutdown()
    }
}
