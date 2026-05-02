package net.mbullington.data.db.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "episodes",
    foreignKeys = [
        ForeignKey(
            entity = SeasonEntity::class,
            parentColumns = ["uri"],
            childColumns = ["seasonUri"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("seasonUri")]
)
data class EpisodeEntity(
    @PrimaryKey
    val uri: String, // video file URI
    val seasonUri: String,
    val episodeNumber: Int,
    val title: String,
    val plot: String? = null,
    val runtime: Int? = null, // in minutes
    val watched: Boolean = false,
    val resumePositionMs: Long = 0,
    val lastPlayedAt: Long? = null,
    val addedAt: Long = System.currentTimeMillis()
)
