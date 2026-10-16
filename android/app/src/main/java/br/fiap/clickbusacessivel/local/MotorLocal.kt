package br.fiap.clickbusacessivel.local

import br.fiap.clickbusacessivel.domain.ApiException
import br.fiap.clickbusacessivel.domain.model.Assento
import br.fiap.clickbusacessivel.domain.model.Bilhete
import br.fiap.clickbusacessivel.domain.model.Cidade
import br.fiap.clickbusacessivel.domain.model.CotacaoCancelamento
import br.fiap.clickbusacessivel.domain.model.DetalheViagem
import br.fiap.clickbusacessivel.domain.model.Embarque
import br.fiap.clickbusacessivel.domain.model.Reserva
import br.fiap.clickbusacessivel.domain.model.ViagemOpcao
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt

/** Guarda as reservas no proprio aparelho (arquivo JSON). Sem servidor, sem internet. */
interface ArmazemDeReservas {
    fun ler(): List<ReservaLocal>
    fun salvar(reservas: List<ReservaLocal>)
}

@Serializable
data class ReservaLocal(
    val id: String,
    val viagemId: String,
    val assentos: List<Int>,
    val passageiro: String,
    val status: String,
    val total: Double,
    val codigo: String? = null,
    val remarcacoes: Int = 0,
    val reembolso: Double? = null,
    val criadaEm: String = ""
)

/** Desenha o QR do bilhete. Separado porque depende do Android (nos testes entra um gerador vazio). */
fun interface GeradorDeQr {
    fun dataUri(conteudo: String): String
}

/**
 * O "servidor" dentro do aplicativo: catalogo, busca, assentos, reserva, compra, bilhete, embarque,
 * remarcacao e cancelamento — tudo local, com as MESMAS regras do backend. O professor instala o APK
 * e usa sem internet, sem chave e sem nada rodando na maquina de ninguem.
 */
