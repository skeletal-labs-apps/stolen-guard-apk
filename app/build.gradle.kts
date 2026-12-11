plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

if (file("google-services.json").exists()) {
    apply(plugin = "com.google.gms.google-services")
    apply(plugin = "com.google.firebase.crashlytics")
} else {
    logger.warn("Firebase is disabled: add app/google-services.json to activate it.")
}

android {
    namespace = "app.stolenguard"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.stolenguard"
        minSdk = 26
        targetSdk = 35
        versionCode = 3
        versionName = "1.0.2"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("release") {
            val path = providers.environmentVariable("STOLEN_GUARD_STORE_FILE").orNull
            if (!path.isNullOrBlank()) storeFile = file(path)
            storePassword = providers.environmentVariable("STOLEN_GUARD_STORE_PASSWORD").orNull
            keyAlias = providers.environmentVariable("STOLEN_GUARD_KEY_ALIAS").orNull
            keyPassword = providers.environmentVariable("STOLEN_GUARD_KEY_PASSWORD").orNull
        }
    }

    buildTypes {
        debug {
            buildConfigField("boolean", "INTERNAL_TEST_BUILD", "true")
        }
        release {
            isMinifyEnabled = true
            isDebuggable = false
            buildConfigField("boolean", "INTERNAL_TEST_BUILD", "false")
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    buildFeatures {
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

tasks.configureEach {
    if (name == "validateSigningRelease") {
        doFirst {
            val required = listOf("STOLEN_GUARD_STORE_FILE", "STOLEN_GUARD_STORE_PASSWORD", "STOLEN_GUARD_KEY_ALIAS", "STOLEN_GUARD_KEY_PASSWORD")
            check(required.all { !System.getenv(it).isNullOrBlank() }) { "Release signing credentials are missing; configure the private signing environment first." }
        }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")

    // BoM 33.16.0 is the newest line compatible with this app's Kotlin 2.0 toolchain.
    implementation(platform("com.google.firebase:firebase-bom:33.16.0"))
    implementation("com.google.firebase:firebase-analytics")
    implementation("com.google.firebase:firebase-config")
    implementation("com.google.firebase:firebase-messaging")
    implementation("com.google.firebase:firebase-crashlytics")
    implementation("com.google.firebase:firebase-firestore")
    implementation("com.google.firebase:firebase-installations")
    implementation("com.google.firebase:firebase-appcheck-playintegrity")
    debugImplementation("com.google.firebase:firebase-appcheck-debug")

    testImplementation("junit:junit:4.13.2")
}
