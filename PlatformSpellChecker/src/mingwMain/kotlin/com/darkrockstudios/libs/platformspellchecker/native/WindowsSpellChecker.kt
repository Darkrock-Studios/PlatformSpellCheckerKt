package com.darkrockstudios.libs.platformspellchecker.native

import com.darkrockstudios.libs.platformspellchecker.log
import com.darkrockstudios.libs.platformspellchecker.spellCheckDispatcher
import com.darkrockstudios.libs.platformspellchecker.systemLocale
import com.darkrockstudios.libs.platformspellchecker.toLanguageTag
import kotlinx.cinterop.invoke
import kotlinx.coroutines.runBlocking
import platform.windows.COINIT_MULTITHREADED

/** Spell checker backed by the Windows Spell Checking API (Windows 8 and later). */
internal class WindowsSpellChecker private constructor(
	override val languageTag: String,
	spellChecker: SpellChecker,
) : NativeSpellChecker {

	private val spellChecker = NativeResource(spellChecker, SpellChecker::close)

	override fun checkText(text: String): List<SpellingError> = spellChecker.use { it.check(text) }

	override fun getSuggestions(word: String): List<String> = spellChecker.use { it.suggest(word) }

	override fun isWordCorrect(word: String): Boolean = checkText(word).isEmpty()

	override fun addToDictionary(word: String) = spellChecker.use { it.add(word) }

	override fun removeFromDictionary(word: String) {
		log.w("removeFromDictionary is not supported by the Windows basic ISpellChecker API")
	}

	override fun ignoreWord(word: String) = spellChecker.use { it.ignore(word) }

	override fun close() = spellChecker.close()

	companion object {
		private val factory: SpellCheckerFactory? by lazy {
			Ole32.coInitializeEx(null, COINIT_MULTITHREADED)
			try {
				SpellCheckerFactory.create()
			} catch (e: ComException) {
				log.e("Failed to create the spell checker factory: ${e.message}", e)
				null
			}
		}

		/**
		 * Runs [block] on a worker thread. Initializing COM on the caller's thread would fix the
		 * apartment of what may be the UI thread, which needs a single threaded one. The first
		 * worker stays alive, which puts every other worker in its multithreaded apartment.
		 */
		private fun <R> withFactory(block: (SpellCheckerFactory) -> R): R? =
			runBlocking(spellCheckDispatcher) { factory?.let(block) }

		fun isAvailable(): Boolean = withFactory { true } ?: false

		fun isLanguageSupported(languageTag: String): Boolean = withFactory { it.isSupported(languageTag) } ?: false

		fun supportedLanguages(): List<String> = withFactory { it.supportedLanguages() }.orEmpty()

		fun create(languageTag: String): WindowsSpellChecker? = withFactory { factory ->
			try {
				if (!factory.isSupported(languageTag)) return@withFactory null
				factory.createSpellChecker(languageTag)?.let { WindowsSpellChecker(languageTag, it) }
			} catch (e: ComException) {
				log.e("Failed to create a spell checker for '$languageTag': ${e.message}", e)
				null
			}
		}

		fun createDefault(): WindowsSpellChecker? = create(systemLocale().toLanguageTag()) ?: create("en-US")
	}
}
