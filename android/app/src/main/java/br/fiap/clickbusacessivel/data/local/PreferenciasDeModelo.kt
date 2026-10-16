package br.fiap.clickbusacessivel.data.local

import android.content.Context
import br.fiap.clickbusacessivel.local.ProvedorDeModelo
import br.fiap.clickbusacessivel.local.ProvedorGroq

/**
 * Guarda a chave gratuita do modelo no proprio aparelho (SharedPreferences). Fica fora do codigo e do
 * repositorio; sem chave, o assistente usa as regras locais.
 */
class PreferenciasDeModelo(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences("clickbus_modelo", Context.MODE_PRIVATE)

    /** Chave em uso: a que estiver salva no aparelho ou a embutida no app (automatica). */
    var chave: String
        get() = (prefs.getString("chave", "") ?: "").ifBlank { embutida }
        set(valor) = prefs.edit().putString("chave", valor.trim()).apply()

    /** Chave que veio no build (android/secrets.properties, fora do repositorio). */
    private val embutida: String get() = runCatching { br.fiap.clickbusacessivel.BuildConfig.GROQ_API_KEY }.getOrDefault("")

    var modelo: String
        get() = prefs.getString("modelo", ProvedorGroq.MODELO_PADRAO) ?: ProvedorGroq.MODELO_PADRAO
        set(valor) = prefs.edit().putString("modelo", valor.trim().ifBlank { ProvedorGroq.MODELO_PADRAO }).apply()

    var endereco: String
        get() = prefs.getString("endereco", "") ?: ""
        set(valor) = prefs.edit().putString("endereco", valor.trim()).apply()

    /** Liga/desliga o uso do modelo sem apagar a chave (util para comparar com as regras). */
    var ligado: Boolean
        get() = prefs.getBoolean("ligado", true)
        set(valor) = prefs.edit().putBoolean("ligado", valor).apply()

    val configurado: Boolean get() = chave.isNotBlank()

    /** O modelo so e usado quando ha chave E o uso esta ligado. */
    val emUso: Boolean get() = configurado && ligado

    fun limpar() = prefs.edit().remove("chave").apply()

    /** Provedor pronto para uso: Groq por padrao, ou o endereco configurado (compativel com OpenAI). */
    fun provedor(): ProvedorDeModelo = ProvedorGroq(
        chave = { chave },
        modelo = { modelo },
        endereco = { endereco.ifBlank { "https://api.groq.com/openai/v1/chat/completions" } }
    )
}
