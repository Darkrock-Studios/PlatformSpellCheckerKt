package com.darkrockstudios.libs.platformspellchecker

import com.darkrockstudios.libs.platformspellchecker.linux.HunspellLibrary
import com.darkrockstudios.libs.platformspellchecker.linux.HunspellWrapper
import com.darkrockstudios.libs.platformspellchecker.linux.withDirectoryLock
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.concurrent.thread
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class HunspellUserDictionaryLockTest {

	@get:Rule
	val tmp = TemporaryFolder()

	private val home = System.getProperty("user.home")

	@Before
	fun setup() {
		assumeTrue("Not running on Linux", System.getProperty("os.name").lowercase().contains("linux"))
		System.setProperty("user.home", tmp.root.path)
	}

	@After
	fun restoreHome() {
		System.setProperty("user.home", home)
	}

	@Test
	fun `the lock excludes flock in other processes`() {
		assumeTrue("flock command not available", File("/usr/bin/flock").exists())
		fun tryLock() = ProcessBuilder("/usr/bin/flock", "-n", tmp.root.path, "true").start().waitFor()

		assertEquals(1, withDirectoryLock(tmp.root) { tryLock() })
		assertEquals(0, tryLock())
	}

	@Test
	fun `concurrent checkers keep each other's words`() {
		assumeTrue("Hunspell library not available", HunspellLibrary.isAvailable())
		assumeTrue("en-US dictionary not available", HunspellWrapper.isLanguageSupported("en-US"))
		val words = List(100) { "xyz" + ('a' + it / 26) + ('a' + it % 26) }

		words.chunked(20).map { chunk ->
			thread {
				assertNotNull(HunspellWrapper.create("en-US")).use { checker ->
					chunk.forEach {
						checker.addToUserDictionary("${it}q")
						checker.addToUserDictionary(it)
						checker.removeFromUserDictionary("${it}q")
					}
				}
			}
		}.forEach { it.join() }

		val saved = File(tmp.root, ".local/share/hunspell/en_US_user.dic").readLines()
		assertEquals(words, saved.sorted())
	}
}
