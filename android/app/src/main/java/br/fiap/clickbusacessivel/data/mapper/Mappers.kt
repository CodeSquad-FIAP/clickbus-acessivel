package br.fiap.clickbusacessivel.data.mapper

import br.fiap.clickbusacessivel.data.remote.dto.BoardingInfoDto
import br.fiap.clickbusacessivel.data.remote.dto.BookingSummaryDto
import br.fiap.clickbusacessivel.data.remote.dto.CityDto
import br.fiap.clickbusacessivel.data.remote.dto.RefundQuote
import br.fiap.clickbusacessivel.data.remote.dto.SeatOptionDto
import br.fiap.clickbusacessivel.data.remote.dto.TicketDto
import br.fiap.clickbusacessivel.data.remote.dto.TripDetailsDto
import br.fiap.clickbusacessivel.data.remote.dto.TripOptionDto
import br.fiap.clickbusacessivel.data.remote.dto.UserDto
import br.fiap.clickbusacessivel.data.remote.dto.VoiceSessionDto
import br.fiap.clickbusacessivel.data.remote.dto.InterpretarResponseDto
import br.fiap.clickbusacessivel.domain.model.Assento
import br.fiap.clickbusacessivel.domain.model.Bilhete
import br.fiap.clickbusacessivel.domain.model.Cidade
import br.fiap.clickbusacessivel.domain.model.CotacaoCancelamento
import br.fiap.clickbusacessivel.domain.model.DetalheViagem
import br.fiap.clickbusacessivel.domain.model.Embarque
import br.fiap.clickbusacessivel.domain.model.EsquemaFerramenta
import br.fiap.clickbusacessivel.domain.model.Reserva
import br.fiap.clickbusacessivel.domain.model.RespostaInterpretada
import br.fiap.clickbusacessivel.domain.model.SessaoVoz
import br.fiap.clickbusacessivel.domain.model.Usuario
import br.fiap.clickbusacessivel.domain.model.ViagemOpcao

fun CityDto.paraModelo() = Cidade(id = id, nome = name, rotulo = label.ifBlank { "$name/$state" })

fun TripOptionDto.paraModelo() = ViagemOpcao(
    id = tripId, viaacao = company, origem = origin, destino = destination, data = departureDate,
    partida = departureTime, chegada = arrivalTime, duracao = durationLabel, preco = priceBrl,
    precoLabel = priceLabel, assentosLivres = availableSeats, classe = serviceClass
,
    paradas = when (serviceClass) {
        "Convencional" -> 1
        "Executivo" -> 0
        else -> 0
    })

fun SeatOptionDto.paraModelo() = Assento(numero = number, disponivel = isAvailable)

fun TripDetailsDto.paraModelo() = DetalheViagem(
    id = tripId, viaacao = company, origem = origin, destino = destination, partidaLabel = departureLabel,
    chegadaLabel = arrivalLabel, preco = priceBrl, precoLabel = priceLabel, classe = serviceClass,
    assentos = seats.map { it.paraModelo() }, condicoes = conditions, aviso = disclaimer
)

fun BookingSummaryDto.paraModelo() = Reserva(
    id = bookingId, status = status, statusLabel = statusLabel, viagemId = tripId, origem = origin,
    destino = destination, partidaLabel = departureLabel, duracao = durationLabel, assentos = seats, precoLabel = priceLabel,
    codigo = confirmationCode, pagamentoSimulado = paymentIsSimulated, podeRemarcar = changeAvailable,
    reembolsoLabel = refundLabel, proximoPasso = nextStep, aviso = disclaimer
)

fun TicketDto.paraModelo() = Bilhete(
    reservaId = bookingId, codigo = code, qrDataUri = qrImageDataUri, trajeto = tripLabel,
    passageiro = passenger, partidaLabel = departureLabel, assentos = seats,
    dicaEmbarque = boardingHint, aviso = disclaimer
)

fun BoardingInfoDto.paraModelo() = Embarque(
    viagemId = tripId, situacao = status, plataforma = platform, portao = gate,
    inicioEmbarque = boardingStartsAt, instrucoes = instructions, atualizadoEm = updatedAtLabel,
    simulado = simulated, aviso = disclaimer
)

fun UserDto.paraModelo() = Usuario(id = id, email = email, nome = displayName, canalPreferido = preferredChannel)

fun VoiceSessionDto.paraModelo() = SessaoVoz(
    modo = mode, simulada = simulated, chaveEfemera = ephemeralKey, modelo = model, voz = voice,
    instrucoes = instructions, urlDeChamadas = callsUrl, ferramentas = tools.map { it.name }, aviso = disclaimer,
                esquemas = tools.map { EsquemaFerramenta(it.name, it.description, it.parametersJson) },
)

fun RefundQuote.paraModelo(emReais: (Double) -> String) = CotacaoCancelamento(
    taxaPercentual = (feeRate * 100).toInt(),
    taxaLabel = emReais(feeBrl),
    reembolsoLabel = emReais(refundBrl),
    explicacao = explanation
)

fun InterpretarResponseDto.paraModelo() = RespostaInterpretada(
    fala = fala, acao = acao, ok = ok, contexto = contexto,
    origemId = origemId, destinoId = destinoId, data = data, passageiros = passageiros,
    viagemId = viagemId, reservaId = reservaId, assentos = assentos
)
