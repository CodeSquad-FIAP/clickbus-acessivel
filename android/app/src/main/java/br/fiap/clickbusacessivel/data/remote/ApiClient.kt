package br.fiap.clickbusacessivel.data.remote

import br.fiap.clickbusacessivel.core.config.AppConfig
import br.fiap.clickbusacessivel.data.remote.dto.ProblemDetails
import br.fiap.clickbusacessivel.domain.ApiException
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.header
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import io.ktor.http.encodeURLParameter
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/**
 * Cliente HTTP unico da aplicacao. Erros da API (RFC 7807) viram ApiException com mensagem em
 * portugues pronta para a tela — nenhuma tela monta mensagem de erro na mao.
 */
class ApiClient(
    val baseUrl: String = AppConfig.apiBaseUrl,
    motor: HttpClientEngine? = null
) {

    private var token: String? = null

    val json: Json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        isLenient = true
        encodeDefaults = true
    }

    private val client = if (motor != null) HttpClient(motor) {
        expectSuccess = false
        install(ContentNegotiation) { json(json) }
        defaultRequest { url(baseUrl); contentType(ContentType.Application.Json) }
    } else HttpClient(OkHttp) {
        expectSuccess = false
        install(ContentNegotiation) { json(json) }
        install(HttpTimeout) {
            requestTimeoutMillis = 25_000
            connectTimeoutMillis = 10_000
        }
        defaultRequest {
            url(baseUrl)
            contentType(ContentType.Application.Json)
        }
    }

    private val clienteTexto = if (motor != null) HttpClient(motor) {
        expectSuccess = false
    } else HttpClient(OkHttp) {
        expectSuccess = false
        install(HttpTimeout) { requestTimeoutMillis = 25_000 }
    }

    /**
     * Quando o token expira (por exemplo, o servidor foi reiniciado), o app entra de novo sozinho e
     * repete a chamada uma vez: a pessoa nunca fica presa numa tela de "sessão expirou".
     */
    var renovarSessao: (suspend () -> Boolean)? = null

    fun definirToken(novo: String?) { token = novo }
    fun tokenAtual(): String? = token

    suspend fun get(path: String, params: Map<String, String> = emptyMap(), autenticado: Boolean = false): String =
        executar(HttpMethod.Get, montarUrl(path, params), null, autenticado)

    suspend fun post(path: String, corpoJson: String? = null, autenticado: Boolean = false): String =
        executar(HttpMethod.Post, path, corpoJson, autenticado)

    suspend fun put(path: String, corpoJson: String? = null, autenticado: Boolean = false): String =
        executar(HttpMethod.Put, path, corpoJson, autenticado)

    /** Envia bytes crus (audio gravado no aparelho) — usado pela transcricao no servidor. */
    suspend fun postBytes(path: String, bytes: ByteArray, tipo: String = "audio/wav", autenticado: Boolean = true): String =
        executar(HttpMethod.Post, path, null, autenticado, tipo, bytes)

    /**
     * Troca de SDP com a OpenAI Realtime API (`/v1/realtime/calls`): texto puro, autenticado pela
     * credencial efemera. Fica aqui para que nenhuma outra camada fale HTTP direto.
     */
    suspend fun postSdp(url: String, credencialEfemera: String, sdp: String): String {
        val resposta = try {
            clienteTexto.request(url) {
                method = HttpMethod.Post
                header(HttpHeaders.Authorization, "Bearer $credencialEfemera")
                header(HttpHeaders.ContentType, "application/sdp")
                setBody(sdp)
            }
        } catch (erro: Exception) {
            throw ApiException("Não consegui falar com o serviço de voz.", "voz_sem_conexao", 0)
        }
        val texto = resposta.bodyAsText()
        if (resposta.status.value >= 400) {
            throw ApiException(
                message = if (resposta.status.value == 401)
                    "A credencial de voz foi recusada. Verifique a chave configurada no servidor."
                else "O serviço de voz recusou a conexão (${resposta.status.value}).",
                code = "voz_recusada",
                status = resposta.status.value,
                corpo = texto.take(400)
            )
        }
        return texto
    }

    fun lerJson(texto: String): JsonElement = json.parseToJsonElement(texto)

    private fun montarUrl(path: String, params: Map<String, String>): String {
        if (params.isEmpty()) return path
        val query = params.entries.joinToString("&") { "${it.key.encodeURLParameter()}=${it.value.encodeURLParameter()}" }
        return "$path?$query"
    }

    private suspend fun executar(metodo: HttpMethod, path: String, corpoJson: String?, autenticado: Boolean, tipo: String = "application/json", bytes: ByteArray? = null): String {
        var resposta = requisitar(metodo, path, corpoJson, autenticado, tipo, bytes)

        if (resposta.status.value == 401 && autenticado && renovarSessao != null) {
            val renovou = runCatching { renovarSessao?.invoke() == true }.getOrDefault(false)
            if (renovou) resposta = requisitar(metodo, path, corpoJson, autenticado, tipo, bytes)
        }

        val texto = resposta.bodyAsText()
        if (resposta.status.value >= 400) throw traduzirErro(resposta.status.value, texto)
        return texto
    }

    private suspend fun requisitar(
        metodo: HttpMethod, path: String, corpoJson: String?, autenticado: Boolean,
        tipo: String = "application/json", bytes: ByteArray? = null
    ): HttpResponse =
        try {
            client.request(path) {
                method = metodo
                if (autenticado) token?.let { header(HttpHeaders.Authorization, "Bearer $it") }
                when {
                    bytes != null -> {
                        contentType(ContentType.parse(tipo))
                        setBody(bytes)
                    }
                    corpoJson != null -> {
                        contentType(ContentType.Application.Json)
                        setBody(corpoJson)
                    }
                }
            }
        } catch (erro: Exception) {
            throw ApiException(
                message = "Sem conexão com o servidor. Confira a rede e tente de novo.",
                code = "sem_conexao",
                status = 0
            )
        }

    fun traduzirErro(status: Int, corpo: String): ApiException {
        val detalhe = runCatching { json.decodeFromString<ProblemDetails>(corpo) }.getOrNull()
        // Falha de servidor (5xx) e sessao expirada NUNCA exibem texto tecnico do backend:
        // a mensagem e sempre nossa, em portugues e acionavel.
        val mensagem = when {
            status >= 500 -> "O serviço falhou agora. Tente novamente em instantes."
            status == 401 -> "Sua sessão expirou. Entre novamente para continuar."
            !detalhe?.detail.isNullOrBlank() -> detalhe!!.detail
            !detalhe?.title.isNullOrBlank() -> detalhe!!.title
            status == 404 -> "Não encontrei essa informação."
            else -> "Não consegui concluir agora. Tente de novo."
        }
        return ApiException(mensagem, detalhe?.code, status, corpo)
    }
}
