package br.fiap.clickbusacessivel.core.config

import android.content.Context
import br.fiap.clickbusacessivel.BuildConfig

/**
 * Configuracao central. Sem `-PapiBaseUrl=...` no build, o aplicativo funciona SOZINHO: catalogo,
 * compras e voz por regras vivem dentro do aparelho e nenhuma rede e necessaria.
 */
object AppConfig {
    lateinit var appContext: Context
        private set

    /** Endereco da API opcional (vazio = modo local, sem servidor). */
    val apiBaseUrl: String get() = BuildConfig.API_BASE_URL.ifBlank { "http://127.0.0.1:1" }

    /** Ha servidor configurado neste build? */
    val modoOnline: Boolean get() = BuildConfig.API_BASE_URL.isNotBlank()

    fun init(context: Context) {
        appContext = context.applicationContext
    }
}
