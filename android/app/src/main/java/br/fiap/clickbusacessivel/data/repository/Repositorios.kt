package br.fiap.clickbusacessivel.data.repository

import br.fiap.clickbusacessivel.data.mapper.paraModelo
import br.fiap.clickbusacessivel.data.remote.ApiClient
import br.fiap.clickbusacessivel.data.remote.dto.AuthResult
import br.fiap.clickbusacessivel.data.remote.dto.BoardingInfoDto
import br.fiap.clickbusacessivel.data.remote.dto.BookingSummaryDto
import br.fiap.clickbusacessivel.data.remote.dto.ChangeRequest
import br.fiap.clickbusacessivel.data.remote.dto.CityDto
import br.fiap.clickbusacessivel.data.remote.dto.ConfirmationRequest
import br.fiap.clickbusacessivel.data.remote.dto.DraftRequest
import br.fiap.clickbusacessivel.data.remote.dto.LoginRequest
import br.fiap.clickbusacessivel.data.remote.dto.PreferencesRequest
import br.fiap.clickbusacessivel.data.remote.dto.RefundQuote
import br.fiap.clickbusacessivel.data.remote.dto.TicketDto
import br.fiap.clickbusacessivel.data.remote.dto.TripDetailsDto
import br.fiap.clickbusacessivel.data.remote.dto.TripSearchResponse
import br.fiap.clickbusacessivel.data.remote.dto.UserDto
import br.fiap.clickbusacessivel.domain.model.Bilhete
import br.fiap.clickbusacessivel.domain.model.Cidade
import br.fiap.clickbusacessivel.domain.model.DetalheViagem
import br.fiap.clickbusacessivel.domain.model.Embarque
import br.fiap.clickbusacessivel.domain.model.Reserva
import br.fiap.clickbusacessivel.domain.model.Usuario
import br.fiap.clickbusacessivel.domain.model.ViagemOpcao

/**
 * Consulta de viagens, assentos e embarque. Tem duas versoes: [TripsRemotos] (API .NET, modo online)
 * e [TripsLocais] (catalogo dentro do aparelho, modo local — o que o aplicativo usa por padrao).
 */
interface TripsRepository {
    suspend fun cidades(): List<Cidade>
    suspend fun buscar(origem: String, destino: String, data: String, passageiros: Int): Pair<List<ViagemOpcao>, String>
    suspend fun detalhes(viagemId: String): DetalheViagem
    suspend fun embarque(viagemId: String): Embarque
}

/** Conta e sessao. */
interface AuthRepository {
    suspend fun entrar(email: String, senha: String): Usuario
    fun sair()
    fun temSessao(): Boolean
    suspend fun atualizarPreferencias(respostasCurtas: Boolean?, falarEmVozAlta: Boolean?, canal: String?): Usuario
}

/** Compra e gestao de viagens. Toda acao com efeito exige confirmacao explicita. */
interface BookingsRepository {
    suspend fun prepararReserva(viagemId: String, assentos: List<Int>, passageiro: String, chaveIdempotencia: String): Reserva
    suspend fun confirmar(reservaId: String, confirmacao: String): Reserva
    suspend fun minhasViagens(): List<Reserva>
    suspend fun bilhete(reservaId: String): Bilhete
    suspend fun cotacaoCancelamento(reservaId: String): RefundQuote
    suspend fun cancelar(reservaId: String, confirmacao: String): Reserva
    suspend fun remarcar(reservaId: String, novaViagemId: String, assentos: List<Int>, confirmacao: String): Reserva
}

/** Modo online: fala com a API .NET (usado quando o build tem `-PapiBaseUrl=...`). */
class TripsRemotos(private val api: ApiClient) : TripsRepository {

    override suspend fun cidades(): List<Cidade> =
        api.json.decodeFromString<List<CityDto>>(api.get("/api/trips/cities")).map { it.paraModelo() }

    override suspend fun buscar(origem: String, destino: String, data: String, passageiros: Int): Pair<List<ViagemOpcao>, String> {
        val resposta = api.json.decodeFromString<TripSearchResponse>(
            api.get("/api/trips/search", mapOf("origin" to origem, "destination" to destino, "date" to data, "passengers" to passageiros.toString()))
        )
        return resposta.options.map { it.paraModelo() } to resposta.disclaimer
    }

    override suspend fun detalhes(viagemId: String): DetalheViagem =
        api.json.decodeFromString<TripDetailsDto>(api.get("/api/trips/$viagemId")).paraModelo()

    override suspend fun embarque(viagemId: String): Embarque =
        api.json.decodeFromString<BoardingInfoDto>(api.get("/api/trips/$viagemId/boarding")).paraModelo()
}

class AuthRemotos(private val api: ApiClient) : AuthRepository {

    override suspend fun entrar(email: String, senha: String): Usuario {
        val resultado = api.json.decodeFromString<AuthResult>(api.post("/api/auth/login", api.json.encodeToString(LoginRequest(email, senha))))
        api.definirToken(resultado.token)
        return resultado.user.paraModelo()
    }

    override fun sair() = api.definirToken(null)
    override fun temSessao(): Boolean = api.tokenAtual() != null

    override suspend fun atualizarPreferencias(respostasCurtas: Boolean?, falarEmVozAlta: Boolean?, canal: String?): Usuario =
        api.json.decodeFromString<UserDto>(
            api.put("/api/auth/preferences", api.json.encodeToString(PreferencesRequest(respostasCurtas, falarEmVozAlta, canal)), autenticado = true)
        ).paraModelo()
}

class BookingsRemotos(private val api: ApiClient) : BookingsRepository {

    override suspend fun prepararReserva(viagemId: String, assentos: List<Int>, passageiro: String, chaveIdempotencia: String): Reserva =
        api.json.decodeFromString<BookingSummaryDto>(
            api.post("/api/bookings/draft", api.json.encodeToString(DraftRequest(viagemId, assentos, passageiro, chaveIdempotencia, assentos.size)), autenticado = true)
        ).paraModelo()

    override suspend fun confirmar(reservaId: String, confirmacao: String): Reserva =
        api.json.decodeFromString<BookingSummaryDto>(
            api.post("/api/bookings/$reservaId/confirm", api.json.encodeToString(ConfirmationRequest(confirmacao)), autenticado = true)
        ).paraModelo()

    override suspend fun minhasViagens(): List<Reserva> =
        api.json.decodeFromString<List<BookingSummaryDto>>(api.get("/api/bookings/mine", autenticado = true)).map { it.paraModelo() }

    override suspend fun bilhete(reservaId: String): Bilhete =
        api.json.decodeFromString<TicketDto>(api.get("/api/bookings/$reservaId/ticket", autenticado = true)).paraModelo()

    override suspend fun cotacaoCancelamento(reservaId: String): RefundQuote =
        api.json.decodeFromString<RefundQuote>(api.get("/api/bookings/$reservaId/cancel-quote", autenticado = true))

    override suspend fun cancelar(reservaId: String, confirmacao: String): Reserva =
        api.json.decodeFromString<BookingSummaryDto>(
            api.post("/api/bookings/$reservaId/cancel", api.json.encodeToString(ConfirmationRequest(confirmacao)), autenticado = true)
        ).paraModelo()

    override suspend fun remarcar(reservaId: String, novaViagemId: String, assentos: List<Int>, confirmacao: String): Reserva =
        api.json.decodeFromString<BookingSummaryDto>(
            api.post("/api/bookings/$reservaId/change", api.json.encodeToString(ChangeRequest(novaViagemId, assentos, confirmacao)), autenticado = true)
        ).paraModelo()
}
