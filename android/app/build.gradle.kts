import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Firebase config is per-deployment (see README "직접 빌드하기"). Without it the app builds but
// shows a "push not configured" state instead of pretending to work.
val hasFirebaseConfig = file("google-services.json").exists()
if (hasFirebaseConfig) apply(plugin = "com.google.gms.google-services")

// 디버그 판은 이름 끝에 .debug를 붙여 가족이 쓰는 앱 옆에 따로 깔린다. Firebase에는 그 이름이 없으므로
// 푸시 없이 돈다. 푸시까지 시험할 때만(에뮬레이터의 e2e) -Papp.debugSuffix= 로 비운다.
val debugSuffix = providers.gradleProperty("app.debugSuffix").orElse(".debug").get()
val debugHasFirebase = hasFirebaseConfig && debugSuffix.isEmpty()

val appVersion = providers.gradleProperty("app.version").orElse("0.1.0").get()
val appVersionCode = appVersion.split('.', '-').take(3).map { it.toIntOrNull() ?: 0 }
    .let { (maj, min, pat) -> maj * 10000 + min * 100 + pat }

val relayUrl = providers.gradleProperty("app.relayUrl")
    .orElse("https://find-my-wife-phone-relay.jeiel85.workers.dev").get()

// --- Release signing (values live in release-signing.properties, never in git) ---------------
// One key for both channels (DECISIONS.md D-10): it signs the GitHub APK and is the Play upload
// key; Play's app signing key is the same key (D-9), so installs from either channel interchange.
val signingProps = Properties().apply {
    rootProject.file("release-signing.properties").takeIf { it.exists() }?.inputStream()?.use(::load)
}
fun signing(name: String): String? = providers.environmentVariable(name).orNull ?: signingProps.getProperty(name)
val storeFilePath = signing("FMWP_RELEASE_STORE_FILE")
val hasReleaseSigning = listOf(
    storeFilePath,
    signing("FMWP_RELEASE_STORE_PASSWORD"),
    signing("FMWP_RELEASE_KEY_ALIAS"),
    signing("FMWP_RELEASE_KEY_PASSWORD"),
).all { !it.isNullOrBlank() }

android {
    namespace = "io.github.jeiel85.findmywifephone"
    compileSdk = 36

    defaultConfig {
        // Kotlin namespace stays io.github.jeiel85.findmywifephone; the app id is what Android and
        // Play see (renamed for Play in v0.3.0 — DECISIONS.md D-9).
        applicationId = "com.jeiel85.ponerdi"
        minSdk = 29
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        targetSdk = 36
        versionCode = appVersionCode
        versionName = appVersion
        buildConfigField("String", "RELAY_URL", "\"$relayUrl\"")
        buildConfigField("boolean", "HAS_FIREBASE", "$hasFirebaseConfig")
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = rootProject.file(storeFilePath!!)
                storePassword = signing("FMWP_RELEASE_STORE_PASSWORD")
                keyAlias = signing("FMWP_RELEASE_KEY_ALIAS")
                keyPassword = signing("FMWP_RELEASE_KEY_PASSWORD")
            }
        }
    }

    // Separate builds per store (DECISIONS.md D-10): same applicationId and signing key,
    // but only the github build carries the self-updater and its install permissions.
    flavorDimensions += "channel"
    productFlavors {
        create("github") { dimension = "channel" }
        create("play") { dimension = "channel" }
    }

    buildTypes {
        debug {
            applicationIdSuffix = debugSuffix.ifEmpty { null }
            buildConfigField("boolean", "HAS_FIREBASE", "$debugHasFirebase")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (hasReleaseSigning) signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.maxHeapSize = "1400m"
                it.systemProperty("ponerdi.shots", providers.gradleProperty("shots").orElse("").get())
            }
        }
    }
    // 화면을 뜰 때(-Pshots)만, tools/room/stills.py --hires가 만든 큰 그림이 정지 그림 자리를 대신한다.
    if (providers.gradleProperty("shots").isPresent) sourceSets["debug"].res.srcDir("build/room/hires")
    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

if (hasFirebaseConfig && !debugHasFirebase) {
    tasks.matching { it.name.startsWith("process") && it.name.endsWith("DebugGoogleServices") }.configureEach { enabled = false }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.work:work-runtime-ktx:2.10.0")

    implementation(platform("com.google.firebase:firebase-bom:33.7.0"))
    implementation("com.google.firebase:firebase-messaging")
    implementation("com.google.android.gms:play-services-location:21.3.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")

    // Play build only: asks Play whether a newer version exists (DECISIONS.md D-11).
    "playImplementation"("com.google.android.play:app-update-ktx:2.1.0")

    implementation("com.journeyapps:zxing-android-embedded:4.3.0")
    implementation("com.google.zxing:core:3.5.3")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    // 울림 화면과 서비스를 그림 없이 PC에서 직접 눌러 보는 시험(AlertScreenTest)과 화면 떠 보기(ScreensTest).
    testImplementation("org.robolectric:robolectric:4.16.1")
    testImplementation("androidx.compose.ui:ui-test-junit4:1.7.6")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
    testImplementation("org.jetbrains.kotlin:kotlin-stdlib:2.1.21")
    debugImplementation("androidx.compose.ui:ui-test-manifest:1.7.6")
    // Device tests (connectedPlayDebugAndroidTest): Play's FakeAppUpdateManager needs a real Context.
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:core:1.6.1")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
}
