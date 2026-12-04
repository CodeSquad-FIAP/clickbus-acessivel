package br.fiap.clickbusacessivel

import br.fiap.clickbusacessivel.local.ArmazemDeReservas
import br.fiap.clickbusacessivel.local.ContextoLocal
import br.fiap.clickbusacessivel.local.GeradorDeQr
import br.fiap.clickbusacessivel.local.InterpretadorLocal
import br.fiap.clickbusacessivel.local.MotorLocal
import br.fiap.clickbusacessivel.local.ReservaLocal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A conversa tem que funcionar SEM servidor: estas frases sao exatamente as que a usuaria falou,
 * e cada resposta precisa executar de verdade no catalogo que vive dentro do aparelho.
 */
class InterpretadorLocalTest {

    private class Memoria : ArmazemDeReservas {
        private var reservas: List<ReservaLocal> = emptyList()
        override fun ler() = reservas
        override fun salvar(reservas: List<ReservaLocal>) { this.reservas = reservas }
    }

    private val motor = MotorLocal(Memoria(), GeradorDeQr { "data:image/png;base64,x" })
    private val voz = InterpretadorLocal(motor)

    private fun falar(texto: String, contexto: ContextoLocal = ContextoLocal()) = voz.interpretar(texto, contexto)

    /** Primeiro assento realmente livre da viagem escolhida. */
    private fun assentoLivre(contexto: ContextoLocal): Int {
        val viagemId = contexto.viagemId!!
        return motor.detalhes(viagemId)!!.assentos.first { it.disponivel }.numero
    }

    @Test fun `pedido completo de compra encontra viagens reais e pergunta qual`() {
        val r = falar("quero fazer a compra de uma passagem de São Paulo para o Rio amanhã")
        assertTrue(r.ok)
        assertEquals("resultados", r.acao)
        assertTrue(r.fala.contains("6 opções"))
        assertTrue(r.fala.contains("assentos livres"))
        assertTrue(r.fala.contains("R$"))
        assertTrue(r.fala.contains("Qual você quer"))
        assertEquals("cidade-sao-paulo", r.origemId)
        assertEquals("cidade-rio-de-janeiro", r.destinoId)
    }

    @Test fun `frase com o emissor no fim tambem entende o trajeto`() {
        val r = falar("quero ir pro Rio saindo de São Paulo amanhã")
        assertEquals("cidade-sao-paulo", r.origemId)
        assertEquals("cidade-rio-de-janeiro", r.destinoId)
        assertEquals("resultados", r.acao)
    }

    @Test fun `pergunta simples de onibus responde com opcoes`() {
        val r = falar("tem ônibus de Curitiba pra Floripa amanhã?")
        assertEquals("cidade-curitiba", r.origemId)
        assertEquals("cidade-florianopolis", r.destinoId)
        assertTrue(r.fala.contains("opções"))
    }

    @Test fun `apelido e quantidade de passageiros sao entendidos`() {
        val r = falar("quero 2 passagens de São Paulo para Salvador amanhã")
        assertEquals(2, r.passageiros)
        assertEquals("cidade-salvador", r.destinoId)
        assertTrue(r.ok)
    }

    @Test fun `conversa completa ate o bilhete, so com a voz`() {
        // 1. busca
        val busca = falar("quero fazer a compra de uma passagem de São Paulo para o Rio amanhã")
        var contexto = ContextoLocal.ler(busca.contexto)

        // 2. escolhe a primeira
        val escolha = falar("quero a primeira", contexto)
        assertEquals("assentos", escolha.acao)
        contexto = ContextoLocal.ler(escolha.contexto)
        assertNotNull(contexto.viagemId)
        assertTrue(escolha.fala.contains("assentos livres"))

        // 3. escolhe um assento que esta realmente livre
        val assento = falar("assento ${assentoLivre(contexto)}", contexto)
        contexto = ContextoLocal.ler(assento.contexto)
        assertTrue(assento.fala.contains("guardado para você"))

        // 4. pede a compra
        val compra = falar("quero comprar", contexto)
        contexto = ContextoLocal.ler(compra.contexto)
        assertNotNull(contexto.reservaId)
        assertTrue(compra.fala.contains("sim, confirmo"))

        // 5. "sim" solto NAO compra
        val generico = falar("sim", contexto)
        assertFalse(generico.ok)
        assertEquals("Rascunho: ainda não comprado", motor.minhas().first().statusLabel)

        // 6. frase exata compra e mostra codigo + embarque
        val confirma = falar("sim, confirmo", contexto)
        assertTrue(confirma.ok)
        assertEquals("Compra confirmada", motor.minhas().first().statusLabel)
        assertTrue(confirma.fala.contains("Seu código é"))
        assertTrue(confirma.fala.contains("Plataforma"))
        assertTrue(confirma.fala.contains("documento com foto"))
    }

