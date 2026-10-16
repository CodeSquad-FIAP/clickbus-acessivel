package br.fiap.clickbusacessivel.local

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URL

/** Fala com o modelo escolhido (Groq, compativel com a OpenAI, ou outro endereco). */
interface ProvedorDeModelo {
    suspend fun responder(sistema: String, fala: String): String?
}

@Serializable
private data class Mensagem(val role: String, val content: String)

@Serializable
private data class FormatoDeResposta(val type: String = "json_object")

@Serializable
private data class RequisicaoDeChat(
    val model: String,
    val temperature: Double = 0.0,
    val response_format: FormatoDeResposta = FormatoDeResposta(),
    val messages: List<Mensagem>
)

@Serializable
private data class RespostaDeChat(val choices: List<Escolha> = emptyList())

@Serializable
private data class Escolha(val message: Mensagem? = null)

/**
 * Provedor gratuito padrao: a Groq, compativel com a API da OpenAI. A chave fica no aparelho (Perfil),
 * nunca no codigo nem no repositorio. Sem chave, sem rede ou com erro, devolve null e as regras locais
 * assumem a conversa — o assistente nunca fica mudo.
 */
class ProvedorGroq(
    private val chave: () -> String?,
    private val modelo: () -> String = { MODELO_PADRAO },
    private val endereco: () -> String = { "https://api.groq.com/openai/v1/chat/completions" }
) : ProvedorDeModelo {

    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false; encodeDefaults = true }

    override suspend fun responder(sistema: String, fala: String): String? = withContext(Dispatchers.IO) {
        val token = chave()?.trim().orEmpty()
        if (token.isBlank()) return@withContext null

        runCatching {
            val pedido = json.encodeToString(
                RequisicaoDeChat.serializer(),
                RequisicaoDeChat(
                    model = modelo(),
                    messages = listOf(Mensagem("system", sistema), Mensagem("user", fala))
                )
            )
            val conexao = (URL(endereco()).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 6_000
                readTimeout = 20_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Authorization", "Bearer $token")
            }
            try {
                conexao.outputStream.use { it.write(pedido.toByteArray(Charsets.UTF_8)) }
                val codigo = conexao.responseCode
                val corpo = (if (codigo in 200..299) conexao.inputStream else conexao.errorStream)
                    ?.use { it.readBytes().toString(Charsets.UTF_8) }
                    .orEmpty()
                if (codigo !in 200..299) null
                else json.decodeFromString(RespostaDeChat.serializer(), corpo).choices.firstOrNull()?.message?.content
            } finally {
                conexao.disconnect()
            }
        }.getOrNull()
    }

    companion object {
        /** Modelo gratuito e rapido, bom o bastante para classificar a intencao da fala. */
        const val MODELO_PADRAO = "llama-3.3-70b-versatile"
    }
}
