package com.anmol.voyage.state

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.anmol.voyage.challenges.ChallengeGameMode
import com.anmol.voyage.challenges.ChallengeRegion
import com.anmol.voyage.challenges.ChallengeStatsBook
import com.anmol.voyage.challenges.ChallengeStatsRecorder
import com.anmol.voyage.data.CountryDataCache
import com.anmol.voyage.data.GeoJsonCountry
import com.anmol.voyage.data.LatLon
import com.anmol.voyage.ui.map.CountryMark
import com.anmol.voyage.ui.map.CountryMarkShape
import com.anmol.voyage.ui.map.CountryStyles
import com.anmol.voyage.ui.map.MapShading
import com.anmol.voyage.ui.theme.VoyagePalette
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

/**
 * Shared app state — the Android counterpart of the iOS `GlobeState`, and the
 * single source of truth for what the user has visited, wishlisted, checked off,
 * and selected. Mutate it through its methods rather than keeping copies in
 * screens.
 *
 * Everything that outlives the process is held in one [PersistedState] snapshot
 * and written through a [StateStore]; the selection is deliberately not part of
 * it, matching iOS, where a launch starts with nothing selected. Saves are
 * requested by every mutation and coalesced, so a burst of taps costs one write.
 *
 * State is exposed as Compose state rather than `StateFlow`, because every
 * reader is a composable and a flow would only be collected back into Compose
 * state at each call site. The map reads these properties inside its `Canvas`
 * draw lambda, so a change there re-runs drawing alone — collecting a flow above
 * the canvas would put it back through composition. Note the granularity: the
 * persisted fields share one snapshot, so a theme change invalidates readers of
 * the visited set too; only the selection is independent. Should a non-Compose
 * consumer ever appear — a widget, a sync worker — that snapshot is already the
 * shape a `StateFlow` would carry.
 */
