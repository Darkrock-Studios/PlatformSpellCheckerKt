package com.darkrockstudios.libs.platformspellchecker

import kotlinx.coroutines.CoroutineDispatcher

// Dispatchers.IO does not resolve in a source set shared by the JVM and Kotlin/Native.
internal expect val spellCheckDispatcher: CoroutineDispatcher

/** The language of the user interface, or null if unknown. */
internal expect fun systemLocale(): SpLocale?

internal fun SpLocale.toLanguageTag(): String =
	if (country.isNullOrBlank()) language else "$language-$country"

/**
 * Parses the language and region out of a language tag. Accepts `_` as the separator too,
 * which NSSpellChecker and Hunspell dictionaries use. Script and variant subtags are dropped.
 */
internal fun parseLanguageTag(tag: String): SpLocale? {
	val subtags = tag.split('-', '_')
	val language = subtags.first().lowercase()
	if (language.length !in 2..8 || !language.all { it in 'a'..'z' } || language == "und") return null
	// A single character starts an extension or private use section, which has no region.
	val region = subtags.drop(1).takeWhile { it.length > 1 }.firstOrNull { subtag ->
		(subtag.length == 2 && subtag.all { it.isLetter() }) || (subtag.length == 3 && subtag.all { it.isDigit() })
	}
	return SpLocale(language, region?.uppercase())
}