    @Test fun `assento ocupado e recusado com sugestao, sem perder a viagem escolhida`() {
        val busca = falar("quero uma passagem de São Paulo para o Rio amanhã")
        val contexto = ContextoLocal.ler(falar("quero a primeira", ContextoLocal.ler(busca.contexto)).contexto)
        val ocupado = (1..44).first { !br.fiap.clickbusacessivel.local.CatalogoLocal.assentoLivre(contexto.viagemId!!, it) }

        val r = falar("assento $ocupado", contexto)
        assertFalse(r.ok)
        assertTrue(r.fala.contains("já está ocupado"))
        assertTrue(r.fala.contains("livres"))
        assertEquals(contexto.viagemId, ContextoLocal.ler(r.contexto).viagemId)
    }

    @Test fun `perguntas de apoio funcionam sem contexto`() {
        assertTrue(falar("minhas viagens").fala.contains("ainda não tem viagens"))
        assertTrue(falar("onde eu embarco").fala.contains("não tenho"))
        assertTrue(falar("o que você faz").fala.contains("Posso buscar viagens"))
    }

    @Test fun `depois de comprar, bilhete e embarque sao respondidos`() {
        val busca = falar("quero uma passagem de São Paulo para o Rio amanhã")
        var contexto = ContextoLocal.ler(falar("quero a primeira", ContextoLocal.ler(busca.contexto)).contexto)
        contexto = ContextoLocal.ler(falar("assento ${assentoLivre(contexto)}", contexto).contexto)
        contexto = ContextoLocal.ler(falar("quero comprar", contexto).contexto)
        contexto = ContextoLocal.ler(falar("sim, confirmo", contexto).contexto)

        val bilhete = falar("qual é o meu bilhete", contexto)
        assertTrue(bilhete.fala.contains("Seu bilhete é"))
        assertTrue(bilhete.fala.replace(" ", "").contains("CB"))   // o codigo e soletrado

        val embarque = falar("onde eu embarco", contexto)
        assertTrue(embarque.fala.contains("Plataforma"))
        assertTrue(embarque.fala.contains("Portão"))

        assertTrue(falar("minhas viagens", contexto).fala.contains("Você tem 1 viagem"))
    }

    @Test fun `pedir para comprar informando o trajeto faz a busca primeiro`() {
        // frase que apareceu na tela do celular: ainda nao havia viagem escolhida
        val r = falar("quero comprar passagem de ônibus de São Paulo para o Rio de Janeiro")
        assertEquals("resultados", r.acao)
        assertTrue(r.ok)
        assertTrue(r.fala.contains("opções"))
        assertEquals("cidade-sao-paulo", r.origemId)
        assertEquals("cidade-rio-de-janeiro", r.destinoId)
    }

    @Test fun `refinamento por voz muda a ordenacao e a fala anuncia a melhor`() {
        val busca = falar("quero uma passagem de São Paulo para o Rio amanhã")
        var contexto = ContextoLocal.ler(busca.contexto)

        val barata = falar("qual é a mais barata?", contexto)
        assertEquals("resultados", barata.acao)
        assertTrue(barata.filtrosAtualizados)
        assertEquals("Mais barata", barata.ordem)
        assertTrue(barata.fala.contains("mais barata"))
        assertTrue(barata.fala.contains("Já está na tela"))

        // o contexto guarda o filtro: o proximo pedido refina EM CIMA dele
        contexto = ContextoLocal.ler(barata.contexto)
        val direto = falar("só as diretas", contexto)
        assertTrue(direto.filtrosAtualizados)
        assertEquals(true, direto.somenteDireto)
        assertEquals("Mais barata", direto.ordem)      // manteve a ordenacao anterior
        assertTrue(direto.fala.contains("diretas"))

        // limpar volta ao estado inicial
        val limpo = falar("limpar filtros", ContextoLocal.ler(direto.contexto))
        assertTrue(limpo.filtrosAtualizados)
        assertEquals(false, limpo.somenteDireto)
        assertTrue(limpo.fala.contains("Filtros limpos"))
    }

