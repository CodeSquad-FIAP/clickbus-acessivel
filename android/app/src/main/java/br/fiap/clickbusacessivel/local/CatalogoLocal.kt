package br.fiap.clickbusacessivel.local

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Catalogo de viagens que vive DENTRO do aplicativo: mesma grade deterministica do servidor
 * (mesma rota + mesmo dia + mesmo horario = mesma viagem) e os mesmos precos por classe.
 * Cidades, operadoras e faixas de preco vem de informacao publica de rotas rodoviarias brasileiras;
 * horarios e valores sao ilustrativos e nao vem de sistemas internos de nenhuma empresa.
 *
 * Nada aqui depende de internet, servidor ou chave: e o que faz o aplicativo funcionar sozinho.
 */
object CatalogoLocal {

    data class CidadeLocal(val id: String, val nome: String, val uf: String) {
        val rotulo: String get() = "$nome/$uf"
    }

    data class PartidaLocal(val hora: Int, val minuto: Int, val classe: String, val assentos: Int)

    data class RotaLocal(val origem: String, val destino: String, val minutos: Int, val precoBase: Double, val operadoras: String)

    /** Alias falado -> cidade. */
    val cidades: Map<String, CidadeLocal> = mapOf(
        "sp" to CidadeLocal("cidade-sao-paulo", "São Paulo", "SP"),
        "camp" to CidadeLocal("cidade-campinas", "Campinas", "SP"),
        "santos" to CidadeLocal("cidade-santos", "Santos", "SP"),
        "rib" to CidadeLocal("cidade-ribeirao-preto", "Ribeirão Preto", "SP"),
        "sjc" to CidadeLocal("cidade-sao-jose-dos-campos", "São José dos Campos", "SP"),
        "sor" to CidadeLocal("cidade-sorocaba", "Sorocaba", "SP"),
        "bauru" to CidadeLocal("cidade-bauru", "Bauru", "SP"),
        "prud" to CidadeLocal("cidade-presidente-prudente", "Presidente Prudente", "SP"),
        "rio" to CidadeLocal("cidade-rio-de-janeiro", "Rio de Janeiro", "RJ"),
        "nit" to CidadeLocal("cidade-niteroi", "Niterói", "RJ"),
        "petro" to CidadeLocal("cidade-petropolis", "Petrópolis", "RJ"),
        "cabofrio" to CidadeLocal("cidade-cabo-frio", "Cabo Frio", "RJ"),
        "campos" to CidadeLocal("cidade-campos-dos-goytacazes", "Campos dos Goytacazes", "RJ"),
        "jf" to CidadeLocal("cidade-juiz-de-fora", "Juiz de Fora", "MG"),
        "bh" to CidadeLocal("cidade-belo-horizonte", "Belo Horizonte", "MG"),
        "uber" to CidadeLocal("cidade-uberlandia", "Uberlândia", "MG"),
        "gv" to CidadeLocal("cidade-governador-valadares", "Governador Valadares", "MG"),
        "mcl" to CidadeLocal("cidade-montes-claros", "Montes Claros", "MG"),
        "vit" to CidadeLocal("cidade-vitoria", "Vitória", "ES"),
        "cur" to CidadeLocal("cidade-curitiba", "Curitiba", "PR"),
        "lon" to CidadeLocal("cidade-londrina", "Londrina", "PR"),
        "mar" to CidadeLocal("cidade-maringa", "Maringá", "PR"),
        "foz" to CidadeLocal("cidade-foz-do-iguacu", "Foz do Iguaçu", "PR"),
        "pg" to CidadeLocal("cidade-ponta-grossa", "Ponta Grossa", "PR"),
        "flor" to CidadeLocal("cidade-florianopolis", "Florianópolis", "SC"),
        "join" to CidadeLocal("cidade-joinville", "Joinville", "SC"),
        "bc" to CidadeLocal("cidade-balneario-camboriu", "Balneário Camboriú", "SC"),
        "blu" to CidadeLocal("cidade-blumenau", "Blumenau", "SC"),
        "cha" to CidadeLocal("cidade-chapeco", "Chapecó", "SC"),
        "poa" to CidadeLocal("cidade-porto-alegre", "Porto Alegre", "RS"),
        "cax" to CidadeLocal("cidade-caxias-do-sul", "Caxias do Sul", "RS"),
        "pel" to CidadeLocal("cidade-pelotas", "Pelotas", "RS"),
        "stm" to CidadeLocal("cidade-santa-maria", "Santa Maria", "RS"),
        "sal" to CidadeLocal("cidade-salvador", "Salvador", "BA"),
        "pseg" to CidadeLocal("cidade-porto-seguro", "Porto Seguro", "BA"),
        "ilh" to CidadeLocal("cidade-ilheus", "Ilhéus", "BA"),
        "vdc" to CidadeLocal("cidade-vitoria-da-conquista", "Vitória da Conquista", "BA"),
        "fsa" to CidadeLocal("cidade-feira-de-santana", "Feira de Santana", "BA"),
        "aju" to CidadeLocal("cidade-aracaju", "Aracaju", "SE"),
        "rec" to CidadeLocal("cidade-recife", "Recife", "PE"),
        "petr" to CidadeLocal("cidade-petrolina", "Petrolina", "PE"),
        "caru" to CidadeLocal("cidade-caruaru", "Caruaru", "PE"),
        "mac" to CidadeLocal("cidade-maceio", "Maceió", "AL"),
        "nat" to CidadeLocal("cidade-natal", "Natal", "RN"),
        "jp" to CidadeLocal("cidade-joao-pessoa", "João Pessoa", "PB"),
        "cg" to CidadeLocal("cidade-campina-grande", "Campina Grande", "PB"),
        "for" to CidadeLocal("cidade-fortaleza", "Fortaleza", "CE"),
        "jdn" to CidadeLocal("cidade-juazeiro-do-norte", "Juazeiro do Norte", "CE"),
        "sob" to CidadeLocal("cidade-sobral", "Sobral", "CE"),
        "ter" to CidadeLocal("cidade-teresina", "Teresina", "PI"),
        "par" to CidadeLocal("cidade-parnaiba", "Parnaíba", "PI"),
        "slz" to CidadeLocal("cidade-sao-luis", "São Luís", "MA"),
        "imp" to CidadeLocal("cidade-imperatriz", "Imperatriz", "MA"),
        "bel" to CidadeLocal("cidade-belem", "Belém", "PA"),
        "sant" to CidadeLocal("cidade-santarem", "Santarém", "PA"),
        "man" to CidadeLocal("cidade-manaus", "Manaus", "AM"),
        "bsb" to CidadeLocal("cidade-brasilia", "Brasília", "DF"),
        "goi" to CidadeLocal("cidade-goiania", "Goiânia", "GO"),
        "rvd" to CidadeLocal("cidade-rio-verde", "Rio Verde", "GO"),
        "cal" to CidadeLocal("cidade-caldas-novas", "Caldas Novas", "GO"),
        "cba" to CidadeLocal("cidade-cuiaba", "Cuiabá", "MT"),
        "ron" to CidadeLocal("cidade-rondonopolis", "Rondonópolis", "MT"),
        "cgd" to CidadeLocal("cidade-campo-grande", "Campo Grande", "MS"),
        "dou" to CidadeLocal("cidade-dourados", "Dourados", "MS"),
        "cor" to CidadeLocal("cidade-corumba", "Corumbá", "MS"),
        "palm" to CidadeLocal("cidade-palmas", "Palmas", "TO"),
        "arg" to CidadeLocal("cidade-araguaina", "Araguaína", "TO"),
    )

