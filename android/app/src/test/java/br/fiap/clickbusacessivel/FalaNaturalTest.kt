package br.fiap.clickbusacessivel

import br.fiap.clickbusacessivel.local.ArmazemDeReservas
import br.fiap.clickbusacessivel.local.ContextoLocal
import br.fiap.clickbusacessivel.local.GeradorDeQr
import br.fiap.clickbusacessivel.local.InterpretadorLocal
import br.fiap.clickbusacessivel.local.MotorLocal
import br.fiap.clickbusacessivel.local.ReservaLocal
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Mede o entendimento das regras com fala NATURAL (ninguem fala em frase pronta). Cada linha aqui e uma
 * forma comum de pedir a mesma coisa; o que falhar vira trabalho de ajuste.
 */
class FalaNaturalTest {

    private class Memoria : ArmazemDeReservas {
        private var reservas: List<ReservaLocal> = emptyList()
        override fun ler() = reservas
        override fun salvar(reservas: List<ReservaLocal>) { this.reservas = reservas }
    }

    private val motor = MotorLocal(Memoria(), GeradorDeQr { "" })
    private val voz = InterpretadorLocal(motor)

    private fun busca(): ContextoLocal =
        ContextoLocal.ler(voz.interpretar("quero uma passagem de São Paulo para o Rio amanhã", ContextoLocal()).contexto)

    private fun resultado(fala: String, contexto: ContextoLocal = busca()) = voz.interpretar(fala, contexto)

    private fun conferir(vararg casos: Pair<String, String>, contexto: ContextoLocal = busca()) {
        val erros = casos.mapNotNull { (fala, esperado) ->
            val r = voz.interpretar(fala, contexto)
            if (r.acao == esperado) null
            else "\"$fala\" -> acao ${r.acao} (esperado $esperado) | fala: ${r.fala.take(90)}"
        }
        assertTrue("falas nao entendidas:\n" + erros.joinToString("\n"), erros.isEmpty())
    }

    @Test fun `formas de pedir a busca`() {
        conferir(
            "quero uma passagem de São Paulo para o Rio amanhã" to "resultados",
            "me vê um ônibus pro Rio saindo de SP amanhã" to "resultados",
            "tem como ir de Curitiba pra Floripa?" to "resultados",
            "queria comprar uma passagem pra Salvador" to "resultados",
            "como faço pra ir de São Paulo a Belo Horizonte amanhã" to "resultados"
        )
    }

    @Test fun `formas de pedir assento`() {
        val comViagem = ContextoLocal.ler(voz.interpretar("quero a primeira", busca()).contexto)
        conferir(
            "assento 17" to "assentos",
            "quero o assento 17" to "assentos",
            "me bota no 17" to "assentos",
            "quero sentar no 20" to "assentos",
            "quais assentos estão livres?" to "assentos",
            contexto = comViagem
        )
    }

    @Test fun `formas de escolher a viagem`() {
        conferir(
            "quero a primeira" to "assentos",
            "pode pegar a primeira" to "assentos",
            "escolhe a opção 2" to "assentos",
            "quero a que sai mais cedo" to "resultados",     // "a que sai mais cedo" = ordenar
            "me mostra a mais barata" to "resultados",       // "mostra" = ordenar
            "escolhe a mais barata" to "assentos"            // "escolhe" = escolher
        )
    }

    @Test fun `formas de pedir a compra e o bilhete`() {
        val comViagem = ContextoLocal.ler(voz.interpretar("quero a primeira", busca()).contexto)
        conferir("pode preparar a compra" to "revisao", "vamos fechar" to "revisao", contexto = comViagem)
        val depoisDaCompra = ContextoLocal.ler(voz.interpretar("quero preparar a compra", comViagem).contexto)
        val confirmado = ContextoLocal.ler(voz.interpretar("sim, confirmo", depoisDaCompra).contexto)
        conferir(
            "meu bilhete" to "bilhete",
            "onde eu embarco" to "bilhete",
            "minhas viagens" to "viagens",
            contexto = confirmado
        )
    }

    @Test fun `formas de filtrar`() {
        conferir(
            "quais são as mais baratas?" to "resultados",
            "só quero os que vão direto" to "resultados",
            "filtra só os leitos" to "resultados",
            "não quero sair de manhã" to "resultados"
        )
    }
}
