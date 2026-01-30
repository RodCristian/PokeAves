package com.example.pokeaves

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.pokeaves.data.BirdDatabase
import com.example.pokeaves.data.BirdEntity
import kotlinx.coroutines.*

class PokedexActivity : AppCompatActivity() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var recycler: RecyclerView
    private lateinit var adapter: BirdAdapter
    private lateinit var txtCounter: TextView
    private lateinit var btnBack: ImageView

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

    override fun onResume() {
        super.onResume()
        loadData()
    }

    private fun loadData() {
        scope.launch {
            val dao = BirdDatabase.get(this@PokedexActivity).birdDao()
            val list = withContext(Dispatchers.IO) { dao.getAll() }
                .sortedByDescending { it.lastSeenAt }

            Log.d("PokeAves", "POKEDEX size=${list.size}")

            txtCounter.text = if (list.isEmpty()) {
                "Descubiertas: 0 (aún no registras aves)"
            } else {
                "Descubiertas: ${list.size}"
            }

            adapter.submit(list)

            recycler.post {
                Log.d("PokeAves", "Recycler w=${recycler.width} h=${recycler.height} items=${adapter.itemCount}")
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }
}

// =====================
// Adapter + ViewHolder
// =====================
class BirdAdapter(private val onClick: (BirdEntity) -> Unit) :
    RecyclerView.Adapter<BirdVH>() {

    private val items = mutableListOf<BirdEntity>()

    fun submit(list: List<BirdEntity>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: android.view.ViewGroup, viewType: Int): BirdVH {
        val v = android.view.LayoutInflater.from(parent.context)
            .inflate(R.layout.item_bird, parent, false)
        return BirdVH(v, onClick)
    }

    override fun onBindViewHolder(holder: BirdVH, position: Int) {
        Log.d("PokeAves", "onBind pos=$position")
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size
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

        // Placeholder visible sí o sí
        img.setImageResource(R.drawable.silhouette_bird)

        val p = b.fotoPath
        if (!p.isNullOrBlank()) {
            try {
                val uri = when {
                    p.startsWith("content://") -> Uri.parse(p)
                    p.startsWith("file://") -> Uri.parse(p)
                    p.startsWith("/") -> Uri.fromFile(java.io.File(p))
                    else -> Uri.parse(p)
                }
                img.setImageURI(uri)
            } catch (e: Exception) {
                // si falla, queda el placeholder
                img.setImageResource(R.drawable.silhouette_bird)
            }
        }
    }
}
