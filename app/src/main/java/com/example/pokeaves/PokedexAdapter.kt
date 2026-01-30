package com.example.pokeaves

import android.net.Uri
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.pokeaves.data.BirdCatalog
import com.example.pokeaves.data.BirdEntity
import com.example.pokeaves.data.PokedexItem

class PokedexAdapter(
    private val onFoundClick: (BirdEntity) -> Unit
) : RecyclerView.Adapter<PokedexVH>() {

    private val items = mutableListOf<PokedexItem>()

    fun submit(list: List<PokedexItem>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PokedexVH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_bird, parent, false)
        return PokedexVH(v, onFoundClick)
    }

    override fun onBindViewHolder(holder: PokedexVH, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size
}

class PokedexVH(itemView: View, private val onFoundClick: (BirdEntity) -> Unit) :
    RecyclerView.ViewHolder(itemView) {

    private val img: ImageView = itemView.findViewById(R.id.img)
    private val name: TextView = itemView.findViewById(R.id.name)
    private val sub: TextView = itemView.findViewById(R.id.sub)
    private val badgeNew: View? = itemView.findViewById(R.id.badge_new)

    fun bind(item: PokedexItem) {
        when (item) {
            is PokedexItem.Found -> {
                val b = item.bird

                name.text = b.nombreComun.ifBlank { "Sin nombre" }
                sub.text = "${b.mejorConfianza}% • ${b.seenCount}x"

                badgeNew?.visibility = if (b.isNew) View.VISIBLE else View.GONE

                itemView.alpha = 1f
                itemView.isClickable = true
                itemView.setOnClickListener { onFoundClick(b) }

                if (!b.fotoPath.isNullOrBlank()) {
                    try { img.setImageURI(Uri.parse(b.fotoPath)) }
                    catch (_: Exception) { img.setImageDrawable(null) }
                } else img.setImageDrawable(null)
            }

            is PokedexItem.Locked -> {
                val key = item.key

                // 🔒 bloqueado: silueta + texto oculto
                name.text = "???"
                sub.text = "Bloqueada"
                badgeNew?.visibility = View.GONE

                itemView.alpha = 0.85f
                itemView.isClickable = false
                itemView.setOnClickListener(null)

                // ✅ silueta “aleatoria estable” según key
                val sil = when (kotlin.math.abs(key.hashCode()) % 3) {
                    0 -> R.drawable.sil_1
                    1 -> R.drawable.sil_2
                    else -> R.drawable.sil_3
                }
                img.setImageResource(sil)
            }
        }
    }
}