class MotorLocal(
    private val armazem: ArmazemDeReservas,
    private val gerarQr: GeradorDeQr = GeradorDeQr { "" },
    private val agora: () -> LocalDateTime = { LocalDateTime.now() }
) {

    private val dias = (0 until CatalogoLocal.DIAS).map { LocalDate.now().plusDays(it.toLong()) }
    private val grade: List<ViagemLocal> by lazy { CatalogoLocal.viagens(dias) }
    private val porId: Map<String, ViagemLocal> by lazy { grade.associateBy { it.id } }

    // ---------------------------------------------------------------- viagens

    fun cidades(): List<Cidade> =
        CatalogoLocal.cidades.values.distinctBy { it.id }
            .map { Cidade(id = it.id, nome = it.nome, rotulo = it.rotulo) }
            .sortedBy { it.nome }

    fun buscar(origemId: String, destinoId: String, data: LocalDate, passageiros: Int): List<ViagemOpcao> {
        if (origemId == destinoId) throw erro("Origem e destino precisam ser diferentes.")
        if (passageiros < 1) throw erro("Informe pelo menos um passageiro.")

        return grade.asSequence()
            .filter { it.origem.id == origemId && it.destino.id == destinoId && it.saida.toLocalDate() == data && it.saida.isAfter(agora().minusMinutes(1)) }
            .sortedBy { it.saida }
            .map { viagem ->
                ViagemOpcao(
                    id = viagem.id,
                    viaacao = viagem.operadora,
                    origem = viagem.origem.rotulo,
                    destino = viagem.destino.rotulo,
                    data = viagem.saida.format(DateTimeFormatter.ISO_LOCAL_DATE),
                    partida = viagem.saida.toLocalTime().toString().take(5),
                    chegada = viagem.chegada.toLocalTime().toString().take(5),
                    duracao = FormatoLocal.duracao(viagem.saida, viagem.chegada),
                    preco = viagem.preco,
                    precoLabel = FormatoLocal.dinheiro(viagem.preco),
                    assentosLivres = assentosLivres(viagem.id, viagem.assentos).size,
                    classe = viagem.classe,
                    paradas = paradasDe(viagem.classe, viagem.id)
                )
            }
            .filter { it.assentosLivres >= passageiros }
            .toList()
    }

    /** Paradas coerentes com o conforto da classe (semi-leito para cima e direto). */
    internal fun paradasDe(classe: String, viagemId: String): Int = when (classe) {
        "Convencional" -> 1 + abs(CatalogoLocal.hash(viagemId) % 2)
        "Executivo" -> abs(CatalogoLocal.hash(viagemId) % 2)
        else -> 0
    }

    fun detalhes(viagemId: String): DetalheViagem? {
        val viagem = porId[viagemId] ?: return null
        val livres = assentosLivres(viagemId, viagem.assentos).toSet()
        return DetalheViagem(
            id = viagem.id,
            viaacao = viagem.operadora,
            origem = viagem.origem.rotulo,
            destino = viagem.destino.rotulo,
            partidaLabel = FormatoLocal.quando(viagem.saida),
            chegadaLabel = FormatoLocal.quando(viagem.chegada),
            preco = viagem.preco,
            precoLabel = FormatoLocal.dinheiro(viagem.preco),
            classe = viagem.classe,
            assentos = (1..viagem.assentos).map { Assento(it, it in livres) },
            condicoes = listOf(
                "Chegue ao terminal com 30 minutos de antecedência e leve um documento com foto.",
                "Horários e valores podem mudar até o embarque; o valor final aparece antes de confirmar.",
                "Remarcação e cancelamento seguem as regras apresentadas antes da confirmação."
            ),
            aviso = ""
        )
    }

    /** Dados internos da viagem (ids, dia e preco) para quem precisa continuar a conversa. */
    fun dadosDaViagem(viagemId: String): DadosDaViagem? {
        val viagem = porId[viagemId] ?: return null
        return DadosDaViagem(
            viagem.origem.id, viagem.destino.id, viagem.saida.toLocalDate(),
            viagem.preco, viagem.classe, "%02d:%02d".format(viagem.saida.hour, viagem.saida.minute)
        )
    }

    fun embarque(viagemId: String): Embarque? {
        val viagem = porId[viagemId] ?: return null
        val plataforma = (viagem.saida.hour % 9) + 1
        val entrou = !viagem.saida.isAfter(agora())
        return Embarque(
            viagemId = viagem.id,
            situacao = if (entrou) "Embarque já iniciado" else "Embarque confirmado",
            plataforma = "Plataforma $plataforma",
            portao = "Portão $plataforma",
            inicioEmbarque = FormatoLocal.quando(viagem.saida.minusMinutes(30)),
            instrucoes = "Chegue com 30 minutos de antecedência.",
            atualizadoEm = FormatoLocal.quando(agora()),
            simulado = false,
            aviso = ""
        )
    }

    // ---------------------------------------------------------------- reservas

    fun criarRascunho(viagemId: String, assentos: List<Int>, passageiro: String): Reserva {
        val viagem = porId[viagemId] ?: throw erro("Não encontrei essa viagem.")
        val escolhidos = assentos.distinct().sorted()
        if (escolhidos.isEmpty()) throw erro("Escolha pelo menos um assento.")
        val livres = assentosLivres(viagemId, viagem.assentos).toSet()
        val ocupado = escolhidos.firstOrNull { it !in livres }
        if (ocupado != null) throw erro("O assento ${"%02d".format(ocupado)} já está ocupado. Quer que eu sugira outro?")

        val reservas = armazem.ler().toMutableList()

        // ja existe RASCUNHO igual: devolve o mesmo (evita duplicar pedido)
        reservas.firstOrNull { it.viagemId == viagemId && it.assentos.sorted() == escolhidos && it.status == "Draft" }
            ?.let { return resumo(it) }

        // assento ja comprado nesta viagem: nao e rascunho, e compra feita
        reservas.firstOrNull { it.viagemId == viagemId && it.assentos.containsAll(escolhidos) && it.status == "Confirmed" }
            ?.let { throw erro("Esses assentos já estão comprados nesta viagem (código ${it.codigo}). Veja o bilhete ou escolha outros assentos.") }

        val reserva = ReservaLocal(
            id = UUID.randomUUID().toString().replace("-", ""),
            viagemId = viagemId,
            assentos = escolhidos,
            passageiro = passageiro.ifBlank { "Viajante" },
            status = "Draft",
            total = (viagem.preco * escolhidos.size * 100).roundToInt() / 100.0,
            criadaEm = FormatoLocal.quandoCurto(agora())
        )
        reservas.add(reserva)
        armazem.salvar(reservas)
        return resumo(reserva)
    }

    fun confirmar(reservaId: String, confirmacao: String?): Reserva {
        val reservas = armazem.ler().toMutableList()
        val indice = reservas.indexOfFirst { it.id == reservaId }
        if (indice < 0) throw erro("Não encontrei essa reserva.")
        val reserva = reservas[indice]
        if (reserva.status == "Confirmed") return resumo(reserva)   // repetir não duplica a compra

        val viagem = porId[reserva.viagemId] ?: throw erro("Não encontrei essa viagem.")
        val problema = PoliticaDeConfirmacao.exigir(confirmacao, "concluir a compra")
        if (problema != null) throw erro(problema, confirmacaoObrigatoria = true)

        val confirmada = reserva.copy(status = "Confirmed", codigo = CodigoDeBilhete.para(reserva.id))
        reservas[indice] = confirmada
        armazem.salvar(reservas)
        return resumo(confirmada)
    }

    fun minhas(): List<Reserva> = armazem.ler().sortedBy { it.criadaEm }.map { resumo(it) }

    fun cotacao(reservaId: String): CotacaoCancelamento {
        val reserva = armazem.ler().firstOrNull { it.id == reservaId } ?: throw erro("Não encontrei essa reserva.")
        val viagem = porId[reserva.viagemId] ?: throw erro("Não encontrei essa viagem.")
        val cotacao = PoliticaDeCancelamento.cotacao(viagem.saida, agora(), reserva.total)
        return CotacaoCancelamento(
            taxaPercentual = (cotacao.percentual * 100).roundToInt(),
            taxaLabel = FormatoLocal.dinheiro(cotacao.taxa),
            reembolsoLabel = FormatoLocal.dinheiro(cotacao.reembolso),
            explicacao = cotacao.explicacao
        )
    }

    /** Numeros crus da cotacao (percentual em fracao, taxa e reembolso em reais). */
    fun cotacaoNumeros(reservaId: String): CotacaoNumeros {
        val reserva = armazem.ler().firstOrNull { it.id == reservaId } ?: throw erro("Não encontrei essa reserva.")
        val viagem = porId[reserva.viagemId] ?: throw erro("Não encontrei essa viagem.")
        val cotacao = PoliticaDeCancelamento.cotacao(viagem.saida, agora(), reserva.total)
        return CotacaoNumeros(cotacao.percentual, cotacao.taxa, cotacao.reembolso, cotacao.explicacao)
    }

    fun cancelar(reservaId: String, confirmacao: String?): Reserva {
        val reservas = armazem.ler().toMutableList()
        val indice = reservas.indexOfFirst { it.id == reservaId }
        if (indice < 0) throw erro("Não encontrei essa reserva.")
        val reserva = reservas[indice]
        val viagem = porId[reserva.viagemId] ?: throw erro("Não encontrei essa viagem.")

        val impedimento = PoliticaDeCancelamento.podeCancelar(reserva.status == "Confirmed", viagem.saida, agora())
        if (impedimento != null) throw erro(impedimento)

        val cotacao = PoliticaDeCancelamento.cotacao(viagem.saida, agora(), reserva.total)
        val problema = PoliticaDeConfirmacao.exigir(
            confirmacao,
            "cancelar a viagem (reembolso de ${FormatoLocal.dinheiro(cotacao.reembolso)})"
        )
        if (problema != null) throw erro(problema, confirmacaoObrigatoria = true)

        val cancelada = reserva.copy(status = "Cancelled", reembolso = cotacao.reembolso)
        reservas[indice] = cancelada
        armazem.salvar(reservas)
        return resumo(cancelada)
    }

    fun remarcar(reservaId: String, novaViagemId: String, assentos: List<Int>, confirmacao: String?): Reserva {
        val reservas = armazem.ler().toMutableList()
        val indice = reservas.indexOfFirst { it.id == reservaId }
        if (indice < 0) throw erro("Não encontrei essa reserva.")
        val reserva = reservas[indice]
        val atual = porId[reserva.viagemId] ?: throw erro("Não encontrei a viagem atual.")

        val impedimento = PoliticaDeCancelamento.podeRemarcar(
            reserva.status == "Confirmed", atual.saida, agora(), reserva.remarcacoes
        )
        if (impedimento != null) throw erro(impedimento)

        val nova = porId[novaViagemId] ?: throw erro("Não encontrei a nova viagem.")
        if (nova.id == atual.id) throw erro("A nova viagem precisa ser diferente da atual.")
        if (nova.origem.id != atual.origem.id || nova.destino.id != atual.destino.id)
            throw erro("A remarcação mantém a mesma origem e o mesmo destino.")

        val escolhidos = assentos.distinct().sorted()
        if (escolhidos.size != reserva.assentos.size) throw erro("Escolha ${reserva.assentos.size} assento(s) na nova viagem.")
        val livres = assentosLivres(nova.id, nova.assentos).toSet()
        val ocupado = escolhidos.firstOrNull { it !in livres }
        if (ocupado != null) throw erro("O assento ${"%02d".format(ocupado)} já está ocupado na nova viagem.")

        val diferenca = (nova.preco - atual.preco) * escolhidos.size
        val dinheiro = when {
            diferenca > 0 -> "custo adicional de ${FormatoLocal.dinheiro(diferenca)}"
            diferenca < 0 -> "crédito de ${FormatoLocal.dinheiro(abs(diferenca))}"
            else -> "sem diferença de preço"
        }
        val problema = PoliticaDeConfirmacao.exigir(
            confirmacao,
            "remarcar para ${FormatoLocal.quandoCurto(nova.saida)} ($dinheiro)"
        )
        if (problema != null) throw erro(problema, confirmacaoObrigatoria = true)

        val remarcada = reserva.copy(
            viagemId = nova.id,
            assentos = escolhidos,
            total = (nova.preco * escolhidos.size * 100).roundToInt() / 100.0,
            remarcacoes = reserva.remarcacoes + 1
        )
        reservas[indice] = remarcada
        armazem.salvar(reservas)
        return resumo(remarcada)
    }

    fun bilhete(reservaId: String): Bilhete? {
        val reserva = armazem.ler().firstOrNull { it.id == reservaId } ?: return null
        val viagem = porId[reserva.viagemId] ?: return null
        val codigo = reserva.codigo ?: return null
        val conteudo = CodigoDeBilhete.conteudoDoQr(codigo, viagem.id, reserva.assentos)
        return Bilhete(
            reservaId = reserva.id,
            codigo = codigo,
            qrDataUri = gerarQr.dataUri(conteudo),
            trajeto = "${viagem.origem.nome} → ${viagem.destino.nome}",
            passageiro = reserva.passageiro,
            partidaLabel = FormatoLocal.quando(viagem.saida),
            assentos = reserva.assentos.sorted(),
            dicaEmbarque = "Chegue ao terminal com 30 minutos de antecedência.",
            aviso = "Apresente este código no embarque e leve um documento com foto."
        )
    }

    /** Reserva no formato que a interface usa. */
    private fun resumo(reserva: ReservaLocal): Reserva {
        val viagem = porId[reserva.viagemId]
        val statusLabel = when (reserva.status) {
            "Draft" -> "Rascunho: ainda não comprado"
            "Confirmed" -> "Compra confirmada"
            else -> "Cancelada"
        }
        val proximoPasso = when (reserva.status) {
            "Draft" -> "Revise os dados e diga \"sim, confirmo\" para comprar."
            "Confirmed" -> "Bilhete disponível. Peça \"onde eu embarco\" quando estiver no terminal."
            else -> "Pedido cancelado."
        }
        return Reserva(
            id = reserva.id,
            status = reserva.status,
            statusLabel = statusLabel,
            viagemId = reserva.viagemId,
            origem = viagem?.origem?.rotulo ?: "",
            destino = viagem?.destino?.rotulo ?: "",
            partidaLabel = viagem?.let { FormatoLocal.quando(it.saida) } ?: "",
            duracao = viagem?.let { FormatoLocal.duracao(it.saida, it.chegada) } ?: "",
            assentos = reserva.assentos.sorted(),
            precoLabel = FormatoLocal.dinheiro(reserva.total),
            codigo = reserva.codigo,
            pagamentoSimulado = false,
            podeRemarcar = reserva.status == "Confirmed" && reserva.remarcacoes < PoliticaDeCancelamento.MAX_REMARCACOES,
            reembolsoLabel = reserva.reembolso?.let { "Reembolso: ${FormatoLocal.dinheiro(it)}" },
            proximoPasso = proximoPasso,
            aviso = "Pagamento confirmado. Nenhum dado de cartão fica armazenado neste aplicativo."
        )
    }

    /** Assentos livres da viagem, ja descontando o que as reservas deste aparelho ocupam. */
    private fun assentosLivres(viagemId: String, total: Int): List<Int> {
        val meus = armazem.ler()
            .filter { it.viagemId == viagemId && it.status != "Cancelled" }
            .flatMap { it.assentos }
            .toSet()
        return (1..total).filter { it !in meus && CatalogoLocal.assentoLivre(viagemId, it) }
    }

    private fun erro(mensagem: String, confirmacaoObrigatoria: Boolean = false) =
        ApiException(mensagem, if (confirmacaoObrigatoria) "confirmacao_obrigatoria" else "regra_local", if (confirmacaoObrigatoria) 428 else 400)
}

/** Resumo interno da viagem (ids, dia e preco) usado pelo interpretador para continuar a conversa. */
data class DadosDaViagem(
    val origemId: String,
    val destinoId: String,
    val data: LocalDate,
    val preco: Double,
    val classe: String,
    val partida: String = ""
)

/** Cotacao em numeros (percentual em fracao). */
data class CotacaoNumeros(val percentual: Double, val taxa: Double, val reembolso: Double, val explicacao: String)
