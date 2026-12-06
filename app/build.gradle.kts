import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

/**
 * Firma de release: en local sale de keystore.properties (ignorado por git);
 * en GitHub Actions, de las variables SIGNING_*. Sin ninguna de las dos, se
 * firma con la clave de depuración.
 */
val keystoreProps = Properties().apply {
    rootProject.file("keystore.properties").takeIf { it.exists() }?.inputStream()?.use(::load)
}

fun signingValue(env: String, prop: String): String? =
    System.getenv(env)?.takeIf { it.isNotBlank() } ?: keystoreProps.getProperty(prop)

val releaseStoreFile = signingValue("SIGNING_STORE_FILE", "storeFile")?.let { rootProject.file(it) }

android {
    namespace = "com.maciasdxv.igglass"
    compileSdk = 37

    defaultConfig {
        // LSPosed Modules Repo exige io.github.<usuario> sin dominio propio.
        applicationId = "io.github.maciasdav.instaglass"
        // RuntimeShader / RenderEffect.createRuntimeShaderEffect requieren API 33.
        minSdk = 33
        targetSdk = 36
        // En CI salen del tag (v1.2.3 → 1.2.3) y de 100 + el número de ejecución,
        // para quedar siempre por encima de las compilaciones locales.
        versionCode = providers.gradleProperty("versionCode").orNull?.toInt() ?: 102
        versionName = providers.gradleProperty("versionName").orNull ?: "1.0.2"
    }

    signingConfigs {
        create("debugConfig") {
            storeFile = file("${rootDir}/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        if (releaseStoreFile?.exists() == true) {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = signingValue("SIGNING_STORE_PASSWORD", "storePassword")
                keyAlias = signingValue("SIGNING_KEY_ALIAS", "keyAlias")
                keyPassword = signingValue("SIGNING_KEY_PASSWORD", "keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debugConfig")
        }
        release {
            // R8 quita lo que no se usa de Compose y los iconos; el módulo se
            // conserva entero (ver proguard-rules.pro).
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        // Material 3 Expressive todavía es experimental.
        optIn.add("androidx.compose.material3.ExperimentalMaterial3Api")
        optIn.add("androidx.compose.material3.ExperimentalMaterial3ExpressiveApi")
    }
}

dependencies {
    // Lo aporta LSPosed en tiempo de ejecución: nunca empaquetarlo.
    compileOnly("de.robv.android.xposed:api:82")

    // App de ajustes: Compose 1.11 (lo que pide Miuix 0.9.3; funciona con SDK 36 y AGP 8.10).
    implementation(platform("androidx.compose:compose-bom:2026.06.01"))
    // 1.5 alfa (la misma que el launcher de Horizon): Material 3 Expressive, figuras y animaciones.
    implementation("androidx.compose.material3:material3:1.5.0-alpha18")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material:material-icons-extended:1.7.8")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.core:core-ktx:1.15.0")

    // Estilo HyperOS (el mismo que usa el gestor de KernelSU). Trae también
    // material-color-utilities, que genera las paletas de Material 3.
    implementation("top.yukonga.miuix.kmp:miuix-ui-android:0.9.3")
    implementation("top.yukonga.miuix.kmp:miuix-preference-android:0.9.3")
    // Generador de paletas de Material You (la misma versión que usa Miuix por dentro).
    implementation("com.materialkolor:material-color-utilities-android:4.1.1")
}
