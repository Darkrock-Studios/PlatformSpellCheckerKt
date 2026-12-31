package com.darkrockstudios.libs.platformspellchecker

import com.darkrockstudios.libs.platformspellchecker.windows.ISpellCheckerFactory
import com.darkrockstudios.libs.platformspellchecker.windows.WindowsSpellChecker
import com.sun.jna.platform.win32.Ole32
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import kotlin.concurrent.thread
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WindowsComApartmentTest {

	@Before
	fun setup() {
		assumeTrue(
			"Windows tests can only run on Windows",
			System.getProperty("os.name").lowercase().contains("windows")
		)
	}

	@Test
	fun `starting COM leaves the calling thread free to become a UI thread`() = onNewThread {
		assertTrue(WindowsSpellChecker.startMultithreadedApartment())

		assertEquals(S_OK, enterSingleThreadedApartment())
		Ole32.INSTANCE.CoUninitialize()
	}

	@Test
	fun `a factory made on a UI thread works there and on other threads`() {
		var factory: ISpellCheckerFactory? = null
		onNewThread {
			assertEquals(S_OK, enterSingleThreadedApartment())
			try {
				factory = WindowsSpellChecker.createFactory()
				assertTrue(factory!!.getSupportedLanguages().isNotEmpty())
			} finally {
				Ole32.INSTANCE.CoUninitialize()
			}
		}

		onNewThread { assertTrue(factory!!.getSupportedLanguages().isNotEmpty()) }
	}

	private fun enterSingleThreadedApartment(): Int =
		Ole32.INSTANCE.CoInitializeEx(null, Ole32.COINIT_APARTMENTTHREADED).toInt()

	/** A thread's apartment cannot be changed, so each test needs a thread COM has not seen. */
	private fun onNewThread(block: () -> Unit) {
		var result: Result<Unit>? = null
		thread { result = runCatching(block) }.join()
		result!!.getOrThrow()
	}

	private companion object {
		const val S_OK = 0
	}
}