    @Test fun `filtro por periodo e por classe sao entendidos`() {
        val busca = falar("quero uma passagem de São Paulo para o Rio amanhã")
        val manha = falar("só as saídas pela manhã", ContextoLocal.ler(busca.contexto))
        assertEquals("Manhã", manha.periodo)
        val leito = falar("mostra só leito", ContextoLocal.ler(manha.contexto))
        assertEquals("Leito", leito.classe)
        assertEquals("Manhã", leito.periodo)          // somou ao filtro anterior
    }

    @Test fun `ida e volta registra a data da volta e pede o dia quando nao vem`() {
        val busca = falar("quero uma passagem de São Paulo para o Rio amanhã")
        val semDia = falar("quero ida e volta", ContextoLocal.ler(busca.contexto))
        assertTrue(semDia.fala.contains("Qual dia você quer para a volta"))

        val comDia = falar("e a volta no dia 25/10", ContextoLocal.ler(busca.contexto))
        val voltaAmanha = falar("e a volta amanhã", ContextoLocal.ler(busca.contexto))
        // Datas relativas a hoje: "amanhã" é sempre hoje + 1, e "25/10" sem ano vira
        // 25/10 deste ano — ou do próximo, quando a data já passou (mesma regra do InterpretadorLocal).
        val hoje = java.time.LocalDate.now()
        val dia25 = java.time.LocalDate.of(hoje.year, 10, 25)
            .let { if (it.isBefore(hoje)) it.plusYears(1) else it }
        assertEquals("volta amanha -> fala=" + voltaAmanha.fala, hoje.plusDays(1).toString(), voltaAmanha.dataVolta)
        assertEquals("acao=" + comDia.acao + " fala=" + comDia.fala, dia25.toString(), comDia.dataVolta)
    }

    @Test fun `cada viagem diz se e direta ou quantas paradas tem`() {
        val r = falar("quero uma passagem de São Paulo para o Rio amanhã")
        val opcoes = motor.buscar("cidade-sao-paulo", "cidade-rio-de-janeiro", java.time.LocalDate.now().plusDays(1), 1)
        assertTrue(opcoes.any { it.paradas == 0 })
        assertTrue(opcoes.any { it.paradas > 0 })
        assertTrue(opcoes.any { it.paradasLabel == "Direto" })
        assertTrue(r.fala.contains("opções"))
    }

    @Test fun `preparar a compra funciona e leva para a revisao`() {
        val busca = falar("quero uma passagem de São Paulo para o Rio amanhã")
        val contexto = ContextoLocal.ler(falar("quero a primeira", ContextoLocal.ler(busca.contexto)).contexto)

        // a frase exata que a usuária usa
        val preparo = falar("quero preparar a compra", contexto)
        assertEquals("revisao", preparo.acao)
        assertTrue(preparo.fala.contains("Resumo"))
        assertTrue(preparo.fala.contains("sim, confirmo"))
        val contextoDoPreparo = ContextoLocal.ler(preparo.contexto)
        assertNotNull(contextoDoPreparo.reservaId)

        // e conclui falando
        val confirma = falar("sim, confirmo", contextoDoPreparo)
        assertTrue(confirma.fala.contains("Compra confirmada"))
        assertEquals("Compra confirmada", motor.minhas().first().statusLabel)
    }

    @Test fun `frases parecidas de compra tambem funcionam`() {
        val busca = falar("quero uma passagem de São Paulo para o Rio amanhã")
        val contexto = ContextoLocal.ler(falar("quero a primeira", ContextoLocal.ler(busca.contexto)).contexto)
        listOf("preparar a compra", "pode preparar a compra", "fazer a reserva", "vamos comprar", "fechar a compra").forEach { frase ->
            val r = falar(frase, contexto)
            assertEquals("falhou em: $frase", "revisao", r.acao)
        }
    }

