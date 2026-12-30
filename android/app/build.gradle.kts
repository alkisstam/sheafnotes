plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    // WorkManager reads its own resources, so tests that schedule sync need them.
    testOptions.unitTests.isIncludeAndroidResources = true
    // The word list, one copy for the web and Android.
    sourceSets["main"].resources.srcDir("../../shared")
    namespace = "io.cleannotes.app"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "com.alkisstam.notes"
        minSdk = 26
        targetSdk = 36
        versionCode = 27
        versionName = "1.13.0"
    }

    // The release key never enters the repo: its path and passwords come from ~/.gradle/gradle.properties
    // (cleanNotes.storeFile, .storePassword, .keyAlias, .keyPassword) or the same names as CLEAN_NOTES_* env vars.
    val key = { name: String -> providers.gradleProperty("cleanNotes.$name").orElse(providers.environmentVariable("CLEAN_NOTES_${name.uppercase()}")).orNull }
    signingConfigs {
        if (key("storeFile") != null) create("release") {
            storeFile = file(key("storeFile")!!)
            storePassword = key("storePassword")
            keyAlias = key("keyAlias")
            keyPassword = key("keyPassword")
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
        // Opted in once here instead of per file; the Expressive APIs still marked experimental are LoadingIndicator and MaterialShapes.
        freeCompilerArgs += listOf(
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3ExpressiveApi",
        )
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.tooling.preview)
    debugImplementation(libs.androidx.ui.tooling)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.code.scanner)
    implementation(libs.androidx.webkit)
    implementation(libs.androidx.work)
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.glance.material3)
    testImplementation(libs.junit)
    // Android's own org.json is a stub in JVM tests.
    testImplementation(libs.org.json)
    // A real Room database for the sync merge test.
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
}

// The note view is the web app's Tiptap editor, built from ../src into assets/editor.
val buildEditor by tasks.registering(Exec::class) {
    val web = rootDir.parentFile
    workingDir = web
    commandLine("npm", "run", "build:android")
    inputs.dir(web.resolve("src"))
    inputs.files(web.resolve("android.html"), web.resolve("vite.config.ts"), web.resolve("package-lock.json"))
    outputs.dir(layout.projectDirectory.dir("src/main/assets/editor"))
}
tasks.named("preBuild") { dependsOn(buildEditor) }
