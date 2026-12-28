package com.darkrockstudios.libs.platformspellchecker

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Runs against the real spell checker, so it needs an en-US dictionary (and libhunspell on Linux). */
class NativeDesktopSpellCheckTest {

	private val factory = PlatformSpellCheckerFactory()

	private fun withChecker(block: suspend (PlatformSpellChecker) -> Unit) = runTest {
		factory.createSpellChecker(SpLocale.EN_US).use { block(it) }
	}

	@Test
	fun `en-US is available`() {
		assertTrue(factory.isAvailable())
		assertTrue(factory.hasLanguage(SpLocale.EN_US))
		assertTrue(factory.availableLocales().any { it.language == "en" }, "${factory.availableLocales()}")
		assertTrue(factory.currentSystemLocale().language.isNotBlank())
	}

	@Test
	fun `an unknown locale is rejected`() = runTest {
		val unknown = SpLocale("qq", "QQ")
		assertFalse(factory.hasLanguage(unknown))
		assertFailsWith<IllegalArgumentException> { factory.createSpellChecker(unknown) }
	}

	@Test
	fun `the default checker works`() = runTest {
		// A missing backend would report every word as correct.
		factory.createSpellChecker().use { assertIs<MisspelledWord>(it.checkWord("xyzabc")) }
	}

	@Test
	fun `words are checked`() = withChecker { checker ->
		assertEquals(CorrectWord("hello"), checker.checkWord(" hello "))
		assertTrue(checker.isWordCorrect("computer"))
		assertFalse(checker.isWordCorrect("xyzabc"))

		val result = assertIs<MisspelledWord>(checker.checkWord("recieve"))
		assertContains(result.suggestions, "receive")
	}

	@Test
	fun `suggestions are limited`() = withChecker { checker ->
		val result = assertIs<MisspelledWord>(checker.checkWord("tset", maxSuggestions = 1))
		assertEquals(1, result.suggestions.size)
	}

	@Test
	fun `sentences report every misspelling and its position`() = withChecker { checker ->
		// The characters ahead of the misspellings take 2 to 4 bytes in UTF-8 and 1 or 2 in UTF-16.
		val text = "Café 😀 the quikc brown fox jumps over the layz dog"

		val corrections = checker.checkMultiword(text)

		assertTrue(corrections.map { it.misspelledWord }.containsAll(listOf("quikc", "layz")), "$corrections")
		corrections.forEach {
			assertEquals(it.misspelledWord, text.substring(it.startIndex, it.startIndex + it.length))
		}
		assertContains(corrections.single { it.misspelledWord == "quikc" }.suggestions, "quick")
	}

	@Test
	fun `correct and blank sentences have no corrections`() = withChecker { checker ->
		assertEquals(emptyList(), checker.checkMultiword("The quick brown fox doesn't jump over the lazy dog"))
		assertEquals(emptyList(), checker.checkMultiword("  \n"))
	}

	@Test
	fun `app-local words are accepted until removed`() = withChecker { checker ->
		checker.addToDictionary("Xyzabc")
		assertTrue(checker.isWordCorrect("xyzabc"))
		assertEquals(emptyList(), checker.checkMultiword("The xyzabc is here"))

		checker.removeFromDictionary("xyzabc")
		assertFalse(checker.isWordCorrect("xyzabc"))
	}

	@Test
	fun `ignored words are accepted`() = withChecker { checker ->
		assertFalse(checker.isWordCorrect("xyzign"))
		checker.ignoreWord("xyzign")
		assertTrue(checker.isWordCorrect("xyzign"))
		assertEquals(emptySet(), checker.userDictionary())
	}

	@Test
	fun `a checker is usable from several threads`() = withChecker { checker ->
		withContext(Dispatchers.Default) {
			val results = List(100) { async { checker.checkWord("recieve") } }.awaitAll()
			assertTrue(results.all { it is MisspelledWord && "receive" in it.suggestions })
		}
	}

	@Test
	fun `a closed checker fails open`() = runTest {
		val checker = factory.createSpellChecker(SpLocale.EN_US)
		checker.checkWord("hello")
		withContext(Dispatchers.Default) {
			repeat(20) { launch { checker.checkMultiword("recieve the layz quikc sentance") } }
			checker.close()
		}
		checker.close()

		assertEquals(CorrectWord("recieve"), checker.checkWord("recieve"))
		assertEquals(emptyList(), checker.checkMultiword("recieve"))
	}
}
