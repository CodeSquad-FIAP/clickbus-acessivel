package br.fiap.clickbusacessivel.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import br.fiap.clickbusacessivel.core.design.AppColors
import br.fiap.clickbusacessivel.core.design.Dimens
import br.fiap.clickbusacessivel.feature.home.HomeScreen
import br.fiap.clickbusacessivel.feature.profile.ProfileScreen
import br.fiap.clickbusacessivel.feature.results.ResultsScreen
import br.fiap.clickbusacessivel.feature.review.ReviewScreen
import br.fiap.clickbusacessivel.feature.search.SearchScreen
import br.fiap.clickbusacessivel.feature.seats.SeatScreen
import br.fiap.clickbusacessivel.feature.ticket.TicketScreen
import br.fiap.clickbusacessivel.feature.trips.MyTripsScreen
import br.fiap.clickbusacessivel.feature.voice.VoiceScreen
import br.fiap.clickbusacessivel.ui.AppViewModel

object Rotas {
    const val INICIO = "inicio"
    const val BUSCA = "busca"
    const val RESULTADOS = "resultados"
    const val ASSENTOS = "assentos"
    const val REVISAO = "revisao"
    const val BILHETE = "bilhete"
    const val VOZ = "voz"
    const val VIAGENS = "viagens"
    const val PERFIL = "perfil"
}

private data class Destino(val rota: String, val rotulo: String, val icone: ImageVector)

private val destinos = listOf(
    Destino(Rotas.INICIO, "Início", Icons.Filled.Home),
    Destino(Rotas.BUSCA, "Buscar", Icons.Filled.Search),
    Destino(Rotas.VOZ, "Voz", Icons.Filled.Mic),
    Destino(Rotas.VIAGENS, "Viagens", Icons.Filled.ConfirmationNumber),
    Destino(Rotas.PERFIL, "Perfil", Icons.Filled.Person)
)

private val titulos = mapOf(
    Rotas.INICIO to "ClickBus Acessível",
    Rotas.BUSCA to "Buscar passagens",
    Rotas.RESULTADOS to "Opções de viagem",
    Rotas.ASSENTOS to "Escolher assento",
    Rotas.REVISAO to "Revisar compra",
    Rotas.BILHETE to "Bilhete e embarque",
    Rotas.VOZ to "Assistente de voz",
    Rotas.VIAGENS to "Minhas viagens",
    Rotas.PERFIL to "Perfil"
)

@Composable
fun AppNavigation(vm: AppViewModel) {
    val nav = rememberNavController()
    val entradaAtual by nav.currentBackStackEntryAsState()
    val rotaAtual = entradaAtual?.destination?.route ?: Rotas.INICIO
    val ehDestinoPrincipal = destinos.any { it.rota == rotaAtual }

    Column(Modifier.fillMaxSize().background(AppColors.SurfaceMuted)) {
        BarraSuperior(
            titulo = titulos[rotaAtual] ?: "ClickBus Acessível",
            aoVoltar = if (!ehDestinoPrincipal) ({ nav.popBackStack() }) else null
        )

        Box(Modifier.weight(1f)) {
            NavHost(navController = nav, startDestination = Rotas.INICIO) {
                composable(Rotas.INICIO) {
                    HomeScreen(
                        vm = vm,
                        aoBuscar = { nav.navigate(Rotas.BUSCA) },
                        aoFalar = { nav.navigate(Rotas.VOZ) },
                        aoVerViagens = { vm.carregarMinhasViagens(); nav.navigate(Rotas.VIAGENS) }
                    )
                }
                composable(Rotas.BUSCA) { SearchScreen(vm) { nav.navigate(Rotas.RESULTADOS) } }
                composable(Rotas.RESULTADOS) {
                    ResultsScreen(vm) { viagemId ->
                        vm.abrirViagem(viagemId)
                        nav.navigate(Rotas.ASSENTOS)
                    }
                }
                composable(Rotas.ASSENTOS) { SeatScreen(vm) { nav.navigate(Rotas.REVISAO) } }
                composable(Rotas.REVISAO) {
                    ReviewScreen(vm) {
                        nav.navigate(Rotas.BILHETE) { popUpTo(Rotas.INICIO) }
                    }
                }
                composable(Rotas.BILHETE) { TicketScreen(vm) { nav.navigate(Rotas.VIAGENS) } }
                composable(Rotas.VOZ) { VoiceScreen(vm) }
                composable(Rotas.VIAGENS) {
                    MyTripsScreen(vm) { viagemId, reservaId ->
                        vm.carregarBilhete(viagemId, reservaId)
                        nav.navigate(Rotas.BILHETE)
                    }
                }
                composable(Rotas.PERFIL) { ProfileScreen(vm) }
            }
        }

        BarraInferior(rotaAtual) { rota ->
            if (rota != rotaAtual) {
                nav.navigate(rota) { popUpTo(Rotas.INICIO) { inclusive = rota == Rotas.INICIO } }
            }
        }
    }
}

@Composable
private fun BarraSuperior(titulo: String, aoVoltar: (() -> Unit)?) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.primary)
            .padding(horizontal = Dimens.space16, vertical = Dimens.space16),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (aoVoltar != null) {
            Box(
                modifier = Modifier
                    .size(Dimens.touchTarget)
                    .testTag("voltar")
                    .clickable(role = Role.Button, onClickLabel = "Voltar", onClick = aoVoltar),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar", tint = MaterialTheme.colorScheme.onPrimary)
            }
            Spacer(Modifier.width(Dimens.space8))
        }
        Text(
            titulo,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onPrimary,
            fontWeight = FontWeight.ExtraBold
        )
    }
}

@Composable
private fun BarraInferior(rotaAtual: String, aoNavegar: (String) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(vertical = Dimens.space4),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        destinos.forEach { destino ->
            val selecionado = destino.rota == rotaAtual
            val cor = if (selecionado) MaterialTheme.colorScheme.primary else AppColors.InkMuted
            Column(
                modifier = Modifier
                    .weight(1f)
                    .height(Dimens.touchTargetLarge)
                    .testTag("nav-${destino.rota}")
                    .clickable(role = Role.Button, onClickLabel = destino.rotulo) { aoNavegar(destino.rota) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(destino.icone, contentDescription = null, tint = cor, modifier = Modifier.size(Dimens.iconMedium))
                Spacer(Modifier.height(Dimens.space2))
                Text(
                    destino.rotulo,
                    style = MaterialTheme.typography.labelSmall,
                    color = cor,
                    fontWeight = if (selecionado) FontWeight.Bold else FontWeight.Normal
                )
            }
        }
    }
}
