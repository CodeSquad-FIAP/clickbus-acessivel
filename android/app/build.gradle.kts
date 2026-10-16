plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// Por padrao o aplicativo NAO usa servidor: tudo roda dentro do aparelho (catalogo, compra, voz por regras).
// Para usar a API .NET (modo online, com fala livre), compile com -PapiBaseUrl=http://<host>:5199.
val apiBaseUrlProp: String = (project.findProperty("apiBaseUrl") as String?) ?: ""

// Chave gratuita do modelo: vem de android/secrets.properties (IGNORADO pelo git) ou de -PgroqApiKey=...
// Ela entra no app para funcionar sem cadastro; por isso nao pode ir para o repositorio.
val groqApiKeyProp: String = run {
    val arquivo = rootProject.file("secrets.properties")
    val doArquivo = if (arquivo.exists()) {
        arquivo.readLines().firstOrNull { it.startsWith("groqApiKey=") }?.substringAfter("=")?.trim().orEmpty()
    } else ""
    doArquivo.ifBlank { (project.findProperty("groqApiKey") as String?) ?: "" }
}

android {
    namespace = "br.fiap.clickbusacessivel"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "br.fiap.clickbusacessivel"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("String", "API_BASE_URL", "\"$apiBaseUrlProp\"")
        buildConfigField("String", "GROQ_API_KEY", "\"$groqApiKeyProp\"")
    }

    buildTypes {
        release {
            optimization {
                enable = false
            }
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
    testOptions {
        unitTests {
            isReturnDefaultValues = true
        }
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.datastore.preferences)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    implementation(libs.webrtc.android)

    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.ktor.client.websockets)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.serialization.kotlinx.json)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.zxing.core)

    testImplementation(libs.junit)
    testImplementation(libs.ktor.client.mock)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.test.rules)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
}
