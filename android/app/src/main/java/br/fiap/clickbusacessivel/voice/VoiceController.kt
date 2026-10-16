package br.fiap.clickbusacessivel.voice

import br.fiap.clickbusacessivel.domain.model.SessaoVoz
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Controla a conversa por voz e decide o modo em tempo de execucao:
 *  - TEMPO_REAL quando o servidor devolve credencial efemera (OpenAI Realtime via WebRTC);
 *  - LOCAL quando nao ha chave configurada (voz do aparelho), para a demonstracao seguir funcional.
 * A interface observa `estado`, `transcricao` e `modo` como estado unico (fonte da verdade).
 */
class VoiceController(private val escopo: CoroutineScope) {
    private var motor: MotorDeVozTempoReal? = null
    private var local: LocalVoiceEngine? = null

    private val _estado = MutableStateFlow(EstadoVoz.DESLIGADO)
    val estado: StateFlow<EstadoVoz> = _estado.asStateFlow()

    private val _transcricao = MutableStateFlow<List<Fala>>(emptyList())
    val transcricao: StateFlow<List<Fala>> = _transcricao.asStateFlow()

    private val _erro = MutableStateFlow<String?>(null)
    val erro: StateFlow<String?> = _erro.asStateFlow()

    private val _modo = MutableStateFlow<ModoVoz?>(null)
    val modo: StateFlow<ModoVoz?> = _modo.asStateFlow()

    private var sessao: SessaoVoz? = null

    /** Prepara o motor conforme a sessao devolvida pelo backend (chamado uma vez ao entrar no app). */
    fun configurar(sessao: SessaoVoz, motorTempoReal: MotorDeVozTempoReal?, localEngine: LocalVoiceEngine?) {
        this.sessao = sessao
        motor = motorTempoReal
        local = localEngine
        local?.let {
            it.preparar()
            it.falarAtivado = true
        }
        _modo.value = if (!sessao.chaveEfemera.isNullOrBlank() && !sessao.simulada) ModoVoz.TEMPO_REAL else ModoVoz.LOCAL
    }

    fun alternarEscuta() {
        escopo.launch {
            when (_modo.value) {
                ModoVoz.TEMPO_REAL -> {
                    if (motor?.ativo == true) {
                        motor?.encerrar()
                        _estado.value = EstadoVoz.DESLIGADO
                    } else {
                        _erro.value = null
                        motor?.conectar(sessao ?: return@launch, ::tratarEvento)
                    }
                }
                ModoVoz.LOCAL -> local?.ouvir(
                    aoTexto = { texto ->
                        registrar(texto, doUsuario = true)
                        aoTextoRecebido?.invoke(texto)
                    },
                    aoEstado = { estado -> _estado.value = estado },
                    aoErro = { mensagem ->
                        _erro.value = mensagem
                        _estado.value = EstadoVoz.ERRO
                    }
                )
                else -> _erro.value = "A voz ainda não está pronta. Tente novamente em instantes."
            }
        }
    }

    /** Callback usado pela interface para tratar o texto ouvido (mesmo caminho dos botoes). */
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

    fun falarResposta(texto: String) {
        _estado.value = EstadoVoz.FALANDO
        local?.falar(texto)
        escopo.launch {
            val palavras = texto.split(" ").size
            kotlinx.coroutines.delay((palavras * 240L).coerceAtLeast(1200L))
            if (_estado.value == EstadoVoz.FALANDO) _estado.value = EstadoVoz.DESLIGADO
        }
    }

    fun parar() {
        motor?.encerrar()
        local?.pararFala()
        _estado.value = EstadoVoz.DESLIGADO
    }

    fun encerrar() {
        motor?.encerrar()
        local?.encerrar()
    }

    data class Fala(val texto: String, val doUsuario: Boolean)
}