    /** Alias -> nome da operadora. */
    val empresas: Map<String, String> = mapOf(
        "cometa" to "Viação Cometa",
        "util" to "Util",
        "mil-e-um" to "Viação 1001",
        "aguia-branca" to "Águia Branca",
        "itapemirim" to "Itapemirim",
        "catarinense" to "Catarinense",
        "pluma" to "Pluma Conforto e Turismo",
        "reunidas" to "Reunidas",
        "eucatur" to "Eucatur",
        "ouro-e-prata" to "Ouro e Prata",
        "expresso-do-sul" to "Expresso do Sul",
        "rapido-federal" to "Rápido Federal",
        "santa-cruz" to "Viação Santa Cruz",
        "andorinha" to "Andorinha",
        "guanabara" to "Guanabara",
        "progresso" to "Viação Progresso",
        "sao-geraldo" to "São Geraldo",
        "princesa-do-norte" to "Princesa do Norte",
        "pronto-sul" to "Pronto Sul",
        "boa-esperanca" to "Boa Esperança",
        "real-expresso" to "Real Expresso",
        "nordeste" to "Viação Nordeste",
        "kaissara" to "Kaissara",
        "penha" to "Viação Penha",
    )

    /** Partidas do dia: horario, classe e quantos assentos aquele onibus tem. */
    val partidas: List<PartidaLocal> = listOf(
        PartidaLocal(6, 30, "Convencional", 44),
        PartidaLocal(8, 0, "Executivo", 40),
        PartidaLocal(13, 15, "Convencional", 44),
        PartidaLocal(18, 45, "Semi-leito", 36),
        PartidaLocal(22, 30, "Leito", 30),
        PartidaLocal(23, 40, "Cama", 24),
    )

