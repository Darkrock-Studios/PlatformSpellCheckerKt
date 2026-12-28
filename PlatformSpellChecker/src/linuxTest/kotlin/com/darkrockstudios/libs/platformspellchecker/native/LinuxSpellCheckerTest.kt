package com.darkrockstudios.libs.platformspellchecker.native

import com.darkrockstudios.libs.platformspellchecker.SpLocale
import com.darkrockstudios.libs.platformspellchecker.systemLocale
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.toKString
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import platform.posix.fclose
import platform.posix.fopen
import platform.posix.fwrite
import platform.posix.mkdtemp
import platform.posix.setenv
import platform.posix.system
import platform.posix.unsetenv
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LinuxSpellCheckerTest {

	private val variables = listOf("HOME", "DICPATH", "LC_ALL", "LC_MESSAGES", "LANG")
	private lateinit var original: Map<String, String?>
	private lateinit var directory: String

	@BeforeTest
	fun setUp() {
		original = variables.associateWith { environment(it) }
		directory = "/tmp/spellchecker-XXXXXX".encodeToByteArray().plus(0).usePinned {
			assertNotNull(mkdtemp(it.addressOf(0))).toKString()
		}
		setenv("HOME", directory, 1)
		unsetenv("DICPATH")
	}

	@AfterTest
	fun tearDown() {
		original.forEach { (name, value) -> if (value == null) unsetenv(name) else setenv(name, value, 1) }
		system("rm -r '$directory'")
	}

	private fun write(name: String, bytes: ByteArray) {
		val file = assertNotNull(fopen("$directory/$name", "w"))
		bytes.usePinned { fwrite(it.addressOf(0), 1u, bytes.size.convert(), file) }
		fclose(file)
	}

	private fun writeDictionary(name: String, encoding: String, words: ByteArray) {
		write("$name.aff", "SET $encoding\nTRY abcdefghijklmnopqrstuvwxyz\n".encodeToByteArray())
		write("$name.dic", "2\n".encodeToByteArray() + words)
	}

	@Test
	fun `dictionaries are found through DICPATH`() {
		writeDictionary("xx_YY", "UTF-8", "alpha\nbeta\n".encodeToByteArray())
		assertNull(HunspellDictionaries.find("xx-YY"))
		assertFalse("xx-YY" in NativeSpellCheckerFactory.supportedLanguages())

		setenv("DICPATH", "/nonexistent::$directory", 1)

		assertEquals("$directory/xx_YY.dic", HunspellDictionaries.find("xx-YY")?.words)
		assertEquals("$directory/xx_YY.dic", HunspellDictionaries.find("xx")?.words)
		assertNull(HunspellDictionaries.find("x"))
		assertContains(NativeSpellCheckerFactory.supportedLanguages(), "xx-YY")
	}

	@Test
	fun `dictionaries named with a hyphen are found`() {
		writeDictionary("xx-AA", "UTF-8", "alpha\nbeta\n".encodeToByteArray())
		writeDictionary("xx-YY", "UTF-8", "alpha\nbeta\n".encodeToByteArray())
		setenv("DICPATH", directory, 1)

		assertEquals("$directory/xx-YY.dic", HunspellDictionaries.find("xx-YY")?.words)
		assertContains(NativeSpellCheckerFactory.supportedLanguages(), "xx-YY")
	}

	@Test
	fun `words are converted to the encoding of the dictionary`() {
		// "schön" and "haus" in ISO 8859-1.
		writeDictionary("xx_YY", "ISO8859-1", "sch".encodeToByteArray() + 0xF6.toByte() + "n\nhaus\n".encodeToByteArray())
		setenv("DICPATH", directory, 1)

		assertNotNull(NativeSpellCheckerFactory.create("xx-YY")).use { checker ->
			assertTrue(checker.isWordCorrect("schön"))
			assertFalse(checker.isWordCorrect("schönn"))
			assertContains(checker.getSuggestions("schönn"), "schön")
			// Not representable in ISO 8859-1.
			assertFalse(checker.isWordCorrect("привет"))
			assertEquals(emptyList(), checker.getSuggestions("привет"))
			assertTrue(checker.isWordCorrect("schön"))
			assertEquals(listOf(6), checker.checkText("schön schönn haus").map { it.startIndex })
		}
	}

	@Test
	fun `system words outside the encoding of the dictionary are accepted`() {
		writeDictionary("xx_YY", "ISO8859-1", "alpha\nbeta\n".encodeToByteArray())
		setenv("DICPATH", directory, 1)

		assertNotNull(NativeSpellCheckerFactory.create("xx-YY")).use {
			it.addToDictionary("Łódź")
			assertTrue(it.isWordCorrect("Łódź"))
		}
		assertNotNull(NativeSpellCheckerFactory.create("xx-YY")).use {
			assertTrue(it.isWordCorrect("Łódź"))
			it.removeFromDictionary("Łódź")
			assertFalse(it.isWordCorrect("Łódź"))
		}
	}

	@Test
	fun `system words persist until removed`() {
		val path = "$directory/.local/share/hunspell/en_US_user.dic"
		val create = { assertNotNull(NativeSpellCheckerFactory.create("en-US")) }

		create().use {
			assertFalse(it.isWordCorrect("xyzabc"))
			it.addToDictionary("xyzabc")
			it.addToDictionary("xyzdéf")
			assertTrue(it.isWordCorrect("xyzabc"))
		}
		assertEquals(listOf("xyzabc", "xyzdéf", ""), readLines(path))

		create().use {
			assertTrue(it.isWordCorrect("xyzabc"))
			it.removeFromDictionary("xyzabc")
			assertFalse(it.isWordCorrect("xyzabc"))
		}
		assertEquals(listOf("xyzdéf", ""), readLines(path))

		create().use {
			assertFalse(it.isWordCorrect("xyzabc"))
			assertTrue(it.isWordCorrect("xyzdéf"))
		}
	}

	@Test
	fun `concurrent checkers keep each other's system words`() = runBlocking {
		val words = List(50) { "xyz" + ('a' + it / 26) + ('a' + it % 26) }
		withContext(Dispatchers.Default) {
			words.chunked(10).forEach { chunk ->
				launch {
					assertNotNull(NativeSpellCheckerFactory.create("en-US")).use { checker ->
						chunk.forEach {
							checker.addToDictionary("$it\u00e9")
							checker.addToDictionary(it)
							checker.removeFromDictionary("$it\u00e9")
						}
					}
				}
			}
		}
		val saved = readLines("$directory/.local/share/hunspell/en_US_user.dic").filter { it.isNotEmpty() }
		assertEquals(words, saved.sorted())
	}

	@Test
	fun `text is split into words`() {
		assertNotNull(NativeSpellCheckerFactory.create("en-US")).use { checker ->
			fun misspelled(text: String) =
				checker.checkText(text).map { text.substring(it.startIndex, it.startIndex + it.length) }

			assertEquals(listOf("wrod"), misspelled("'wrod', isn't NASAX a x1y2 (word)"))
			assertEquals(listOf("éxyzé", "ñandx"), misspelled("éxyzé ñandx"))
		}
	}

	@Test
	fun `a missing dictionary yields no checker`() {
		assertNull(NativeSpellCheckerFactory.create("qq-QQ"))
	}

	@Test
	fun `the system locale is read from the environment`() {
		unsetenv("LC_ALL")
		unsetenv("LC_MESSAGES")
		setenv("LANG", "de_DE.UTF-8", 1)
		assertEquals(SpLocale.DE_DE, systemLocale())
		setenv("LC_MESSAGES", "sr_RS@latin", 1)
		assertEquals(SpLocale.SR_RS, systemLocale())
		setenv("LC_ALL", "C.UTF-8", 1)
		assertEquals(SpLocale.EN, systemLocale())
		setenv("LC_ALL", "POSIX", 1)
		assertEquals(SpLocale.EN, systemLocale())
	}

	@Test
	fun `the default checker falls back to an installed language`() {
		setenv("LC_ALL", "qq_QQ.UTF-8", 1)
		assertNotNull(NativeSpellCheckerFactory.createDefault()).use { assertTrue(it.isWordCorrect("hello")) }
	}
}
