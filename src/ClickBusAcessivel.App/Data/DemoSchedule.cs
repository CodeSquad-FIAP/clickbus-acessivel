using ClickBusAcessivel.Domain.Entities;
using Microsoft.EntityFrameworkCore;

namespace ClickBusAcessivel.App.Data;

/// <summary>
/// Grade de viagens do modo de demonstracao, gerada de forma DETERMINISTICA e IDEMPOTENTE
/// (mesma rota + mesmo dia + mesmo horario => mesmo Id, entao nada duplica ao reiniciar).
///
/// Cidades, empresas, duracoes e faixas de preco foram montadas a partir de informacao PUBLICA de
/// rotas rodoviarias brasileiras (paginas publicas de rota e horarios divulgados pelas proprias
/// viações). Nao ha consulta a sistemas internos da ClickBus nem tarifa oficial: horarios e valores
/// sao ilustrativos e mudam no site real a cada dia.
/// </summary>
public static class DemoSchedule
{
    public const int DaysAhead = 7;

    /// <summary>Alias -> (Id, Nome, UF).</summary>
    private static readonly Dictionary<string, (string Id, string Name, string State)> Cidades = new()
    {
        ["sp"] = ("cidade-sao-paulo", "São Paulo", "SP"),
        ["camp"] = ("cidade-campinas", "Campinas", "SP"),
        ["santos"] = ("cidade-santos", "Santos", "SP"),
        ["rib"] = ("cidade-ribeirao-preto", "Ribeirão Preto", "SP"),
        ["sjc"] = ("cidade-sao-jose-dos-campos", "São José dos Campos", "SP"),
        ["sor"] = ("cidade-sorocaba", "Sorocaba", "SP"),
        ["bauru"] = ("cidade-bauru", "Bauru", "SP"),
        ["prud"] = ("cidade-presidente-prudente", "Presidente Prudente", "SP"),
        ["rio"] = ("cidade-rio-de-janeiro", "Rio de Janeiro", "RJ"),
        ["nit"] = ("cidade-niteroi", "Niterói", "RJ"),
        ["petro"] = ("cidade-petropolis", "Petrópolis", "RJ"),
        ["cabofrio"] = ("cidade-cabo-frio", "Cabo Frio", "RJ"),
        ["campos"] = ("cidade-campos-dos-goytacazes", "Campos dos Goytacazes", "RJ"),
        ["jf"] = ("cidade-juiz-de-fora", "Juiz de Fora", "MG"),
        ["bh"] = ("cidade-belo-horizonte", "Belo Horizonte", "MG"),
        ["uber"] = ("cidade-uberlandia", "Uberlândia", "MG"),
        ["gv"] = ("cidade-governador-valadares", "Governador Valadares", "MG"),
        ["mcl"] = ("cidade-montes-claros", "Montes Claros", "MG"),
        ["vit"] = ("cidade-vitoria", "Vitória", "ES"),
        ["cur"] = ("cidade-curitiba", "Curitiba", "PR"),
        ["lon"] = ("cidade-londrina", "Londrina", "PR"),
        ["mar"] = ("cidade-maringa", "Maringá", "PR"),
        ["foz"] = ("cidade-foz-do-iguacu", "Foz do Iguaçu", "PR"),
        ["pg"] = ("cidade-ponta-grossa", "Ponta Grossa", "PR"),
        ["flor"] = ("cidade-florianopolis", "Florianópolis", "SC"),
        ["join"] = ("cidade-joinville", "Joinville", "SC"),
        ["bc"] = ("cidade-balneario-camboriu", "Balneário Camboriú", "SC"),
        ["blu"] = ("cidade-blumenau", "Blumenau", "SC"),
        ["cha"] = ("cidade-chapeco", "Chapecó", "SC"),
        ["poa"] = ("cidade-porto-alegre", "Porto Alegre", "RS"),
        ["cax"] = ("cidade-caxias-do-sul", "Caxias do Sul", "RS"),
        ["pel"] = ("cidade-pelotas", "Pelotas", "RS"),
        ["stm"] = ("cidade-santa-maria", "Santa Maria", "RS"),
        ["sal"] = ("cidade-salvador", "Salvador", "BA"),
        ["pseg"] = ("cidade-porto-seguro", "Porto Seguro", "BA"),
        ["ilh"] = ("cidade-ilheus", "Ilhéus", "BA"),
        ["vdc"] = ("cidade-vitoria-da-conquista", "Vitória da Conquista", "BA"),
        ["fsa"] = ("cidade-feira-de-santana", "Feira de Santana", "BA"),
        ["aju"] = ("cidade-aracaju", "Aracaju", "SE"),
        ["rec"] = ("cidade-recife", "Recife", "PE"),
        ["petr"] = ("cidade-petrolina", "Petrolina", "PE"),
        ["caru"] = ("cidade-caruaru", "Caruaru", "PE"),
        ["mac"] = ("cidade-maceio", "Maceió", "AL"),
        ["nat"] = ("cidade-natal", "Natal", "RN"),
        ["jp"] = ("cidade-joao-pessoa", "João Pessoa", "PB"),
        ["cg"] = ("cidade-campina-grande", "Campina Grande", "PB"),
        ["for"] = ("cidade-fortaleza", "Fortaleza", "CE"),
        ["jdn"] = ("cidade-juazeiro-do-norte", "Juazeiro do Norte", "CE"),
        ["sob"] = ("cidade-sobral", "Sobral", "CE"),
        ["ter"] = ("cidade-teresina", "Teresina", "PI"),
        ["par"] = ("cidade-parnaiba", "Parnaíba", "PI"),
        ["slz"] = ("cidade-sao-luis", "São Luís", "MA"),
        ["imp"] = ("cidade-imperatriz", "Imperatriz", "MA"),
        ["bel"] = ("cidade-belem", "Belém", "PA"),
        ["sant"] = ("cidade-santarem", "Santarém", "PA"),
        ["man"] = ("cidade-manaus", "Manaus", "AM"),
        ["bsb"] = ("cidade-brasilia", "Brasília", "DF"),
        ["goi"] = ("cidade-goiania", "Goiânia", "GO"),
        ["rvd"] = ("cidade-rio-verde", "Rio Verde", "GO"),
        ["cal"] = ("cidade-caldas-novas", "Caldas Novas", "GO"),
        ["cba"] = ("cidade-cuiaba", "Cuiabá", "MT"),
        ["ron"] = ("cidade-rondonopolis", "Rondonópolis", "MT"),
        ["cgd"] = ("cidade-campo-grande", "Campo Grande", "MS"),
        ["dou"] = ("cidade-dourados", "Dourados", "MS"),
        ["cor"] = ("cidade-corumba", "Corumbá", "MS"),
        ["palm"] = ("cidade-palmas", "Palmas", "TO"),
        ["arg"] = ("cidade-araguaina", "Araguaína", "TO"),
    };

