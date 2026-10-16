package br.fiap.clickbusacessivel.domain.model

/** Modelos usados pela interface. DTOs da API nunca chegam direto na tela. */
data class Cidade(val id: String, val nome: String, val rotulo: String)

data class ViagemOpcao(
    val id: String, val viaacao: String, val origem: String, val destino: String, val data: String,
    val partida: String, val chegada: String, val duracao: String, val preco: Double,
    val precoLabel: String, val assentosLivres: Int, val classe: String,
    val paradas: Int = 0
) {
    /** "Direto" ou "N paradas" — usado no cartao de resultado e no filtro por voz. */
    val paradasLabel: String get() = if (paradas == 0) "Direto" else if (paradas == 1) "1 parada" else "$paradas paradas"

    val periodo: Periodo get() = when (partida.take(2).toIntOrNull() ?: 12) {
        in 0..11 -> Periodo.MANHA
        in 12..17 -> Periodo.TARDE
        else -> Periodo.NOITE
    }
}

enum class Periodo(val rotulo: String) {
    MANHA("Manhã"), TARDE("Tarde"), NOITE("Noite")
}

data class Assento(val numero: Int, val disponivel: Boolean)

data class DetalheViagem(
    val id: String, val viaacao: String, val origem: String, val destino: String,
    val partidaLabel: String, val chegadaLabel: String, val preco: Double, val precoLabel: String,
    val classe: String, val assentos: List<Assento>, val condicoes: List<String>, val aviso: String
)

data class Reserva(
    val id: String, val status: String, val statusLabel: String, val viagemId: String,
    val origem: String, val destino: String, val partidaLabel: String, val duracao: String, val assentos: List<Int>,
    val precoLabel: String, val codigo: String?, val pagamentoSimulado: Boolean, val podeRemarcar: Boolean,
    val reembolsoLabel: String?, val proximoPasso: String, val aviso: String
)

data class Bilhete(
    val reservaId: String, val codigo: String, val qrDataUri: String, val trajeto: String,
    val passageiro: String, val partidaLabel: String, val assentos: List<Int>,
    val dicaEmbarque: String, val aviso: String
)

data class Embarque(
    val viagemId: String, val situacao: String, val plataforma: String, val portao: String,
    val inicioEmbarque: String, val instrucoes: String, val atualizadoEm: String,
    val simulado: Boolean, val aviso: String
)

data class Usuario(val id: String, val email: String, val nome: String, val canalPreferido: String)

data class EsquemaFerramenta(val nome: String, val descricao: String, val parametrosJson: String)

data class SessaoVoz(
    val modo: String, val simulada: Boolean, val chaveEfemera: String?, val modelo: String, val voz: String,
    val instrucoes: String, val urlDeChamadas: String, val ferramentas: List<String>, val aviso: String,
    val esquemas: List<EsquemaFerramenta> = emptyList()
)

data class ResultadoFerramenta(val nome: String, val ok: Boolean, val mensagemErro: String?, val dados: String)

data class CotacaoCancelamento(
    val taxaPercentual: Int, val taxaLabel: String, val reembolsoLabel: String, val explicacao: String
)

/** Turno da conversa por voz: o que o assistente falou e o que a tela deve abrir. */
data class RespostaInterpretada(
    val fala: String, val acao: String, val ok: Boolean, val contexto: String?,
    val origemId: String?, val destinoId: String?, val data: String?, val passageiros: Int?,
    val viagemId: String?, val reservaId: String?, val assentos: List<Int>,
    // refinamentos pedidos por voz: entram na MESMA busca que a tela manual usa
    val ordem: String? = null, val periodo: String? = null, val classe: String? = null,
    val somenteDireto: Boolean? = null, val filtrosAtualizados: Boolean = false, val dataVolta: String? = null
)
