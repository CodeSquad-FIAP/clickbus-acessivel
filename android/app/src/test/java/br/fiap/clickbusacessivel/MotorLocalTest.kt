package br.fiap.clickbusacessivel

import br.fiap.clickbusacessivel.domain.ApiException
import br.fiap.clickbusacessivel.local.ArmazemDeReservas
import br.fiap.clickbusacessivel.local.CatalogoLocal
import br.fiap.clickbusacessivel.local.GeradorDeQr
import br.fiap.clickbusacessivel.local.MotorLocal
import br.fiap.clickbusacessivel.local.ReservaLocal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * O aplicativo tem que funcionar SOZINHO: estas provas rodam sem servidor, sem internet e sem chave,
 * usando o catalogo e as regras que agora vivem dentro do aparelho.
 */
class MotorLocalTest {

    private class ArmazemEmMemoria : ArmazemDeReservas {
        private var reservas: List<ReservaLocal> = emptyList()
        override fun ler(): List<ReservaLocal> = reservas
        override fun salvar(reservas: List<ReservaLocal>) { this.reservas = reservas }
    }

    private val qrFalso = GeradorDeQr { conteudo -> "data:image/png;base64,QR($conteudo)" }
    private fun motor(agora: LocalDateTime = LocalDateTime.now()) = MotorLocal(ArmazemEmMemoria(), qrFalso) { agora }

    private val amanha = LocalDate.now().plusDays(1)

    @Test fun `catalogo local tem muitas cidades, rotas e partidas`() {
        assertTrue(CatalogoLocal.cidades.size >= 60)
        assertTrue(CatalogoLocal.rotas.size >= 140)
        assertEquals(6, CatalogoLocal.partidas.size)
        val viagens = CatalogoLocal.viagens(listOf(amanha))
        assertTrue(viagens.size >= 800)
    }

    @Test fun `busca devolve opcoes reais com horario, empresa, classe e preco`() {
        val opcoes = motor().buscar("cidade-sao-paulo", "cidade-rio-de-janeiro", amanha, 1)
        assertEquals(6, opcoes.size)
        assertTrue(opcoes.all { it.preco > 0 && it.assentosLivres > 0 })
        assertTrue(opcoes.map { it.classe }.containsAll(listOf("Convencional", "Cama")))
        assertTrue(opcoes.first().precoLabel.startsWith("R$"))
        // ordem por horario
        assertEquals(opcoes.map { it.partida }.sorted(), opcoes.map { it.partida })
    }

    @Test fun `preco cresce com o conforto da classe`() {
        val opcoes = motor().buscar("cidade-sao-paulo", "cidade-rio-de-janeiro", amanha, 1).associateBy { it.classe }
        assertTrue(opcoes.getValue("Cama").preco > opcoes.getValue("Leito").preco)
        assertTrue(opcoes.getValue("Leito").preco > opcoes.getValue("Semi-leito").preco)
        assertTrue(opcoes.getValue("Semi-leito").preco > opcoes.getValue("Convencional").preco)
    }

    @Test fun `detalhes trazem mapa de assentos com livres e ocupados`() {
        val viagem = motor().buscar("cidade-sao-paulo", "cidade-rio-de-janeiro", amanha, 1).first()
        val detalhes = motor().detalhes(viagem.id)
        assertNotNull(detalhes)
        assertEquals(detalhes!!.assentos.size, CatalogoLocal.assentosDaClasse(detalhes.classe))
        assertTrue(detalhes.assentos.any { it.disponivel })
        assertTrue(detalhes.assentos.any { !it.disponivel })
        assertTrue(detalhes.condicoes.isNotEmpty())
    }

    @Test fun `assento ocupado e recusado e a compra nao acontece`() {
        val m = motor()
        val viagem = m.buscar("cidade-sao-paulo", "cidade-rio-de-janeiro", amanha, 1).first()
        val ocupado = (1..44).first { !CatalogoLocal.assentoLivre(viagem.id, it) }

        val erro = runCatching { m.criarRascunho(viagem.id, listOf(ocupado), "Viajante") }.exceptionOrNull()
        assertTrue(erro is ApiException)
        assertTrue(erro!!.message!!.contains("ocupado"))
        assertTrue(m.minhas().isEmpty())
    }

