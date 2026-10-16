package br.fiap.clickbusacessivel.core.config

import android.content.Context
import br.fiap.clickbusacessivel.BuildConfig

/** Configuracao central: a URL da API vem do build (`-PapiBaseUrl=...`), nunca fixa no codigo. */
object AppConfig {
    lateinit var appContext: Context
        private set

    val apiBaseUrl: String get() = BuildConfig.API_BASE_URL

    fun init(context: Context) {
        appContext = context.applicationContext
    }
}
