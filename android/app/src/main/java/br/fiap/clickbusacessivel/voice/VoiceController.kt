package br.fiap.clickbusacessivel.voice

import br.fiap.clickbusacessivel.domain.model.SessaoVoz
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Controla a conversa por voz e decide o modo em tempo de execucao:
 *  - TEMPO_REAL quando o servidor devolve credencial efemera (Gemini/OpenAI);
 *  - LOCAL (sem chave) quando a voz e do aparelho, com duas formas de ouvir:
 *      . COM transcricao no servidor (Whisper gratuito): grava um turno, para sozinho no silencio,
 *        manda o audio e recebe o texto. E o caminho mais parecido com conversa de verdade;
 *      . SEM transcricao: usa o reconhecedor do proprio aparelho.
 *
 * Nos dois casos a conversa e CONTINUA: fala, ouve a resposta e o microfone volta sozinho.
 */
class VoiceController(private val escopo: CoroutineScope) {
    private var motor: MotorDeVozTempoReal? = null
    private var local: LocalVoiceEngine? = null
    private var gravador: GravadorDeVoz? = null
    private var transcricaoNoServidor = false

    private var conversaContinua = false
    private var falhasSeguidas = 0
    private val maxFalhasSeguidas = 3
    private var turno: Job? = null

    /** Converte o audio gravado em texto (dado pela camada de dados, que fala com o servidor). */
    var aoTranscrever: (suspend (ByteArray) -> String?)? = null

    private val _estado = MutableStateFlow(EstadoVoz.DESLIGADO)
    val estado: StateFlow<EstadoVoz> = _estado.asStateFlow()

    private val _transcricao = MutableStateFlow<List<Fala>>(emptyList())
    val transcricao: StateFlow<List<Fala>> = _transcricao.asStateFlow()

    private val _erro = MutableStateFlow<String?>(null)
    val erro: StateFlow<String?> = _erro.asStateFlow()

    private val _modo = MutableStateFlow<ModoVoz?>(null)
    val modo: StateFlow<ModoVoz?> = _modo.asStateFlow()

    private var sessao: SessaoVoz? = null

    fun configurar(
        sessao: SessaoVoz,
        motorTempoReal: MotorDeVozTempoReal?,
        localEngine: LocalVoiceEngine?,
        gravadorVoz: GravadorDeVoz? = null,
        comTranscricaoNoServidor: Boolean = false
    ) {
        this.sessao = sessao
        motor = motorTempoReal
        local = localEngine
        gravador = gravadorVoz
        transcricaoNoServidor = comTranscricaoNoServidor
        local?.let {
            it.preparar()
            it.falarAtivado = true
        }
        _modo.value = if (!sessao.chaveEfemera.isNullOrBlank() && !sessao.simulada) ModoVoz.TEMPO_REAL else ModoVoz.LOCAL
    }

    fun alternarEscuta() {
        when (_modo.value) {
            ModoVoz.TEMPO_REAL -> escopo.launch {
                val motorAtual = motor
                if (motorAtual?.ativo == true) {
                    motorAtual.encerrar()
                    _estado.value = EstadoVoz.DESLIGADO
                } else {
                    _erro.value = null
                    motorAtual?.conectar(sessao ?: return@launch, ::tratarEvento)
                }
            }
            ModoVoz.LOCAL -> if (conversaContinua) encerrarConversaLocal() else iniciarConversaLocal()
            else -> _erro.value = "A voz ainda não está pronta. Tente novamente em instantes."
        }
    }

    private fun iniciarConversaLocal() {
        conversaContinua = true
        falhasSeguidas = 0
        _erro.value = null
        ouvirAgora()
    }

    private fun ouvirAgora() {
        if (!conversaContinua) return
        if (transcricaoNoServidor && gravador != null && aoTranscrever != null) escutarComServidor() else escutarComAparelho()
    }

    /** Grava o turno no aparelho, transcreve no servidor e entrega o texto (caminho preferido). */
    private fun escutarComServidor() {
        _erro.value = null
        _estado.value = EstadoVoz.OUVINDO
        turno = escopo.launch {
            val wav = runCatching { gravador?.gravarTurno { _estado.value = EstadoVoz.OUVINDO } }.getOrNull()
            if (wav == null) {
                falhou("Não ouvi nada. Pode falar de novo.")
                return@launch
            }
            _estado.value = EstadoVoz.PROCESSANDO
            val texto = runCatching { aoTranscrever?.invoke(wav) }.getOrNull()
            if (texto.isNullOrBlank()) {
                falhou("Não entendi o que foi dito.")
                return@launch
            }
            falhasSeguidas = 0
            registrar(texto, doUsuario = true)
            aoTextoRecebido?.invoke(texto)
        }
    }

