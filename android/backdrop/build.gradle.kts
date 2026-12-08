plugins { id("com.android.library"); id("org.jetbrains.kotlin.android"); id("org.jetbrains.kotlin.plugin.compose") }
android { namespace = "com.kyant.backdrop"; compileSdk = 35
 defaultConfig { minSdk = 31 }
 buildFeatures { compose = true }
 compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
 kotlinOptions { jvmTarget = "17"; freeCompilerArgs += "-Xcontext-parameters" }
}
dependencies {
 implementation(platform("androidx.compose:compose-bom:2025.11.01"))
 api("androidx.compose.foundation:foundation")
 implementation("org.jetbrains:annotations:26.0.2")
}
