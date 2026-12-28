package com.darkrockstudios.libs.platformspellchecker.native

import com.darkrockstudios.libs.platformspellchecker.parseLanguageTag
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.autoreleasepool
import kotlinx.cinterop.useContents
import platform.AppKit.NSSpellChecker
import platform.Foundation.NSMakeRange
import platform.Foundation.NSNotFound

/**
 * Spell checker backed by NSSpellChecker.
 *
 * @param language passed to every call, or null for automatic detection. The checker is shared by
 * the whole process, so its own language must not be changed.
 */
internal class MacOSSpellChecker private constructor(
	override val languageTag: String,
	private val language: String?,
) : NativeSpellChecker {

	// The spell document scopes ignored words to this instance.
	private val document = NativeResource(NSSpellChecker.uniqueSpellDocumentTag()) { tag ->
		pooled { shared.closeSpellDocumentWithTag(tag) }
	}

	override fun checkText(text: String): List<SpellingError> = document.use { tag ->
		pooled {
			val errors = mutableListOf<SpellingError>()
			var start = 0
			while (start < text.length) {
				val error = findMisspelling(text, start, tag) ?: break
				errors += error
				start = error.startIndex + error.length
			}
			errors
		}
	}

	override fun isWordCorrect(word: String): Boolean = document.use { tag ->
		pooled { findMisspelling(word, 0, tag) == null }
	}

	private fun findMisspelling(text: String, start: Int, tag: Long): SpellingError? =
		shared.checkSpellingOfString(
			stringToCheck = text,
			startingAt = start.toLong(),
			language = language,
			wrap = false,
			inSpellDocumentWithTag = tag,
			wordCount = null,
		).useContents {
			if (location == NSNotFound.toULong() || length == 0uL) return null
			SpellingError(location.toInt(), length.toInt(), CorrectiveAction.GET_SUGGESTIONS)
		}

	override fun getSuggestions(word: String): List<String> = document.use { tag ->
		pooled {
			shared.guessesForWordRange(
				range = NSMakeRange(0u, word.length.toULong()),
				inString = word,
				language = language,
				inSpellDocumentWithTag = tag,
			).orEmpty().filterIsInstance<String>()
		}
	}

	override fun addToDictionary(word: String) = document.use { pooled { shared.learnWord(word) } }

	override fun removeFromDictionary(word: String) = document.use { pooled { shared.unlearnWord(word) } }

	override fun ignoreWord(word: String) = document.use { tag ->
		pooled { shared.ignoreWord(word, inSpellDocumentWithTag = tag) }
	}

	override fun close() = document.close()

	companion object {
		private val shared: NSSpellChecker get() = NSSpellChecker.sharedSpellChecker()

		// The first request of a process can time out against a cold spell server and report no
		// misspelling.
		private val warmUp by lazy<Unit> {
			pooled { shared.checkSpellingOfString("warmup", startingAt = 0) }
		}

		fun availableLanguages(): List<String> = pooled {
			shared.availableLanguages().filterIsInstance<String>()
		}

		fun isLanguageSupported(languageTag: String): Boolean {
			val language = parseLanguageTag(languageTag)?.language ?: return false
			return availableLanguages().any { parseLanguageTag(it)?.language == language }
		}

		fun create(languageTag: String): MacOSSpellChecker {
			warmUp
			val candidates = listOf(languageTag, languageTag.replace('-', '_'))
			return MacOSSpellChecker(languageTag, availableLanguages().firstOrNull { it in candidates })
		}

		fun createDefault(): MacOSSpellChecker {
			warmUp
			return MacOSSpellChecker(pooled { shared.language() }, language = null)
		}

		/** Coroutine worker threads never drain their autorelease pool. */
		@OptIn(BetaInteropApi::class)
		private inline fun <R> pooled(block: () -> R): R = autoreleasepool(block)
	}
}
