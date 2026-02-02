package com.example.pokeaves

import android.content.Intent
import android.media.MediaPlayer
import android.os.Bundle
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.example.pokeaves.data.BirdDatabase
import com.example.pokeaves.data.BirdEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PokedexActivity : AppCompatActivity() {

    private lateinit var recycler: RecyclerView
    private lateinit var adapter: BirdAdapter
    private lateinit var txtCounter: TextView
    private lateinit var btnBack: ImageView

    // ✅ Música (se reinicia al entrar a la colección)
    private var bg: MediaPlayer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_pokedex)

        recycler = findViewById(R.id.recycler)
        txtCounter = findViewById(R.id.txt_counter)
        btnBack = findViewById(R.id.btn_back)

        btnBack.setOnClickListener { finish() }

        recycler.layoutManager = GridLayoutManager(this, 3)
        recycler.setHasFixedSize(true)

        adapter = BirdAdapter { bird ->
            startActivity(Intent(this, BirdDetailActivity::class.java).apply {
                putExtra("key", bird.key)
            })
        }
        recycler.adapter = adapter
    }

    override fun onStart() {
        super.onStart()
        // ✅ Inicia música (reinicia cada vez que entras)
        if (bg == null) {
            bg = MediaPlayer.create(this, R.raw.fondo).apply {
                isLooping = true
                setVolume(0.3f, 0.3f)
            }
        }
        try { bg?.start() } catch (_: Exception) {}
    }

    override fun onStop() {
        super.onStop()
        // ✅ Se pausa SOLO si la app deja de estar visible (o cambias a otra)
        try { if (bg?.isPlaying == true) bg?.pause() } catch (_: Exception) {}
    }

    override fun onDestroy() {
        super.onDestroy()
        try { bg?.release() } catch (_: Exception) {}
        bg = null
    }

    override fun onResume() {
        super.onResume()
        loadData()
    }

    private fun loadData() {
        lifecycleScope.launch {
            val dao = BirdDatabase.get(this@PokedexActivity).birdDao()

            val list = withContext(Dispatchers.IO) {
                dao.getAll().sortedByDescending { it.lastSeenAt }
            }

            txtCounter.text = if (list.isEmpty()) {
                "Descubiertas: 0 (aún no registras aves)"
            } else {
                "Descubiertas: ${list.size}"
            }

            adapter.submitList(list)
        }
    }
}

// =====================
// ListAdapter + DiffUtil
// =====================
private val DIFF = object : DiffUtil.ItemCallback<BirdEntity>() {
    override fun areItemsTheSame(oldItem: BirdEntity, newItem: BirdEntity) = oldItem.key == newItem.key
    override fun areContentsTheSame(oldItem: BirdEntity, newItem: BirdEntity) = oldItem == newItem
}

class BirdAdapter(private val onClick: (BirdEntity) -> Unit) :
    ListAdapter<BirdEntity, BirdVH>(DIFF) {

    override fun onCreateViewHolder(parent: android.view.ViewGroup, viewType: Int): BirdVH {
        val v = android.view.LayoutInflater.from(parent.context)
            .inflate(R.layout.item_bird, parent, false)
        return BirdVH(v, onClick)
    }

    override fun onBindViewHolder(holder: BirdVH, position: Int) {
        holder.bind(getItem(position))
    }
}

class BirdVH(itemView: android.view.View, private val onClick: (BirdEntity) -> Unit) :
    RecyclerView.ViewHolder(itemView) {

    private val img: ImageView = itemView.findViewById(R.id.img)
    private val name: TextView = itemView.findViewById(R.id.name)
    private val sub: TextView = itemView.findViewById(R.id.sub)

    private var current: BirdEntity? = null

    init {
        itemView.setOnClickListener { current?.let(onClick) }
    }

    fun bind(b: BirdEntity) {
        current = b

        name.text = b.nombreComun.ifBlank { "Sin nombre" }
        sub.text = "${b.mejorConfianza}% • ${b.seenCount}x"

        val p = b.fotoPath

        img.load(p) {
            placeholder(R.drawable.silhouette_bird)
            error(R.drawable.silhouette_bird)
            crossfade(true)
            size(220)
        }
    }
}
