package com.anmol.voyage.daily

import java.net.URI
import java.net.URISyntaxException

/**
 * The link shared results end with — iOS's `DailyLink`. Where voyage is installed,
 * it opens the Daily tab. The manifest's App Link filter names the same address.
 */
object DailyLink {
    fun opensDaily(link: String?): Boolean {
        val uri = try {
            URI(link ?: return false)
        } catch (error: URISyntaxException) {
            return false
        }
        return uri.scheme == "https" && uri.host.equals("myvoyage.app", ignoreCase = true) && uri.path == "/daily"
    }
}
