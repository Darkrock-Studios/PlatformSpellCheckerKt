package com.darkrockstudios.libs.platformspellchecker.native

import com.darkrockstudios.libs.platformspellchecker.log
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.CFunction
import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.CPointerVar
import kotlinx.cinterop.CPointerVarOf
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.reinterpret
import platform.posix.RTLD_LOCAL
import platform.posix.RTLD_NOW
import platform.posix.dlopen
import platform.posix.dlsym

internal typealias CString = CPointer<ByteVar>
internal typealias WordFunction = CPointer<CFunction<(COpaquePointer, CString) -> Int>>

/** The address of a `char **`, which Hunspell points at an array it allocates. */
internal typealias CStringListOut = CPointer<CPointerVar<CPointerVarOf<CString>>>

/**
 * Hunspell's C API, resolved at run time: linking against it would stop an app from starting
 * where Hunspell is not installed.
 *
 * Reference: https://github.com/hunspell/hunspell/blob/master/src/hunspell/hunspell.h
 */
internal class HunspellLibrary private constructor(private val library: COpaquePointer) {
	val create: CPointer<CFunction<(CString, CString) -> COpaquePointer?>> = symbol("Hunspell_create")
	val destroy: CPointer<CFunction<(COpaquePointer) -> Unit>> = symbol("Hunspell_destroy")
	val spell: WordFunction = symbol("Hunspell_spell")
	val suggest: CPointer<CFunction<(COpaquePointer, CStringListOut, CString) -> Int>> =
		symbol("Hunspell_suggest")
	val freeList: CPointer<CFunction<(COpaquePointer, CStringListOut, Int) -> Unit>> =
		symbol("Hunspell_free_list")
	val add: WordFunction = symbol("Hunspell_add")
	val remove: WordFunction = symbol("Hunspell_remove")
	val dictionaryEncoding: CPointer<CFunction<(COpaquePointer) -> CString?>> = symbol("Hunspell_get_dic_encoding")

	private fun <T : Function<*>> symbol(name: String): CPointer<CFunction<T>> =
		checkNotNull(dlsym(library, name)) { "Hunspell does not export $name" }.reinterpret()

	companion object {
		// The unversioned names only exist where the -dev package is installed.
		private val LIBRARY_NAMES =
			listOf("1.7", "1.6", "1.5", "1.4", "1.3").flatMap { listOf("libhunspell-$it.so.0", "libhunspell-$it.so") } +
				listOf("libhunspell.so", "libhunspell.so.0")

		/** The installed library, or null if there is none. */
		val instance: HunspellLibrary? by lazy {
			val library = LIBRARY_NAMES.firstNotNullOfOrNull { dlopen(it, RTLD_NOW or RTLD_LOCAL) }
			if (library == null) log.e("Failed to load Hunspell library")
			library?.let(::HunspellLibrary)
		}
	}
}
