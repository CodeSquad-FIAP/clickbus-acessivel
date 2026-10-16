package br.fiap.clickbusacessivel.data.repository

import br.fiap.clickbusacessivel.data.mapper.paraModelo
import br.fiap.clickbusacessivel.data.remote.dto.InterpretarResponseDto
import br.fiap.clickbusacessivel.data.remote.ApiClient
import br.fiap.clickbusacessivel.data.remote.dto.ToolCallRequest
import br.fiap.clickbusacessivel.data.remote.dto.ToolCallResponse
import br.fiap.clickbusacessivel.data.remote.dto.InterpretarRequest
import br.fiap.clickbusacessivel.data.remote.dto.TranscricaoResponseDto
import br.fiap.clickbusacessivel.data.remote.dto.VoiceStatusDto
import br.fiap.clickbusacessivel.data.remote.dto.VoiceSessionDto
import br.fiap.clickbusacessivel.domain.ApiException
import br.fiap.clickbusacessivel.domain.model.ResultadoFerramenta
import br.fiap.clickbusacessivel.domain.model.RespostaInterpretada
import br.fiap.clickbusacessivel.domain.model.SessaoVoz

/**
 * Voz: cria a sessao (credencial efemera emitida pelo backend) e executa as ferramentas pedidas
 * pela conversa. O aparelho nunca ve a chave permanente da OpenAI.
 */
class VoiceRepository(private val api: ApiClient) {

    val json get() = api.json

    suspend fun criarSessao(): SessaoVoz =
        api.json.decodeFromString<VoiceSessionDto>(api.post("/api/voice/session", "{}", autenticado = true))
            .paraModelo()

    /**
     * Um turno da conversa no servidor: e ele que entende o pedido, executa as ferramentas de verdade
     * (busca, assentos, reserva, compra, bilhete, embarque) e devolve o que falar. Sem chave nenhuma.
     */
    suspend fun interpretar(texto: String, contexto: String?): RespostaInterpretada =
        api.json.decodeFromString<br.fiap.clickbusacessivel.data.remote.dto.InterpretarResponseDto>(
            api.post("/api/voice/interpretar", api.json.encodeToString(InterpretarRequest(texto, contexto)), autenticado = true)
        ).paraModelo()

    /** Manda o audio gravado para o servidor transcrever (Whisper gratuito). Null quando nao ha chave. */
    suspend fun ouvir(audioWav: ByteArray): String? =
        api.json.decodeFromString<TranscricaoResponseDto>(api.postBytes("/api/voice/ouvir", audioWav)).texto

    /** Como o servidor esta configurado: qual cerebro e se a transcricao gratuita esta ligada. */
    suspend fun status(): VoiceStatusDto =
        api.json.decodeFromString<VoiceStatusDto>(api.get("/api/voice/status", autenticado = true))

    suspend fun enviarSdp(url: String, credencialEfemera: String, sdp: String): String =
        api.postSdp(url, credencialEfemera, sdp)

    /**
     * Executa a ferramenta no servidor. Recusa (428 confirmacao obrigatoria, 400 validacao) NAO e
     * falha de rede: e uma resposta legitima que a conversa deve repetir para a pessoa.
     */
    suspend fun executarFerramenta(nome: String, argumentosJson: String): ResultadoFerramenta {
        val corpo = try {
            api.post("/api/voice/tool-calls", api.json.encodeToString(ToolCallRequest(nome, argumentosJson)), autenticado = true)
        } catch (erro: ApiException) {
            return lerResposta(nome, erro.corpo, erro.message)
        }
        return lerResposta(nome, corpo, "Não consegui executar essa ação.")
    }

    private fun lerResposta(nome: String, corpo: String?, padrao: String): ResultadoFerramenta {
        val resposta = corpo?.let { runCatching { api.json.decodeFromString<ToolCallResponse>(it) }.getOrNull() }
        return ResultadoFerramenta(
            nome = resposta?.name?.ifBlank { nome } ?: nome,
            ok = resposta?.ok ?: false,
            mensagemErro = resposta?.errorMessage ?: if (resposta?.ok == true) null else padrao,
            dados = resposta?.data?.toString() ?: "{}"
        )
    }

    fun lerEvento(mensagem: String) = api.lerJson(mensagem)

    /** Escapa um JSON para ser embutido como string em outro JSON (saida da ferramenta). */
    fun escapar(texto: String): String = api.json.encodeToString(kotlinx.serialization.json.JsonElement.serializer(), api.lerJson(texto))
}
