package br.fiap.clickbusacessivel.voice

import br.fiap.clickbusacessivel.domain.model.SessaoVoz

/** Estados da conversa por voz — a interface sempre mostra (e anuncia) em qual deles esta. */
enum class EstadoVoz {
    DESLIGADO,
    CONECTANDO,
    OUVINDO,
    PROCESSANDO,
    FALANDO,
    ERRO;

    val descricao: String
        get() = when (this) {
            DESLIGADO -> "Microfone desligado"
            CONECTANDO -> "Conectando a conversa…"
            OUVINDO -> "Ouvindo — pode falar"
            PROCESSANDO -> "Processando o que você disse"
            FALANDO -> "Respondendo em voz alta"
            ERRO -> "Algo falhou na conversa"
        }
}

enum class ModoVoz {
    /** Conversa em tempo real (OpenAI Realtime API, WebRTC com credencial efemera). */
    TEMPO_REAL,

    /** Voz do proprio aparelho (reconhecimento + sintese locais), usada sem chave configurada. */
    LOCAL
}

/** Eventos emitidos pela camada de voz para a interface. */
sealed interface EventoVoz {
    data class Estado(val estado: EstadoVoz) : EventoVoz
    data class Transcricao(val texto: String, val doUsuario: Boolean) : EventoVoz
    data class Ferramenta(val nome: String, val ok: Boolean, val mensagemErro: String?) : EventoVoz
    data class Erro(val mensagem: String) : EventoVoz
    data class Modo(val modo: ModoVoz, val aviso: String) : EventoVoz
}

/**
 * Motor de conversa em tempo real. Duas implementacoes, mesmo contrato:
 *  - RealtimeVoiceClient: OpenAI Realtime (WebRTC, paga);
 *  - GeminiVoiceClient: Gemini Live (WebSocket, plano gratuito do Google).
 * Quem escolhe e o modo que o backend devolveu na sessao, nunca a interface.
 */
interface MotorDeVozTempoReal {
    val ativo: Boolean
    suspend fun conectar(sessao: SessaoVoz, emitir: (EventoVoz) -> Unit)
    fun encerrar()
}
