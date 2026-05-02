package net.mbullington.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import net.mbullington.data.db.dao.EpisodeDao
import net.mbullington.data.db.dao.MovieDao
import net.mbullington.data.db.dao.SeasonDao
import net.mbullington.data.db.dao.ShowDao
import net.mbullington.data.db.entity.EpisodeEntity
import net.mbullington.data.db.entity.MovieEntity
import net.mbullington.data.db.entity.SeasonEntity
import net.mbullington.data.db.entity.ShowEntity

@Database(
    entities = [
        MovieEntity::class,
        ShowEntity::class,
        SeasonEntity::class,
        EpisodeEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun movieDao(): MovieDao
    abstract fun showDao(): ShowDao
    abstract fun seasonDao(): SeasonDao
    abstract fun episodeDao(): EpisodeDao

    companion object {
        fun create(context: Context): AppDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                "mplayer.db"
            ).build()
        }
    }
}
