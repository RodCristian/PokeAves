package com.example.pokeaves.data

import com.example.pokeaves.data.BirdEntity

sealed class PokedexItem {
    data class Found(val bird: BirdEntity) : PokedexItem()
    data class Locked(val key: String) : PokedexItem()
}
