package com.darkrockstudios.libs.platformspellchecker

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LanguageTagTest {
	@Test
	fun `language and region are parsed with either separator`() {
		assertEquals(SpLocale.EN_US, parseLanguageTag("en-US"))
		assertEquals(SpLocale.EN_US, parseLanguageTag("en_US"))
		assertEquals(SpLocale.EN_US, parseLanguageTag("EN-us"))
		assertEquals(SpLocale.DE, parseLanguageTag("de"))
		assertEquals(SpLocale("es", "419"), parseLanguageTag("es-419"))
	}

	@Test
	fun `script and variant are dropped`() {
		assertEquals(SpLocale("sr", "RS"), parseLanguageTag("sr-Latn-RS"))
		assertEquals(SpLocale("ca", "ES"), parseLanguageTag("ca-ES-valencia"))
		assertEquals(SpLocale("zh"), parseLanguageTag("zh-Hans"))
	}

	@Test
	fun `extensions and private use subtags are not regions`() {
		assertEquals(SpLocale.EN, parseLanguageTag("en-u-ca-gregory"))
		assertEquals(SpLocale.EN, parseLanguageTag("en-x-us"))
		assertEquals(SpLocale.EN_US, parseLanguageTag("en-US-u-ca-gregory"))
	}

	@Test
	fun `tags without a language are rejected`() {
		listOf("", "-US", "C", "und", "12").forEach { assertNull(parseLanguageTag(it), it) }
	}

	@Test
	fun `a locale converts to a language tag`() {
		assertEquals("en-US", SpLocale.EN_US.toLanguageTag())
		assertEquals("en", SpLocale.EN.toLanguageTag())
	}
}
