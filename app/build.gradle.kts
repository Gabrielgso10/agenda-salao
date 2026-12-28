import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

android {
    namespace = "br.com.salao.agenda"
    compileSdk = 35

    defaultConfig {
        applicationId = "br.com.salao.agenda"
        minSdk = 26
        targetSdk = 35
        versionCode = 51
        versionName = "0.10.0"
    }

    // A chave de assinatura fica fora do repositório. Procura keystore.properties na raiz do projeto
    // ou no caminho indicado pela variável AGENDA_KEYSTORE_PROPS. Sem ela, o release sai sem assinatura.
    val propsAssinatura = (System.getenv("AGENDA_KEYSTORE_PROPS")?.let(::File) ?: rootProject.file("keystore.properties"))
        .takeIf { it.exists() }
        ?.let { arquivo -> Properties().apply { arquivo.inputStream().use(::load) } }

    signingConfigs {
        if (propsAssinatura != null) {
            create("release") {
                storeFile = file(propsAssinatura.getProperty("storeFile"))
                storePassword = propsAssinatura.getProperty("storePassword")
                keyAlias = propsAssinatura.getProperty("keyAlias")
                keyPassword = propsAssinatura.getProperty("keyPassword")
            }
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
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        // O Robolectric baixa o Android dos testes por conta própria, fora dos repositórios do Gradle.
        unitTests.all {
            it.systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2")
        }
    }
    // Esquemas exportados pelo Room, usados nos testes de migração (só no build de debug, nunca no release).
    sourceSets.getByName("debug").assets.srcDir("$projectDir/schemas")
    lint {
        warningsAsErrors = false
        abortOnError = true
    }
}

room { schemaDirectory("$projectDir/schemas") }

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.icons)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.navigation.compose)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.biometric)
    implementation(libs.fragment.ktx)
    implementation(libs.play.services.auth)
    implementation(libs.coroutines.play.services)
    implementation(libs.work.runtime)

    testImplementation(libs.junit)
    testImplementation(libs.work.testing)
    testImplementation(platform(libs.compose.bom))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.room.testing)
    testImplementation(libs.mockwebserver)
}
