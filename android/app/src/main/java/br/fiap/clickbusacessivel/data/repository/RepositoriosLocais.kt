package br.fiap.clickbusacessivel.data.repository

import android.content.Context
import br.fiap.clickbusacessivel.data.remote.dto.RefundQuote
import br.fiap.clickbusacessivel.domain.ApiException
import br.fiap.clickbusacessivel.domain.model.Bilhete
import br.fiap.clickbusacessivel.domain.model.Cidade
import br.fiap.clickbusacessivel.domain.model.DetalheViagem
import br.fiap.clickbusacessivel.domain.model.Embarque
import br.fiap.clickbusacessivel.domain.model.Reserva
import br.fiap.clickbusacessivel.domain.model.Usuario
import br.fiap.clickbusacessivel.domain.model.ViagemOpcao
import br.fiap.clickbusacessivel.local.MotorLocal
import java.time.LocalDate

/**
 * Modo local (padrao): nenhuma chamada de rede. Catalogo, assentos, compra, bilhete, embarque,
 * remarcacao e cancelamento rodam dentro do aparelho, com as mesmas regras da API.
 */
class TripsLocais(private val motor: MotorLocal) : TripsRepository {

    override suspend fun cidades(): List<Cidade> = motor.cidades()

    override suspend fun buscar(origem: String, destino: String, data: String, passageiros: Int): Pair<List<ViagemOpcao>, String> =
        motor.buscar(origem, destino, runCatching { LocalDate.parse(data) }.getOrDefault(LocalDate.now()), passageiros) to
            "Rotas, horários e valores de referência para teste do aplicativo."

    override suspend fun detalhes(viagemId: String): DetalheViagem =
        motor.detalhes(viagemId) ?: throw ApiException("Não encontrei essa viagem.", "regra_local", 404)

    override suspend fun embarque(viagemId: String): Embarque =
        motor.embarque(viagemId) ?: throw ApiException("Não encontrei informação de embarque para essa viagem.", "regra_local", 404)
}

/**
 * Conta local: e uma conta de uso no proprio aparelho (nome, e-mail e preferencias), sem servidor.
 * Serve para o app abrir com um perfil e guardar as preferencias de voz.
 */
class AuthLocais(context: Context) : AuthRepository {

    private val prefs = context.applicationContext.getSharedPreferences("clickbus_local", Context.MODE_PRIVATE)

    override suspend fun entrar(email: String, senha: String): Usuario {
        val limpo = email.trim()
        if (!limpo.contains("@") || limpo.length < 5)
            throw ApiException("Informe um e-mail válido para entrar.", "regra_local", 400)
        if (senha.trim().length < 4)
            throw ApiException("A senha precisa de pelo menos 4 caracteres.", "regra_local", 400)

        val nome = prefs.getString("nome", null)
            ?: limpo.substringBefore("@").replaceFirstChar { it.uppercase() }.ifBlank { "Viajante" }
        val usuario = Usuario(id = "local", email = limpo, nome = nome, canalPreferido = prefs.getString("canal", "voz") ?: "voz")
        prefs.edit().putString("email", limpo).putString("nome", usuario.nome).apply()
        return usuario
    }

    override fun sair() = prefs.edit().remove("email").apply()
    override fun temSessao(): Boolean = !prefs.getString("email", null).isNullOrBlank()

    override suspend fun atualizarPreferencias(respostasCurtas: Boolean?, falarEmVozAlta: Boolean?, canal: String?): Usuario {
        val alteracoes = prefs.edit()
        if (canal != null) alteracoes.putString("canal", canal)
        if (respostasCurtas != null) alteracoes.putBoolean("respostasCurtas", respostasCurtas)
        if (falarEmVozAlta != null) alteracoes.putBoolean("falarEmVozAlta", falarEmVozAlta)
        alteracoes.apply()
        return Usuario(
            id = "local",
            email = prefs.getString("email", "") ?: "",
            nome = prefs.getString("nome", "Viajante") ?: "Viajante",
            canalPreferido = prefs.getString("canal", "voz") ?: "voz"
        )
    }
}

class BookingsLocais(private val motor: MotorLocal) : BookingsRepository {

    override suspend fun prepararReserva(viagemId: String, assentos: List<Int>, passageiro: String, chaveIdempotencia: String): Reserva =
        motor.criarRascunho(viagemId, assentos, passageiro)

    override suspend fun confirmar(reservaId: String, confirmacao: String): Reserva =
        motor.confirmar(reservaId, confirmacao)

    override suspend fun minhasViagens(): List<Reserva> = motor.minhas()

    override suspend fun bilhete(reservaId: String): Bilhete =
        motor.bilhete(reservaId) ?: throw ApiException("Esse bilhete ainda não existe: conclua a compra primeiro.", "regra_local", 404)

    override suspend fun cotacaoCancelamento(reservaId: String): RefundQuote {
        val cotacao = motor.cotacaoNumeros(reservaId)
        return RefundQuote(
            feeRate = cotacao.percentual,
            feeBrl = cotacao.taxa,
            refundBrl = cotacao.reembolso,
            explanation = cotacao.explicacao
        )
    }

    override suspend fun cancelar(reservaId: String, confirmacao: String): Reserva =
        motor.cancelar(reservaId, confirmacao)

    override suspend fun remarcar(reservaId: String, novaViagemId: String, assentos: List<Int>, confirmacao: String): Reserva =
        motor.remarcar(reservaId, novaViagemId, assentos, confirmacao)
}
