package com.darkrockstudios.libs.platformspellchecker.native

internal actual object NativeSpellCheckerFactory {
	actual fun isAvailable(): Boolean = WindowsSpellChecker.isAvailable()

	actual fun isLanguageSupported(languageTag: String): Boolean = WindowsSpellChecker.isLanguageSupported(languageTag)

	actual fun supportedLanguages(): List<String> = WindowsSpellChecker.supportedLanguages()

	actual fun create(languageTag: String): NativeSpellChecker? = WindowsSpellChecker.create(languageTag)

	actual fun createDefault(): NativeSpellChecker? = WindowsSpellChecker.createDefault()
}
