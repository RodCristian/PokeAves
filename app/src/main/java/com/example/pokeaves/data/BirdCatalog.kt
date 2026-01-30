package com.example.pokeaves.data

object BirdCatalog {
    // Lista “objetivo” (puedes agregar más)
    val keys = listOf(
        "chincol",
        "gorrión",
        "diuca",
        "tenca",
        "zorzal",
        "loica",
        "queltehue",
        "cachudito",
        "picaflor",
        "tiuque",
        "jilguero",
        "chirihue",
        "paloma",
        "tortola",
        "carpintero",
        "tagua",
        "gaviota",
        "fiu",
        "rayadito",
        "traro"
    )

    // nombres para mostrar mientras estén bloqueadas
    fun displayNameFor(key: String): String {
        return when (key) {
            "chincol" -> "Chincol"
            "gorrión" -> "Gorrión"
            "diuca" -> "Diuca"
            "tenca" -> "Tenca"
            "zorzal" -> "Zorzal"
            "loica" -> "Loica"
            "queltehue" -> "Queltehue"
            "cachudito" -> "Cachudito"
            "picaflor" -> "Picaflor"
            "tiuque" -> "Tiuque"
            else -> key.replaceFirstChar { it.uppercase() }
        }
    }
}
