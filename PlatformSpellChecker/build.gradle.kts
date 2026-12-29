import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
	alias(libs.plugins.kotlin.multiplatform)
	alias(libs.plugins.android.kotlin.multiplatform.library)
	alias(libs.plugins.dokka)
	alias(libs.plugins.maven.central.publish)
}

dokka {
	moduleName.set("PlatformSpellChecker")
	dokkaSourceSets.configureEach {
		includes.from("Module.md")
		sourceLink {
			localDirectory.set(rootDir)
			remoteUrl("https://github.com/Darkrock-Studios/PlatformSpellCheckerKt/blob/main")
			remoteLineSuffix.set("#L")
		}
	}
}

kotlin {
	compilerOptions {
		freeCompilerArgs.add("-Xexpect-actual-classes")
	}

	android {
		namespace = "com.darkrockstudios.libs.platformspellchecker"
		compileSdk = libs.versions.android.compileSdk.get().toInt()
		minSdk = libs.versions.android.minSdk.get().toInt()

		compilerOptions {
			jvmTarget.set(JvmTarget.fromTarget(libs.versions.jvm.get()))
		}

		withDeviceTest {
			instrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
		}
	}

	jvm("desktop") {
		compilerOptions {
			jvmTarget.set(JvmTarget.fromTarget(libs.versions.jvm.get()))
			// Compile against the JDK API we target, not whichever JDK runs the build.
			freeCompilerArgs.add("-Xjdk-release=${libs.versions.jvm.get()}")
		}
	}

	// iOS targets
	iosArm64()
	iosSimulatorArm64()
	iosX64()

	// Native desktop targets
	macosArm64()
	linuxX64()
	linuxArm64()
	mingwX64()

	@OptIn(ExperimentalKotlinGradlePluginApi::class)
	applyDefaultHierarchyTemplate {
		common {
			// The JVM target already owns the name "desktop".
			group("sharedDesktop") {
				withJvm()
				group("nativeDesktop") {
					group("macos") { withMacos() }
					group("linux") { withLinux() }
					group("mingw") { withMingw() }
				}
			}
		}
	}

	sourceSets {
		commonMain.dependencies {
			implementation(libs.kotlinx.coroutines.core)
			implementation(libs.kermit)
		}

		matching { it.name.startsWith("macos") || it.name.startsWith("linux") || it.name.startsWith("mingw") }.configureEach {
			languageSettings.optIn("kotlinx.cinterop.ExperimentalForeignApi")
		}

		commonTest.dependencies {
			implementation(libs.kotlin.test)
			implementation(libs.kotlinx.coroutines.test)
		}

		androidMain.dependencies {
			implementation(libs.kotlinx.coroutines.android)
		}

		getByName("desktopMain") {
			dependencies {
				implementation(libs.kotlinx.coroutines.swing)
				implementation(libs.jna)
				implementation(libs.jna.platform)
			}
		}

		getByName("desktopTest") {
			dependencies {
				implementation(libs.kotlin.test.junit)
			}
		}

		getByName("androidDeviceTest") {
			dependencies {
				implementation(libs.kotlin.test)
				implementation(libs.kotlinx.coroutines.test)
				implementation(libs.androidx.junit)
				implementation(libs.androidx.test.runner)
			}
		}
	}
}

// Publishing configuration
group = "com.darkrockstudios"
version = project.findProperty("library.version") as String? ?: "1.0.0-SNAPSHOT"

mavenPublishing {
	coordinates(
		groupId = "com.darkrockstudios",
		artifactId = "platform-spellcheckerkt",
		version = version.toString()
	)

	pom {
		name.set("PlatformSpellChecker")
		description.set("A Kotlin Multiplatform library providing spell checking functionality for Android, iOS, and Desktop (JVM and Kotlin/Native on macOS, Linux, and Windows)")
		url.set("https://github.com/Darkrock-Studios/PlatformSpellCheckerKt")

		licenses {
			license {
				name.set("MIT License")
				url.set("https://opensource.org/licenses/MIT")
			}
		}

		developers {
			developer {
				id.set("darkrock-studios")
				name.set("Adam Brown")
				url.set("https://github.com/Darkrock-Studios")
			}
		}

		scm {
			connection.set("scm:git:git://github.com/Darkrock-Studios/PlatformSpellCheckerKt.git")
			developerConnection.set("scm:git:ssh://github.com/Darkrock-Studios/PlatformSpellCheckerKt.git")
			url.set("https://github.com/Darkrock-Studios/PlatformSpellCheckerKt")
		}
	}

	// Automatically signs artifacts when publishing
	signAllPublications()

	// Publishes to Maven Central via central.sonatype.com
	publishToMavenCentral(automaticRelease = true)
}

