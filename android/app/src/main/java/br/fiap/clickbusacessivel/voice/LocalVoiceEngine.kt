package br.fiap.clickbusacessivel.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import java.util.Locale

/**
 * Voz do proprio aparelho, usada quando NAO ha chave configurada no servidor: reconhecimento local
 * em pt-BR e sintese de fala. Mantem a conversa funcional e deixa claro para a pessoa qual modo esta ativo.
 */
class LocalVoiceEngine(private val contexto: Context) {

    private var reconhecedor: SpeechRecognizer? = null
    private var sintetizador: TextToSpeech? = null
    private var pronto = false

    var falarAtivado: Boolean = true

    fun preparar() {
        if (sintetizador == null) {
            sintetizador = TextToSpeech(contexto) { status ->
                pronto = status == TextToSpeech.SUCCESS
                if (pronto) sintetizador?.language = Locale("pt", "BR")
            }
        }
    }

    fun disponivel(): Boolean = SpeechRecognizer.isRecognitionAvailable(contexto)

    fun ouvir(aoTexto: (String) -> Unit, aoEstado: (EstadoVoz) -> Unit, aoErro: (String) -> Unit) {
        if (!disponivel()) {
            aoErro("Este aparelho não tem reconhecimento de voz. Use o campo de texto.")
            return
        }
        reconhecedor?.destroy()
        reconhecedor = SpeechRecognizer.createSpeechRecognizer(contexto).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) { aoEstado(EstadoVoz.OUVINDO) }
                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() { aoEstado(EstadoVoz.PROCESSANDO) }
                override fun onPartialResults(parciais: Bundle?) = Unit
                override fun onEvent(eventType: Int, params: Bundle?) = Unit
                override fun onError(erro: Int) {
                    aoEstado(EstadoVoz.ERRO)
                    aoErro(
                        when (erro) {
                            SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                                "Não entendi o que foi dito. Toque no microfone e fale de novo."
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                                "Preciso da permissão do microfone para ouvir você."
                            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                                "O reconhecimento de voz precisa de internet agora."
                            else -> "Não consegui ouvir agora. Tente de novo ou use o texto."
                        }
                    )
                }
                override fun onResults(resultados: Bundle?) {
                    val texto = resultados?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    if (texto.isNullOrBlank()) {
                        aoErro("Não entendi o que foi dito. Tente de novo.")
                    } else {
                        aoTexto(texto)
                    }
                    aoEstado(EstadoVoz.DESLIGADO)
                }
            })
        }
        val intencao = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        reconhecedor?.startListening(intencao)
    }

    fun falar(texto: String) {
        if (!falarAtivado || !pronto || texto.isBlank()) return
        sintetizador?.speak(texto, TextToSpeech.QUEUE_FLUSH, null, "resposta")
    }

    fun pararFala() {
        runCatching { sintetizador?.stop() }
    }

    fun encerrar() {
        runCatching { reconhecedor?.destroy() }
        runCatching { sintetizador?.shutdown() }
        reconhecedor = null
        sintetizador = null
    }
}
