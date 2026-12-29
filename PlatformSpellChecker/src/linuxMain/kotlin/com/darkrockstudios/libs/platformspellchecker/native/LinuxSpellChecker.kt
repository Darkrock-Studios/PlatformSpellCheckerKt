package com.darkrockstudios.libs.platformspellchecker.native

import com.darkrockstudios.libs.platformspellchecker.log
import com.darkrockstudios.libs.platformspellchecker.systemLocale
import com.darkrockstudios.libs.platformspellchecker.toLanguageTag
import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.CPointerVar
import kotlinx.cinterop.CPointerVarOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.cstr
import kotlinx.cinterop.get
import kotlinx.cinterop.invoke
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.toCValues
import kotlinx.cinterop.toKString
import kotlinx.cinterop.value

/** Spell checker backed by the Hunspell library installed on the system. */
internal class LinuxSpellChecker private constructor(
	override val languageTag: String,
	private val library: HunspellLibrary,
	handle: COpaquePointer,
) : NativeSpellChecker {

	private class Hunspell(val handle: COpaquePointer, val encoding: DictionaryEncoding) {
		/** Lowercase words accepted without asking Hunspell: ignored ones, and those [encoding] can't represent. */
		val acceptedWords = mutableSetOf<String>()
	}

	// Hunspell instances are not thread safe.
	private val hunspell = NativeResource(
		Hunspell(handle, DictionaryEncoding.of(library.dictionaryEncoding(handle)?.toKString())),
	) {
		library.destroy(it.handle)
		it.encoding.close()
	}
	private val userDictionary = HunspellDictionaries.userDictionary(languageTag)

	override fun checkText(text: String): List<SpellingError> =
		WORD.findAll(text)
			.filter { it.value.length > 1 && !isAcronym(it.value) && !isWordCorrect(it.value) }
			.map { SpellingError(it.range.first, it.value.length, CorrectiveAction.GET_SUGGESTIONS) }
			.toList()

	private fun isAcronym(word: String): Boolean = word.all { it.isUpperCase() }

	override fun isWordCorrect(word: String): Boolean = hunspell.use {
		word.lowercase() in it.acceptedWords || it.call(word, library.spell) != 0
	}

	override fun getSuggestions(word: String): List<String> = hunspell.use { hunspell ->
		val bytes = hunspell.encoding.encode(word) ?: return@use emptyList()
		memScoped {
			val list = alloc<CPointerVar<CPointerVarOf<CString>>>()
			val count = library.suggest(hunspell.handle, list.ptr, bytes.toCValues().ptr)
			if (count <= 0) return@use emptyList()
			try {
				(0 until count).mapNotNull { index -> list.value?.get(index)?.let(hunspell.encoding::decode) }
			} finally {
				library.freeList(hunspell.handle, list.ptr, count)
			}
		}
	}

	override fun addToDictionary(word: String): Unit = hunspell.use {
		it.add(word)
		val directory = HunspellDictionaries.userDirectory()
		createDirectories(directory)
		withDirectoryLock(directory) { appendText(userDictionary, "$word\n") }
	}

	override fun removeFromDictionary(word: String): Unit = hunspell.use {
		it.acceptedWords -= word.lowercase()
		it.call(word, library.remove)
		if (!isReadable(userDictionary)) return@use
		withDirectoryLock(HunspellDictionaries.userDirectory()) {
			val remaining = readWords().filterNot { entry -> entry.equals(word, ignoreCase = true) }
			replaceText(userDictionary, remaining.joinToString("") { entry -> "$entry\n" })
		}
	}

	override fun ignoreWord(word: String): Unit = hunspell.use {
		it.acceptedWords += word.lowercase()
	}

	override fun close() = hunspell.close()

	private fun loadUserDictionary() {
		if (!isReadable(userDictionary)) return
		try {
			hunspell.use { readWords().forEach { word -> it.add(word) } }
		} catch (e: FileException) {
			log.e("Failed to load user dictionary: ${e.message}", e)
		}
	}

	private fun readWords(): List<String> = readLines(userDictionary).map { it.trim() }.filter { it.isNotEmpty() }

	private fun Hunspell.add(word: String) {
		if (encoding.encode(word) == null) acceptedWords += word.lowercase() else call(word, library.add)
	}

	/** @return 0 if the dictionary's encoding can't represent [word], so it can't contain it either. */
	private fun Hunspell.call(word: String, function: WordFunction): Int {
		val bytes = encoding.encode(word) ?: return 0
		return memScoped { function(handle, bytes.toCValues().ptr) }
	}

	companion object {
		// Apostrophes are included for contractions like "don't".
		private val WORD = Regex("""\b[\p{L}']+\b""")

		fun create(languageTag: String): LinuxSpellChecker? {
			val library = HunspellLibrary.instance ?: return null
			val files = HunspellDictionaries.find(languageTag)
			if (files == null) {
				log.e("No dictionary files found for language: $languageTag")
				return null
			}
			val handle = memScoped { library.create(files.affix.cstr.ptr, files.words.cstr.ptr) }
			if (handle == null) {
				log.e("Hunspell_create failed for $languageTag")
				return null
			}
			return LinuxSpellChecker(languageTag, library, handle).apply { loadUserDictionary() }
		}

		/** Prefers the system's language, then en-US, then whatever is installed. */
		fun createDefault(): LinuxSpellChecker? {
			val locale = systemLocale()
			val candidates = sequence {
				yieldAll(listOfNotNull(locale?.toLanguageTag(), locale?.language, "en-US"))
				yieldAll(HunspellDictionaries.availableLanguages())
			}
			val languageTag = candidates.firstOrNull { HunspellDictionaries.find(it) != null }
			if (languageTag == null) {
				log.e("No dictionary files found for any language")
				return null
			}
			return create(languageTag)
		}
	}
}
