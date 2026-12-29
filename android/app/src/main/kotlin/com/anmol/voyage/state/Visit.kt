package com.anmol.voyage.state

import java.util.UUID
import kotlinx.serialization.Serializable

/**
 * One stay in a country — iOS's `Visit`. Its dates are [VisitDate] texts, so they
 * read the same in every time zone; [to] equals [from] when it has no end.
 */
@Serializable
data class Visit(
    val id: String,
    val country: String,
    val from: String,
    val to: String,
    val title: String = "",
    val note: String = "",
    /** File names in [VisitPhotos]; a restored backup has the names without the files. */
    val photos: List<String> = emptyList(),
) {
    val period: String get() = VisitDate.parse(from)?.let { VisitDate.period(it, VisitDate.parse(to)) }.orEmpty()

    val year: String get() = VisitDate.parse(from)?.year?.toString().orEmpty()

    val periodBesideYear: String? get() = VisitDate.parse(from)?.let { VisitDate.periodBesideYear(it, VisitDate.parse(to)) }

    val length: VisitLength?
        get() = VisitDate.parse(from)?.let { start -> VisitDate.parse(to)?.let { VisitLength.of(start, it) } }

    companion object {
        val NEWEST_FIRST: Comparator<Visit> =
            compareByDescending<Visit> { it.from }.thenByDescending { it.to }.thenByDescending { it.id }
    }
}

const val MILLIS_PER_DAY = 86_400_000L

/** A visit being added or edited — iOS's `VisitDraft`. */
@Serializable
data class VisitDraft(
    val id: String,
    val country: String,
    val isNew: Boolean,
    val dates: VisitDates,
    val title: String = "",
    val note: String = "",
    val photos: List<String> = emptyList(),
) {
    /** Nothing filled in yet, so closing it loses nothing. */
    val isBlank: Boolean get() = dates.isUntouched && title.isEmpty() && note.isEmpty() && photos.isEmpty()

    val photosLeft: Int get() = PHOTO_LIMIT - photos.size

    fun withDates(change: VisitDates.() -> VisitDates) = copy(dates = dates.change())

    fun withTitle(text: String) = copy(title = text.take(TITLE_LIMIT))

    fun withNote(text: String) = copy(note = text.take(NOTE_LIMIT))

    fun withPhotos(names: List<String>) = copy(photos = photos + names.take(photosLeft))

    fun withoutPhoto(name: String) = copy(photos = photos - name)

    /** The first photo is the cover. */
    fun withCover(name: String) = if (name in photos) copy(photos = listOf(name) + (photos - name)) else this

    fun toVisit(): Visit {
        val from = dates.from
        return Visit(id, country, from.text, (dates.to?.takeIf(from::isBefore) ?: from).text, title.trim(), note.trim(), photos)
    }

    companion object {
        const val TITLE_LIMIT = 80
        const val NOTE_LIMIT = 1000
        const val PHOTO_LIMIT = 3

        fun new(country: String, dates: VisitDates = VisitDates.of(null, null)) =
            VisitDraft(UUID.randomUUID().toString(), country, isNew = true, dates)

        fun of(visit: Visit) = with(visit) {
            val dates = VisitDates.of(VisitDate.parse(from), VisitDate.parse(to))
            VisitDraft(id, country, isNew = false, dates, title, note, photos)
        }
    }
}
