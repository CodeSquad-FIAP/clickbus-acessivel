package br.fiap.clickbusacessivel.voice

import android.content.Context
import br.fiap.clickbusacessivel.data.repository.VoiceRepository
import br.fiap.clickbusacessivel.domain.model.SessaoVoz
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.DataChannel
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.audio.JavaAudioDeviceModule
import java.nio.ByteBuffer

/**
 * Conversa em tempo real com a OpenAI Realtime API por WebRTC — o mesmo fluxo de voz do ChatGPT:
 *
 *  1. o BACKEND cria a credencial efemera (`POST /api/voice/session` -> `POST /v1/realtime/client_secrets`);
 *     a chave permanente nunca entra no aparelho;
 *  2. o app monta a conexao de audio (microfone -> WebRTC; a resposta toca pelo modulo de audio do WebRTC);
 *  3. o SDP vai para `https://api.openai.com/v1/realtime/calls` autenticado com a credencial efemera;
 *  4. eventos trafegam no canal de dados `oai-events` (transcricao, interrupcao, chamada de ferramenta);
 *  5. ferramenta pedida pelo modelo e executada pelo SERVIDOR (`/api/voice/tool-calls`).
 */
class RealtimeVoiceClient(
    private val contexto: Context,
    private val repositorio: VoiceRepository,
    private val escopo: CoroutineScope
) : MotorDeVozTempoReal {
    private var fabrica: PeerConnectionFactory? = null
    private var conexao: PeerConnection? = null
    private var canal: DataChannel? = null
    private var fonteAudio: AudioSource? = null
    private var faixaAudio: AudioTrack? = null
    private var moduloAudio: JavaAudioDeviceModule? = null

    override var ativo: Boolean = false
        private set

    override suspend fun conectar(sessao: SessaoVoz, emitir: (EventoVoz) -> Unit) = withContext(Dispatchers.Default) {
        val credencial = sessao.chaveEfemera
        if (credencial.isNullOrBlank() || sessao.urlDeChamadas.isBlank()) {
            emitir(EventoVoz.Erro("A conversa em tempo real precisa de credencial do servidor."))
            return@withContext
        }
        try {
            emitir(EventoVoz.Estado(EstadoVoz.CONECTANDO))

            PeerConnectionFactory.initialize(
                PeerConnectionFactory.InitializationOptions.builder(contexto).createInitializationOptions()
            )
            moduloAudio = JavaAudioDeviceModule.builder(contexto)
                .setUseHardwareAcousticEchoCanceler(true)
                .setUseHardwareNoiseSuppressor(true)
                .createAudioDeviceModule()
            fabrica = PeerConnectionFactory.builder()
                .setAudioDeviceModule(moduloAudio)
                .createPeerConnectionFactory()

            val fabricaLocal = fabrica ?: throw IllegalStateException("motor de voz indisponível")
            fonteAudio = fabricaLocal.createAudioSource(MediaConstraints())
            faixaAudio = fabricaLocal.createAudioTrack("audio-entrada", fonteAudio)

            conexao = fabricaLocal.createPeerConnection(configuracao(), observadorConexao(emitir))
                ?: throw IllegalStateException("não consegui criar a conexão de voz")
            conexao!!.addTrack(faixaAudio, listOf("fluxo-voz"))

            canal = conexao!!.createDataChannel("oai-events", DataChannel.Init().apply { ordered = true })
            canal!!.registerObserver(observadorCanal(emitir))

            val oferta = criarOferta()
            val observadorLocal = ObservadorSdp()
            conexao!!.setLocalDescription(observadorLocal, oferta)
            observadorLocal.aguardar()

            val respostaSdp = repositorio.enviarSdp(sessao.urlDeChamadas, credencial, oferta.description)
            val observadorRemoto = ObservadorSdp()
            conexao!!.setRemoteDescription(observadorRemoto, SessionDescription(SessionDescription.Type.ANSWER, respostaSdp))
            observadorRemoto.aguardar()

            ativo = true
            emitir(EventoVoz.Estado(EstadoVoz.OUVINDO))
        } catch (erro: Exception) {
            encerrar()
            emitir(EventoVoz.Erro(erro.message ?: "Não consegui abrir a conversa em tempo real."))
        }
    }

    private fun configuracao(): PeerConnection.RTCConfiguration =
        PeerConnection.RTCConfiguration(emptyList()).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
            bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE
        }

    private suspend fun criarOferta(): SessionDescription {
        val pronto = CompletableDeferred<SessionDescription>()
        conexao!!.createOffer(object : SdpObserver {
            override fun onCreateSuccess(descricao: SessionDescription) { pronto.complete(descricao) }
            override fun onCreateFailure(erro: String) { pronto.completeExceptionally(IllegalStateException(erro)) }
            override fun onSetSuccess() = Unit
            override fun onSetFailure(erro: String) = Unit
        }, MediaConstraints().apply { mandatory.add(MediaConstraints.KeyValuePair("offerToReceiveAudio", "true")) })
        return pronto.await()
    }

    private fun observadorConexao(emitir: (EventoVoz) -> Unit) = object : PeerConnection.Observer {
        override fun onSignalingChange(novo: PeerConnection.SignalingState?) = Unit
        override fun onIceConnectionChange(novo: PeerConnection.IceConnectionState?) {
            if (novo == PeerConnection.IceConnectionState.FAILED || novo == PeerConnection.IceConnectionState.DISCONNECTED) {
                emitir(EventoVoz.Erro("A conexão de voz caiu. Toque em falar para tentar de novo."))
            }
        }
        override fun onIceConnectionReceivingChange(recebendo: Boolean) = Unit
        override fun onIceGatheringChange(novo: PeerConnection.IceGatheringState?) = Unit
        override fun onIceCandidate(candidato: IceCandidate?) = Unit
        override fun onIceCandidatesRemoved(candidatos: Array<out IceCandidate>?) = Unit
        override fun onAddStream(fluxo: MediaStream?) = Unit
        override fun onRemoveStream(fluxo: MediaStream?) = Unit
        override fun onDataChannel(canalRecebido: DataChannel?) = Unit
        override fun onRenegotiationNeeded() = Unit
        override fun onAddTrack(receptor: RtpReceiver?, fluxos: Array<out MediaStream>?) = Unit
    }

    private fun observadorCanal(emitir: (EventoVoz) -> Unit) = object : DataChannel.Observer {
        override fun onBufferedAmountChange(anterior: Long) = Unit
        override fun onStateChange() {
            if (canal?.state() == DataChannel.State.CLOSED && ativo) {
                emitir(EventoVoz.Erro("A conversa foi encerrada pelo servidor. Toque em falar para reconectar."))
            }
        }
        override fun onMessage(buffer: DataChannel.Buffer) {
            val bytes = ByteArray(buffer.data.remaining())
            buffer.data.get(bytes)
            tratarEvento(String(bytes, Charsets.UTF_8), emitir)
        }
    }

    /** Interpreta os eventos do servidor sem acoplar o app ao formato interno de cada um. */
    private fun tratarEvento(mensagem: String, emitir: (EventoVoz) -> Unit) {
        val raiz = runCatching { repositorio.lerEvento(mensagem).jsonObject }.getOrNull() ?: return
        when (raiz["type"]?.jsonPrimitive?.content) {
            "response.output_audio_transcript.done" ->
                raiz["transcript"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
                    ?.let { emitir(EventoVoz.Transcricao(it, doUsuario = false)) }
            "conversation.item.input_audio_transcription.completed" ->
                raiz["transcript"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
                    ?.let { emitir(EventoVoz.Transcricao(it, doUsuario = true)) }
            "response.created" -> emitir(EventoVoz.Estado(EstadoVoz.PROCESSANDO))
            "output_audio_buffer.started" -> emitir(EventoVoz.Estado(EstadoVoz.FALANDO))
            "output_audio_buffer.stopped" -> emitir(EventoVoz.Estado(EstadoVoz.OUVINDO))
            "input_audio_buffer.speech_started" -> emitir(EventoVoz.Estado(EstadoVoz.OUVINDO))
            "error" -> emitir(
                EventoVoz.Erro(raiz["error"]?.jsonObject?.get("message")?.jsonPrimitive?.content ?: "Erro na conversa por voz.")
            )
            "response.done" -> raiz["response"]?.jsonObject?.get("output")?.jsonArray?.forEach { item ->
                val objeto = item.jsonObject
                if (objeto["type"]?.jsonPrimitive?.content == "function_call") {
                    val nome = objeto["name"]?.jsonPrimitive?.content
                    val argumentos = objeto["arguments"]?.jsonPrimitive?.content ?: "{}"
                    val idChamada = objeto["call_id"]?.jsonPrimitive?.content
                    if (nome != null && idChamada != null) executarFerramenta(nome, argumentos, idChamada, emitir)
                }
            }
        }
    }

    /** O modelo NAO executa regra de negocio: ele pede a ferramenta; o backend valida e executa. */
    private fun executarFerramenta(nome: String, argumentosJson: String, idChamada: String, emitir: (EventoVoz) -> Unit) {
        escopo.launch {
            val resultado = repositorio.executarFerramenta(nome, argumentosJson)
            emitir(EventoVoz.Ferramenta(resultado.nome, resultado.ok, resultado.mensagemErro))
            val saida = repositorio.escapar(resultado.dados)
            enviar("{\"type\":\"conversation.item.create\",\"item\":{\"type\":\"function_call_output\",\"call_id\":\"$idChamada\",\"output\":$saida}}")
            enviar("{\"type\":\"response.create\"}")
        }
    }

    private fun enviar(payload: String) {
        val bytes = payload.toByteArray(Charsets.UTF_8)
        canal?.send(DataChannel.Buffer(ByteBuffer.wrap(bytes), false))
    }

    override fun encerrar() {
        ativo = false
        runCatching { canal?.close() }
        runCatching { conexao?.close() }
        runCatching { faixaAudio?.dispose() }
        runCatching { fonteAudio?.dispose() }
        runCatching { moduloAudio?.release() }
        runCatching { fabrica?.dispose() }
        canal = null; conexao = null; faixaAudio = null; fonteAudio = null; moduloAudio = null; fabrica = null
    }

    private class ObservadorSdp : SdpObserver {
        private val conclusao = CompletableDeferred<Unit>()
        override fun onCreateSuccess(descricao: SessionDescription) = Unit
        override fun onCreateFailure(erro: String) { conclusao.complete(Unit) }
        override fun onSetSuccess() { conclusao.complete(Unit) }
        override fun onSetFailure(erro: String) { conclusao.complete(Unit) }
        suspend fun aguardar() { conclusao.await() }
    }
}