    /** Usa o reconhecedor do proprio aparelho (sem chave de transcricao). */
    private fun escutarComAparelho() {
        local?.ouvir(
            aoTexto = { texto ->
                falhasSeguidas = 0
                registrar(texto, doUsuario = true)
                aoTextoRecebido?.invoke(texto)
            },
            aoEstado = { estado -> _estado.value = estado },
            aoErro = { mensagem -> falhou(mensagem) }
        )
    }

    /** Não entendi não encerra a conversa: espera um instante e ouve de novo (até 3 vezes). */
    private fun falhou(mensagem: String) {
        if (!conversaContinua) return
        falhasSeguidas++
        _erro.value = mensagem
        if (falhasSeguidas < maxFalhasSeguidas) {
            _estado.value = EstadoVoz.OUVINDO
            escopo.launch {
                delay(900)
                if (conversaContinua) {
                    _erro.value = null
                    ouvirAgora()
                }
            }
        } else {
            conversaContinua = false
            _erro.value = "$mensagem Você também pode tocar em um atalho aqui embaixo."
            _estado.value = EstadoVoz.ERRO
        }
    }

    private fun encerrarConversaLocal() {
        conversaContinua = false
        turno?.cancel()
        gravador?.cancelar()
        local?.cancelarEscuta()
        local?.pararFala()
        _estado.value = EstadoVoz.DESLIGADO
    }

    /** Callback usado pela interface para tratar o texto ouvido (mesmo caminho dos atalhos). */
    var aoTextoRecebido: ((String) -> Unit)? = null

    private fun tratarEvento(evento: EventoVoz) {
        when (evento) {
            is EventoVoz.Estado -> _estado.value = evento.estado
            is EventoVoz.Transcricao -> registrar(evento.texto, evento.doUsuario)
            is EventoVoz.Erro -> { _erro.value = evento.mensagem; _estado.value = EstadoVoz.ERRO }
            is EventoVoz.Modo -> _modo.value = evento.modo
            is EventoVoz.Ferramenta -> Unit
        }
    }

    fun registrar(texto: String, doUsuario: Boolean) {
        _transcricao.value = _transcricao.value + Fala(texto, doUsuario)
    }

    fun limparTranscricao() { _transcricao.value = emptyList() }
    fun limparErro() { _erro.value = null }

    /** Mostra na tela um problema vindo da conversa (ex.: serviço fora do ar). */
    fun relatarErro(mensagem: String) {
        _erro.value = mensagem
        if (conversaContinua) { conversaContinua = false }
        _estado.value = EstadoVoz.ERRO
    }

    /** Fala a resposta e, quando a fala termina de verdade, volta a ouvir (conversa continua). */
    fun falarResposta(texto: String) {
        _estado.value = EstadoVoz.FALANDO
        val motorLocal = local
        if (motorLocal == null) {
            escopo.launch {
                delay((texto.split(" ").size * 240L).coerceAtLeast(1200L))
                if (_estado.value == EstadoVoz.FALANDO) _estado.value = EstadoVoz.DESLIGADO
            }
            return
        }
        motorLocal.falar(texto) {
            if (conversaContinua) {
                _estado.value = EstadoVoz.OUVINDO
                ouvirAgora()
            } else if (_estado.value == EstadoVoz.FALANDO) {
                _estado.value = EstadoVoz.DESLIGADO
            }
        }
    }

    fun parar() {
        conversaContinua = false
        turno?.cancel()
        gravador?.cancelar()
        motor?.encerrar()
        local?.cancelarEscuta()
        local?.pararFala()
        _estado.value = EstadoVoz.DESLIGADO
    }

    fun encerrar() {
        conversaContinua = false
        turno?.cancel()
        gravador?.cancelar()
        motor?.encerrar()
        local?.cancelarEscuta()
        local?.encerrar()
    }

    data class Fala(val texto: String, val doUsuario: Boolean)
}
