import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

// Firebase is opt-in. Keep the public Android client configuration outside Git.
fun firebaseConfig(variant: String, packageId: String): Map<String, String> {
    val config = file("src/$variant/google-services.json").takeIf { it.exists() }
        ?: file("google-services.json").takeIf { it.exists() } ?: return emptyMap()
    val root = groovy.json.JsonSlurper().parse(config) as Map<*, *>
    val project = root["project_info"] as Map<*, *>
    val client = (root["client"] as List<*>).filterIsInstance<Map<*, *>>().firstOrNull {
        ((it["client_info"] as Map<*, *>)["android_client_info"] as Map<*, *>)["package_name"] == packageId
    } ?: return emptyMap()
    val web = (client["oauth_client"] as List<*>).filterIsInstance<Map<*, *>>().firstOrNull {
        it["client_type"] == 3
    } ?: error("Enable Google Sign-In and download google-services.json again")
    return mapOf(
        "PROJECT" to project["project_id"].toString(),
        "APP" to (client["client_info"] as Map<*, *>)["mobilesdk_app_id"].toString(),
        "KEY" to ((client["api_key"] as List<*>).first() as Map<*, *>)["current_key"].toString(),
        "WEB" to web["client_id"].toString()
    )
}

android {
    namespace = "com.sk.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.sk.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 22
        versionName = "1.18.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables.useSupportLibrary = true
    }

    signingConfigs {
        create("release") {
            // Ключ подписи лежит вне репозитория; пути/пароли берутся из gradle.properties или переменных окружения.
            val storePath = providers.gradleProperty("SK_KEYSTORE_FILE").orNull
                ?: System.getenv("SK_KEYSTORE_FILE")
            // В gradle.properties обратный слэш съедается форматом .properties, поэтому путь
            // приводим к единому виду: C:\path\to\key.jks -> C:/path/to/key.jks
            val storeFilePath = storePath?.replace("\\", "/")
            if (storeFilePath != null && file(storeFilePath).exists()) {
                storeFile = file(storeFilePath)
                storePassword = providers.gradleProperty("SK_KEYSTORE_PASSWORD").orNull
                    ?: System.getenv("SK_KEYSTORE_PASSWORD")
                keyAlias = providers.gradleProperty("SK_KEY_ALIAS").orNull
                    ?: System.getenv("SK_KEY_ALIAS")
                keyPassword = providers.gradleProperty("SK_KEY_PASSWORD").orNull
                    ?: System.getenv("SK_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        all {
            val config = if (name == "debug" && providers.gradleProperty("skPhoneTests").orNull == "true")
                emptyMap() else firebaseConfig(name, if (name == "debug") "com.sk.app.debug" else "com.sk.app")
            for (key in listOf("PROJECT", "APP", "KEY", "WEB")) {
                buildConfigField("String", "FIREBASE_$key", groovy.json.JsonOutput.toJson(config[key].orEmpty()))
            }
        }
        debug {
            applicationIdSuffix = if (providers.gradleProperty("skPhoneTests").orNull == "true") ".synccheck" else ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            val configured = signingConfigs.findByName("release")?.storeFile
            if (configured != null) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = false
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "META-INF/DEPENDENCIES")
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    sourceSets {
        getByName("main").kotlin.srcDir("src/main/kotlin")
        getByName("test").kotlin.srcDir("src/test/kotlin")
        getByName("androidTest").kotlin.srcDir("src/androidTest/kotlin")
        if (providers.gradleProperty("skEmulators").orNull == "true") {
            getByName("debug").res.srcDir("src/firebaseEmulator/res")
        }
        getByName("androidTest").assets.srcDirs(files("$projectDir/schemas"))
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
    arg("room.incremental", "true")
}

dependencies {
    implementation(platform("com.google.firebase:firebase-bom:33.12.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")
    implementation("androidx.credentials:credentials:1.3.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("androidx.lifecycle:lifecycle-process:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    ksp(libs.androidx.room.compiler)

    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)

    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.espresso.core)
    androidTestImplementation(libs.androidx.room.testing)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
}
