package net.mbullington.data.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "shows")
data class ShowEntity(
    @PrimaryKey
    val uri: String, // folder URI
    val title: String,
    val plot: String? = null,
    val year: Int? = null,
    val rating: Float? = null,
    val genre: String? = null,
    val studio: String? = null,
    val posterUri: String? = null,
    val fanartUri: String? = null,
    val addedAt: Long = System.currentTimeMillis()
)
