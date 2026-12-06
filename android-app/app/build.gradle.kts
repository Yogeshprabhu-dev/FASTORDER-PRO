import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.hilt.android)
    alias(libs.plugins.ksp)
    alias(libs.plugins.google.services)
}

android {
    namespace = "com.fastorderpro.app"
    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }

    val localPropsFile = rootProject.file("local.properties")
    val localProps = Properties()
    if (localPropsFile.exists()) {
        localPropsFile.inputStream().use { localProps.load(it) }
    }

    val keystorePropsFile = rootProject.file("keystore.properties")
    val keystoreProps = Properties()
    if (keystorePropsFile.exists()) {
        keystorePropsFile.inputStream().use { keystoreProps.load(it) }
    }

    val resolvedPaymentBackendUrl = (
        providers.gradleProperty("paymentBackendUrl").orNull
            ?: localProps.getProperty("paymentBackendUrl")
            ?: localProps.getProperty("PAYMENT_BACKEND_URL")
            ?: keystoreProps.getProperty("paymentBackendUrl")
            ?: keystoreProps.getProperty("PAYMENT_BACKEND_URL")
            ?: keystoreProps.getProperty("FASTORDER_PAYMENT_BACKEND_URL")
            ?: System.getenv("FASTORDER_PAYMENT_BACKEND_URL")
            ?: System.getenv("PAYMENT_BACKEND_URL")
            ?: ""
        ).trim().trimEnd('/')

    val escapedPaymentBackendUrl = resolvedPaymentBackendUrl
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")

    defaultConfig {
        applicationId = "com.fastorderpro.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "PAYMENT_BACKEND_URL", "\"$escapedPaymentBackendUrl\"")
    }
    fun resolveSigningProp(propName: String, envName: String): String? =
        (keystoreProps.getProperty(propName)
            ?: keystoreProps.getProperty(envName)
            ?: System.getenv(envName))
            ?.trim()
            ?.takeIf { it.isNotEmpty() }

    val releaseStorePath = resolveSigningProp("storeFile", "FASTORDER_KEYSTORE_PATH")
    val releaseStorePass = resolveSigningProp("storePassword", "FASTORDER_KEYSTORE_PASSWORD")
    val releaseKeyAlias = resolveSigningProp("keyAlias", "FASTORDER_KEY_ALIAS")
    val releaseKeyPass = resolveSigningProp("keyPassword", "FASTORDER_KEY_PASSWORD")

    val missingSigningProps = buildList {
        if (releaseStorePath == null) add("storeFile / FASTORDER_KEYSTORE_PATH")
        if (releaseStorePass == null) add("storePassword / FASTORDER_KEYSTORE_PASSWORD")
        if (releaseKeyAlias == null) add("keyAlias / FASTORDER_KEY_ALIAS")
        if (releaseKeyPass == null) add("keyPassword / FASTORDER_KEY_PASSWORD")
    }

    val isReleaseBuildRequested = gradle.startParameter.taskNames.any {
        it.contains("Release", ignoreCase = true) && !it.contains("UnitTest", ignoreCase = true) && !it.contains("lint", ignoreCase = true)
    }

    if (isReleaseBuildRequested) {
        if (missingSigningProps.isNotEmpty()) {
            throw GradleException(
                "Release signing is not configured. Missing: ${missingSigningProps.joinToString(", ")}. " +
                    "Set them in android-app/keystore.properties or as environment variables."
            )
        }
        val keystoreFile = file(releaseStorePath!!)
        if (!keystoreFile.exists()) {
            throw GradleException("Release keystore file does not exist at configured path: $releaseStorePath")
        }
    }

    val hasReleaseSigning = missingSigningProps.isEmpty() && file(releaseStorePath!!).exists()

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(releaseStorePath!!)
                storePassword = releaseStorePass
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPass
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:design-system"))
    implementation(project(":core:database"))
    implementation(project(":core:permissions"))
    implementation(project(":core:accessibility"))
    implementation(project(":core:notifications"))
    implementation(project(":engine:data-extraction"))
    implementation(project(":engine:event-detection"))
    implementation(project(":engine:decision-engine"))
    implementation(project(":engine:verification"))
    implementation(project(":engine:acceptance"))
    implementation(project(":platform-profiles:rapido"))
    implementation(project(":platform-profiles:uber"))
    implementation(project(":platform-profiles:ola"))
    implementation(project(":platform-profiles:namma-yatri"))
    implementation(project(":platform-profiles:porter"))
    implementation(project(":feature:authentication"))
    implementation(project(":feature:dashboard"))
    implementation(project(":feature:smart-filters"))
    implementation(project(":feature:app-connections"))
    implementation(project(":feature:history"))
    implementation(project(":feature:membership"))
    implementation(project(":feature:owner"))
    implementation(project(":feature:support"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.hilt.navigation.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)

    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.razorpay.checkout)

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