    @Test fun `a fala lista TODOS os assentos livres, um por um`() {
        val busca = falar("quero uma passagem de São Paulo para o Rio amanhã")
        val escolha = falar("quero a primeira", ContextoLocal.ler(busca.contexto))
        val contexto = ContextoLocal.ler(escolha.contexto)
        val livres = motor.detalhes(contexto.viagemId!!)!!.assentos.filter { it.disponivel }.map { it.numero }

        assertTrue(escolha.fala.contains("${livres.size} assentos livres"))
        val faltando = livres.filterNot { escolha.fala.contains(Regex("(?<![0-9])$it(?![0-9])")) }
        assertTrue("nao falou os assentos $faltando", faltando.isEmpty())
        assertTrue(escolha.fala.contains("Ocupados são"))

        val lista = falar("quais assentos estão livres?", contexto)
        assertTrue(lista.fala.contains("${livres.size} assentos livres"))
    }

    @Test fun `escolher a viagem funciona, com e sem dizer qual`() {
        val busca = falar("quero uma passagem de São Paulo para o Rio amanhã")
        val contexto = ContextoLocal.ler(busca.contexto)

        // sem dizer qual: le as opcoes que estao na tela
        val semQual = falar("quero escolher a viagem", contexto)
        assertEquals("resultados", semQual.acao)
        assertTrue(semQual.fala.contains("opções na tela"))
        assertTrue(semQual.fala.contains("Qual delas"))

        // dizendo qual: escolhe de verdade e vai para os assentos
        val primeira = falar("escolhe a primeira", contexto)
        assertEquals("assentos", primeira.acao)
        assertTrue(primeira.fala.contains("Viagem das"))
        assertTrue(primeira.fala.contains("assentos livres"))
    }

    @Test fun `ordinais e numero da opcao escolhem a viagem certa`() {
        val busca = falar("quero uma passagem de São Paulo para o Rio amanhã")
        val contexto = ContextoLocal.ler(busca.contexto)
        val naTela = br.fiap.clickbusacessivel.local.FiltrosDeBusca().aplicar(
            motor.buscar("cidade-sao-paulo", "cidade-rio-de-janeiro", java.time.LocalDate.now().plusDays(1), 1)
        )

        val segunda = falar("quero a segunda", contexto)
        assertEquals("fala=" + segunda.fala, "assentos", segunda.acao)
        assertTrue("escolheu outra viagem", segunda.fala.contains(naTela[1].partida))

        val terceira = falar("escolhe a opção 3", contexto)
        assertEquals("fala=" + terceira.fala, "assentos", terceira.acao)
        assertTrue("escolheu outra viagem", terceira.fala.contains(naTela[2].partida))
    }

    @Test fun `escolher respeita os filtros que estao na tela`() {
        val busca = falar("quero uma passagem de São Paulo para o Rio amanhã")
        var contexto = ContextoLocal.ler(busca.contexto)

        // aplica "só as diretas" e depois escolhe a primeira: tem que ser uma direta
        contexto = ContextoLocal.ler(falar("só as diretas", contexto).contexto)
        val escolhida = falar("escolhe a primeira", contexto)
        assertEquals("assentos", escolhida.acao)
        assertTrue("escolheu uma viagem com paradas: " + escolhida.fala, escolhida.fala.contains("Direto"))
    }

    @Test fun `escolher a mais barata escolhe (nao apenas ordena)`() {
        val busca = falar("quero uma passagem de São Paulo para o Rio amanhã")
        val contexto = ContextoLocal.ler(busca.contexto)
        val barata = motor.buscar("cidade-sao-paulo", "cidade-rio-de-janeiro", java.time.LocalDate.now().plusDays(1), 1).minBy { it.preco }

        val escolhida = falar("escolhe a mais barata", contexto)
        assertEquals("assentos", escolhida.acao)
        assertTrue("nao escolheu a mais barata: " + escolhida.fala, escolhida.fala.contains(barata.partida))
    }

    @Test fun `normalizacao tira acento e troca pontuacao por espaco`() {
        assertEquals("opcao 3 sao paulo", InterpretadorLocal.normalizar("Opção 3 — São Paulo!"))
        assertEquals("sim confirmo", InterpretadorLocal.normalizar("Sim, confirmo"))
        assertEquals("25 10", InterpretadorLocal.normalizar("25/10"))
        assertEquals("06 30", InterpretadorLocal.normalizar("06:30"))
    }