    /// <summary>Alias -> nome da empresa (operadoras reais que atuam nessas ligacoes).</summary>
    private static readonly Dictionary<string, string> Empresas = new()
    {
        ["cometa"] = "Viação Cometa",
        ["util"] = "Util",
        ["mil-e-um"] = "Viação 1001",
        ["aguia-branca"] = "Águia Branca",
        ["itapemirim"] = "Itapemirim",
        ["catarinense"] = "Catarinense",
        ["pluma"] = "Pluma Conforto e Turismo",
        ["reunidas"] = "Reunidas",
        ["eucatur"] = "Eucatur",
        ["ouro-e-prata"] = "Ouro e Prata",
        ["expresso-do-sul"] = "Expresso do Sul",
        ["rapido-federal"] = "Rápido Federal",
        ["santa-cruz"] = "Viação Santa Cruz",
        ["andorinha"] = "Andorinha",
        ["guanabara"] = "Guanabara",
        ["progresso"] = "Viação Progresso",
        ["sao-geraldo"] = "São Geraldo",
        ["princesa-do-norte"] = "Princesa do Norte",
        ["pronto-sul"] = "Pronto Sul",
        ["boa-esperanca"] = "Boa Esperança",
        ["real-expresso"] = "Real Expresso",
        ["nordeste"] = "Viação Nordeste",
        ["kaissara"] = "Kaissara",
        ["penha"] = "Viação Penha",
    };

