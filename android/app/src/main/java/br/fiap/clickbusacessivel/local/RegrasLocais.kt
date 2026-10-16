package br.fiap.clickbusacessivel.local

import java.security.MessageDigest
import java.text.NumberFormat
import java.time.Duration
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Formato de dinheiro, data e duracao — igual ao que o servidor devolvia, para a tela nao mudar. */
object FormatoLocal {
    private val moeda: NumberFormat = NumberFormat.getCurrencyInstance(Locale("pt", "BR"))
    private val dataHora = DateTimeFormatter.ofPattern("dd/MM/yyyy 'às' HH:mm")
    private val dataCurta = DateTimeFormatter.ofPattern("dd/MM 'às' HH:mm")

    fun dinheiro(valor: Double): String = moeda.format(valor)
    fun quando(instante: LocalDateTime): String = instante.format(dataHora)
    fun quandoCurto(instante: LocalDateTime): String = instante.format(dataCurta)
    fun duracao(minutos: Long): String = "${minutos / 60}h${(minutos % 60).toString().padStart(2, '0')}"
    fun duracao(de: LocalDateTime, ate: LocalDateTime): String = duracao(Duration.between(de, ate).toMinutes())
}

/**
 * Confirmacao de acoes com efeito (compra, remarcacao, cancelamento): a mesma regra do servidor.
 * Uma resposta generica ("ta", "ok", silencio) NUNCA autoriza a operacao.
 */
object PoliticaDeConfirmacao {
    private val explicitos = setOf(
        "sim confirmo", "confirmo", "pode confirmar", "sim pode confirmar", "quero confirmar",
        "isso confirmo", "confirmado", "sim quero confirmar"
    )
    private val ambiguos = setOf(
        "sim", "ta", "ok", "okay", "beleza", "certo", "pode", "pode ser", "uhum", "aham", "blz",
        "entendi", "ja", "valeu", "obrigado", "obrigada"
    )

    fun normalizar(fala: String?): String {
        if (fala.isNullOrBlank()) return ""
        val semAcento = java.text.Normalizer.normalize(fala.trim().lowercase(), java.text.Normalizer.Form.NFD)
            .replace(Regex("[\\u0300-\\u036f]"), "")
            .map { if (it.code < 128 && it.isLetterOrDigit()) it else ' ' }
            .joinToString("")
        return semAcento.split(' ').filter { it.isNotBlank() }.joinToString(" ")
    }

    fun eConfirmacaoExplicita(fala: String?): Boolean = normalizar(fala) in explicitos
    fun eAmbiguo(fala: String?): Boolean = normalizar(fala) in ambiguos

    /** Devolve null quando a confirmacao esta correta; senao, a mensagem que orienta a pessoa. */
    fun exigir(fala: String?, operacao: String): String? {
        val texto = normalizar(fala)
        return when {
            texto.isEmpty() -> "Para $operacao eu preciso da sua confirmação. Diga: sim, confirmo."
            texto in ambiguos -> "Entendi um \"sim\" genérico. Para $operacao eu preciso de um \"sim, confirmo\". Pode confirmar?"
            texto !in explicitos -> "Não entendi a confirmação para $operacao. Diga: sim, confirmo."
            else -> null
        }
    }
}

/** Regras de cancelamento e remarcacao. Percentuais sao de demonstracao, nao politica comercial real. */
object PoliticaDeCancelamento {
    const val TAXA_ACIMA_24H = 0.05
    const val TAXA_ATE_24H = 0.50
    const val TAXA_ABAIXO_2H = 1.00
    const val MAX_REMARCACOES = 1
    const val CORTE_REMARCACAO_MINUTOS = 30

    /** Taxa, valor da taxa, reembolso e a explicacao que a tela mostra ANTES de confirmar. */
    fun cotacao(saida: LocalDateTime, agora: LocalDateTime, pago: Double): Cotacao {
        val horas = Duration.between(agora, saida).toHours()
        val (percentual, explicacao) = when {
            horas >= 24 -> TAXA_ACIMA_24H to "Faltam mais de 24 horas para o embarque: taxa de 5%."
            horas >= 2 -> TAXA_ATE_24H to "Faltam menos de 24 horas para o embarque: taxa de 50%."
            else -> TAXA_ABAIXO_2H to "Faltam menos de 2 horas para o embarque: sem reembolso."
        }
        val taxa = pago * percentual
        return Cotacao(percentual, taxa, explicacao, pago - taxa)
    }

    data class Cotacao(
        val percentual: Double,
        val taxa: Double,
        val explicacao: String,
        val reembolso: Double
    )

    fun podeRemarcar(confirmada: Boolean, saida: LocalDateTime, agora: LocalDateTime, remarcacoes: Int): String? = when {
        !confirmada -> "Só uma viagem confirmada pode ser remarcada."
        !saida.isAfter(agora) -> "Essa viagem já partiu e não pode ser remarcada."
        agora.isAfter(saida.minusMinutes(CORTE_REMARCACAO_MINUTOS.toLong())) ->
            "Faltam menos de $CORTE_REMARCACAO_MINUTOS minutos para o embarque: remarcação indisponível."
        remarcacoes >= MAX_REMARCACOES -> "Esta reserva já foi remarcada uma vez."
        else -> null
    }

    fun podeCancelar(confirmada: Boolean, saida: LocalDateTime, agora: LocalDateTime): String? = when {
        !confirmada -> "Só uma viagem confirmada pode ser cancelada."
        !saida.isAfter(agora) -> "Essa viagem já partiu: o cancelamento não está disponível."
        else -> null
    }
}

/** Codigo e conteudo do QR do bilhete: mesmo formato do servidor. */
object CodigoDeBilhete {
    fun para(reservaId: String): String {
        val hash = MessageDigest.getInstance("SHA-256").digest(reservaId.toByteArray(Charsets.UTF_8))
        val hex = hash.joinToString("") { "%02X".format(it) }
        return "CB" + hex.take(10)
    }

    fun conteudoDoQr(codigo: String, viagemId: String, assentos: List<Int>): String =
        "CLICKBUS-ACESSIVEL|$codigo|$viagemId|assentos:${assentos.sorted().joinToString("-")}"
}