    @Test fun `assento nao vira horario-viagem e fica guardado para depois`() {
        val busca = falar("quero uma passagem de São Paulo para o Rio amanhã")
        val contexto = ContextoLocal.ler(busca.contexto)

        // caso relatado: "quero o assento 17" abria uma viagem que sai 17h
        val pedido = falar("quero o assento 17", contexto)
        assertEquals("resultados", pedido.acao)
        assertTrue(pedido.fala.contains("Anotei o assento 17"))
        val depoisDoPedido = ContextoLocal.ler(pedido.contexto)
        assertNull("escolheu viagem sozinho", depoisDoPedido.viagemId)
        assertEquals(listOf(17), depoisDoPedido.assentos)

        // escolher a viagem aplica o assento ja anotado
        val escolha = falar("quero a primeira", depoisDoPedido)
        assertEquals("assentos", escolha.acao)
        assertTrue("fala=" + escolha.fala, escolha.fala.contains("17"))
        assertTrue("fala=" + escolha.fala, escolha.fala.contains("guardado") || escolha.fala.contains("ocupado"))
    }

    @Test fun `horario continua funcionando quando a pessoa fala em horas`() {
        val busca = falar("quero uma passagem de São Paulo para o Rio amanhã")
        val contexto = ContextoLocal.ler(busca.contexto)
        val escolhida = falar("quero o das 18:45", contexto)
        assertEquals("assentos", escolhida.acao)
        assertTrue("fala=" + escolhida.fala, escolhida.fala.contains("18:45"))
    }

    @Test fun `nao compra antes de revisar, mesmo com a frase exata`() {
        val busca = falar("quero uma passagem de São Paulo para o Rio amanhã")
        val comViagem = ContextoLocal.ler(falar("quero a primeira", ContextoLocal.ler(busca.contexto)).contexto)
        val aberta = ContextoLocal.ler(falar("quero preparar a compra", comViagem).contexto)

        // reserva aberta, mas sem ter passado pelo resumo: a frase exata NAO pode comprar
        val semRevisao = aberta.copy(etapa = "assentos")
        val tentativa = falar("sim, confirmo", semRevisao)
        assertEquals("revisao", tentativa.acao)
        assertFalse(tentativa.ok)
        assertTrue("fala=" + tentativa.fala, tentativa.fala.contains("Antes de comprar, revise"))
        assertEquals("Rascunho: ainda não comprado", motor.minhas().first().statusLabel)

        // depois de mostrar o resumo, a confirmacao conclui
        val confirmado = falar("sim, confirmo", ContextoLocal.ler(tentativa.contexto))
        assertTrue("fala=" + confirmado.fala, confirmado.fala.contains("Compra confirmada"))
        assertEquals("Compra confirmada", motor.minhas().first().statusLabel)
    }

    @Test fun `numero impossivel de assento pergunta em vez de escolher errado`() {
        val busca = falar("quero uma passagem de São Paulo para o Rio amanhã")
        val comViagem = ContextoLocal.ler(falar("quero a primeira", ContextoLocal.ler(busca.contexto)).contexto)

        // o reconhecedor do aparelho colou os digitos: "assento 22" chegou como "assento 122"
        val errado = falar("assento 122", comViagem)
        assertFalse(errado.ok)
        assertTrue("fala=" + errado.fala, errado.fala.contains("Não existe assento 122"))
        assertTrue("fala=" + errado.fala, errado.fala.contains("assento 22"))
        assertTrue("escolheu assento sem confirmar", ContextoLocal.ler(errado.contexto).assentos.isEmpty())

        // e o numero certo continua funcionando
        val certo = falar("assento 22", comViagem)
        assertEquals("assentos", certo.acao)
        assertTrue("fala=" + certo.fala, certo.fala.contains("22"))
    }

    @Test fun `preparar algo ja comprado mostra o bilhete em vez de pedir confirmacao`() {
        val busca = falar("quero uma passagem de São Paulo para o Rio amanhã")
        var contexto = ContextoLocal.ler(falar("quero a primeira", ContextoLocal.ler(busca.contexto)).contexto)
        contexto = ContextoLocal.ler(falar("quero preparar a compra", contexto).contexto)
        contexto = ContextoLocal.ler(falar("sim, confirmo", contexto).contexto)
        assertEquals("Compra confirmada", motor.minhas().first().statusLabel)

        // mesma viagem e mesmo assento de novo: nao pode parecer nova compra
        val depois = falar("quero preparar a compra", contexto.copy(assentos = motor.minhas().first().assentos))
        assertEquals("bilhete", depois.acao)
        assertTrue("fala=" + depois.fala, depois.fala.contains("já está comprada"))
        assertTrue("fala=" + depois.fala, depois.fala.contains("código"))
        assertEquals(1, motor.minhas().size)     // nao criou compra nova
    }

