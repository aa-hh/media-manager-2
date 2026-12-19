package io.github.aahh.mediamanager2.tv.ui.title

import io.github.aahh.mediamanager2.tv.api.AddOptions
import io.github.aahh.mediamanager2.tv.api.Added
import io.github.aahh.mediamanager2.tv.api.ApiResult
import io.github.aahh.mediamanager2.tv.api.MovieChoices
import io.github.aahh.mediamanager2.tv.api.QualityProfile
import io.github.aahh.mediamanager2.tv.api.SeriesChoices
import io.github.aahh.mediamanager2.tv.api.ShowPreview
import io.github.aahh.mediamanager2.tv.api.Airing
import io.github.aahh.mediamanager2.tv.api.CollectionSize
import io.github.aahh.mediamanager2.tv.api.FilmPreview
import io.github.aahh.mediamanager2.tv.ui.browse.discoverDate
import java.time.LocalDate

// The add dialog's rules, copied from the web's add sentence (src/client/title/AddControls.tsx). The TV keeps the web's
// defaults and lets the owner change only the quality profile.

/** The last add's profile when the service still has it, else its first. Needs at least one profile. */
private fun defaultProfile(options: AddOptions): Int =
    options.qualityProfiles.firstOrNull { it.id == options.lastChoice?.qualityProfileId }?.id ?: options.qualityProfiles.first().id

/** The last add's root folder when the service still has it, else its first. Needs at least one folder. */
private fun defaultFolder(options: AddOptions): String =
    options.rootFolders.firstOrNull { it.path == options.lastChoice?.rootFolderPath }?.path ?: options.rootFolders.first().path

fun defaultSeriesChoices(options: AddOptions): SeriesChoices = SeriesChoices(
    monitor = "all",
    monitorNewSeasons = true,
    qualityProfileId = defaultProfile(options),
    rootFolderPath = defaultFolder(options),
    seasonFolder = true,
    seriesType = "standard",
)

fun defaultMovieChoices(options: AddOptions): MovieChoices = MovieChoices(
    monitor = "movieOnly",
    minimumAvailability = "released",
    qualityProfileId = defaultProfile(options),
    rootFolderPath = defaultFolder(options),
)

fun withProfile(choices: SeriesChoices, profileId: Int): SeriesChoices = choices.copy(qualityProfileId = profileId)

fun withProfile(choices: MovieChoices, profileId: Int): MovieChoices = choices.copy(qualityProfileId = profileId)

/** The profile after [currentId], wrapping to the first; the first when [currentId] is not listed. */
fun nextProfile(options: AddOptions, currentId: Int): QualityProfile {
    val profiles = options.qualityProfiles
    val index = profiles.indexOfFirst { it.id == currentId }
    return profiles[(index + 1) % profiles.size]
}

fun addSentence(tv: Boolean, folder: String, profile: String): String =
    if (tv) {
        "Monitor all episodes. Save to $folder using profile $profile."
    } else {
        "Monitor just the movie once it’s available. Save to $folder using profile $profile."
    }

/**
 * The monitor choices Discover's add step steps through, as value and words, in the web's order. A show has no
 * "specific seasons" (it needs a season picker); a film offers "entire collection" only when [inCollection].
 */
fun monitorChoices(tv: Boolean, inCollection: Boolean): List<Pair<String, String>> =
    if (tv) {
        listOf("all" to "all episodes", "future" to "future episodes", "lastSeason" to "newest season", "none" to "no episodes")
    } else {
        listOfNotNull("movieOnly" to "just the movie", if (inCollection) "movieAndCollection" to "entire collection" else null, "none" to "nothing")
    }

private fun dayOf(iso: String?): LocalDate? =
    iso?.takeIf { it.length >= 10 }?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() }

private fun airedEpisodes(count: Int) = if (count == 1) "1 aired episode" else "$count aired episodes"

/**
 * What the service does once the title is added with [monitor]: the words that follow its name in the add step
 * ("searches once it is out at home, 14 Jan 2027."). Aired counts leave out the specials season.
 */