    /** Rotas: origem, destino, duracao em minutos, preco base (convencional) e operadoras. */
    val rotas: List<RotaLocal> = listOf(
        RotaLocal("sp", "rio", 375, 189.90, "cometa,util,mil-e-um"),
        RotaLocal("sp", "camp", 95, 39.90, "mil-e-um,cometa"),
        RotaLocal("sp", "santos", 75, 44.90, "pronto-sul,cometa"),
        RotaLocal("sp", "rib", 270, 129.90, "cometa,expresso-do-sul"),
        RotaLocal("sp", "sjc", 120, 54.90, "mil-e-um,pronto-sul"),
        RotaLocal("sp", "sor", 105, 49.90, "cometa,pronto-sul"),
        RotaLocal("sp", "bauru", 300, 139.90, "cometa,expresso-do-sul"),
        RotaLocal("sp", "prud", 480, 219.90, "cometa,expresso-do-sul"),
        RotaLocal("sp", "cur", 375, 169.90, "cometa,catarinense,expresso-do-sul"),
        RotaLocal("sp", "flor", 720, 329.90, "catarinense,pluma,eucatur"),
        RotaLocal("sp", "poa", 1080, 449.90, "eucatur,pluma,expresso-do-sul"),
        RotaLocal("sp", "bh", 525, 199.90, "cometa,util,mil-e-um"),
        RotaLocal("sp", "uber", 600, 259.90, "cometa,ouro-e-prata"),
        RotaLocal("sp", "vit", 810, 299.90, "aguia-branca,itapemirim"),
        RotaLocal("sp", "bsb", 900, 369.90, "real-expresso,ouro-e-prata,cometa"),
        RotaLocal("sp", "goi", 840, 349.90, "real-expresso,ouro-e-prata"),
        RotaLocal("sp", "cba", 1200, 429.90, "andorinha,eucatur"),
        RotaLocal("sp", "cgd", 900, 389.90, "andorinha,ouro-e-prata"),
        RotaLocal("sp", "foz", 960, 429.90, "pluma,eucatur"),
        RotaLocal("sp", "lon", 420, 199.90, "catarinense,eucatur"),
        RotaLocal("sp", "mar", 480, 229.90, "catarinense,pluma"),
        RotaLocal("sp", "sal", 1500, 699.90, "guanabara,itapemirim"),
        RotaLocal("sp", "rec", 2160, 899.90, "guanabara,itapemirim,sao-geraldo"),
        RotaLocal("sp", "for", 2400, 999.90, "guanabara,sao-geraldo"),
        RotaLocal("sp", "bel", 2280, 899.90, "boa-esperanca,princesa-do-norte"),
        RotaLocal("sp", "pseg", 1080, 449.90, "guanabara,aguia-branca"),
        RotaLocal("camp", "sp", 90, 39.90, "mil-e-um,cometa"),
        RotaLocal("camp", "rio", 495, 219.90, "cometa,util"),
        RotaLocal("camp", "bh", 540, 209.90, "cometa,util"),
        RotaLocal("camp", "cur", 390, 159.90, "catarinense,cometa"),
        RotaLocal("camp", "flor", 720, 319.90, "catarinense,pluma"),
        RotaLocal("camp", "bsb", 840, 349.90, "real-expresso"),
        RotaLocal("camp", "poa", 1080, 439.90, "eucatur,pluma"),
        RotaLocal("rio", "sp", 390, 199.90, "cometa,util,expresso-do-sul"),
        RotaLocal("rio", "camp", 495, 219.90, "cometa,util"),
        RotaLocal("rio", "bh", 380, 165.99, "cometa,util"),
        RotaLocal("rio", "vit", 590, 279.90, "aguia-branca,itapemirim"),
        RotaLocal("rio", "jf", 150, 89.90, "util,cometa"),
        RotaLocal("rio", "petro", 90, 34.90, "util"),
        RotaLocal("rio", "cabofrio", 150, 59.90, "util,mil-e-um"),
        RotaLocal("rio", "campos", 300, 119.90, "util,mil-e-um"),
        RotaLocal("rio", "pseg", 1080, 499.90, "guanabara,aguia-branca"),
        RotaLocal("rio", "sal", 1560, 759.90, "guanabara,itapemirim"),
        RotaLocal("rio", "cur", 660, 269.90, "pluma,catarinense"),
        RotaLocal("rio", "flor", 900, 349.90, "catarinense,pluma"),
        RotaLocal("rio", "bsb", 1080, 419.90, "real-expresso,ouro-e-prata"),
        RotaLocal("rio", "goi", 1020, 399.90, "real-expresso"),
        RotaLocal("rio", "rec", 2100, 869.90, "guanabara,sao-geraldo"),
        RotaLocal("rio", "for", 2280, 949.90, "guanabara"),
        RotaLocal("bh", "sp", 525, 199.90, "cometa,util,mil-e-um"),
        RotaLocal("bh", "rio", 380, 165.99, "cometa,util"),
        RotaLocal("bh", "vit", 480, 219.90, "aguia-branca,itapemirim"),
        RotaLocal("bh", "bsb", 660, 279.90, "real-expresso,ouro-e-prata"),
        RotaLocal("bh", "uber", 300, 139.90, "cometa,ouro-e-prata"),
        RotaLocal("bh", "jf", 180, 99.90, "util,cometa"),
        RotaLocal("bh", "sal", 1080, 499.90, "guanabara,itapemirim"),
        RotaLocal("bh", "gv", 300, 139.90, "aguia-branca,cometa"),
        RotaLocal("bh", "mcl", 330, 149.90, "cometa,ouro-e-prata"),
        RotaLocal("bh", "campos", 420, 169.90, "util,mil-e-um"),
        RotaLocal("vit", "rio", 590, 279.90, "aguia-branca,itapemirim"),
        RotaLocal("vit", "bh", 480, 219.90, "aguia-branca,itapemirim"),
        RotaLocal("vit", "sal", 900, 399.90, "aguia-branca,itapemirim"),
        RotaLocal("vit", "sp", 810, 299.90, "aguia-branca,itapemirim"),
        RotaLocal("cur", "sp", 360, 159.90, "cometa,catarinense"),
        RotaLocal("cur", "flor", 280, 119.90, "catarinense,pluma"),
        RotaLocal("cur", "poa", 570, 229.90, "eucatur,pluma"),
        RotaLocal("cur", "foz", 480, 199.90, "pluma,eucatur"),
        RotaLocal("cur", "lon", 240, 99.90, "catarinense,eucatur"),
        RotaLocal("cur", "mar", 300, 129.90, "catarinense,pluma"),
        RotaLocal("cur", "join", 150, 79.90, "catarinense"),
        RotaLocal("cur", "bc", 180, 89.90, "catarinense,pluma"),
        RotaLocal("cur", "pg", 120, 59.90, "catarinense"),
        RotaLocal("cur", "rio", 660, 269.90, "pluma,catarinense"),
        RotaLocal("cur", "bsb", 1080, 419.90, "catarinense,real-expresso"),
        RotaLocal("flor", "sp", 720, 329.90, "catarinense,pluma"),
        RotaLocal("flor", "cur", 280, 119.90, "catarinense,pluma"),
        RotaLocal("flor", "poa", 330, 149.90, "eucatur,pluma"),
        RotaLocal("flor", "join", 180, 89.90, "catarinense"),
        RotaLocal("flor", "bc", 90, 39.90, "catarinense"),
        RotaLocal("flor", "blu", 120, 49.90, "catarinense"),
        RotaLocal("flor", "cha", 480, 199.90, "eucatur,pluma"),
        RotaLocal("poa", "sp", 1080, 449.90, "eucatur,pluma"),
        RotaLocal("poa", "cur", 570, 229.90, "eucatur,pluma"),
        RotaLocal("poa", "flor", 330, 149.90, "eucatur,pluma"),
        RotaLocal("poa", "cax", 120, 54.90, "eucatur"),
        RotaLocal("poa", "pel", 240, 99.90, "eucatur,pluma"),
        RotaLocal("poa", "stm", 300, 119.90, "eucatur"),
        RotaLocal("sal", "pseg", 480, 199.90, "guanabara,aguia-branca"),
        RotaLocal("sal", "ilh", 360, 159.90, "aguia-branca"),
        RotaLocal("sal", "aju", 300, 139.90, "guanabara,progresso"),
        RotaLocal("sal", "mac", 480, 219.90, "progresso,guanabara"),
        RotaLocal("sal", "fsa", 120, 59.90, "guanabara,progresso"),
        RotaLocal("sal", "vdc", 480, 199.90, "guanabara,progresso"),
        RotaLocal("sal", "rec", 660, 279.90, "guanabara,progresso,sao-geraldo"),
        RotaLocal("sal", "for", 1020, 429.90, "guanabara,nordeste"),
        RotaLocal("sal", "ter", 720, 319.90, "guanabara,nordeste"),
        RotaLocal("sal", "sp", 1500, 699.90, "guanabara,itapemirim"),
        RotaLocal("sal", "rio", 1560, 759.90, "guanabara,itapemirim"),
        RotaLocal("aju", "sal", 300, 139.90, "guanabara,progresso"),
        RotaLocal("rec", "for", 720, 299.90, "guanabara,nordeste,sao-geraldo"),
        RotaLocal("rec", "mac", 180, 89.90, "progresso,guanabara"),
        RotaLocal("rec", "nat", 240, 119.90, "nordeste,sao-geraldo"),
        RotaLocal("rec", "jp", 120, 69.90, "nordeste,sao-geraldo"),
        RotaLocal("rec", "caru", 130, 49.90, "progresso"),
        RotaLocal("rec", "sal", 660, 279.90, "progresso,sao-geraldo"),
        RotaLocal("rec", "petr", 700, 289.90, "progresso,sao-geraldo"),
        RotaLocal("for", "jdn", 480, 199.90, "nordeste,guanabara"),
        RotaLocal("for", "sob", 240, 99.90, "nordeste"),
        RotaLocal("for", "nat", 330, 149.90, "nordeste,sao-geraldo"),
        RotaLocal("for", "ter", 540, 219.90, "nordeste,guanabara"),
        RotaLocal("for", "slz", 780, 329.90, "nordeste,boa-esperanca"),
        RotaLocal("for", "rec", 720, 299.90, "nordeste,sao-geraldo"),
        RotaLocal("nat", "jp", 195, 89.90, "nordeste,sao-geraldo"),
        RotaLocal("nat", "rec", 240, 119.90, "nordeste,sao-geraldo"),
        RotaLocal("jp", "cg", 120, 59.90, "nordeste,progresso"),
        RotaLocal("mac", "rec", 180, 89.90, "progresso,guanabara"),
        RotaLocal("mac", "sal", 480, 219.90, "progresso,guanabara"),
        RotaLocal("ter", "par", 330, 139.90, "nordeste"),
        RotaLocal("ter", "slz", 420, 189.90, "nordeste,boa-esperanca"),
        RotaLocal("slz", "bel", 780, 329.90, "boa-esperanca,princesa-do-norte"),
        RotaLocal("slz", "imp", 480, 199.90, "boa-esperanca,princesa-do-norte"),
        RotaLocal("slz", "ter", 420, 189.90, "boa-esperanca,nordeste"),
        RotaLocal("bel", "sant", 720, 279.90, "boa-esperanca,nordeste"),
        RotaLocal("bel", "sp", 2280, 899.90, "boa-esperanca,princesa-do-norte"),
        RotaLocal("bsb", "goi", 180, 99.90, "real-expresso,andorinha"),
        RotaLocal("bsb", "sp", 900, 369.90, "real-expresso,ouro-e-prata"),
        RotaLocal("bsb", "bh", 660, 279.90, "real-expresso,ouro-e-prata"),
        RotaLocal("bsb", "rio", 1080, 419.90, "real-expresso,ouro-e-prata"),
        RotaLocal("bsb", "cgd", 660, 279.90, "andorinha,real-expresso"),
        RotaLocal("bsb", "cba", 660, 279.90, "andorinha,real-expresso"),
        RotaLocal("goi", "sp", 840, 349.90, "real-expresso,ouro-e-prata"),
        RotaLocal("goi", "bsb", 180, 99.90, "real-expresso,andorinha"),
        RotaLocal("goi", "cgd", 720, 299.90, "andorinha,ouro-e-prata"),
        RotaLocal("goi", "cba", 600, 259.90, "andorinha,eucatur"),
        RotaLocal("goi", "rvd", 240, 99.90, "andorinha"),
        RotaLocal("goi", "cal", 150, 69.90, "andorinha"),
        RotaLocal("cba", "cgd", 480, 199.90, "andorinha,eucatur"),
        RotaLocal("cba", "ron", 210, 89.90, "andorinha"),
        RotaLocal("cba", "bsb", 660, 279.90, "andorinha,real-expresso"),
        RotaLocal("ron", "cgd", 300, 129.90, "andorinha,eucatur"),
        RotaLocal("cgd", "dou", 240, 99.90, "andorinha,eucatur"),
        RotaLocal("cgd", "cor", 420, 179.90, "andorinha"),
        RotaLocal("cgd", "sp", 900, 389.90, "andorinha,ouro-e-prata"),
        RotaLocal("cgd", "cba", 480, 199.90, "andorinha,eucatur"),
        RotaLocal("palm", "arg", 480, 199.90, "real-expresso,boa-esperanca"),
        RotaLocal("palm", "bsb", 600, 259.90, "real-expresso"),
        RotaLocal("palm", "goi", 480, 199.90, "real-expresso"),
        RotaLocal("arg", "bel", 600, 249.90, "boa-esperanca"),
    )

