package com.anmol.voyage.daily

import java.net.URI
import java.net.URISyntaxException

/**
 * The link shared results end with — iOS's `DailyLink`. Where voyage is installed,
 * it opens the Daily tab. The manifest's App Link filter names the same addresses.
 */
class DailyLink private constructor(val game: DailyGame?) {
    companion object {
        fun parse(link: String?): DailyLink? {
            val uri = try {
                URI(link ?: return null)
            } catch (error: URISyntaxException) {
                return null
            }
            if (uri.scheme != "https" || !uri.host.equals("myvoyage.app", ignoreCase = true)) return null
            if (uri.path == "/daily") return DailyLink(null)
            return DailyGame.entries.firstOrNull { uri.path == "/daily/${it.slug}" }?.let(::DailyLink)
        }
    }
}