    /// <summary>Partidas do dia por rota: horario, classe e quantos assentos aquele onibus tem.</summary>
    private static readonly (int Hour, int Minute, string ServiceClass, int Seats)[] Partidas =
    {
        (6, 30, "Convencional", 44),
        (8, 0, "Executivo", 40),
        (13, 15, "Convencional", 44),
        (18, 45, "Semi-leito", 36),
        (22, 30, "Leito", 30),
        (23, 40, "Cama", 24)
    };

    /// <summary>Origem, destino, duracao em minutos, preco base (poltrona convencional) e empresas.</summary>
    private static readonly (string Origin, string Destination, int Minutes, decimal BasePrice, string Companies)[] Rotas =
    {
        ("sp", "rio", 375, 189.90m, "cometa,util,mil-e-um"),
        ("sp", "camp", 95, 39.90m, "mil-e-um,cometa"),
        ("sp", "santos", 75, 44.90m, "pronto-sul,cometa"),
        ("sp", "rib", 270, 129.90m, "cometa,expresso-do-sul"),
        ("sp", "sjc", 120, 54.90m, "mil-e-um,pronto-sul"),
        ("sp", "sor", 105, 49.90m, "cometa,pronto-sul"),
        ("sp", "bauru", 300, 139.90m, "cometa,expresso-do-sul"),
        ("sp", "prud", 480, 219.90m, "cometa,expresso-do-sul"),
        ("sp", "cur", 375, 169.90m, "cometa,catarinense,expresso-do-sul"),
        ("sp", "flor", 720, 329.90m, "catarinense,pluma,eucatur"),
        ("sp", "poa", 1080, 449.90m, "eucatur,pluma,expresso-do-sul"),
        ("sp", "bh", 525, 199.90m, "cometa,util,mil-e-um"),
        ("sp", "uber", 600, 259.90m, "cometa,ouro-e-prata"),
        ("sp", "vit", 810, 299.90m, "aguia-branca,itapemirim"),
        ("sp", "bsb", 900, 369.90m, "real-expresso,ouro-e-prata,cometa"),
        ("sp", "goi", 840, 349.90m, "real-expresso,ouro-e-prata"),
        ("sp", "cba", 1200, 429.90m, "andorinha,eucatur"),
        ("sp", "cgd", 900, 389.90m, "andorinha,ouro-e-prata"),
        ("sp", "foz", 960, 429.90m, "pluma,eucatur"),
        ("sp", "lon", 420, 199.90m, "catarinense,eucatur"),
        ("sp", "mar", 480, 229.90m, "catarinense,pluma"),
        ("sp", "sal", 1500, 699.90m, "guanabara,itapemirim"),
        ("sp", "rec", 2160, 899.90m, "guanabara,itapemirim,sao-geraldo"),
        ("sp", "for", 2400, 999.90m, "guanabara,sao-geraldo"),
        ("sp", "bel", 2280, 899.90m, "boa-esperanca,princesa-do-norte"),
        ("sp", "pseg", 1080, 449.90m, "guanabara,aguia-branca"),
        ("camp", "sp", 90, 39.90m, "mil-e-um,cometa"),
        ("camp", "rio", 495, 219.90m, "cometa,util"),
        ("camp", "bh", 540, 209.90m, "cometa,util"),
        ("camp", "cur", 390, 159.90m, "catarinense,cometa"),
        ("camp", "flor", 720, 319.90m, "catarinense,pluma"),
        ("camp", "bsb", 840, 349.90m, "real-expresso"),
        ("camp", "poa", 1080, 439.90m, "eucatur,pluma"),
        ("rio", "sp", 390, 199.90m, "cometa,util,expresso-do-sul"),
        ("rio", "camp", 495, 219.90m, "cometa,util"),
        ("rio", "bh", 380, 165.99m, "cometa,util"),
        ("rio", "vit", 590, 279.90m, "aguia-branca,itapemirim"),
        ("rio", "jf", 150, 89.90m, "util,cometa"),
        ("rio", "petro", 90, 34.90m, "util"),
        ("rio", "cabofrio", 150, 59.90m, "util,mil-e-um"),
        ("rio", "campos", 300, 119.90m, "util,mil-e-um"),
        ("rio", "pseg", 1080, 499.90m, "guanabara,aguia-branca"),
        ("rio", "sal", 1560, 759.90m, "guanabara,itapemirim"),
        ("rio", "cur", 660, 269.90m, "pluma,catarinense"),
        ("rio", "flor", 900, 349.90m, "catarinense,pluma"),
        ("rio", "bsb", 1080, 419.90m, "real-expresso,ouro-e-prata"),
        ("rio", "goi", 1020, 399.90m, "real-expresso"),
        ("rio", "rec", 2100, 869.90m, "guanabara,sao-geraldo"),
        ("rio", "for", 2280, 949.90m, "guanabara"),
        ("bh", "sp", 525, 199.90m, "cometa,util,mil-e-um"),
        ("bh", "rio", 380, 165.99m, "cometa,util"),
        ("bh", "vit", 480, 219.90m, "aguia-branca,itapemirim"),
        ("bh", "bsb", 660, 279.90m, "real-expresso,ouro-e-prata"),
        ("bh", "uber", 300, 139.90m, "cometa,ouro-e-prata"),
        ("bh", "jf", 180, 99.90m, "util,cometa"),
        ("bh", "sal", 1080, 499.90m, "guanabara,itapemirim"),
        ("bh", "gv", 300, 139.90m, "aguia-branca,cometa"),
        ("bh", "mcl", 330, 149.90m, "cometa,ouro-e-prata"),
        ("bh", "campos", 420, 169.90m, "util,mil-e-um"),
        ("vit", "rio", 590, 279.90m, "aguia-branca,itapemirim"),
        ("vit", "bh", 480, 219.90m, "aguia-branca,itapemirim"),
        ("vit", "sal", 900, 399.90m, "aguia-branca,itapemirim"),
        ("vit", "sp", 810, 299.90m, "aguia-branca,itapemirim"),
        ("cur", "sp", 360, 159.90m, "cometa,catarinense"),
        ("cur", "flor", 280, 119.90m, "catarinense,pluma"),
        ("cur", "poa", 570, 229.90m, "eucatur,pluma"),
        ("cur", "foz", 480, 199.90m, "pluma,eucatur"),
        ("cur", "lon", 240, 99.90m, "catarinense,eucatur"),
        ("cur", "mar", 300, 129.90m, "catarinense,pluma"),
        ("cur", "join", 150, 79.90m, "catarinense"),
        ("cur", "bc", 180, 89.90m, "catarinense,pluma"),
        ("cur", "pg", 120, 59.90m, "catarinense"),
        ("cur", "rio", 660, 269.90m, "pluma,catarinense"),
        ("cur", "bsb", 1080, 419.90m, "catarinense,real-expresso"),
        ("flor", "sp", 720, 329.90m, "catarinense,pluma"),
        ("flor", "cur", 280, 119.90m, "catarinense,pluma"),
        ("flor", "poa", 330, 149.90m, "eucatur,pluma"),
        ("flor", "join", 180, 89.90m, "catarinense"),
        ("flor", "bc", 90, 39.90m, "catarinense"),
        ("flor", "blu", 120, 49.90m, "catarinense"),
        ("flor", "cha", 480, 199.90m, "eucatur,pluma"),
        ("poa", "sp", 1080, 449.90m, "eucatur,pluma"),
        ("poa", "cur", 570, 229.90m, "eucatur,pluma"),
        ("poa", "flor", 330, 149.90m, "eucatur,pluma"),
        ("poa", "cax", 120, 54.90m, "eucatur"),
        ("poa", "pel", 240, 99.90m, "eucatur,pluma"),
        ("poa", "stm", 300, 119.90m, "eucatur"),
        ("sal", "pseg", 480, 199.90m, "guanabara,aguia-branca"),
        ("sal", "ilh", 360, 159.90m, "aguia-branca"),
        ("sal", "aju", 300, 139.90m, "guanabara,progresso"),
        ("sal", "mac", 480, 219.90m, "progresso,guanabara"),
        ("sal", "fsa", 120, 59.90m, "guanabara,progresso"),
        ("sal", "vdc", 480, 199.90m, "guanabara,progresso"),
        ("sal", "rec", 660, 279.90m, "guanabara,progresso,sao-geraldo"),
        ("sal", "for", 1020, 429.90m, "guanabara,nordeste"),
        ("sal", "ter", 720, 319.90m, "guanabara,nordeste"),
        ("sal", "sp", 1500, 699.90m, "guanabara,itapemirim"),
        ("sal", "rio", 1560, 759.90m, "guanabara,itapemirim"),
        ("aju", "sal", 300, 139.90m, "guanabara,progresso"),
        ("rec", "for", 720, 299.90m, "guanabara,nordeste,sao-geraldo"),
        ("rec", "mac", 180, 89.90m, "progresso,guanabara"),
        ("rec", "nat", 240, 119.90m, "nordeste,sao-geraldo"),
        ("rec", "jp", 120, 69.90m, "nordeste,sao-geraldo"),
        ("rec", "caru", 130, 49.90m, "progresso"),
        ("rec", "sal", 660, 279.90m, "progresso,sao-geraldo"),
        ("rec", "petr", 700, 289.90m, "progresso,sao-geraldo"),
        ("for", "jdn", 480, 199.90m, "nordeste,guanabara"),
        ("for", "sob", 240, 99.90m, "nordeste"),
        ("for", "nat", 330, 149.90m, "nordeste,sao-geraldo"),
        ("for", "ter", 540, 219.90m, "nordeste,guanabara"),
        ("for", "slz", 780, 329.90m, "nordeste,boa-esperanca"),
        ("for", "rec", 720, 299.90m, "nordeste,sao-geraldo"),
        ("nat", "jp", 195, 89.90m, "nordeste,sao-geraldo"),
        ("nat", "rec", 240, 119.90m, "nordeste,sao-geraldo"),
        ("jp", "cg", 120, 59.90m, "nordeste,progresso"),
        ("mac", "rec", 180, 89.90m, "progresso,guanabara"),
        ("mac", "sal", 480, 219.90m, "progresso,guanabara"),
        ("ter", "par", 330, 139.90m, "nordeste"),
        ("ter", "slz", 420, 189.90m, "nordeste,boa-esperanca"),
        ("slz", "bel", 780, 329.90m, "boa-esperanca,princesa-do-norte"),
        ("slz", "imp", 480, 199.90m, "boa-esperanca,princesa-do-norte"),
        ("slz", "ter", 420, 189.90m, "boa-esperanca,nordeste"),
        ("bel", "sant", 720, 279.90m, "boa-esperanca,nordeste"),
        ("bel", "sp", 2280, 899.90m, "boa-esperanca,princesa-do-norte"),
        ("bsb", "goi", 180, 99.90m, "real-expresso,andorinha"),
        ("bsb", "sp", 900, 369.90m, "real-expresso,ouro-e-prata"),
        ("bsb", "bh", 660, 279.90m, "real-expresso,ouro-e-prata"),
        ("bsb", "rio", 1080, 419.90m, "real-expresso,ouro-e-prata"),
        ("bsb", "cgd", 660, 279.90m, "andorinha,real-expresso"),
        ("bsb", "cba", 660, 279.90m, "andorinha,real-expresso"),
        ("goi", "sp", 840, 349.90m, "real-expresso,ouro-e-prata"),
        ("goi", "bsb", 180, 99.90m, "real-expresso,andorinha"),
        ("goi", "cgd", 720, 299.90m, "andorinha,ouro-e-prata"),
        ("goi", "cba", 600, 259.90m, "andorinha,eucatur"),
        ("goi", "rvd", 240, 99.90m, "andorinha"),
        ("goi", "cal", 150, 69.90m, "andorinha"),
        ("cba", "cgd", 480, 199.90m, "andorinha,eucatur"),
        ("cba", "ron", 210, 89.90m, "andorinha"),
        ("cba", "bsb", 660, 279.90m, "andorinha,real-expresso"),
        ("ron", "cgd", 300, 129.90m, "andorinha,eucatur"),
        ("cgd", "dou", 240, 99.90m, "andorinha,eucatur"),
        ("cgd", "cor", 420, 179.90m, "andorinha"),
        ("cgd", "sp", 900, 389.90m, "andorinha,ouro-e-prata"),
        ("cgd", "cba", 480, 199.90m, "andorinha,eucatur"),
        ("palm", "arg", 480, 199.90m, "real-expresso,boa-esperanca"),
        ("palm", "bsb", 600, 259.90m, "real-expresso"),
        ("palm", "goi", 480, 199.90m, "real-expresso"),
        ("arg", "bel", 600, 249.90m, "boa-esperanca"),
    };