    /** Quantos dias de grade o app gera a partir de hoje. */
    const val DIAS = 7

    private val fatorClasse = mapOf("Executivo" to 1.15, "Semi-leito" to 1.35, "Leito" to 1.60, "Cama" to 1.90)

    fun assentosDaClasse(classe: String): Int =
        partidas.firstOrNull { it.classe.equals(classe, ignoreCase = true) }?.assentos ?: 44

    /** Assento ocupado de forma deterministica: a mesma viagem mostra sempre o mesmo mapa. */
    fun assentoLivre(viagemId: String, numero: Int): Boolean = abs(hash("$viagemId-$numero") % Int.MAX_VALUE) % 100 >= 35

    /** Hash estavel, igual ao do servidor (mesmo texto => mesmo numero). */
    internal fun hash(texto: String): Int {
        var h = 17
        for (c in texto) h = h * 31 + c.code
        return h
    }

    private fun preco(base: Double, hora: Int, classe: String, id: String): Double {
        val classeFator = fatorClasse[classe] ?: 1.0
        val noturno = if (hora >= 21 || hora < 6) 1.08 else 1.00
        val variacao = 1.0 + (abs(hash(id) % Int.MAX_VALUE) % 15 - 7) / 100.0
        val valor = base * classeFator * noturno * variacao
        return valor.roundToInt() - 0.01
    }

