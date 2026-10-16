package br.fiap.clickbusacessivel.feature.voice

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import br.fiap.clickbusacessivel.core.design.AppColors
import br.fiap.clickbusacessivel.core.design.Dimens
import br.fiap.clickbusacessivel.core.ui.components.OrbeVoz
import br.fiap.clickbusacessivel.ui.AppViewModel
import br.fiap.clickbusacessivel.voice.EstadoVoz
import kotlinx.coroutines.delay

/**
 * Conversa por voz em tela cheia, com o visual do modo de voz do ChatGPT: fundo preto, um orbe
 * luminoso no centro e quase nada de texto. O orbe E o botao do microfone e muda de cor conforme o
 * estado; acima dele aparece o que a pessoa falou e a resposta do assistente, aparecendo aos poucos.
 * Sem campo de texto; se o microfone falhar, aparecem atalhos tocaveis.
 */
@Composable
fun VoiceScreen(vm: AppViewModel) {
    val estado by vm.voz.estado.collectAsState()
    val falas by vm.voz.transcricao.collectAsState()
    val erro by vm.voz.erro.collectAsState()
    var vozAlta by remember { mutableStateOf(true) }

    val falaDoUsuario = falas.lastOrNull { it.doUsuario }
    val resposta = falas.lastOrNull { !it.doUsuario }
    // Atalhos tocaveis: aparecem quando a conversa esta parada ou quando o microfone falhou —
    // e o caminho sem fala, sem precisar de teclado.
    val mostrarAtalhos = estado == EstadoVoz.DESLIGADO || estado == EstadoVoz.ERRO

    Box(
        Modifier
            .fillMaxSize()
            .background(AppColors.Ink)
            .systemBarsPadding()
            .testTag("tela-voz")
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(horizontal = Dimens.space24, vertical = Dimens.space20),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Topo enxuto: so um botao discreto para limpar a conversa.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                if (falas.isNotEmpty()) {
                    BotaoRedondoEscuro(Icons.Filled.Delete, "Limpar conversa", "botao-limpar") {
                        vm.voz.limparTranscricao()
                    }
                }
            }

            Spacer(Modifier.weight(0.8f))

            // Conversa: texto puro, discreto, sem caixas nem rotulos.
            if (falaDoUsuario != null) {
                Text(
                    falaDoUsuario.texto,
                    color = Color.White.copy(alpha = 0.92f),
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.End,
                    modifier = Modifier.fillMaxWidth().testTag("fala-usuario")
                )
                Spacer(Modifier.height(Dimens.space16))
            }
            Box(Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                if (resposta != null) {
                    TextoDigitando(resposta.texto)
                }
            }

            Spacer(Modifier.weight(1f))

            OrbeVoz(estado = estado, aoTocar = { vm.alternarMicrofone() }, tamanho = 288.dp)
            Spacer(Modifier.height(Dimens.space12))
            Text(
                estado.descricao,
                color = Color.White.copy(alpha = 0.38f),
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("estado-voz")
            )

            if (vm.erroConexao != null) {
                Spacer(Modifier.height(Dimens.space12))
                Text(
                    "Sem conexão com o serviço. Toque para tentar de novo.",
                    color = Color.White.copy(alpha = 0.75f),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .clickable(role = Role.Button) { vm.tentarNovamente() }
                        .testTag("aviso-conexao")
                )
            }

            if (erro != null) {
                Spacer(Modifier.height(Dimens.space12))
                Text(
                    erro!!,
                    color = Color.White.copy(alpha = 0.75f),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(Modifier.weight(1f))

            // Atalhos so quando nao da para falar: mantem a tela limpa no uso normal.
            if (mostrarAtalhos) {
                LazyRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Dimens.space8)) {
                    items(
                        listOf(
                            "Ir de São Paulo para o Rio amanhã",
                            "Minhas viagens",
                            "Onde eu embarco?",
                            "Falar com um atendente"
                        )
                    ) { fala -> ChipEscuro(fala) { vm.processarComando(fala) } }
                }
                Spacer(Modifier.height(Dimens.space16))
            }

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                BotaoRedondoEscuro(
                    icone = if (vozAlta) Icons.Filled.VolumeUp else Icons.Filled.VolumeOff,
                    descricao = if (vozAlta) "Desligar a voz do assistente" else "Ligar a voz do assistente",
                    testTag = "botao-voz-alta"
                ) {
                    vozAlta = !vozAlta
                    vm.alternarFalarEmVozAlta()
                }
                BotaoRedondoClaro(Icons.Filled.Close, "Encerrar a conversa", "botao-encerrar") {
                    vm.voz.parar()
                }
            }
        }
    }
}

/** Resposta do assistente com efeito de "digitando": o texto vai aparecendo aos poucos. */
@Composable
private fun TextoDigitando(texto: String) {
    var visiveis by remember(texto) { mutableIntStateOf(0) }
    LaunchedEffect(texto) {
        visiveis = 0
        val passo = (texto.length / 48).coerceAtLeast(1)
        while (visiveis < texto.length) {
            delay(26)
            visiveis = (visiveis + passo).coerceAtMost(texto.length)
        }
    }
    Text(
        texto.take(visiveis),
        color = Color.White,
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.fillMaxWidth().testTag("resposta-assistente")
    )
}

@Composable
private fun ChipEscuro(texto: String, aoClicar: () -> Unit) {
    Text(
        texto,
        color = Color.White.copy(alpha = 0.92f),
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier
            .heightIn(min = Dimens.touchTarget)
            .clip(RoundedCornerShape(Dimens.radiusPill))
            .background(Color.White.copy(alpha = 0.12f))
            .clickable(role = Role.Button) { aoClicar() }
            .padding(horizontal = Dimens.space16, vertical = Dimens.space12)
    )
}

@Composable
private fun BotaoRedondoEscuro(icone: ImageVector, descricao: String, testTag: String? = null, aoClicar: () -> Unit) {
    Box(
        Modifier
            .size(Dimens.touchTargetLarge)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.14f))
            .clickable(role = Role.Button) { aoClicar() }
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .semantics { contentDescription = descricao },
        contentAlignment = Alignment.Center
    ) {
        Icon(icone, contentDescription = null, tint = Color.White, modifier = Modifier.size(Dimens.iconMedium))
    }
}

@Composable
private fun BotaoRedondoClaro(icone: ImageVector, descricao: String, testTag: String? = null, aoClicar: () -> Unit) {
    Box(
        Modifier
            .size(Dimens.touchTargetLarge)
            .clip(CircleShape)
            .background(Color.White)
            .clickable(role = Role.Button) { aoClicar() }
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .semantics { contentDescription = descricao },
        contentAlignment = Alignment.Center
    ) {
        Icon(icone, contentDescription = null, tint = AppColors.Ink, modifier = Modifier.size(Dimens.iconMedium))
    }
}
