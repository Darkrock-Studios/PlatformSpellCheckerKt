package com.darkrockstudios.libs.platformspellchecker.native

/** Entry point to the operating system's spell checker. Language tags are BCP47, e.g. "en-US". */
internal expect object NativeSpellCheckerFactory {
	fun isAvailable(): Boolean
	fun isLanguageSupported(languageTag: String): Boolean

	/** Tags with an installed dictionary; empty if the backend can't enumerate them. */
	fun supportedLanguages(): List<String>

	/** @return null if the backend or its dictionary is missing. */
	fun create(languageTag: String): NativeSpellChecker?

	/** Creates a checker for the user's language, or null if the backend is missing. */
	fun createDefault(): NativeSpellChecker?
}