    fun idDaViagem(origemAlias: String, destinoAlias: String, dia: LocalDate, partida: PartidaLocal): String =
        "viagem-$origemAlias-$destinoAlias-${"%04d%02d%02d".format(dia.year, dia.monthValue, dia.dayOfMonth)}-${"%02d%02d".format(partida.hora, partida.minuto)}-${partida.classe.lowercase()}"

    /** Gera a grade dos proximos dias (mesma conta do servidor, sem duplicar nada). */
    fun viagens(dias: List<LocalDate>): List<ViagemLocal> {
        val lista = ArrayList<ViagemLocal>(dias.size * rotas.size * partidas.size)
        for (dia in dias) {
            for (rota in rotas) {
                val operadoras = rota.operadoras.split(",").filter { it.isNotBlank() }
                for ((indice, partida) in partidas.withIndex()) {
                    val saida = LocalDateTime.of(dia, LocalTime.of(partida.hora, partida.minuto))
                    val id = idDaViagem(rota.origem, rota.destino, dia, partida)
                    lista.add(
                        ViagemLocal(
                            id = id,
                            operadora = empresas[operadoras[indice % operadoras.size]] ?: "Operadora",
                            origem = cidades[rota.origem] ?: continue,
                            destino = cidades[rota.destino] ?: continue,
                            saida = saida,
                            chegada = saida.plusMinutes(rota.minutos.toLong()),
                            classe = partida.classe,
                            preco = preco(rota.precoBase, partida.hora, partida.classe, id),
                            assentos = partida.assentos
                        )
                    )
                }
            }
        }
        return lista
    }
}

/** Uma viagem da grade local (equivalente ao que a API devolvia). */
data class ViagemLocal(
    val id: String,
    val operadora: String,
    val origem: CatalogoLocal.CidadeLocal,
    val destino: CatalogoLocal.CidadeLocal,
    val saida: LocalDateTime,
    val chegada: LocalDateTime,
    val classe: String,
    val preco: Double,
    val assentos: Int
) {
    val duracaoMinutos: Long get() = java.time.Duration.between(saida, chegada).toMinutes()
}
