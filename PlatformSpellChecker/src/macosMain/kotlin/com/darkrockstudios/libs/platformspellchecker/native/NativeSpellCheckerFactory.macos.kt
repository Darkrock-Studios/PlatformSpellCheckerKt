package com.darkrockstudios.libs.platformspellchecker.native

internal actual object NativeSpellCheckerFactory {
	actual fun isAvailable(): Boolean = true

	actual fun isLanguageSupported(languageTag: String): Boolean = MacOSSpellChecker.isLanguageSupported(languageTag)

	actual fun supportedLanguages(): List<String> = MacOSSpellChecker.availableLanguages()

	actual fun create(languageTag: String): NativeSpellChecker? = MacOSSpellChecker.create(languageTag)

	actual fun createDefault(): NativeSpellChecker? = MacOSSpellChecker.createDefault()
}
