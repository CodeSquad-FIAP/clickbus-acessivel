package br.fiap.clickbusacessivel.data

import br.fiap.clickbusacessivel.data.remote.ApiClient
import br.fiap.clickbusacessivel.data.repository.BookingsRepository
import br.fiap.clickbusacessivel.data.repository.TripsRepository
import br.fiap.clickbusacessivel.data.repository.VoiceRepository
import br.fiap.clickbusacessivel.domain.ApiException
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicReference

/**
 * Testes de contrato do app com a API, usando um motor HTTP falso: nenhuma rede, nenhuma chave,
 * nenhum backend ligado. Cobrem o caminho mais delicado — a recusa por falta de confirmacao.
 */
class RepositoriosTest {

    private fun api(status: Int, corpo: String, captura: AtomicReference<String?>? = null): ApiClient {
        val motor = MockEngine { requisicao ->
            captura?.set(requisicao.headers[HttpHeaders.Authorization])
            respond(
                content = corpo,
                status = HttpStatusCode.fromValue(status),
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }
        return ApiClient(baseUrl = "http://teste.local", motor = motor)
    }

    @Test
    fun `busca de viagens devolve opcoes mapeadas`() = runTest {
        val json = """
        {"source":"demonstracao","simulated":true,"count":1,"disclaimer":"Dados de demonstração: horários sintéticos.",
         "options":[{"tripId":"viagem-1","company":"Viação Horizonte (fictícia)","origin":"São Paulo/SP","destination":"Rio de Janeiro/RJ",
         "departureDate":"16/10/2026","departureTime":"06:30","arrivalTime":"12:30","durationLabel":"6h00","priceBrl":189.9,
         "priceLabel":"R$ 189,90","availableSeats":34,"serviceClass":"Convencional"}]}
        """.trimIndent()

        val (opcoes, aviso) = TripsRepository(api(200, json)).buscar("cidade-sao-paulo", "cidade-rio-de-janeiro", "2026-10-16", 1)

        assertEquals(1, opcoes.size)
        assertEquals("viagem-1", opcoes.first().id)
        assertEquals("São Paulo/SP", opcoes.first().origem)
        assertEquals(189.9, opcoes.first().preco, 0.001)
        assertTrue(aviso.contains("demonstração"))
    }

    @Test
    fun `token da sessao vai no cabecalho das rotas autenticadas`() = runTest {
        val capturado = AtomicReference<String?>(null)
        val json = """[{"bookingId":"b1","status":"Confirmed","statusLabel":"Compra confirmada (simulada)","tripId":"t1",
                       "origin":"A","destination":"B","departureLabel":"16/10/2026 às 06:30","durationLabel":"6h00","seats":[3],
                       "totalPriceBrl":189.9,"priceLabel":"R$ 189,90","confirmationCode":"CB123","paymentIsSimulated":true,
                       "changeAvailable":true,"createdAtLabel":"15/10 às 21:00","nextStep":"Bilhete disponível.","disclaimer":"Compra simulada."}]"""

        val api = api(200, json, capturado)
        api.definirToken("token-de-teste")
        val reservas = BookingsRepository(api).minhasViagens()

        assertEquals("Bearer token-de-teste", capturado.get())
        assertEquals(1, reservas.size)
        assertEquals("CB123", reservas.first().codigo)
    }

    @Test
    fun `recusa por falta de confirmacao vira erro explicito na tela`() = runTest {
        val json = """{"title":"Confirmação necessária","detail":"Entendi um \"sim\" genérico. Para confirmar a compra eu preciso de um \"sim, confirmo\".","status":428,"code":"confirmacao_obrigatoria"}"""
        val api = api(428, json).also { it.definirToken("t") }

        val erro = assertThrows(ApiException::class.java) {
            kotlinx.coroutines.runBlocking { BookingsRepository(api).confirmar("b1", "tá") }
        }
        assertTrue(erro.exigeConfirmacao)
        assertTrue(erro.message.contains("sim, confirmo"))
    }

    @Test
    fun `ferramenta recusada pelo servidor volta como resultado, nao como queda de rede`() = runTest {
        val json = """{"name":"cancel_booking","ok":false,"errorCode":"confirmacao_obrigatoria",
                       "errorMessage":"Para cancelar a viagem eu preciso de um \"sim, confirmo\".","data":null}"""
        val api = api(428, json).also { it.definirToken("t") }

        val resultado = VoiceRepository(api).executarFerramenta("cancel_booking", """{"booking_id":"b1","confirmation":"sim"}""")

        assertFalse(resultado.ok)
        assertEquals("cancel_booking", resultado.nome)
        assertTrue(resultado.mensagemErro!!.contains("sim, confirmo"))
    }

    @Test
    fun `ferramenta bem sucedida devolve os dados reais`() = runTest {
        val json = """{"name":"search_trips","ok":true,"errorCode":null,"errorMessage":null,
                       "data":{"source":"demonstracao","count":5,"options":[]}}"""
        val api = api(200, json).also { it.definirToken("t") }

        val resultado = VoiceRepository(api).executarFerramenta("search_trips", """{"origin":"a"}""")

        assertTrue(resultado.ok)
        assertTrue(resultado.dados.contains("\"count\":5"))
    }

    @Test
    fun `sessao de voz simulada nao expoe credencial`() = runTest {
        val json = """{"mode":"simulado","simulated":true,"ephemeralKey":null,"model":"mock-local","voice":"voz-simulada",
                       "instructions":"","callsUrl":"","tools":[{"name":"search_trips","description":"","parametersJson":"{}"}],
                       "disclaimer":"Modo simulado: nenhuma chave está configurada."}"""
        val api = api(200, json).also { it.definirToken("t") }

        val sessao = VoiceRepository(api).criarSessao()

        assertTrue(sessao.simulada)
        assertEquals(null, sessao.chaveEfemera)
        assertEquals(listOf("search_trips"), sessao.ferramentas)
    }

    @Test
    fun `erro de rede vira mensagem clara para a pessoa`() = runTest {
        val motor = MockEngine { throw java.io.IOException("sem rede") }
        val api = ApiClient(baseUrl = "http://teste.local", motor = motor)

        val erro = assertThrows(ApiException::class.java) {
            kotlinx.coroutines.runBlocking { TripsRepository(api).cidades() }
        }
        assertTrue(erro.semConexao)
        assertTrue(erro.message.contains("Sem conexão"))
    }
}
