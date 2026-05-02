package net.mbullington.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import net.mbullington.data.db.entity.EpisodeEntity

data class EpisodeWithShowPoster(
    val uri: String,
    val seasonUri: String,
    val episodeNumber: Int,
    val title: String,
    val plot: String?,
    val runtime: Int?,
    val watched: Boolean,
    val resumePositionMs: Long,
    val lastPlayedAt: Long?,
    val addedAt: Long,
    val showPosterUri: String?,
    val showTitle: String?
)

@Dao
interface EpisodeDao {

    @Query("SELECT * FROM episodes WHERE seasonUri = :seasonUri ORDER BY episodeNumber ASC")
    fun getEpisodesForSeason(seasonUri: String): Flow<List<EpisodeEntity>>

    @Query("""
        SELECT e.* FROM episodes e
        INNER JOIN seasons s ON e.seasonUri = s.uri
        WHERE s.showUri = :showUri
        ORDER BY s.seasonNumber ASC, e.episodeNumber ASC
    """)
    fun getEpisodesForShow(showUri: String): Flow<List<EpisodeEntity>>

    @Query("""
        SELECT e.uri, e.seasonUri, e.episodeNumber, e.title, e.plot, e.runtime,
               e.watched, e.resumePositionMs, e.lastPlayedAt, e.addedAt,
               sh.posterUri as showPosterUri, sh.title as showTitle
        FROM episodes e
        INNER JOIN seasons s ON e.seasonUri = s.uri
        INNER JOIN shows sh ON s.showUri = sh.uri
        WHERE e.resumePositionMs > 0 AND NOT e.watched
        ORDER BY e.lastPlayedAt DESC LIMIT :limit
    """)
    fun getContinueWatchingWithShowPoster(limit: Int = 10): Flow<List<EpisodeWithShowPoster>>

    @Query("""
        SELECT e.uri, e.seasonUri, e.episodeNumber, e.title, e.plot, e.runtime,
               e.watched, e.resumePositionMs, e.lastPlayedAt, e.addedAt,
               sh.posterUri as showPosterUri, sh.title as showTitle
        FROM episodes e
        INNER JOIN seasons s ON e.seasonUri = s.uri
        INNER JOIN shows sh ON s.showUri = sh.uri
        WHERE NOT e.watched
          AND EXISTS (
              SELECT 1
              FROM seasons watchedSeason
              INNER JOIN episodes watchedEpisode ON watchedEpisode.seasonUri = watchedSeason.uri
              WHERE watchedSeason.showUri = sh.uri
                AND watchedEpisode.watched
          )
          AND e.uri = (
              SELECT nextEpisode.uri
              FROM episodes nextEpisode
              INNER JOIN seasons nextSeason ON nextEpisode.seasonUri = nextSeason.uri
              WHERE nextSeason.showUri = sh.uri
                AND NOT nextEpisode.watched
              ORDER BY nextSeason.seasonNumber ASC, nextEpisode.episodeNumber ASC
              LIMIT 1
          )
        ORDER BY (
            SELECT MAX(watchedEpisode.lastPlayedAt)
            FROM seasons watchedSeason
            INNER JOIN episodes watchedEpisode ON watchedEpisode.seasonUri = watchedSeason.uri
            WHERE watchedSeason.showUri = sh.uri
              AND watchedEpisode.watched
        ) DESC
        LIMIT :limit
    """)
    fun getUpNextWithShowPoster(limit: Int = 10): Flow<List<EpisodeWithShowPoster>>

    @Query("SELECT * FROM episodes WHERE uri = :uri")
    suspend fun getByUri(uri: String): EpisodeEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(episode: EpisodeEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(episodes: List<EpisodeEntity>)

    @Query("UPDATE episodes SET resumePositionMs = :positionMs, lastPlayedAt = :timestamp WHERE uri = :uri")
    suspend fun updatePlaybackPosition(uri: String, positionMs: Long, timestamp: Long = System.currentTimeMillis())

    @Query("UPDATE episodes SET watched = :watched, resumePositionMs = 0, lastPlayedAt = :timestamp WHERE uri = :uri")
    suspend fun setWatched(uri: String, watched: Boolean, timestamp: Long = System.currentTimeMillis())

    @Query("DELETE FROM episodes WHERE uri = :uri")
    suspend fun delete(uri: String)

    @Query("DELETE FROM episodes WHERE uri NOT IN (:activeUris)")
    suspend fun deleteStale(activeUris: List<String>)

    @Query("DELETE FROM episodes")
    suspend fun deleteAll()
}