    /// <summary>Quantos assentos o onibus de cada classe tem (usado na grade e nos testes).</summary>
    public static int SeatsFor(string serviceClass)
        => Partidas.FirstOrDefault(p => string.Equals(p.ServiceClass, serviceClass, StringComparison.OrdinalIgnoreCase)).Seats is var s && s > 0 ? s : 44;

    public static IReadOnlyList<City> BuildCities()
        => Cidades.Values.Select(c => new City { Id = c.Id, Name = c.Name, State = c.State }).ToList();

    public static IReadOnlyList<TransportCompany> BuildCompanies()
        => Empresas.Select(e => new TransportCompany { Id = e.Key, Name = e.Value }).ToList();

    /// <summary>Assento ocupado de forma deterministica: a mesma viagem mostra sempre o mesmo mapa.</summary>
    public static bool IsSeatAvailable(string tripId, int seatNumber) => Hash($"{tripId}-{seatNumber}") % 100 >= 35;

    public static IReadOnlyList<Trip> BuildTrips(DateTime todayUtc)
    {
        var trips = new List<Trip>();
        var dia0 = todayUtc.Date;
        for (var d = 0; d < DaysAhead; d++)
        {
            var dia = dia0.AddDays(d);
            foreach (var rota in Rotas)
            {
                var origem = Cidades[rota.Origin];
                var destino = Cidades[rota.Destination];
                var operadoras = rota.Companies.Split(',', StringSplitOptions.RemoveEmptyEntries);
                for (var p = 0; p < Partidas.Length; p++)
                {
                    var partida = Partidas[p];
                    var saida = dia.AddHours(partida.Hour).AddMinutes(partida.Minute);
                    var id = $"viagem-{rota.Origin}-{rota.Destination}-{dia:yyyyMMdd}-{partida.Hour:00}{partida.Minute:00}-{partida.ServiceClass.ToLowerInvariant()}";
                    trips.Add(new Trip
                    {
                        Id = id,
                        CompanyId = operadoras[p % operadoras.Length],
                        OriginCityId = origem.Id,
                        DestinationCityId = destino.Id,
                        Departure = saida,
                        Arrival = saida.AddMinutes(rota.Minutes),
                        PriceBrl = Preco(rota.BasePrice, partida.Hour, partida.ServiceClass, id),
                        ServiceClass = partida.ServiceClass,
                    });
                }
            }
        }
        return trips;
    }