fun whatHappens(tv: Boolean, monitor: String, film: FilmPreview?, airing: Airing?, collection: CollectionSize?, today: LocalDate): String {
    if (!tv) {
        val home = listOfNotNull(dayOf(film?.releaseDates?.digital), dayOf(film?.releaseDates?.physical)).minOrNull()
        return when (monitor) {
            "movieOnly" -> when {
                home != null && !home.isAfter(today) || film?.status == "released" -> "starts searching as soon as you add it."
                home != null -> "searches once it is out at home, ${discoverDate(home.toString(), today)}."
                else -> "searches once it is out at home."
            }
            "movieAndCollection" -> collection?.films?.let { "searches up to ${if (it == 1) "1 film" else "$it films"} once each is out at home." }
                ?: "searches the collection’s films once each is out at home."
            else -> "adds it without searching."
        }
    }
    val counted = airing?.seasons?.filter { it.seasonNumber > 0 }
    val aired = counted?.sumOf { it.aired }
    val newest = counted?.maxByOrNull { it.seasonNumber }
    val next = discoverDate(airing?.nextAirDate, today)
    return when (monitor) {
        "all" -> when (aired) {
            null -> "searches the aired episodes now, then each new one as it airs."
            0 -> if (next != null) "searches from $next; nothing has aired yet." else "searches once the first episode airs; nothing has aired yet."
            else -> "searches the ${airedEpisodes(aired)} now, then each new one as it airs."
        }
        "future" -> when (aired) {
            null -> "skips the aired episodes and searches each new one as it airs."
            0 -> "searches each new episode as it airs."
            else -> "skips the ${airedEpisodes(aired)} and searches each new one as it airs."
        }
        "lastSeason" -> when {
            newest == null -> "searches the newest season’s aired episodes now, then the rest as they air."
            newest.aired == 0 -> "searches season ${newest.seasonNumber} as its episodes air."
            else -> "searches season ${newest.seasonNumber}’s ${airedEpisodes(newest.aired)} now, then the rest as they air."
        }
        else -> "adds it without searching."
    }
}

/** The web's words for a Sonarr or Radarr failure code, or [fallback] for any other. */
private fun failureMessage(serviceName: String, code: String?, fallback: String): String = when (code) {
    "not_configured" -> "$serviceName isn’t connected. Add it in Settings."
    "rejected" -> "$serviceName refused the API key. Check the key in Settings."
    "unreachable" -> "$serviceName didn’t answer. Check it’s running, then try again."
    "not_found" -> if (serviceName == "Sonarr") "Sonarr can’t find this show on TheTVDB." else "Radarr can’t find this movie on TMDB."
    else -> fallback
}

/** Why the dialog cannot offer an add yet ([serviceName] is `Sonarr` or `Radarr`), or null when it can. */
fun optionsProblem(serviceName: String, result: ApiResult<AddOptions>): String? {
    val kinds = if (serviceName == "Sonarr") "shows" else "movies"
    val loadFailed = "Couldn’t load $serviceName’s quality profiles and root folders."
    return when (result) {
        is ApiResult.Ok -> when {
            result.value.qualityProfiles.isEmpty() -> "$serviceName has no quality profile. Create one in $serviceName to add $kinds."
            result.value.rootFolders.isEmpty() -> "$serviceName has no root folder. Add one in $serviceName to add $kinds."
            else -> null
        }
        is ApiResult.Error -> failureMessage(serviceName, result.code, loadFailed)
        is ApiResult.Failed -> loadFailed
    }
}

/** Why a Trakt show card cannot be added: the preview found no TheTVDB id, or the lookup failed. The lookup asks TMDB first, so the server's
 * reason, which names TMDB or Sonarr, beats the per-code words. Null when it found one. */
fun lookupProblem(result: ApiResult<ShowPreview>): String? {
    val notFound = "Couldn’t find this show on TheTVDB."
    return when (result) {
        is ApiResult.Ok -> if (result.value.links?.tvdbId != null) null else notFound
        is ApiResult.Error -> if (result.status == 404) notFound else result.reason ?: failureMessage("Sonarr", result.code, "Couldn’t look this show up. Try again in a minute.")
        is ApiResult.Failed -> "Can’t reach Media Manager."
    }
}

/** Why an add did not go through, or null when it did (201). A 409 shows Sonarr or Radarr's own reason. A lost reply
 * warns that the add may have happened, because the server does not deduplicate adds (as the web says). */
fun addProblem(serviceName: String, result: ApiResult<Added?>): String? {
    val fallback = "$serviceName didn’t add it."
    return when (result) {
        is ApiResult.Ok -> if (result.status == 201 && result.value != null) null else fallback
        is ApiResult.Error -> if (result.status == 409) result.reason ?: fallback else failureMessage(serviceName, result.code, fallback)
        is ApiResult.Failed -> "Lost contact with Media Manager. The add may have gone through, so check the library before trying again."
    }
}
