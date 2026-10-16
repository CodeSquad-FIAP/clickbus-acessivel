package br.fiap.clickbusacessivel

import br.fiap.clickbusacessivel.local.ArmazemDeReservas
import br.fiap.clickbusacessivel.local.ContextoLocal
import br.fiap.clickbusacessivel.local.GeradorDeQr
import br.fiap.clickbusacessivel.local.InterpretadorLocal
import br.fiap.clickbusacessivel.local.MotorLocal
import br.fiap.clickbusacessivel.local.ReservaLocal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    @Test fun `frases reais da usuaria (do print do diagnostico)`() {
        val busca = voz.interpretar("quero uma passagem de São Paulo para o Rio amanhã", ContextoLocal())
        val comViagem = ContextoLocal.ler(voz.interpretar("quero a primeira", ContextoLocal.ler(busca.contexto)).contexto)
        val comAssento = ContextoLocal.ler(voz.interpretar("Quero o assento 5.", comViagem).contexto)

        // "Prepare a compra." caia em "Nao entendi o pedido" (conjugacao diferente)
        val preparo = voz.interpretar("Prepare a compra.", comAssento)
        assertEquals("revisao", preparo.acao)

        // ela le o rotulo do botao na tela e fala (contexto novo, sem rascunho anterior)
        val outraViagem = ContextoLocal.ler(voz.interpretar("quero a primeira",
            ContextoLocal.ler(voz.interpretar("quero uma passagem de São Paulo para o Rio depois de amanhã", ContextoLocal()).contexto)).contexto)
        val rotulo = voz.interpretar("Revisar e continuar.", outraViagem)
        assertEquals("rotulo do botao -> acao " + rotulo.acao + " | " + rotulo.fala.take(80), "revisao", rotulo.acao)

        // horario falado por extenso, como na frase longa que ela falou
        val extenso = voz.interpretar("Eu quero a viagem que sairá das 18 horas e 45 minutos da Viação Cometa.", ContextoLocal.ler(busca.contexto))
        assertEquals("assentos", extenso.acao)
        assertTrue("fala=" + extenso.fala, extenso.fala.contains("18:45"))
    }

    @Test fun `escolher pelo nome da empresa (frases do print)`() {
        val busca = voz.interpretar("Quero uma passagem de São Paulo para o Rio amanhã", ContextoLocal())
        val contexto = ContextoLocal.ler(busca.contexto)

        // "Pegue a da aviação cometa." caia em "Nao entendi o pedido"
        val pegou = voz.interpretar("Pegue a da aviação cometa.", contexto)
        assertEquals("acao=" + pegou.acao + " | " + pegou.fala.take(80), "assentos", pegou.acao)
        assertTrue("fala=" + pegou.fala, pegou.fala.contains("Cometa"))

        // variacoes da mesma ideia
        listOf("quero a da cometa", "pega a da 1001", "a da util", "quero a da 1001").forEach { frase ->
            val r = voz.interpretar(frase, contexto)
            assertEquals("falhou em: $frase -> " + r.fala.take(60), "assentos", r.acao)
        }
    }

    private fun comCompraFeita(): ContextoLocal {
        var contexto = ContextoLocal.ler(voz.interpretar("quero uma passagem de São Paulo para o Rio amanhã", ContextoLocal()).contexto)
        contexto = ContextoLocal.ler(voz.interpretar("quero a primeira", contexto).contexto)
        contexto = ContextoLocal.ler(voz.interpretar("quero preparar a compra", contexto).contexto)
        return ContextoLocal.ler(voz.interpretar("sim, confirmo", contexto).contexto)
    }

    @Test fun `formas de cancelar a viagem por voz`() {
        val erros = listOf(
            "Me arrependi, quero cancelar a viagem.",
            "Cancela essa passagem pra mim.",
            "Desisti da viagem.",
            "Quero cancelar, por favor.",
            "Não quero mais essa viagem."
        ).mapNotNull { fala ->
            val r = voz.interpretar(fala, comCompraFeita())
            // cancelar comeca mostrando a cotacao (taxa e reembolso) e pedindo a confirmacao
            if (r.fala.contains("reembolso")) null else "\"$fala\" -> ${r.fala.take(70)}"
        }
        assertTrue("formas de cancelar nao entendidas:\n" + erros.joinToString("\n"), erros.isEmpty())
    }

    @Test fun `resposta curta no cancelamento orienta em vez de nao entender`() {
        var contexto = ContextoLocal.ler(voz.interpretar("Quero cancelar a viagem.", comCompraFeita()).contexto)
        // "Pode." respondendo "Pode confirmar?" precisa explicar a frase exata, nao dizer que nao entendeu
        val curta = voz.interpretar("Pode.", contexto)
        assertTrue("fala=" + curta.fala, curta.fala.contains("sim, confirmo"))
        assertFalse(curta.fala.contains("Não entendi"))

        contexto = ContextoLocal.ler(voz.interpretar("Pode confirmar.", contexto).contexto)
        assertTrue("nao cancelou", motor.minhas().none { it.status == "Confirmed" })
    }

    @Test fun `formas de remarcar a viagem por voz`() {
        val erros = listOf(
            "Quero remarcar para amanhã.",
            "Dá pra passar pro dia seguinte?",
            "Quero trocar pra mais tarde.",
            "Consegue mudar meu horário?"
        ).mapNotNull { fala ->
            val r = voz.interpretar(fala, comCompraFeita())
            if (r.fala.contains("Trocar para") || r.fala.contains("remarcar")) null
            else "\"$fala\" -> ${r.fala.take(70)}"
        }
        assertTrue("formas de remarcar nao entendidas:\n" + erros.joinToString("\n"), erros.isEmpty())
    }

    @Test fun `numero puro responde a pergunta 'qual assento' (frase do log)`() {
        val busca = voz.interpretar("Quero uma passagem saindo de São Paulo para Vitória.", ContextoLocal())
        var contexto = ContextoLocal.ler(busca.contexto)
        contexto = ContextoLocal.ler(voz.interpretar("A escolha da Águia Branca.", contexto).contexto)

        // log real: "Eu quero 22." caia em "Nao entendi" (so "assento 22" funcionava)
        val r = voz.interpretar("Eu quero 22.", contexto)
        assertEquals("acao=" + r.acao + " | " + r.fala.take(70), "assentos", r.acao)
        assertTrue("fala=" + r.fala, r.fala.contains("22"))

        // e continua sem confundir quantidade de passagens com assento
        val passagens = voz.interpretar("quero 2 passagens", contexto)
        assertFalse(passagens.fala.contains("assento 2 guardado"))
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
