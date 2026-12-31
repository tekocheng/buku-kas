plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
}

val gitCommitCount = runCatching {
    val exec = providers.exec {
        workingDir(rootProject.projectDir)
        commandLine("git", "rev-list", "--count", "HEAD")
        isIgnoreExitValue = true
    }
    if (exec.result.get().exitValue == 0) {
        exec.standardOutput.asBytes.get().toString(Charsets.UTF_8).trim().toIntOrNull()
    } else {
        null
    }
}.getOrNull() ?: 1

val gitShortSha = runCatching {
    val exec = providers.exec {
        workingDir(rootProject.projectDir)
        commandLine("git", "rev-parse", "--short", "HEAD")
        isIgnoreExitValue = true
    }
    if (exec.result.get().exitValue == 0) {
        exec.standardOutput.asBytes.get().toString(Charsets.UTF_8).trim()
            .takeIf { it.matches(Regex("[0-9a-fA-F]{4,40}")) }
    } else {
        null
    }
}.getOrNull()

val latestTag = runCatching {
    val exec = providers.exec {
        workingDir(rootProject.projectDir)
        commandLine("git", "describe", "--tags", "--abbrev=0", "--match", "v*", "--exclude", "*-ci.*", "HEAD")
        isIgnoreExitValue = true
    }
    if (exec.result.get().exitValue == 0) {
        exec.standardOutput.asBytes.get().toString(Charsets.UTF_8).trim().takeIf { it.isNotEmpty() }
    } else {
        null
    }
}.getOrNull()

val ciBuildNumber = if (latestTag != null) {
    runCatching {
        val exec = providers.exec {
            workingDir(rootProject.projectDir)
            commandLine("git", "rev-list", "--count", "$latestTag..HEAD")
            isIgnoreExitValue = true
        }
        if (exec.result.get().exitValue == 0) {
            exec.standardOutput.asBytes.get().toString(Charsets.UTF_8).trim().toIntOrNull()
        } else {
            null
        }
    }.getOrNull() ?: gitCommitCount
} else {
    gitCommitCount
}

val baseVersion = "1.0.2"
val resolvedVersionCode = System.getenv("APP_VERSION_CODE")?.toIntOrNull() ?: gitCommitCount
val resolvedVersionName = System.getenv("APP_VERSION_NAME")?.takeIf { it.isNotBlank() }
    ?: if (gitShortSha != null && ciBuildNumber > 0) "$baseVersion-ci.$ciBuildNumber.$gitShortSha" else baseVersion

android {
    namespace = "id.kas.buku"
    compileSdk = 37

    defaultConfig {
        applicationId = "id.kas.buku"
        minSdk = 26
        targetSdk = 35
        versionCode = resolvedVersionCode
        versionName = resolvedVersionName
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    androidResources {
        localeFilters += listOf("in", "id", "en")
    }

    val releaseKeystorePath = System.getenv("KEYSTORE_FILE")?.takeIf { it.isNotBlank() }
    val releaseKeystorePassword = System.getenv("KEYSTORE_PASSWORD")?.takeIf { it.isNotBlank() }
    val releaseKeyAlias = System.getenv("KEY_ALIAS")?.takeIf { it.isNotBlank() }
    val releaseKeyPassword = System.getenv("KEY_PASSWORD")?.takeIf { it.isNotBlank() }
    val hasReleaseSigning = releaseKeystorePath != null &&
        releaseKeystorePassword != null &&
        releaseKeyAlias != null &&
        releaseKeyPassword != null &&
        file(releaseKeystorePath).isFile
    val allowDebugSigningForRelease = (findProperty("allowDebugSigning") as? String)?.toBoolean() == true

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(releaseKeystorePath!!)
                storePassword = releaseKeystorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = when {
                hasReleaseSigning -> signingConfigs.getByName("release")
                allowDebugSigningForRelease -> signingConfigs.getByName("debug")
                else -> null
            }
        }
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    packaging {
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "/META-INF/androidx/**/LICENSE.txt",
            )
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
    arg("room.incremental", "true")
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.09.00")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.11.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.0")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")

    val roomVersion = "2.8.5"
    implementation("androidx.room:room-runtime:$roomVersion")
    implementation("androidx.room:room-ktx:$roomVersion")
    ksp("androidx.room:room-compiler:$roomVersion")

    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("androidx.work:work-runtime-ktx:2.12.0")
    implementation("com.google.android.gms:play-services-auth:22.0.0")

    testImplementation("junit:junit:4.13.2")
}
