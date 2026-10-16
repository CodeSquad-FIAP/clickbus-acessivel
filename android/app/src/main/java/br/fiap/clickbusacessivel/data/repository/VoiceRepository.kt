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
import br.fiap.clickbusacessivel.local.CerebroDeModelo
import br.fiap.clickbusacessivel.local.ContextoLocal
import br.fiap.clickbusacessivel.local.PoliticaDeConfirmacao
import br.fiap.clickbusacessivel.local.InterpretadorLocal
import br.fiap.clickbusacessivel.local.MotorLocal
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/**
 * Voz da conversa. [VoiceRemoto] cria a sessao no servidor (Gemini Live / OpenAI Realtime) e manda os
 * turnos para la; [VoiceLocal] entende a fala por regras e EXECUTA no proprio aparelho, sem rede.
 */
interface VoiceRepository {
    val json: Json
    suspend fun criarSessao(): SessaoVoz
    suspend fun interpretar(texto: String, contexto: String?): RespostaInterpretada
    suspend fun ouvir(audioWav: ByteArray): String?
    suspend fun status(): VoiceStatusDto
    suspend fun enviarSdp(url: String, credencialEfemera: String, sdp: String): String
    suspend fun executarFerramenta(nome: String, argumentosJson: String): ResultadoFerramenta
    fun lerEvento(mensagem: String): JsonElement
    fun escapar(texto: String): String
}

/**
 * Modo online: a chave permanente nunca vai para o aparelho, so a credencial efemera emitida pelo backend.
 */
class VoiceRemoto(private val api: ApiClient) : VoiceRepository {

    override val json get() = api.json

    override suspend fun criarSessao(): SessaoVoz =
        api.json.decodeFromString<VoiceSessionDto>(api.post("/api/voice/session", "{}", autenticado = true)).paraModelo()

    override suspend fun interpretar(texto: String, contexto: String?): RespostaInterpretada =
        api.json.decodeFromString<InterpretarResponseDto>(
            api.post("/api/voice/interpretar", api.json.encodeToString(InterpretarRequest(texto, contexto)), autenticado = true)
        ).paraModelo()

    override suspend fun ouvir(audioWav: ByteArray): String? =
        api.json.decodeFromString<TranscricaoResponseDto>(api.postBytes("/api/voice/ouvir", audioWav)).texto

    override suspend fun status(): VoiceStatusDto =
        api.json.decodeFromString<VoiceStatusDto>(api.get("/api/voice/status", autenticado = true))

    override suspend fun enviarSdp(url: String, credencialEfemera: String, sdp: String): String =
        api.postSdp(url, credencialEfemera, sdp)

    override suspend fun executarFerramenta(nome: String, argumentosJson: String): ResultadoFerramenta {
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

    override fun lerEvento(mensagem: String): JsonElement = api.lerJson(mensagem)

    override fun escapar(texto: String): String =
        api.json.encodeToString(JsonElement.serializer(), api.lerJson(texto))
}

/**
 * Modo local: a conversa inteira acontece no aparelho. Cada turno executa de verdade sobre o catalogo
 * interno (busca, assento, compra, bilhete, embarque, remarcacao, cancelamento) — sem servidor,
 * sem chave e sem internet. A fala e a escuta usam os recursos de voz do proprio Android.
 */
class VoiceLocal(
    private val motor: MotorLocal,
    private val cerebro: CerebroDeModelo? = null,
    private val modeloAtivo: () -> Boolean = { false },
    private val transcritor: br.fiap.clickbusacessivel.local.TranscritorDeVoz? = null
) : VoiceRepository {

    private val interpretador = InterpretadorLocal(motor)

    override val json: Json = Json { ignoreUnknownKeys = true; explicitNulls = false; isLenient = true; encodeDefaults = true }

    override suspend fun criarSessao(): SessaoVoz = SessaoVoz(
        modo = "local",
        simulada = false,
        chaveEfemera = null,
        modelo = "regras locais (no aparelho)",
        voz = "voz do aparelho",
        instrucoes = "Fale normalmente: buscar viagens, escolher assento, comprar, ver bilhete, embarcar, remarcar ou cancelar.",
        urlDeChamadas = "",
        ferramentas = listOf("search_trips", "trip_details", "create_booking", "confirm_booking", "my_bookings", "get_ticket", "boarding_info", "cancel_booking", "change_booking"),
        aviso = ""
    )

    /**
     * Um turno da conversa. Com a chave do modelo configurada, a fala livre e reescrita na forma que o
     * motor entende (o modelo nao executa nada); sem chave, sem rede ou resposta estranha, as regras
     * locais respondem a fala original. A compra nunca se conclui por causa do modelo: a frase exata de
     * confirmacao tem que ter saido da boca da pessoa.
     */
    override suspend fun interpretar(texto: String, contexto: String?): RespostaInterpretada {
        val ctx = ContextoLocal.ler(contexto)
        val canonico = if (modeloAtivo()) cerebro?.let { runCatching { it.reformular(texto, ctx) }.getOrNull() } else null
        val podeUsar = canonico != null &&
            (!canonico.contains("sim, confirmo") || PoliticaDeConfirmacao.eConfirmacaoExplicita(texto))
        if (podeUsar) {
            val pelaReformulacao = interpretador.interpretar(canonico!!, ctx)
            if (pelaReformulacao.ok || pelaReformulacao.acao != "nenhuma") return pelaReformulacao
        }
        return interpretador.interpretar(texto, ctx)
    }

    /**
     * Escuta: com a chave configurada, manda o audio gravado para o Whisper gratuito (muito mais preciso
     * que o reconhecedor do Android, que trocava "assento 22" por "122"). Sem chave, o app usa o
     * reconhecedor do proprio aparelho.
     */
    override suspend fun ouvir(audioWav: ByteArray): String? =
        if (modeloAtivo()) transcritor?.transcrever(audioWav) else null

    override suspend fun status(): VoiceStatusDto = VoiceStatusDto(
        mode = "local",
        simulated = false,
        cerebro = if (modeloAtivo()) "modelo gratuito no aparelho" else "regras locais (no aparelho)",
        // com a chave ligada, a escuta tambem e gratuita e precisa (Whisper)
        transcricao = modeloAtivo()
    )

    /** Só para a tela de Perfil: mostra como o modelo reescreveria a frase, sem executar nada. */
    suspend fun reformularParaTeste(fala: String, contexto: String?): String? =
        cerebro?.reformular(fala, ContextoLocal.ler(contexto))

    override suspend fun enviarSdp(url: String, credencialEfemera: String, sdp: String): String =
        throw ApiException("Modo local: a conversa não usa chamadas em tempo real.", "regra_local", 400)

    override suspend fun executarFerramenta(nome: String, argumentosJson: String): ResultadoFerramenta =
        ResultadoFerramenta(nome, false, "Modo local: as ações são executadas no aparelho durante a conversa.", "{}")

    override fun lerEvento(mensagem: String): JsonElement = json.parseToJsonElement(mensagem)

    override fun escapar(texto: String): String = json.encodeToString(JsonElement.serializer(), json.parseToJsonElement(texto))
}
