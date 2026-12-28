package com.darkrockstudios.libs.platformspellchecker.native

internal actual object NativeSpellCheckerFactory {
	actual fun isAvailable(): Boolean = HunspellLibrary.instance != null

	actual fun isLanguageSupported(languageTag: String): Boolean = HunspellDictionaries.find(languageTag) != null

	actual fun supportedLanguages(): List<String> = HunspellDictionaries.availableLanguages()

	actual fun create(languageTag: String): NativeSpellChecker? = LinuxSpellChecker.create(languageTag)

	actual fun createDefault(): NativeSpellChecker? = LinuxSpellChecker.createDefault()
}
