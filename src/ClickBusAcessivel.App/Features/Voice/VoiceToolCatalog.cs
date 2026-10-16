using ClickBusAcessivel.Domain.Ports;

namespace ClickBusAcessivel.App.Features.Voice;

/// <summary>
/// Catalogo de ferramentas expostas a conversa. Espelha exatamente os casos de uso implementados na API:
/// o modelo interpreta a intencao, mas quem valida e executa e o backend (nunca o modelo direto).
/// </summary>
public static class VoiceToolCatalog
{
    public static IReadOnlyList<VoiceToolSchema> All() => new List<VoiceToolSchema>
    {
        new("search_trips", "Pesquisa viagens por origem, destino e data.",
            """{"type":"object","properties":{"origin":{"type":"string","description":"Id ou nome da cidade de origem"},"destination":{"type":"string","description":"Id ou nome da cidade de destino"},"date":{"type":"string","description":"Data no formato AAAA-MM-DD"},"passengers":{"type":"integer","minimum":1,"maximum":10}},"required":["origin","destination","date"]}"""),

        new("get_trip_details", "Detalhes e condicoes de uma viagem, incluindo assentos.",
            """{"type":"object","properties":{"trip_id":{"type":"string"}},"required":["trip_id"]}"""),

        new("select_seat", "Verifica se um assento esta livre na viagem informada.",
            """{"type":"object","properties":{"trip_id":{"type":"string"},"seat_number":{"type":"integer"}},"required":["trip_id","seat_number"]}"""),

        new("create_booking_draft", "Prepara a reserva sem cobrar nada. Exige confirmacao depois.",
            """{"type":"object","properties":{"trip_id":{"type":"string"},"seats":{"type":"array","items":{"type":"integer"}},"passenger_name":{"type":"string"},"idempotency_key":{"type":"string","description":"Use o mesmo valor ao repetir a mesma acao"}},"required":["trip_id","seats","passenger_name"]}"""),

        new("confirm_purchase", "Conclui a compra. Somente com confirmacao explicita do passageiro.",
            """{"type":"object","properties":{"booking_id":{"type":"string"},"confirmation":{"type":"string","description":"Fala do passageiro, por exemplo: sim, confirmo"}},"required":["booking_id","confirmation"]}"""),

        new("list_my_trips", "Lista as viagens da pessoa autenticada.",
            """{"type":"object","properties":{}}"""),

        new("get_ticket", "Devolve o bilhete e o codigo da reserva confirmada.",
            """{"type":"object","properties":{"booking_id":{"type":"string"}},"required":["booking_id"]}"""),

        new("change_booking", "Remarca para outra viagem com a mesma origem e destino.",
            """{"type":"object","properties":{"booking_id":{"type":"string"},"new_trip_id":{"type":"string"},"seats":{"type":"array","items":{"type":"integer"}},"confirmation":{"type":"string"}},"required":["booking_id","new_trip_id","seats","confirmation"]}"""),

        new("cancel_booking", "Cancela a reserva seguindo as regras simuladas.",
            """{"type":"object","properties":{"booking_id":{"type":"string"},"confirmation":{"type":"string"}},"required":["booking_id","confirmation"]}"""),

        new("get_boarding_info", "Informacao de embarque: plataforma, portao e orientacao.",
            """{"type":"object","properties":{"trip_id":{"type":"string"}},"required":["trip_id"]}"""),

        new("get_terminal_directions", "Passo a passo ate a plataforma de embarque.",
            """{"type":"object","properties":{"trip_id":{"type":"string"}},"required":["trip_id"]}"""),

        new("request_human_help", "Oferece um caminho de atendimento humano (simulado neste prototipo).",
            """{"type":"object","properties":{"reason":{"type":"string"}},"required":["reason"]}""")
    };
}
