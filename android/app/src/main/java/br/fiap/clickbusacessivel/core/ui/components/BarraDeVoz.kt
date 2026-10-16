package br.fiap.clickbusacessivel.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.fiap.clickbusacessivel.core.design.AppColors
import br.fiap.clickbusacessivel.core.design.Dimens
import br.fiap.clickbusacessivel.ui.AppViewModel
import br.fiap.clickbusacessivel.voice.EstadoVoz

/**
 * Camada de voz persistente: aparece nas telas de navegacao (resultados, busca, viagens, perfil)
 * mostrando em que pe a conversa esta e mantendo o microfone a um toque. A conversa NUNCA reinicia
 * ao trocar de tela — o controle vive na aplicacao, nao na tela.
 */
@Composable
fun BarraDeVoz(vm: AppViewModel, aoAbrirConversa: () -> Unit, modifier: Modifier = Modifier) {
    val estado by vm.voz.estado.collectAsState()
    val transcricao by vm.voz.transcricao.collectAsState()
    val ultima = transcricao.lastOrNull()
    val ligado = estado != EstadoVoz.DESLIGADO

    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Dimens.space16))
            .background(AppColors.DarkSurface)
            .clickable(role = Role.Button, onClickLabel = "Abrir a conversa por voz") { aoAbrirConversa() }
            .padding(horizontal = Dimens.space12, vertical = Dimens.space8)
            .testTag("barra-voz"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(corDoEstado(estado)))
        Spacer(Modifier.width(Dimens.space8))
        Column(Modifier.weight(1f)) {
            Text(
                if (ligado) estado.descricao else "Toque para falar com o assistente",
                color = Color.White,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("barra-voz-estado")
            )
            if (ultima != null) {
                Text(
                    (if (ultima.doUsuario) "Você: " else "Assistente: ") + ultima.texto,
                    color = Color.White.copy(alpha = 0.72f),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.width(Dimens.space8))
        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space4), verticalAlignment = Alignment.CenterVertically) {
            IconeDaBarra(
                if (estado == EstadoVoz.OUVINDO) Icons.Filled.MicOff else Icons.Filled.Mic,
                if (estado == EstadoVoz.OUVINDO) "Silenciar o microfone" else "Falar agora",
                "barra-voz-microfone"
            ) { vm.alternarMicrofone() }
            if (ligado) {
                IconeDaBarra(Icons.Filled.Close, "Encerrar a conversa", "barra-voz-encerrar") { vm.voz.parar() }
            }
        }
    }
}

@Composable
private fun IconeDaBarra(
    icone: androidx.compose.ui.graphics.vector.ImageVector,
    descricao: String,
    testTag: String,
    aoClicar: () -> Unit
) {
    Box(
        Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.14f))
            .clickable(role = Role.Button, onClickLabel = descricao) { aoClicar() }
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Icon(icone, contentDescription = descricao, tint = Color.White, modifier = Modifier.size(22.dp))
    }
}

/** Cor do ponto de estado: roxo ouvindo, magenta falando, ambar processando, vermelho erro. */
private fun corDoEstado(estado: EstadoVoz): Color = when (estado) {
    EstadoVoz.OUVINDO -> Color(0xFFA528FF)      // roxo ClickBus
    EstadoVoz.FALANDO -> Color(0xFFED145B)      // magenta FIAP
    EstadoVoz.PROCESSANDO -> Color(0xFFFFC24B)
    EstadoVoz.CONECTANDO -> Color(0xFF7C4DFF)
    EstadoVoz.ERRO -> AppColors.Error
    EstadoVoz.DESLIGADO -> Color(0xFF9AA3AD)
}

/** Sobe a barra quando a conversa esta em andamento, para dar o feedback sem poluir. */
@Composable
fun EspacoBarraDeVoz() = Spacer(Modifier.height(72.dp))
