package com.example.pokeaves

import android.media.MediaPlayer
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.example.pokeaves.data.BirdDatabase
import kotlinx.coroutines.*

class BirdDetailActivity : AppCompatActivity() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    // ✅ Música (se reinicia al entrar a detalle)
    private var bg: MediaPlayer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_bird_detail)

        val key = intent.getStringExtra("key") ?: return

        val img = findViewById<ImageView>(R.id.img)
        val btnBack = findViewById<ImageView>(R.id.btn_back)

        val title = findViewById<TextView>(R.id.title)
        val subtitle = findViewById<TextView>(R.id.subtitle)

        val txtConf = findViewById<TextView>(R.id.txt_conf)
        val txtSeen = findViewById<TextView>(R.id.txt_seen)

        val secDesc = findViewById<TextView>(R.id.section_desc)
        val secDatos = findViewById<TextView>(R.id.section_datos)
        val secDist = findViewById<TextView>(R.id.section_dist)

        val desc = findViewById<TextView>(R.id.txt_desc)
        val datos = findViewById<TextView>(R.id.txt_datos)
        val dist = findViewById<TextView>(R.id.txt_dist)
        val reg = findViewById<TextView>(R.id.txt_reg)

        btnBack.setOnClickListener { finish() }

        scope.launch {
            val dao = BirdDatabase.get(this@BirdDetailActivity).birdDao()

            // ✅ al entrar, quita NEW
            withContext(Dispatchers.IO) { dao.markNotNew(key) }

            val bird = withContext(Dispatchers.IO) { dao.getByKey(key) } ?: return@launch

            title.text = "🦜 ${bird.nombreComun}"
            subtitle.text = bird.nombreCientifico?.let { "🔬 $it" }.orEmpty()

            txtConf.text = "Confianza ${bird.mejorConfianza}%"
            txtSeen.text = "Visto ${bird.seenCount}x"

            // Secciones: si vienen vacías, las escondemos
            if (bird.descripcion.isNullOrBlank()) {
                secDesc.visibility = View.GONE
                desc.visibility = View.GONE
            } else {
                desc.text = bird.descripcion
            }

            if (bird.datos.isNullOrBlank()) {
                secDatos.visibility = View.GONE
                datos.visibility = View.GONE
            } else {
                datos.text = bird.datos
            }

            if (bird.distinguir.isNullOrBlank()) {
                secDist.visibility = View.GONE
                dist.visibility = View.GONE
            } else {
                dist.text = bird.distinguir
            }

            reg.text = buildString {
                append("• Visto: ").append(bird.seenCount).append(" veces\n")
                append("• Primera vez: ")
                    .append(android.text.format.DateFormat.format("dd/MM/yyyy HH:mm", bird.firstSeenAt))
                    .append("\n")
                append("• Última vez: ")
                    .append(android.text.format.DateFormat.format("dd/MM/yyyy HH:mm", bird.lastSeenAt))
            }

            if (!bird.fotoPath.isNullOrBlank()) {
                img.setImageURI(Uri.parse(bird.fotoPath))
            }
        }
    }

    // ✅ Inicia música (reinicia)
    override fun onStart() {
        super.onStart()
        if (bg == null) {
            bg = MediaPlayer.create(this, R.raw.fondo).apply {
                isLooping = true
                setVolume(0.3f, 0.3f)
            }
        }
        try { bg?.start() } catch (_: Exception) {}
    }

    // ✅ Se pausa si la Activity deja de estar visible
    override fun onStop() {
        super.onStop()
        try { if (bg?.isPlaying == true) bg?.pause() } catch (_: Exception) {}
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
        try { bg?.release() } catch (_: Exception) {}
        bg = null
    }
}
