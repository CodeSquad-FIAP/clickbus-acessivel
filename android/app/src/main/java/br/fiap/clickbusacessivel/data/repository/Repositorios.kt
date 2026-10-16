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

/** Consulta de viagens, assentos e embarque (adaptador substituivel por API autorizada). */
class TripsRepository(private val api: ApiClient) {

    suspend fun cidades(): List<Cidade> =
        api.json.decodeFromString<List<CityDto>>(api.get("/api/trips/cities")).map { it.paraModelo() }

    suspend fun buscar(origem: String, destino: String, data: String, passageiros: Int): Pair<List<ViagemOpcao>, String> {
        val resposta = api.json.decodeFromString<TripSearchResponse>(
            api.get(
                "/api/trips/search",
                mapOf(
                    "origin" to origem,
                    "destination" to destino,
                    "date" to data,
                    "passengers" to passageiros.toString()
                )
            )
        )
        return resposta.options.map { it.paraModelo() } to resposta.disclaimer
    }

    suspend fun detalhes(viagemId: String): DetalheViagem =
        api.json.decodeFromString<TripDetailsDto>(api.get("/api/trips/$viagemId")).paraModelo()

    suspend fun embarque(viagemId: String): Embarque =
        api.json.decodeFromString<BoardingInfoDto>(api.get("/api/trips/$viagemId/boarding")).paraModelo()
}

/** Conta e sessao (token JWT guardado apenas em memoria). */
class AuthRepository(private val api: ApiClient) {

    suspend fun entrar(email: String, senha: String): Usuario {
        val resultado = api.json.decodeFromString<AuthResult>(
            api.post("/api/auth/login", api.json.encodeToString(LoginRequest(email, senha)))
        )
        api.definirToken(resultado.token)
        return resultado.user.paraModelo()
    }

    fun sair() = api.definirToken(null)
    fun temSessao(): Boolean = api.tokenAtual() != null

    suspend fun atualizarPreferencias(
        respostasCurtas: Boolean?,
        falarEmVozAlta: Boolean?,
        canal: String?
    ): Usuario = api.json.decodeFromString<UserDto>(
        api.put(
            "/api/auth/preferences",
            api.json.encodeToString(PreferencesRequest(respostasCurtas, falarEmVozAlta, canal)),
            autenticado = true
        )
    ).paraModelo()
}

/** Compra e gestao de viagens. Toda acao com efeito exige confirmacao explicita no servidor. */
class BookingsRepository(private val api: ApiClient) {

    suspend fun prepararReserva(
        viagemId: String,
        assentos: List<Int>,
        passageiro: String,
        chaveIdempotencia: String
    ): Reserva = api.json.decodeFromString<BookingSummaryDto>(
        api.post(
            "/api/bookings/draft",
            api.json.encodeToString(DraftRequest(viagemId, assentos, passageiro, chaveIdempotencia, assentos.size)),
            autenticado = true
        )
    ).paraModelo()

    suspend fun confirmar(reservaId: String, confirmacao: String): Reserva =
        api.json.decodeFromString<BookingSummaryDto>(
            api.post(
                "/api/bookings/$reservaId/confirm",
                api.json.encodeToString(ConfirmationRequest(confirmacao)),
                autenticado = true
            )
        ).paraModelo()

    suspend fun minhasViagens(): List<Reserva> =
        api.json.decodeFromString<List<BookingSummaryDto>>(api.get("/api/bookings/mine", autenticado = true))
            .map { it.paraModelo() }

    suspend fun bilhete(reservaId: String): Bilhete =
        api.json.decodeFromString<TicketDto>(api.get("/api/bookings/$reservaId/ticket", autenticado = true))
            .paraModelo()

    suspend fun cotacaoCancelamento(reservaId: String): RefundQuote =
        api.json.decodeFromString<RefundQuote>(api.get("/api/bookings/$reservaId/cancel-quote", autenticado = true))

    suspend fun cancelar(reservaId: String, confirmacao: String): Reserva =
        api.json.decodeFromString<BookingSummaryDto>(
            api.post(
                "/api/bookings/$reservaId/cancel",
                api.json.encodeToString(ConfirmationRequest(confirmacao)),
                autenticado = true
            )
        ).paraModelo()

    suspend fun remarcar(reservaId: String, novaViagemId: String, assentos: List<Int>, confirmacao: String): Reserva =
        api.json.decodeFromString<BookingSummaryDto>(
            api.post(
                "/api/bookings/$reservaId/change",
                api.json.encodeToString(ChangeRequest(novaViagemId, assentos, confirmacao)),
                autenticado = true
            )
        ).paraModelo()
}
