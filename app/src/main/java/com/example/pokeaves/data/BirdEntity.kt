package com.example.pokeaves.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "birds")
data class BirdEntity(
    @PrimaryKey val key: String, // ej: "chincol" o "chincol_zonotrichia"
    val nombreComun: String,
    val nombreCientifico: String?,
    val descripcion: String?,
    val datos: String?,          // guardamos listas como texto
    val distinguir: String?,
    val fotoPath: String?,       // ruta local del jpg
    val mejorConfianza: Int,
    val firstSeenAt: Long,
    val lastSeenAt: Long,
    val seenCount: Int,
    val isNew: Boolean = false
)
