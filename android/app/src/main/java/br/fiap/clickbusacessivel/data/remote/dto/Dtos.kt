package br.fiap.clickbusacessivel.data.remote.dto

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

// ---------- viagens ----------
@Serializable
data class CityDto(val id: String, val name: String, val state: String = "", val label: String = "")

@Serializable
data class TripOptionDto(
    val tripId: String, val company: String = "", val origin: String = "", val destination: String = "",
    val departureDate: String = "", val departureTime: String = "", val arrivalTime: String = "",
    val durationLabel: String = "", val priceBrl: Double = 0.0, val priceLabel: String = "",
    val availableSeats: Int = 0, val serviceClass: String = ""
)

@Serializable
data class TripSearchResponse(
    val source: String = "", val simulated: Boolean = true, val count: Int = 0,
    val options: List<TripOptionDto> = emptyList(), val disclaimer: String = ""
)

@Serializable
data class SeatOptionDto(val number: Int, val isAvailable: Boolean = true, val label: String = "")

@Serializable
data class TripDetailsDto(
    val tripId: String, val company: String = "", val origin: String = "", val destination: String = "",
    val departureLabel: String = "", val arrivalLabel: String = "", val priceBrl: Double = 0.0,
    val priceLabel: String = "", val serviceClass: String = "", val seats: List<SeatOptionDto> = emptyList(),
    val conditions: List<String> = emptyList(), val disclaimer: String = ""
)

@Serializable
data class BoardingInfoDto(
    val tripId: String, val status: String = "", val platform: String = "", val gate: String = "",
    val boardingStartsAt: String = "", val instructions: String = "", val updatedAtLabel: String = "",
    val source: String = "", val simulated: Boolean = true, val disclaimer: String = ""
)

// ---------- conta ----------
@Serializable
data class UserDto(
    val id: String, val email: String = "", val displayName: String = "",
    val preferShortAnswers: Boolean = false, val speakResponsesAloud: Boolean = true,
    val preferredChannel: String = "voz"
)

@Serializable
data class AuthResult(val token: String, val expiresAt: String = "", val user: UserDto)

@Serializable
data class LoginRequest(val email: String, val password: String)

@Serializable
data class PreferencesRequest(
    val preferShortAnswers: Boolean? = null, val speakResponsesAloud: Boolean? = null,
    val preferredChannel: String? = null
)

// ---------- reservas ----------
@Serializable
data class BookingSummaryDto(
    val bookingId: String, val status: String = "", val statusLabel: String = "", val tripId: String = "",
    val company: String = "", val origin: String = "", val destination: String = "",
    val departureLabel: String = "", val durationLabel: String = "", val seats: List<Int> = emptyList(),
    val totalPriceBrl: Double = 0.0, val priceLabel: String = "", val confirmationCode: String? = null,
    val paymentIsSimulated: Boolean = true, val changeAvailable: Boolean = false, val refundLabel: String? = null,
    val createdAtLabel: String = "", val nextStep: String = "", val disclaimer: String = ""
)

@Serializable
data class TicketDto(
    val bookingId: String, val code: String = "", val qrImageDataUri: String = "", val tripLabel: String = "",
    val passenger: String = "", val departureLabel: String = "", val seats: List<Int> = emptyList(),
    val boardingHint: String = "", val disclaimer: String = ""
)

@Serializable
data class RefundQuote(
    val feeRate: Double = 0.0, val feeBrl: Double = 0.0, val refundBrl: Double = 0.0, val explanation: String = ""
)

@Serializable
data class DraftRequest(
    val tripId: String, val seats: List<Int>, val passengerName: String,
    val idempotencyKey: String? = null, val passengers: Int? = null
)

@Serializable
data class ConfirmationRequest(val confirmation: String)

@Serializable
data class ChangeRequest(val newTripId: String, val seats: List<Int>, val confirmation: String)

// ---------- voz ----------
@Serializable
data class VoiceToolSchema(val name: String, val description: String = "", val parametersJson: String = "")

@Serializable
data class VoiceSessionDto(
    val mode: String = "simulado", val simulated: Boolean = true, val ephemeralKey: String? = null,
    val expiresAt: String? = null, val model: String = "", val voice: String = "", val instructions: String = "",
    val callsUrl: String = "", val tools: List<VoiceToolSchema> = emptyList(), val disclaimer: String = ""
)

@Serializable
data class ToolCallRequest(val name: String, val arguments: String)

@Serializable
data class ToolCallResponse(
    val name: String = "", val ok: Boolean = false, val errorCode: String? = null,
    val errorMessage: String? = null, val data: JsonElement? = null
)

@Serializable
data class ProblemDetails(val title: String = "", val detail: String = "", val status: Int = 0, val code: String? = null)

/** Pedido de um turno da conversa por voz (o contexto volta e vai de novo a cada turno). */
@Serializable
data class InterpretarRequest(val texto: String, val contexto: String? = null)

/** Resposta do servidor: o que falar, o que a tela deve fazer e o contexto atualizado. */
@Serializable
data class InterpretarResponseDto(
    val fala: String = "", val acao: String = "nenhuma", val ok: Boolean = true,
    val contexto: String? = null, val origemId: String? = null, val destinoId: String? = null,
    val data: String? = null, val passageiros: Int? = null,
    val viagemId: String? = null, val reservaId: String? = null, val assentos: List<Int> = emptyList()
)

/** Resposta da transcricao no servidor: sem chave configurada, `disponivel` vem falso. */
@Serializable
data class TranscricaoResponseDto(val disponivel: Boolean = false, val texto: String? = null)

/** Como a voz esta configurada no servidor (qual cerebro e se ha transcricao gratuita). */
@Serializable
data class VoiceStatusDto(val mode: String = "simulado", val simulated: Boolean = true, val cerebro: String = "regras", val transcricao: Boolean = false)