    /// <summary>Preco por classe de poltrona, com adicional noturno e pequena variacao deterministica.</summary>
    private static decimal Preco(decimal basePrice, int hora, string classe, string id)
    {
        var fatorClasse = classe switch
        {
            "Executivo" => 1.15m,
            "Semi-leito" => 1.35m,
            "Leito" => 1.60m,
            "Cama" => 1.90m,
            _ => 1.00m
        };
        var noturno = hora >= 21 || hora < 6 ? 1.08m : 1.00m;
        var variacao = 1m + (Hash(id) % 15 - 7) / 100m;
        var valor = basePrice * fatorClasse * noturno * variacao;
        return Math.Round(valor, 0) - 0.01m;
    }

    /// <summary>Hash estavel (mesmo texto => mesmo numero), sem depender do gerador aleatorio.</summary>
    private static int Hash(string texto)
    {
        unchecked
        {
            var h = 17;
            foreach (var c in texto) h = h * 31 + c;
            return Math.Abs(h % int.MaxValue);
        }
    }

    /// <summary>Insere cidades, empresas, usuario de entrada e a grade dos proximos dias, sem duplicar.</summary>
    public static async Task EnsureSeededAsync(AppDbContext db, DateTime todayUtc, CancellationToken ct = default)
    {
        if (!await db.Cities.AnyAsync(ct))
        {
            db.Cities.AddRange(BuildCities());
            db.Companies.AddRange(BuildCompanies());
            await db.SaveChangesAsync(ct);
        }

        if (!await db.Users.AnyAsync(ct))
        {
            db.Users.Add(new AppUser
            {
                Id = "usuario-demo",
                Email = "demo@exemplo.com",
                DisplayName = "Viajante",
                PasswordHash = ClickBusAcessivel.App.Features.Auth.PasswordHasher.Hash("demo12345"),
                PreferShortAnswers = true,
                SpeakResponsesAloud = true,
                PreferredChannel = "voz"
            });
            await db.SaveChangesAsync(ct);
        }

        var desejadas = BuildTrips(todayUtc);
        var primeiroDia = todayUtc.Date;
        var ultimoDia = primeiroDia.AddDays(DaysAhead);
        var existentes = await db.Trips.Where(t => t.Departure >= primeiroDia && t.Departure < ultimoDia)
                                       .Select(t => t.Id).ToListAsync(ct);
        var conjunto = existentes.ToHashSet();
        var novas = desejadas.Where(t => !conjunto.Contains(t.Id)).ToList();
        if (novas.Count == 0) return;

        // Insercao em lote: sem deteccao automatica de mudancas, o seed de milhares de viagens/assentos
        // fica varias vezes mais rapido (roda uma vez; depois o seed e idempotente e nao faz nada).
        var detectar = db.ChangeTracker.AutoDetectChangesEnabled;
        db.ChangeTracker.AutoDetectChangesEnabled = false;
        db.Trips.AddRange(novas);
        var assentos = new List<Seat>(novas.Count * 36);
        foreach (var trip in novas)
        {
            var classe = trip.ServiceClass.ToLowerInvariant();
            var quantidade = Partidas.First(p => p.ServiceClass.ToLowerInvariant() == classe).Seats;
            for (var n = 1; n <= quantidade; n++)
                assentos.Add(new Seat { Id = $"{trip.Id}-{n:00}", TripId = trip.Id, Number = n, IsAvailable = IsSeatAvailable(trip.Id, n) });
        }
        db.Seats.AddRange(assentos);
        await db.SaveChangesAsync(ct);
        db.ChangeTracker.AutoDetectChangesEnabled = detectar;
    }
}
