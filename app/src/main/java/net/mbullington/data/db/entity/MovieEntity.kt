package net.mbullington.data.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "movies")
data class MovieEntity(
    @PrimaryKey
    val uri: String,
    val title: String,
    val plot: String? = null,
    val year: Int? = null,
    val rating: Float? = null,
    val runtime: Int? = null, // in minutes
    val genre: String? = null,
    val tagline: String? = null,
    val studio: String? = null,
    val posterUri: String? = null,
    val fanartUri: String? = null,
    val watched: Boolean = false,
    val resumePositionMs: Long = 0,
    val lastPlayedAt: Long? = null,
    val addedAt: Long = System.currentTimeMillis()
)