    @Test fun `assento ja comprado nao pode ser comprado de novo`() {
        val busca = falar("quero uma passagem de São Paulo para o Rio amanhã")
        var contexto = ContextoLocal.ler(falar("quero a primeira", ContextoLocal.ler(busca.contexto)).contexto)
        if (contexto.assentos.isEmpty()) {
            val livre = motor.detalhes(contexto.viagemId!!)!!.assentos.first { it.disponivel }.numero
            contexto = ContextoLocal.ler(falar("assento $livre", contexto).contexto)
        }
        contexto = ContextoLocal.ler(falar("quero preparar a compra", contexto).contexto)
        contexto = ContextoLocal.ler(falar("sim, confirmo", contexto).contexto)
        val comprados = motor.minhas().first().assentos

        // pedir de novo os mesmos assentos ja comprados nao vira nova compra
        val repetido = falar("quero preparar a compra", contexto.copy(assentos = comprados))
        assertEquals("bilhete", repetido.acao)
        assertEquals(1, motor.minhas().size)
    }

    @Test fun `resposta curta sim prepara a compra, mas nunca conclui`() {
        val busca = falar("Quero ir de São Paulo para o Rio hoje.")
        var contexto = ContextoLocal.ler(falar("Escolha a passagem mais barata.", ContextoLocal.ler(busca.contexto)).contexto)
        // Assento livre de verdade, não um número fixo: a ocupação é um hash determinístico
        // do id da viagem (que inclui a data), então um assento fixo pode estar ocupado
        // em outro dia — em 16/10 o 13 estava livre, em 04/12 não está.
        contexto = ContextoLocal.ler(falar("Quero o assento ${assentoLivre(contexto)}.", contexto).contexto)

        // log real: "Sim." respondendo "Quer que eu prepare a compra?" caia em "Nao entendi"
        val sim = falar("Sim.", contexto)
        assertEquals("revisao", sim.acao)
        assertTrue("fala=" + sim.fala, sim.fala.contains("sim, confirmo"))
        assertEquals("Rascunho: ainda não comprado", motor.minhas().first().statusLabel)

        // e um "Sim." na etapa de confirmacao NAO compra
        val semFrase = falar("Sim.", ContextoLocal.ler(sim.contexto))
        assertFalse(semFrase.ok)
        assertEquals("Rascunho: ainda não comprado", motor.minhas().first().statusLabel)

        // com a frase exata, conclui
        val confirmado = falar("Sim, confirmo.", ContextoLocal.ler(sim.contexto))
        assertTrue(confirmado.fala.contains("Compra confirmada"))
    }

    @Test fun `frase sem sentido orienta sem quebrar`() {
        val r = falar("bom dia tudo bem")
        assertFalse(r.ok)
        assertTrue(r.fala.contains("Não entendi"))
    }

    @Test fun `cancelamento por voz pede confirmacao e faz a cotacao`() {
        val busca = falar("quero uma passagem de São Paulo para o Rio depois de amanhã")
        var contexto = ContextoLocal.ler(falar("quero a primeira", ContextoLocal.ler(busca.contexto)).contexto)
        contexto = ContextoLocal.ler(falar("assento ${assentoLivre(contexto)}", contexto).contexto)
        contexto = ContextoLocal.ler(falar("quero comprar", contexto).contexto)
        contexto = ContextoLocal.ler(falar("sim, confirmo", contexto).contexto)

        val pedido = falar("quero cancelar a viagem", contexto)
        assertTrue(pedido.fala.contains("reembolso"))
        assertFalse(pedido.ok)   // ainda nao cancelou
        contexto = ContextoLocal.ler(pedido.contexto)

        val feito = falar("sim, confirmo", contexto)
        assertTrue(feito.fala.contains("Cancelamento feito"))
        assertEquals("Cancelada", motor.minhas().first().statusLabel)
    }
}
