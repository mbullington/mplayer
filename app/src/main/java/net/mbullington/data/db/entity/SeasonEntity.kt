package net.mbullington.data.db.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "seasons",
    foreignKeys = [
        ForeignKey(
            entity = ShowEntity::class,
            parentColumns = ["uri"],
            childColumns = ["showUri"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("showUri")]
)
data class SeasonEntity(
    @PrimaryKey
    val uri: String, // folder URI
    val showUri: String,
    val seasonNumber: Int,
    val posterUri: String? = null
)
