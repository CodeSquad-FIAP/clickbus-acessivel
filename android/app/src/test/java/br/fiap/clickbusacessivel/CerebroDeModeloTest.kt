package br.fiap.clickbusacessivel

import br.fiap.clickbusacessivel.data.repository.VoiceLocal
import br.fiap.clickbusacessivel.local.ArmazemDeReservas
import br.fiap.clickbusacessivel.local.CerebroDeModelo
import br.fiap.clickbusacessivel.local.ContextoLocal
import br.fiap.clickbusacessivel.local.GeradorDeQr
import br.fiap.clickbusacessivel.local.MotorLocal
import br.fiap.clickbusacessivel.local.ProvedorDeModelo
import br.fiap.clickbusacessivel.local.ReservaLocal
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * O entendimento por modelo nao pode virar um risco: o modelo so reescreve a fala, o motor local
 * executa e fala os numeros, e uma compra NUNCA se conclui por causa do modelo.
 */
class CerebroDeModeloTest {

    private class Memoria : ArmazemDeReservas {
        private var reservas: List<ReservaLocal> = emptyList()
        override fun ler() = reservas
        override fun salvar(reservas: List<ReservaLocal>) { this.reservas = reservas }
    }

    private class ProvedorFalso(private val resposta: String?) : ProvedorDeModelo {
        var chamadas = 0
        override suspend fun responder(sistema: String, fala: String): String? {
            chamadas++
            return resposta
        }
    }

    private val motor = MotorLocal(Memoria(), GeradorDeQr { "data:image/png;base64,x" })

    private fun voz(respostaDoModelo: String?) = VoiceLocal(
        motor = motor,
        cerebro = CerebroDeModelo(ProvedorFalso(respostaDoModelo)),
        modeloAtivo = { respostaDoModelo != null }
    )

    @Test fun `fala livre e reescrita pelo modelo e executada de verdade no aparelho`() = runBlocking {
        val repo = voz("""{"frase":"quero uma passagem de São Paulo para o Rio amanhã"}""")
        val resposta = repo.interpretar("me vê um ônibus pro Rio saindo de SP amanhã cedo", null)

        assertEquals("resultados", resposta.acao)
        assertTrue(resposta.fala.contains("opções"))
        assertEquals("cidade-sao-paulo", resposta.origemId)
        assertEquals("cidade-rio-de-janeiro", resposta.destinoId)
        // o conteudo falado vem do motor local, com dados reais
        assertTrue(resposta.fala.contains("R$"))
    }

    @Test fun `sem chave (provedor nulo) as regras respondem a fala original`() = runBlocking {
        val repo = voz(null)
        val resposta = repo.interpretar("quero uma passagem de São Paulo para o Rio amanhã", null)
        assertEquals("resultados", resposta.acao)
        assertTrue(resposta.fala.contains("opções"))
    }

    @Test fun `resposta estranha do modelo nao e usada`() = runBlocking {
        val repo = voz("Desculpe, não entendi o que você quis dizer sobre a viagem toda, poderia repetir por favor?")
        val resposta = repo.interpretar("quero uma passagem de São Paulo para o Rio amanhã", null)
        assertEquals("resultados", resposta.acao)
    }

    @Test fun `modelo nunca conclui compra sem a frase exata da pessoa`() = runBlocking {
        // o modelo tenta transformar "pode fechar, quero comprar essa" em confirmacao
        val repo = voz("""{"frase":"sim, confirmo"}""")

        val busca = repo.interpretar("quero uma passagem de São Paulo para o Rio amanhã", null)
        var contexto = ContextoLocal.ler(busca.contexto).copy(filtros = "")
        val escolha = repo.interpretar("quero a primeira", contexto.serializar())
        contexto = ContextoLocal.ler(escolha.contexto)

        val tentativa = repo.interpretar("pode fechar, quero comprar essa", contexto.serializar())
        assertEquals("revisao", tentativa.acao)
        assertEquals("Rascunho: ainda não comprado", motor.minhas().first().statusLabel)

        // e com a frase exata a compra conclui
        val contextoDoPreparo = ContextoLocal.ler(tentativa.contexto)
        val confirma = repo.interpretar("sim, confirmo", contextoDoPreparo.serializar())
        assertTrue(confirma.fala.contains("Compra confirmada"))
    }

    @Test fun `limpeza da resposta descarta lixo e mantem frases boas`() {
        val cerebro = CerebroDeModelo(ProvedorFalso(null))
        assertNull(cerebro.limpar(""))
        assertNull(cerebro.limpar("{\"frase\":\"\"}"))
        assertNull(cerebro.limpar("a".repeat(400)))
        assertEquals("quero a primeira", cerebro.limpar("""{"frase":"quero a primeira"}"""))
        assertEquals("só as diretas", cerebro.limpar("só as diretas"))
    }

    @Test fun `prompt leva o estado da conversa e a data de hoje`() {
        val cerebro = CerebroDeModelo(ProvedorFalso(null), hoje = { java.time.LocalDate.of(2026, 10, 16) })
        val texto = cerebro.instrucoes(ContextoLocal(origemId = "cidade-sao-paulo", destinoId = "cidade-rio-de-janeiro", data = "2026-10-17"))
        assertTrue(texto.contains("2026-10-16"))
        assertTrue(texto.contains("cidade-sao-paulo"))
        assertTrue(texto.contains("fala livre") || texto.contains("Reescreva"))
        assertFalse(texto.contains("sim, confirmo") && !texto.contains("fechado, pode confirmar"))
    }
}
