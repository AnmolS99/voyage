package com.anmol.voyage.ui.visits

/** The country as it reads in a sentence — iOS's `VisitStrings.withArticle`. */
internal fun withArticle(country: String): String = when {
    country.startsWith("The ") -> "the " + country.removePrefix("The ")
    country in NAMES_WITH_ARTICLE -> "the $country"
    else -> country
}

private val NAMES_WITH_ARTICLE = setOf(
    "Central African Republic", "Comoros", "Democratic Republic of the Congo",
    "Dominican Republic", "Falkland Islands", "Faroe Islands",
    "French Southern and Antarctic Lands", "Gambia", "Maldives",
    "Marshall Islands", "Netherlands", "Philippines",
    "Republic of the Congo", "Solomon Islands", "United Arab Emirates",
    "United Kingdom", "United States of America",
)
