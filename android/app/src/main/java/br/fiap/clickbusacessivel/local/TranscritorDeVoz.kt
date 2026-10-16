package br.fiap.clickbusacessivel.local

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

/** Transforma o audio gravado no aparelho em texto. */
interface TranscritorDeVoz {
    suspend fun transcrever(wav: ByteArray): String?
}

@Serializable
private data class RespostaDeTranscricao(val text: String = "")

/**
 * Transcricao gratuita pelo Whisper da Groq (mesma chave do entendimento). O reconhecedor do proprio
 * Android erra muito com numero ("assento 22" virava "122"); ouvir pelo Whisper resolve a raiz, e o
 * audio sai do aparelho so quando a chave esta configurada.
 */
class TranscritorGroq(
    private val chave: () -> String?,
    private val modelo: () -> String = { MODELO_PADRAO },
    private val endereco: () -> String = { "https://api.groq.com/openai/v1/audio/transcriptions" }
) : TranscritorDeVoz {

    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }

    override suspend fun transcrever(wav: ByteArray): String? = withContext(Dispatchers.IO) {
        val token = chave()?.trim().orEmpty()
        if (token.isBlank() || wav.isEmpty()) return@withContext null

        runCatching {
            val limite = "----clickbus${System.nanoTime()}"
            val corpo = corpoMultipart(limite, wav)
            val conexao = (URL(endereco()).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 6_000
                readTimeout = 30_000
                doOutput = true
                setRequestProperty("Content-Type", "multipart/form-data; boundary=$limite")
                setRequestProperty("Authorization", "Bearer $token")
            }
            try {
                conexao.outputStream.use { it.write(corpo) }
                val codigo = conexao.responseCode
                val texto = (if (codigo in 200..299) conexao.inputStream else conexao.errorStream)
                    ?.use { it.readBytes().toString(Charsets.UTF_8) }
                    .orEmpty()
                if (codigo !in 200..299) null
                else json.decodeFromString(RespostaDeTranscricao.serializer(), texto).text.trim().ifBlank { null }
            } finally {
                conexao.disconnect()
            }
        }.getOrNull()
    }

    private fun corpoMultipart(limite: String, wav: ByteArray): ByteArray {
        val saida = ByteArrayOutputStream()
        fun campo(nome: String, valor: String) {
            saida.write("--$limite\r\n".toByteArray())
            saida.write("Content-Disposition: form-data; name=\"$nome\"\r\n\r\n".toByteArray())
            saida.write("$valor\r\n".toByteArray())
        }
        campo("model", modelo())
        campo("language", "pt")
        campo("response_format", "json")
        campo("prompt", "App de passagens de ônibus. Exemplos: quero o assento 22; quero uma passagem de São Paulo para o Rio amanhã.")

        saida.write("--$limite\r\n".toByteArray())
        saida.write("Content-Disposition: form-data; name=\"file\"; filename=\"turno.wav\"\r\n".toByteArray())
        saida.write("Content-Type: audio/wav\r\n\r\n".toByteArray())
        saida.write(wav)
        saida.write("\r\n--$limite--\r\n".toByteArray())
        return saida.toByteArray()
    }

    companion object {
        const val MODELO_PADRAO = "whisper-large-v3-turbo"
    }
}
