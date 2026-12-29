package com.darkrockstudios.libs.platformspellchecker.native

internal class DictionaryFiles(val affix: String, val words: String)

/** Finds the dictionaries installed on the system, and the user's own word lists. */
internal object HunspellDictionaries {
	private val SYSTEM_DIRECTORIES = listOf(
		"/usr/share/hunspell",
		"/usr/share/myspell",
		"/usr/share/myspell/dicts",
		"/usr/local/share/hunspell",
		"/usr/local/share/myspell",
	)

	/** The `DICPATH` entries, colon separated as the hunspell CLI reads it, then the system's directories. */
	private fun searchDirectories(): List<String> =
		environment("DICPATH").orEmpty().split(':').filter { it.isNotBlank() } + SYSTEM_DIRECTORIES

	fun userDirectory(): String = "${homeDirectory()}/.local/share/hunspell"

	/** The user's word list for [languageTag]. It may not exist. */
	fun userDictionary(languageTag: String): String =
		"${userDirectory()}/${languageTag.replace('-', '_')}_user.dic"

	/** Prefers an exact match, then the bare language, then any region of that language. */
	fun find(languageTag: String): DictionaryFiles? {
		val name = languageTag.replace('-', '_')
		val language = name.substringBefore('_')

		return (searchDirectories() + userDirectory()).firstNotNullOfOrNull { directory ->
			files(directory, name)
				?: files(directory, name.replace('_', '-'))
				?: files(directory, language)
				?: listDirectory(directory)
					.filter { it.endsWith(".aff") && it.split('_', '-', '.').first() == language }
					.firstNotNullOfOrNull { files(directory, it.removeSuffix(".aff")) }
		}
	}

	private fun files(directory: String, name: String): DictionaryFiles? =
		DictionaryFiles("$directory/$name.aff", "$directory/$name.dic")
			.takeIf { isReadable(it.affix) && isReadable(it.words) }

	fun availableLanguages(): List<String> = searchDirectories()
		.flatMap { listDirectory(it) }
		.filter { it.endsWith(".dic") }
		.map { it.removeSuffix(".dic").replace('_', '-') }
		.distinct()
		.sorted()
}
