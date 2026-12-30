package com.anmol.voyage.store

import android.app.Activity
import com.anmol.voyage.state.GlobeStyle

enum class PurchaseOutcome { Unlocked, Pending, Cancelled, Failed }

/** The globe styles that cost money, each a one-time purchase. iOS `StyleStore`. */
interface StyleStore {
    /** What is owned, or null until Google Play has answered. Compose state. */
    val owned: Set<GlobeStyle>?

    /** Google Play's price for each style it sells here. Compose state. */
    val prices: Map<GlobeStyle, String>

    suspend fun loadPrices()

    suspend fun buy(activity: Activity, style: GlobeStyle): PurchaseOutcome
}

fun StyleStore.isUnlocked(style: GlobeStyle): Boolean = style.productId == null || owned.orEmpty().contains(style)

/** [chosen], or the default style once a purchase is known to be gone, as after a refund. */
fun usableStyle(chosen: GlobeStyle, owned: Set<GlobeStyle>?): GlobeStyle =
    if (chosen.productId == null || owned == null || chosen in owned) chosen else GlobeStyle.Realistic