class VoyageState(
    private val store: StateStore = InMemoryStateStore(),
    coroutineScope: CoroutineScope? = null,
    private val visitPhotos: VisitPhotos? = null,
    private val countryNamed: (String) -> GeoJsonCountry? = { null },
) : ViewModel(), ChallengeStatsRecorder {

    /** [viewModelScope] in the app; JVM tests pass an unconfined scope instead. */
    private val scope: CoroutineScope = coroutineScope ?: viewModelScope

    /** Conflated: only the newest snapshot is worth writing. */
    private val saveRequests = Channel<PersistedState>(Channel.CONFLATED)

    private var persisted by mutableStateOf(PersistedState())

    /**
     * Whether the saved state has been read back yet. The activity holds the
     * splash screen until it has, so no frame is ever drawn with the wrong theme
     * or an empty map.
     */
    var isLoaded by mutableStateOf(false)
        private set

    /** The tapped country, by name. Null when nothing is selected. */
    var selectedCountry: String? by mutableStateOf(null)
        private set

    /**
     * Geographic center of [selectedCountry]. The map does not recenter on
     * selection (neither does iOS's); the globe flies its camera here, as iOS's
     * `centerOnSelectedCountry` does. Computed at selection time on both
     * platforms rather than in the renderer.
     */
    var selectedCountryCenter: LatLon? by mutableStateOf(null)
        private set

    /**
     * Whether the globe is turning on its own, as it does before it is touched.
     *
     * Not persisted, exactly as on iOS: `GlobeState.isAutoRotating` starts true
     * on every launch, and the globe greets you spinning whatever you left it
     * doing. Selection is what turns it off and deselection what turns it back
     * on — see [selectCountry] and [clearSelection] — plus the globe itself,
     * which reports a drag or a zoom through [stopAutoRotation].
     */
    var isAutoRotating by mutableStateOf(true)
        private set

    val visitedCountries: Set<String> get() = persisted.visitedCountries

    val wishlistCountries: Set<String> get() = persisted.wishlistCountries

    val checkedCities: Map<String, Set<String>> get() = persisted.checkedCities

    val checkedAttractions: Map<String, Set<String>> get() = persisted.checkedAttractions

    val viewMode: ViewMode get() = persisted.viewMode

    val globeStyle: GlobeStyle get() = persisted.globeStyle


    val showsTerrain: Boolean get() = persisted.showsTerrain

    val themeMode: ThemeMode get() = persisted.themeMode

    override val challengeStats: ChallengeStatsBook get() = ChallengeStatsBook(persisted.challengeStats)

    init {
        scope.launch {
            for (snapshot in saveRequests) store.save(snapshot)
        }
        scope.launch {
            val loaded = try {
                store.load()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                // Losing saved state is bad; refusing to start is worse.
                Log.w(TAG, "Could not read saved state", failure)
                PersistedState()
            }
            val migrated = loaded.migrated()
            persisted = migrated
            isLoaded = true
            // Write migrations back so they are paid for once, as iOS does after
            // merging its two stores.
            if (migrated != loaded) requestSave()
            // Without any visits the saved state may just be unreadable, so keep the photos.
            if (migrated.visits.isNotEmpty()) deleteUnusedPhotos(minAgeMillis = MILLIS_PER_DAY)
        }
    }

    // ---- Selection (not persisted) ----

    fun selectCountry(name: String, center: LatLon? = null) {
        selectedCountry = name
        selectedCountryCenter = center
        // A country you are looking at should not drift off the screen.
        isAutoRotating = false
    }

    fun clearSelection() {
        selectedCountry = null
        selectedCountryCenter = null
        isAutoRotating = true
    }

    /**
     * Called by the globe when a drag or a zoom starts.
     *
     * Interaction ends the idle spin for good; only deselecting brings it back,
     * which is iOS's rule — its gesture handlers set `isAutoRotating = false` and
     * nothing but `deselectCountry`/`resetSelection` sets it true again.
     */
    fun stopAutoRotation() {
        isAutoRotating = false
    }

    /**
     * Bumped each time Home's tab is re-selected while the globe is showing, to
     * turn the globe to where the user is — see [returnHome]. Not persisted.
     */
    var homeRequest by mutableIntStateOf(0)
        private set

    /**
     * Sends the globe home: deselects, so the country's card closes, and asks
     * the globe to fly to the user's time zone's city ([Daylight.location]), or
     * its launch pose if the zone has none, where the idle spin carries on.
     *
     * The spin is turned back on here rather than when the flight lands,
     * because the globe lets a flight outrank it — and a drag during the flight
     * turns it off again through [stopAutoRotation], as any drag does.
     * iOS `GlobeState.returnHome`.
     */
    fun returnHome() {
        clearSelection()
        homeRequest++
    }

    // ---- Visited ----

    fun isVisited(name: String): Boolean = name in persisted.visitedCountries

    /** The selected country's last change of status, for the globe and the map to play. */
    var countryMark: CountryMark? by mutableStateOf(null)
        private set

    private fun mark(name: String, color: Color?, transform: (PersistedState) -> PersistedState) {
        val before = selectedBorder(name)
        mutate(transform)
        val after = selectedBorder(name)
        if (name != selectedCountry || before == after) return
        val extent = countryNamed(name)?.let(CountryMarkShape::of)?.extentChord
        countryMark = CountryMark(
            name, extent, color, before, after,
            interrupting = countryMark, startNanos = System.nanoTime(),
        )
    }

    private fun selectedBorder(name: String): MapShading =
        CountryStyles.of(isVisited(name), isInWishlist(name), isSelected = true, hasTexture = true).border

    fun addVisit(name: String) = mark(name, VoyagePalette.visited) {
        it.copy(visitedCountries = it.visitedCountries + name)
    }

    fun removeVisit(name: String) = mark(name, color = null) {
        it.copy(visitedCountries = it.visitedCountries - name)
    }

    fun toggleVisited(name: String) {
        if (isVisited(name)) removeVisit(name) else addVisit(name)
    }

    // ---- Visits ----

    fun visitsIn(country: String): List<Visit> =
        persisted.visits.filter { it.country == country }.sortedWith(Visit.NEWEST_FIRST)

    /** Whether the country's card asks when you were there. */
    fun asksForVisit(country: String): Boolean =
        isVisited(country) && persisted.visits.none { it.country == country }

    fun saveVisit(draft: VisitDraft) {
        val visit = draft.toVisit() ?: return
        mutate { state -> state.copy(visits = state.visits.filterNot { it.id == visit.id } + visit) }
        deleteUnusedPhotos()
        if (!isVisited(draft.country)) addVisit(draft.country)
    }

    fun deleteVisit(id: String) {
        mutate { state -> state.copy(visits = state.visits.filterNot { it.id == id }) }
        deleteUnusedPhotos()
    }

    private fun deleteUnusedPhotos(minAgeMillis: Long = 0) {
        val photos = visitPhotos ?: return
        val used = persisted.visits.flatMapTo(HashSet()) { it.photos }
        scope.launch { photos.deleteAllExcept(used, minAgeMillis) }
    }

    // ---- Wishlist ----

    fun isInWishlist(name: String): Boolean = name in persisted.wishlistCountries

    fun addToWishlist(name: String) = mark(name, VoyagePalette.wishlist) {
        it.copy(wishlistCountries = it.wishlistCountries + name)
    }

    fun removeFromWishlist(name: String) = mark(name, color = null) {
        it.copy(wishlistCountries = it.wishlistCountries - name)
    }

    fun toggleWishlist(name: String) {
        if (isInWishlist(name)) removeFromWishlist(name) else addToWishlist(name)
    }

    // ---- Highlight checklists ----

    fun checkedCitiesFor(country: String): Set<String> = persisted.checkedCities[country].orEmpty()

    fun checkedAttractionsFor(country: String): Set<String> =
        persisted.checkedAttractions[country].orEmpty()

    fun isCityChecked(city: String, country: String): Boolean = city in checkedCitiesFor(country)

    fun isAttractionChecked(attraction: String, country: String): Boolean =
        attraction in checkedAttractionsFor(country)

    // Checking a city or attraction marks its country visited — you've been
    // there. Unchecking leaves the visit alone: only the Visited button removes
    // one. As iOS's `GlobeState.toggleCheckedCity`.
    fun toggleCheckedCity(city: String, country: String) = mutate {
        val checked = it.checkedCities.toggling(city, country)
        it.copy(
            checkedCities = checked,
            visitedCountries = it.visitedCountries.visitedIfChecked(city, country, checked),
        )
    }

    fun toggleCheckedAttraction(attraction: String, country: String) = mutate {
        val checked = it.checkedAttractions.toggling(attraction, country)
        it.copy(
            checkedAttractions = checked,
            visitedCountries = it.visitedCountries.visitedIfChecked(attraction, country, checked),
        )
    }

    // ---- Preferences ----

    fun setViewMode(mode: ViewMode) = mutate { it.copy(viewMode = mode) }

    fun toggleViewMode() = setViewMode(
        if (viewMode == ViewMode.Globe) ViewMode.Map else ViewMode.Globe,
    )

    fun setGlobeStyle(style: GlobeStyle) = mutate { it.copy(globeStyle = style) }


    fun setShowsTerrain(shows: Boolean) = mutate { it.copy(showsTerrain = shows) }

    fun setThemeMode(mode: ThemeMode) = mutate { it.copy(themeMode = mode) }

    // ---- Challenges ----

    override fun recordChallengeGame(
        mode: ChallengeGameMode,
        region: ChallengeRegion,
        correct: Int,
        total: Int,
        timeSeconds: Double,
    ): Boolean {
        val recorded = challengeStats.recording(mode, region, correct, total, timeSeconds)
        mutate { it.copy(challengeStats = recorded.book.byKey) }
        return recorded.isNewBest
    }

    /**
     * Clears everything the user has marked and every challenge result, leaving
     * their appearance preferences alone — what iOS's Settings reset does with
     * `resetAllData()` and `ChallengeStatsStore.resetAll()`.
     */
    fun resetAllData() {
        clearSelection()
        mutate {
            it.copy(
                visitedCountries = emptySet(),
                wishlistCountries = emptySet(),
                checkedCities = emptyMap(),
                checkedAttractions = emptyMap(),
                visits = emptyList(),
                challengeStats = emptyMap(),
            )
        }
        deleteUnusedPhotos()
    }

    private fun mutate(transform: (PersistedState) -> PersistedState) {
        val updated = transform(persisted)
        if (updated == persisted) return
        persisted = updated
        requestSave()
    }

    private fun requestSave() {
        saveRequests.trySend(persisted)
    }

    companion object {
        private const val TAG = "VoyageState"

        /** Builds the activity-scoped instance over the real, process-wide store. */
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                VoyageState(
                    DataStoreStateStore.shared,
                    visitPhotos = VisitPhotos.shared,
                    countryNamed = CountryDataCache.shared::countryNamed,
                )
            }
        }
    }
}

/**
 * Adds or removes [item] under [country], dropping the country entirely once
 * nothing is checked — iOS prunes empty sets the same way, and it keeps the
 * saved document from growing a key per country the user ever opened.
 */
private fun Map<String, Set<String>>.toggling(
    item: String,
    country: String,
): Map<String, Set<String>> {
    val current = this[country].orEmpty()
    val updated = if (item in current) current - item else current + item
    return if (updated.isEmpty()) this - country else this + (country to updated)
}

/** [this] plus [country] when [item] is now among its checked items in [checked]. */
private fun Set<String>.visitedIfChecked(
    item: String,
    country: String,
    checked: Map<String, Set<String>>,
): Set<String> = if (item in checked[country].orEmpty()) this + country else this
