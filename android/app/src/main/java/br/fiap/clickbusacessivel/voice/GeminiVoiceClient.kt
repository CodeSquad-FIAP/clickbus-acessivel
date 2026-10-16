package br.fiap.clickbusacessivel.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.util.Base64
import br.fiap.clickbusacessivel.data.repository.VoiceRepository
import br.fiap.clickbusacessivel.domain.model.SessaoVoz
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * Conversa por voz em tempo real GRATUITA: Gemini Live API (plano gratuito do Google AI Studio).
 *
 * Fluxo (documentacao oficial, ai.google.dev/gemini-api/docs/live-api):
 *   1. o backend cria um token efemero e devolve a URL do WebSocket;
 *   2. o aparelho conecta e envia o setup (modelo, modalidades, instrucoes e ferramentas);
 *   3. audio do microfone vai como PCM16 16 kHz em `realtimeInput`; a resposta volta como PCM16 24 kHz;
 *   4. quando o modelo pede uma ferramenta, o aparelho consulta o BACKEND (`/api/voice/tool-calls`),
 *      que valida e executa de verdade; o resultado volta em `toolResponse`.
 * A chave permanente do Google nunca chega ao aparelho.
 */
class GeminiVoiceClient(
    private val contexto: Context,
    private val repositorio: VoiceRepository,
    private val escopo: CoroutineScope
) : MotorDeVozTempoReal {

    companion object {
        private const val TAXA_ENTRADA = 16_000
        private const val TAXA_SAIDA = 24_000
        private const val BLOCO_ENTRADA = 3_200 // 100 ms de PCM16 mono a 16 kHz
        private val CHAVES_DE_ESQUEMA = setOf("type", "format", "description", "nullable", "enum", "items", "properties", "required")
    }

    private val cliente = HttpClient(OkHttp) { install(WebSockets) }
    private var trabalho: Job? = null
    private var gravador: AudioRecord? = null
    private var altoFalante: AudioTrack? = null
    private var setupConfirmado = false
    private val saidaAcumulada = StringBuilder()

    override var ativo: Boolean = false
        private set

    override suspend fun conectar(sessao: SessaoVoz, emitir: (EventoVoz) -> Unit) {
        if (ativo) return
        if (sessao.chaveEfemera.isNullOrBlank() || sessao.urlDeChamadas.isBlank()) {
            emitir(EventoVoz.Erro("A conversa por voz não recebeu credencial. Saia e entre novamente."))
            emitir(EventoVoz.Estado(EstadoVoz.ERRO))
            return
        }
        trabalho = escopo.launch {
            emitir(EventoVoz.Estado(EstadoVoz.CONECTANDO))
            try {
                abrirSessao(sessao, emitir, comOpcionais = true)
            } catch (falha: Throwable) {
                if (setupConfirmado) {
                    emitir(EventoVoz.Erro(mensagemAmigavel(falha)))
                    emitir(EventoVoz.Estado(EstadoVoz.ERRO))
                } else {
                    // Segunda tentativa sem os campos opcionais (transcricao e voz): aumenta a
                    // compatibilidade entre versoes do Live API sem exigir nada da pessoa.
                    runCatching { abrirSessao(sessao, emitir, comOpcionais = false) }
                        .onFailure { emitir(EventoVoz.Erro(mensagemAmigavel(it))); emitir(EventoVoz.Estado(EstadoVoz.ERRO)) }
                }
            } finally {
                soltarAudio()
                emitir(EventoVoz.Estado(EstadoVoz.DESLIGADO))
            }
        }
    }

    private suspend fun abrirSessao(sessao: SessaoVoz, emitir: (EventoVoz) -> Unit, comOpcionais: Boolean) {
        setupConfirmado = false
        cliente.webSocket(urlString = sessao.urlDeChamadas) {
            ativo = true
            val fila = Channel<String>(Channel.UNLIMITED)
            try {
                send(Frame.Text(montarSetup(sessao, comOpcionais)))
                val escritor = launch { for (mensagem in fila) send(Frame.Text(mensagem)) }
                val microfone = launch(Dispatchers.IO) { capturarMicrofone(fila, emitir) }
                for (quadro in incoming) {
                    if (quadro is Frame.Text) tratarTexto(quadro.readText(), sessao, emitir, fila)
                }
                escritor.cancel()
                microfone.cancel()
            } finally {
                fila.close()
            }
        }
        if (!setupConfirmado && trabalho?.isActive == true)
            throw IllegalStateException("o servidor de voz encerrou a conexão antes de responder")
    }

    override fun encerrar() {
        trabalho?.cancel()
        trabalho = null
        soltarAudio()
    }

    // ---------------------------------------------------------------- mensagens
    private suspend fun tratarTexto(texto: String, sessao: SessaoVoz, emitir: (EventoVoz) -> Unit, fila: Channel<String>) {
        val raiz = runCatching { repositorio.json.parseToJsonElement(texto).jsonObject }.getOrNull() ?: return

        if (raiz.containsKey("setupComplete")) {
            setupConfirmado = true
            emitir(EventoVoz.Estado(EstadoVoz.OUVINDO))
            return
        }
        raiz["goAway"]?.let { emitir(EventoVoz.Erro("A conversa vai ser encerrada pelo serviço de voz. Toque no microfone para reconectar.")) }

        raiz["toolCall"]?.jsonObject?.get("functionCalls")?.jsonArray?.forEach { elemento ->
            val chamada = elemento.jsonObject
            val nome = chamada["name"]?.jsonPrimitive?.contentOrNull ?: return@forEach
            val id = chamada["id"]?.jsonPrimitive?.contentOrNull ?: nome
            val argumentos = (chamada["args"] as? JsonObject)?.toString() ?: "{}"
            val resultado = repositorio.executarFerramenta(nome, argumentos)
            emitir(EventoVoz.Ferramenta(nome, resultado.ok, resultado.mensagemErro))
            val resposta = buildJsonObject {
                put("ok", resultado.ok)
                if (resultado.ok) put("dados", repositorio.lerEvento(resultado.dados))
                else put("erro", resultado.mensagemErro ?: "Não foi possível concluir essa ação.")
            }
            fila.trySend(
                buildJsonObject {
                    putJsonObject("toolResponse") {
                        putJsonArray("functionResponses") {
                            addJsonObject {
                                put("id", id)
                                put("name", nome)
                                put("response", resposta)
                            }
                        }
                    }
                }.toString()
            )
        }

        raiz["serverContent"]?.jsonObject?.let { conteudo ->
            if (conteudo["interrupted"]?.jsonPrimitive?.booleanOrNull == true) {
                limparAudio()
                saidaAcumulada.clear()
            }
            conteudo["inputTranscription"]?.jsonObject?.get("text")?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.isNotBlank() }?.let { emitir(EventoVoz.Transcricao(it.trim(), true)) }

            conteudo["outputTranscription"]?.jsonObject?.get("text")?.jsonPrimitive?.contentOrNull
                ?.let { saidaAcumulada.append(it) }

            var tocouSom = false
            conteudo["modelTurn"]?.jsonObject?.get("parts")?.jsonArray?.forEach { parte ->
                val dados = parte.jsonObject["inlineData"]?.jsonObject?.get("data")?.jsonPrimitive?.contentOrNull
                if (!dados.isNullOrBlank()) {
                    tocarAudio(Base64.decode(dados, Base64.DEFAULT))
                    tocouSom = true
                }
                parte.jsonObject["text"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?.let { saidaAcumulada.append(it) }
            }
            if (tocouSom) emitir(EventoVoz.Estado(EstadoVoz.FALANDO))

            if (conteudo["turnComplete"]?.jsonPrimitive?.booleanOrNull == true) {
                saidaAcumulada.toString().trim().takeIf { it.isNotBlank() }
                    ?.let { emitir(EventoVoz.Transcricao(it, false)) }
                saidaAcumulada.clear()
                limparAudio()
                emitir(EventoVoz.Estado(EstadoVoz.OUVINDO))
            }
        }
    }

    private fun montarSetup(sessao: SessaoVoz, comOpcionais: Boolean): String = buildJsonObject {
        putJsonObject("setup") {
            val modelo = sessao.modelo.ifBlank { "gemini-3.8-live" }
            put("model", if (modelo.startsWith("models/")) modelo else "models/$modelo")
            putJsonArray("responseModalities") { add("AUDIO") }
            putJsonObject("systemInstruction") { putJsonArray("parts") { addJsonObject { put("text", sessao.instrucoes) } } }

            val declaracoes = sessao.esquemas.map { esquema ->
                buildJsonObject {
                    put("name", esquema.nome)
                    if (esquema.descricao.isNotBlank()) put("description", esquema.descricao)
                    runCatching { repositorio.lerEvento(esquema.parametrosJson) }.getOrNull()?.let { parametros ->
                        put("parameters", limparEsquema(parametros))
                    }
                }
            }
            if (declaracoes.isNotEmpty()) {
                putJsonArray("tools") { addJsonObject { put("functionDeclarations", JsonArray(declaracoes)) } }
            }
            if (comOpcionais) {
                putJsonObject("inputAudioTranscription") {}
                putJsonObject("outputAudioTranscription") {}
                if (sessao.voz.isNotBlank()) {
                    putJsonObject("speechConfig") {
                        putJsonObject("voiceConfig") { putJsonObject("prebuiltVoiceConfig") { put("voiceName", sessao.voz) } }
                    }
                }
            }
        }
    }.toString()

    /** O Gemini recusa palavras-chave de JSON Schema que ele nao conhece (ex.: minimum/maximum). */
    private fun limparEsquema(elemento: kotlinx.serialization.json.JsonElement): kotlinx.serialization.json.JsonElement =
        when (elemento) {
            is JsonObject -> buildJsonObject {
                elemento.forEach { (chave, valor) ->
                    when (chave) {
                        "properties" -> putJsonObject("properties") { valor.jsonObject.forEach { (k, v) -> put(k, limparEsquema(v)) } }
                        "items" -> put("items", limparEsquema(valor))
                        else -> if (chave in CHAVES_DE_ESQUEMA) put(chave, valor)
                    }
                }
            }
            else -> elemento
        }

    // ---------------------------------------------------------------- audio
    private suspend fun capturarMicrofone(fila: Channel<String>, emitir: (EventoVoz) -> Unit) {
        val local = runCatching {
            val minimo = AudioRecord.getMinBufferSize(TAXA_ENTRADA, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            AudioRecord.Builder()
                .setAudioSource(MediaRecorder.AudioSource.VOICE_RECOGNITION)
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(TAXA_ENTRADA)
                        .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                        .build()
                )
                .setBufferSizeInBytes(maxOf(minimo, BLOCO_ENTRADA * 4))
                .build()
        }.getOrNull()
        if (local == null) {
            emitir(EventoVoz.Erro("Não consegui abrir o microfone neste aparelho."))
            return
        }
        if (runCatching { local.startRecording() }.isFailure) {
            runCatching { local.release() }
            emitir(EventoVoz.Erro("Não consegui abrir o microfone. Confira a permissão deste app."))
            return
        }
        gravador = local
        try {
            val bloco = ByteArray(BLOCO_ENTRADA)
            while (currentCoroutineContext().isActive) {
                val lidos = local.read(bloco, 0, bloco.size)
                if (lidos > 0) fila.trySend(quadroDeAudio(bloco.copyOf(lidos)))
            }
        } finally {
            runCatching { local.stop() }
            runCatching { local.release() }
            gravador = null
        }
    }

    private fun quadroDeAudio(pcm: ByteArray): String = buildJsonObject {
        putJsonObject("realtimeInput") {
            putJsonObject("audio") {
                put("data", Base64.encodeToString(pcm, Base64.NO_WRAP))
                put("mimeType", "audio/pcm;rate=$TAXA_ENTRADA")
            }
        }
    }.toString()

    private fun tocarAudio(pcm: ByteArray) {
        val trilha = altoFalante ?: runCatching { abrirAltoFalante() }.getOrNull()?.also { altoFalante = it } ?: return
        runCatching { trilha.write(pcm, 0, pcm.size) }
    }

    private fun abrirAltoFalante(): AudioTrack {
        val minimo = AudioTrack.getMinBufferSize(TAXA_SAIDA, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val trilha = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(TAXA_SAIDA)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(maxOf(minimo, TAXA_SAIDA))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        trilha.play()
        return trilha
    }

    private fun limparAudio() = runCatching {
        altoFalante?.pause()
        altoFalante?.flush()
        altoFalante?.play()
    }

    private fun soltarAudio() {
        ativo = false
        runCatching { altoFalante?.stop() }
        runCatching { altoFalante?.release() }
        altoFalante = null
        runCatching { gravador?.stop() }
        runCatching { gravador?.release() }
        gravador = null
    }

    private fun mensagemAmigavel(falha: Throwable): String {
        val causa = falha.message?.take(120)?.trim()
        return if (causa.isNullOrBlank()) "Não consegui manter a conversa por voz. Confira sua internet e tente de novo."
        else "Não consegui manter a conversa por voz ($causa). Confira sua internet e tente de novo."
    }
}
