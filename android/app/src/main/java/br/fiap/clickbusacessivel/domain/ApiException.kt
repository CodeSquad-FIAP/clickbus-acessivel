package br.fiap.clickbusacessivel.domain

/**
 * Erro vindo da API no formato RFC 7807. `code` permite que a tela reaja de forma especifica —
 * em especial `confirmacao_obrigatoria` (HTTP 428), que pede confirmacao explicita.
 * O corpo original fica guardado para que a camada de voz possa ler a resposta da ferramenta.
 */
class ApiException(
    override val message: String,
    val code: String? = null,
    val status: Int = 0,
    val corpo: String? = null
) : Exception(message) {

    val exigeConfirmacao: Boolean get() = code == "confirmacao_obrigatoria" || status == 428
    val sessaoExpirada: Boolean get() = status == 401
    val semConexao: Boolean get() = status == 0
}
