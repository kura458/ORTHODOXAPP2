import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

android {
    namespace = "com.example.orthodoxapp"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.example.orthodoxapp"
        minSdk = 24
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        val localProps = Properties().apply {
            val f = rootProject.file("local.properties")
            if (f.exists()) f.inputStream().use { load(it) }
        }
        val mapsApiKey = System.getenv("MAPS_API_KEY")
            ?: localProps.getProperty("MAPS_API_KEY")
            ?: ""
        manifestPlaceholders["MAPS_API_KEY"] = mapsApiKey

        buildConfigField("String", "DEBUG_PHYSICAL_API_URL", "\"\"")
        buildConfigField("String", "DEBUG_USB_API_URL", "\"\"")
    }

    signingConfigs {
        val keystorePropsFile = rootProject.file("keystore.properties")
        if (keystorePropsFile.exists()) {
            val props = Properties().apply {
                keystorePropsFile.inputStream().use { load(it) }
            }
            create("release") {
                storeFile = file(props.getProperty("storeFile"))
                storePassword = props.getProperty("storePassword")
                keyAlias = props.getProperty("keyAlias")
                keyPassword = props.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            val localProps = Properties().apply {
                val f = rootProject.file("local.properties")
                if (f.exists()) f.inputStream().use { load(it) }
            }
            val lanHost = System.getenv("DEBUG_LAN_HOST")
                ?: localProps.getProperty("DEBUG_LAN_HOST")
                ?: detectLanIpv4()
                ?: "127.0.0.1"
            buildConfigField("String", "API_BASE_URL", "\"http://10.0.2.2:5000/api/\"")
            buildConfigField("String", "DEBUG_PHYSICAL_API_URL", "\"http://$lanHost:5000/api/\"")
            buildConfigField("String", "DEBUG_USB_API_URL", "\"http://127.0.0.1:5000/api/\"")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            val releaseApiUrl = System.getenv("RELEASE_API_BASE_URL")
                ?: project.findProperty("RELEASE_API_BASE_URL")?.toString()
                ?: "https://api.tewahedo-finance.org/api/"
            buildConfigField("String", "API_BASE_URL", "\"$releaseApiUrl\"")
            signingConfigs.findByName("release")?.let { signingConfig = it }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }

    kotlinOptions {
        jvmTarget = "11"
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1,NOTICE.md,LICENSE.md}"
        }
    }

    lint {
        abortOnError = true
        checkReleaseBuilds = true
    }

    sourceSets {
        getByName("androidTest").assets.srcDirs("$projectDir/schemas")
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation("com.google.android.material:material:1.12.0")

    // Room & SQLCipher encryption
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    implementation("net.zetetic:sqlcipher-android:4.6.1@aar")
    implementation("androidx.sqlite:sqlite-ktx:2.4.0")
    ksp(libs.androidx.room.compiler)

    // Navigation
    implementation(libs.androidx.navigation.compose)

    // Material Icons Extended
    implementation("androidx.compose.material:material-icons-extended")
    
    // Coil for Image Loading
    implementation("io.coil-kt:coil-compose:2.6.0")

    // Retrofit
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-gson:2.11.0")
    implementation("com.squareup.okhttp3:logging-interceptor:4.12.0")

    // SignalR
    implementation("com.microsoft.signalr:signalr:8.0.0")
    implementation("io.reactivex.rxjava3:rxjava:3.1.8")

    // Google Maps
    implementation("com.google.maps.android:maps-compose:4.4.1")
    implementation("com.google.android.gms:play-services-maps:18.2.0")

    // Firebase (Disabled until google-services.json is added to prevent startup crash)
    // implementation(platform("com.google.firebase:firebase-bom:33.1.0"))
    // implementation("com.google.firebase:firebase-messaging-ktx")

    // Security & WorkManager
    implementation("androidx.security:security-crypto:1.1.0-alpha06")
    implementation("androidx.work:work-runtime-ktx:2.9.1")

    testImplementation(libs.junit)
    testImplementation("androidx.work:work-testing:2.9.1")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.8.1")
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation("androidx.room:room-testing:2.6.1")
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}

fun detectLanIpv4(): String? {
    val ignoredAdapters = listOf("wsl", "hyper-v", "vethernet", "virtualbox", "vbox", "vmware", "docker", "loopback")
    return try {
        NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            .filter { iface ->
                val name = "${iface.name} ${iface.displayName}".lowercase()
                iface.isUp && !iface.isLoopback && !iface.isVirtual &&
                    ignoredAdapters.none { name.contains(it) }
            }
            .flatMap { it.inetAddresses.toList() }
            .filterIsInstance<Inet4Address>()
            .mapNotNull { it.hostAddress }
            .firstOrNull { address ->
                address.startsWith("192.168.") ||
                    address.startsWith("10.") ||
                    address.startsWith("172.")
            }
    } catch (_: Exception) {
        null
    }
}