package br.fiap.clickbusacessivel.data

import br.fiap.clickbusacessivel.data.remote.ApiClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Traducao dos erros da API para mensagens em portugues e sinalizacao de confirmacao obrigatoria. */
class ErrosDaApiTest {

    private val api = ApiClient(baseUrl = "http://localhost")

    @Test
    fun `erro de validacao traz a mensagem do servidor`() {
        val corpo = """{"title":"Não foi possível continuar","detail":"Origem e destino precisam ser diferentes.","status":400,"code":"validacao"}"""
        val erro = api.traduzirErro(400, corpo)
        assertEquals("Origem e destino precisam ser diferentes.", erro.message)
        assertEquals("validacao", erro.code)
        assertFalse(erro.exigeConfirmacao)
    }

    @Test
    fun `confirmacao obrigatoria e sinalizada para a tela pedir de novo`() {
        val corpo = """{"title":"Confirmação necessária","detail":"Para confirmar a compra eu preciso da sua confirmação. Diga: sim, confirmo.","status":428,"code":"confirmacao_obrigatoria"}"""
        val erro = api.traduzirErro(428, corpo)
        assertTrue(erro.exigeConfirmacao)
        assertTrue(erro.message.contains("sim, confirmo"))
    }

    @Test
    fun `sessao expirada tem mensagem propria`() {
        val erro = api.traduzirErro(401, "")
        assertTrue(erro.sessaoExpirada)
        assertEquals("Sua sessão expirou. Entre novamente para continuar.", erro.message)
    }

    @Test
    fun `falha do servidor nao vaza detalhe tecnico`() {
        val corpo = """{"title":"An error occurred","detail":"","status":500}"""
        val erro = api.traducirErroSeNecessario(500, corpo)
        assertTrue(erro.message.contains("falhou agora"))
    }

    @Test
    fun `pedido inexistente usa mensagem simples`() {
        val erro = api.traduzirErro(404, """{"detail":"Nao encontrei esse pedido.","status":404,"code":"nao_encontrado"}""")
        assertEquals("Nao encontrei esse pedido.", erro.message)
        assertEquals("nao_encontrado", erro.code)
    }

    private fun ApiClient.traducirErroSeNecessario(status: Int, corpo: String) = traduzirErro(status, corpo)
}
