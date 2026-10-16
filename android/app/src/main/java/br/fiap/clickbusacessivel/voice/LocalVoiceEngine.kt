package br.fiap.clickbusacessivel.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

/**
 * Voz do proprio aparelho (reconhecimento e sintese locais), usada quando NAO ha chave configurada:
 * e o modo gratuito, sem chave e sem servico externo pago.
 *
 * IMPORTANTE: SpeechRecognizer e TextToSpeech exigem a thread principal do Android. Todas as
 * chamadas publicas passam por [noMain], entao quem chama nao precisa saber disso.
 */
class LocalVoiceEngine(private val contexto: Context) {

    private val principal = Handler(Looper.getMainLooper())
    private var reconhecedor: SpeechRecognizer? = null
    private var sintetizador: TextToSpeech? = null
    private var pronto = false
    private var ouvindo = false

    /** Chamado quando a fala termina de verdade (o loop da conversa continua so depois disso). */
    private var aoTerminarDeFalar: (() -> Unit)? = null

    var falarAtivado: Boolean = true

    private fun noMain(bloco: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) bloco() else principal.post(bloco)
    }

    fun preparar() = noMain {
        if (sintetizador == null) {
            sintetizador = TextToSpeech(contexto) { status ->
                pronto = status == TextToSpeech.SUCCESS
                if (pronto) {
                    runCatching { sintetizador?.language = Locale("pt", "BR") }
                    sintetizador?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) = Unit
                        override fun onDone(utteranceId: String?) { concluirFala() }
                        @Deprecated("Assinatura antiga exigida pela API")
                        override fun onError(utteranceId: String?) { concluirFala() }
                        override fun onError(utteranceId: String?, errorCode: Int) { concluirFala() }
                    })
                }
            }
        }
    }

    fun disponivel(): Boolean = runCatching { SpeechRecognizer.isRecognitionAvailable(contexto) }.getOrDefault(false)

    fun ouvir(aoTexto: (String) -> Unit, aoEstado: (EstadoVoz) -> Unit, aoErro: (String) -> Unit) = noMain {
        if (!disponivel()) {
            aoErro("Este aparelho não tem reconhecimento de voz disponível. Use o campo de texto.")
            return@noMain
        }
        // Recria o reconhecedor: reutilizar instancia antiga e a causa mais comum de falha silenciosa.
        runCatching { reconhecedor?.destroy() }
        reconhecedor = null

        val criado = runCatching { SpeechRecognizer.createSpeechRecognizer(contexto) }.getOrNull()
        if (criado == null) {
            aoErro("Não consegui iniciar o microfone neste aparelho. Use o campo de texto.")
            return@noMain
        }

        criado.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { aoEstado(EstadoVoz.OUVINDO) }
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() { aoEstado(EstadoVoz.PROCESSANDO) }
            override fun onPartialResults(parciais: Bundle?) = Unit
            override fun onEvent(eventType: Int, params: Bundle?) = Unit

            override fun onError(erro: Int) {
                ouvindo = false
                aoEstado(EstadoVoz.ERRO)
                aoErro(mensagemDoErro(erro))
            }

            override fun onResults(resultados: Bundle?) {
                ouvindo = false
                val texto = resultados?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull { it.isNotBlank() }
                if (texto.isNullOrBlank()) {
                    aoEstado(EstadoVoz.ERRO)
                    aoErro("Não entendi o que foi dito. Toque no microfone e fale de novo.")
                } else {
                    aoTexto(texto)
                    aoEstado(EstadoVoz.DESLIGADO)
                }
            }
        })
        reconhecedor = criado

        val intencao = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            // Turnos mais rapidos: menos silencio exigido antes de considerar que a pessoa terminou.
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 900L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 600L)
        }
        val inicio = runCatching { criado.startListening(intencao) }
        if (inicio.isFailure) {
            ouvindo = false
            aoEstado(EstadoVoz.ERRO)
            aoErro("Não consegui abrir o microfone. Verifique a permissão e tente de novo.")
            return@noMain
        }
        ouvindo = true
        aoEstado(EstadoVoz.OUVINDO)
    }

    private fun mensagemDoErro(erro: Int): String = when (erro) {
        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
            "Não entendi o que foi dito. Toque no microfone e fale de novo."
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
            "Preciso da permissão do microfone para ouvir você."
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
            "O reconhecimento de voz precisa de internet agora. Tente de novo ou use o texto."
        SpeechRecognizer.ERROR_AUDIO, SpeechRecognizer.ERROR_CLIENT ->
            "Tive um problema com o microfone. Toque para tentar de novo."
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY ->
            "O reconhecimento está ocupado. Espere um instante e toque de novo."
        else -> "Não consegui ouvir agora. Tente de novo ou use o texto."
    }

    /**
     * Fala a resposta e avisa quando terminar (mesmo quando a fala esta desligada ou o sintetizador
     * nao esta pronto), para a conversa continua voltar a ouvir sem depender de toque.
     */
    fun falar(texto: String, aoTerminar: (() -> Unit)? = null) = noMain {
        if (!falarAtivado || !pronto || texto.isBlank()) {
            principal.post { aoTerminar?.invoke() }
            return@noMain
        }
        aoTerminarDeFalar = aoTerminar
        val pedido = runCatching { sintetizador?.speak(texto, TextToSpeech.QUEUE_FLUSH, null, "resposta") }
        if (pedido?.isFailure == true) principal.post { concluirFala() }
    }

    private fun concluirFala() {
        val aviso = aoTerminarDeFalar
        aoTerminarDeFalar = null
        aviso?.invoke()
    }

    fun pararFala() = noMain { runCatching { sintetizador?.stop() } }

    /** Interrompe a escuta em andamento (usado quando a conversa e encerrada). */
    fun cancelarEscuta() = noMain {
        ouvindo = false
        runCatching { reconhecedor?.cancel() }
    }

    fun encerrar() = noMain {
        runCatching { reconhecedor?.destroy() }
        runCatching { sintetizador?.shutdown() }
        reconhecedor = null
        sintetizador = null
        pronto = false
        ouvindo = false
    }
}
