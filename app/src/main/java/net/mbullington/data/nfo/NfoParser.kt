package net.mbullington.data.nfo

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException
import java.io.IOException
import java.io.InputStream

/**
 * Parser for Kodi-style NFO files.
 * Supports <movie>, <tvshow>, and <episodedetails> root elements.
 */
object NfoParser {

    fun parseMovie(inputStream: InputStream): MovieNfo? {
        return try {
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(inputStream, null)
            parser.nextTag()

            if (parser.name == "movie") {
                readMovieNfo(parser)
            } else null
        } catch (e: XmlPullParserException) {
            null
        } catch (e: IOException) {
            null
        }
    }

    fun parseTvShow(inputStream: InputStream): TvShowNfo? {
        return try {
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(inputStream, null)
            parser.nextTag()

            if (parser.name == "tvshow") {
                readTvShowNfo(parser)
            } else null
        } catch (e: XmlPullParserException) {
            null
        } catch (e: IOException) {
            null
        }
    }

    fun parseEpisode(inputStream: InputStream): EpisodeNfo? {
        return try {
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(inputStream, null)
            parser.nextTag()

            if (parser.name == "episodedetails") {
                readEpisodeNfo(parser)
            } else null
        } catch (e: XmlPullParserException) {
            null
        } catch (e: IOException) {
            null
        }
    }

    private fun readMovieNfo(parser: XmlPullParser): MovieNfo {
        var title: String? = null
        var plot: String? = null
        var year: Int? = null
        var rating: Float? = null
        var runtime: Int? = null
        var genre: String? = null
        var tagline: String? = null
        var studio: String? = null

        while (parser.next() != XmlPullParser.END_TAG) {
            if (parser.eventType != XmlPullParser.START_TAG) continue

            when (parser.name) {
                "title" -> title = readText(parser)
                "plot" -> plot = readText(parser)
                "year" -> year = readText(parser).toIntOrNull()
                "rating" -> rating = readText(parser).toFloatOrNull()
                "runtime" -> runtime = readText(parser).filter { it.isDigit() }.toIntOrNull()
                "genre" -> genre = readText(parser)
                "tagline" -> tagline = readText(parser)
                "studio" -> studio = readText(parser)
                else -> skip(parser)
            }
        }

        return MovieNfo(
            title = title,
            plot = plot,
            year = year,
            rating = rating,
            runtime = runtime,
            genre = genre,
            tagline = tagline,
            studio = studio
        )
    }

    private fun readTvShowNfo(parser: XmlPullParser): TvShowNfo {
        var title: String? = null
        var plot: String? = null
        var year: Int? = null
        var rating: Float? = null
        var genre: String? = null
        var studio: String? = null

        while (parser.next() != XmlPullParser.END_TAG) {
            if (parser.eventType != XmlPullParser.START_TAG) continue

            when (parser.name) {
                "title" -> title = readText(parser)
                "plot" -> plot = readText(parser)
                "year" -> year = readText(parser).toIntOrNull()
                "rating" -> rating = readText(parser).toFloatOrNull()
                "genre" -> genre = readText(parser)
                "studio" -> studio = readText(parser)
                else -> skip(parser)
            }
        }

        return TvShowNfo(
            title = title,
            plot = plot,
            year = year,
            rating = rating,
            genre = genre,
            studio = studio
        )
    }

    private fun readEpisodeNfo(parser: XmlPullParser): EpisodeNfo {
        var title: String? = null
        var plot: String? = null
        var season: Int? = null
        var episode: Int? = null
        var runtime: Int? = null

        while (parser.next() != XmlPullParser.END_TAG) {
            if (parser.eventType != XmlPullParser.START_TAG) continue

            when (parser.name) {
                "title" -> title = readText(parser)
                "plot" -> plot = readText(parser)
                "season" -> season = readText(parser).toIntOrNull()
                "episode" -> episode = readText(parser).toIntOrNull()
                "runtime" -> runtime = readText(parser).filter { it.isDigit() }.toIntOrNull()
                else -> skip(parser)
            }
        }

        return EpisodeNfo(
            title = title,
            plot = plot,
            season = season,
            episode = episode,
            runtime = runtime
        )
    }

    private fun readText(parser: XmlPullParser): String {
        var result = ""
        if (parser.next() == XmlPullParser.TEXT) {
            result = parser.text
            parser.nextTag()
        }
        return result.trim()
    }

    private fun skip(parser: XmlPullParser) {
        if (parser.eventType != XmlPullParser.START_TAG) {
            throw IllegalStateException()
        }
        var depth = 1
        while (depth != 0) {
            when (parser.next()) {
                XmlPullParser.END_TAG -> depth--
                XmlPullParser.START_TAG -> depth++
            }
        }
    }
}

data class MovieNfo(
    val title: String?,
    val plot: String?,
    val year: Int?,
    val rating: Float?,
    val runtime: Int?,
    val genre: String?,
    val tagline: String?,
    val studio: String?
)

data class TvShowNfo(
    val title: String?,
    val plot: String?,
    val year: Int?,
    val rating: Float?,
    val genre: String?,
    val studio: String?
)

data class EpisodeNfo(
    val title: String?,
    val plot: String?,
    val season: Int?,
    val episode: Int?,
    val runtime: Int?
)
