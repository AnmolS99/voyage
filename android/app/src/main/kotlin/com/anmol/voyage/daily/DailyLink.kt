package com.anmol.voyage.daily

import java.net.URI
import java.net.URISyntaxException
import java.net.URLDecoder

/**
 * The link shared results end with — iOS's `DailyLink`. Where voyage is installed,
 * it opens the Daily tab. The manifest's App Link filter names the same address.
 */
class DailyLink private constructor(val game: DailyGame?) {
    companion object {
        fun parse(link: String?): DailyLink? {
            val uri = try {
                URI(link ?: return null)
            } catch (error: URISyntaxException) {
                return null
            }
            if (uri.scheme != "https" || !uri.host.equals("myvoyage.app", ignoreCase = true) || uri.path != "/daily") return null
            val selector = uri.rawQuery?.split('&')?.firstOrNull {
                URLDecoder.decode(it.substringBefore('='), "UTF-8") == "game"
            } ?: return DailyLink(null)
            val value = URLDecoder.decode(selector.substringAfter('=', ""), "UTF-8")
            return DailyLink(DailyGame.entries.firstOrNull { it.serialName == value } ?: DailyGame.ShortestRoute)
        }
    }
}