    @Test fun `compra exige a frase exata e devolve bilhete com codigo e qr`() {
        val m = motor()
        val viagem = m.buscar("cidade-sao-paulo", "cidade-rio-de-janeiro", amanha, 2).first()
        val livres = (1..44).filter { CatalogoLocal.assentoLivre(viagem.id, it) }.take(2)
        val rascunho = m.criarRascunho(viagem.id, livres, "Yasmin")

        // "sim" solto nao conclui
        val recusa = runCatching { m.confirmar(rascunho.id, "sim") }.exceptionOrNull()
        assertTrue(recusa is ApiException && recusa.message!!.contains("genérico"))
        assertEquals("Rascunho: ainda não comprado", m.minhas().first().statusLabel)

        val confirmada = m.confirmar(rascunho.id, "sim, confirmo")
        assertEquals("Compra confirmada", confirmada.statusLabel)
        assertTrue(confirmada.codigo!!.startsWith("CB"))
        assertEquals(12, confirmada.codigo!!.length)   // "CB" + 10 caracteres

        val bilhete = m.bilhete(rascunho.id)
        assertNotNull(bilhete)
        assertEquals(confirmada.codigo, bilhete!!.codigo)
        assertTrue(bilhete.qrDataUri.contains("CLICKBUS-ACESSIVEL"))
        assertEquals(livres.sorted(), bilhete.assentos)
    }

    @Test fun `assento comprado deixa de aparecer como livre para quem usa o mesmo aparelho`() {
        val m = motor()
        val viagem = m.buscar("cidade-sao-paulo", "cidade-rio-de-janeiro", amanha, 1).first()
        val livre = (1..44).first { CatalogoLocal.assentoLivre(viagem.id, it) }
        val rascunho = m.criarRascunho(viagem.id, listOf(livre), "Viajante")
        m.confirmar(rascunho.id, "sim, confirmo")

        val depois = m.detalhes(viagem.id)!!.assentos.first { it.numero == livre }
        assertFalse(depois.disponivel)
        assertEquals(viagem.assentosLivres - 1, m.buscar("cidade-sao-paulo", "cidade-rio-de-janeiro", amanha, 1).first().assentosLivres)
    }

    @Test fun `embarque traz plataforma e portao de forma estavel`() {
        val m = motor()
        val viagem = m.buscar("cidade-sao-paulo", "cidade-rio-de-janeiro", amanha, 1).first()
        val embarque1 = m.embarque(viagem.id)!!
        val embarque2 = m.embarque(viagem.id)!!
        assertEquals(embarque1.plataforma, embarque2.plataforma)
        assertTrue(embarque1.plataforma.startsWith("Plataforma"))
        assertTrue(embarque1.portao.startsWith("Portão"))
    }

    @Test fun `cancelamento mostra a cotacao antes e exige confirmacao`() {
        val m = motor()
        // daqui a dois dias: sempre mais de 24 horas de antecedencia, entao a taxa e 5% em qualquer horario
        val viagem = m.buscar("cidade-sao-paulo", "cidade-rio-de-janeiro", LocalDate.now().plusDays(2), 1).first()
        val livre = (1..44).first { CatalogoLocal.assentoLivre(viagem.id, it) }
        val rascunho = m.criarRascunho(viagem.id, listOf(livre), "Viajante")
        m.confirmar(rascunho.id, "sim, confirmo")

        val cotacao = m.cotacao(rascunho.id)
        assertEquals(5, cotacao.taxaPercentual)          // falta mais de 24h
        assertTrue(cotacao.reembolsoLabel.startsWith("R$"))

        val recusa = runCatching { m.cancelar(rascunho.id, "ok") }.exceptionOrNull()
        assertTrue(recusa is ApiException)
        assertEquals("Compra confirmada", m.minhas().first().statusLabel)

        val cancelada = m.cancelar(rascunho.id, "sim, confirmo")
        assertEquals("Cancelada", cancelada.statusLabel)
        assertTrue(cancelada.reembolsoLabel!!.startsWith("Reembolso:"))
    }

    @Test fun `remarcacao mantem trajeto, cobra diferenca e so vale uma vez`() {
        val m = motor()
        val opcoes = m.buscar("cidade-sao-paulo", "cidade-rio-de-janeiro", amanha, 1)
        val primeira = opcoes.first()
        val livre = (1..44).first { CatalogoLocal.assentoLivre(primeira.id, it) }
        val rascunho = m.criarRascunho(primeira.id, listOf(livre), "Viajante")
        m.confirmar(rascunho.id, "sim, confirmo")

        val outra = opcoes.last()
        val livreOutra = (1..44).first { CatalogoLocal.assentoLivre(outra.id, it) }
        val remarcada = m.remarcar(rascunho.id, outra.id, listOf(livreOutra), "sim, confirmo")
        assertEquals(outra.id, remarcada.viagemId)
        assertFalse(remarcada.podeRemarcar)

        val segundaVez = runCatching { m.remarcar(rascunho.id, primeira.id, listOf(livre), "sim, confirmo") }.exceptionOrNull()
        assertTrue(segundaVez is ApiException && segundaVez.message!!.contains("já foi remarcada"))
    }

    @Test fun `viagem inexistente e busca invalida sao tratadas sem quebrar`() {
        val m = motor()
        assertNull(m.detalhes("viagem-que-nao-existe"))
        assertNull(m.embarque("viagem-que-nao-existe"))
        assertTrue(runCatching { m.buscar("cidade-sao-paulo", "cidade-sao-paulo", amanha, 1) }.exceptionOrNull() is ApiException)
    }
}
