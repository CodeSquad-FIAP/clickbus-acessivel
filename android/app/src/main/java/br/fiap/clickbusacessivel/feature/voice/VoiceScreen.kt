package br.fiap.clickbusacessivel.feature.voice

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import br.fiap.clickbusacessivel.core.design.AppColors
import br.fiap.clickbusacessivel.core.design.Dimens
import br.fiap.clickbusacessivel.core.ui.components.BotaoPrincipal
import br.fiap.clickbusacessivel.core.ui.components.BotaoSecundario
import br.fiap.clickbusacessivel.core.ui.components.CabecalhoSecao
import br.fiap.clickbusacessivel.core.ui.components.CampoTexto
import br.fiap.clickbusacessivel.core.ui.components.Cartao
import br.fiap.clickbusacessivel.core.ui.components.FaixaAviso
import br.fiap.clickbusacessivel.core.ui.components.TipoAviso
import br.fiap.clickbusacessivel.ui.AppViewModel
import br.fiap.clickbusacessivel.voice.EstadoVoz
import br.fiap.clickbusacessivel.voice.ModoVoz
import androidx.compose.runtime.collectAsState

@Composable
fun VoiceScreen(vm: AppViewModel) {
    val estado by vm.voz.estado.collectAsState()
    val falas by vm.voz.transcricao.collectAsState()
    val erro by vm.voz.erro.collectAsState()
    val modo by vm.voz.modo.collectAsState()
    var comando by remember { mutableStateOf("") }

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Dimens.screenHorizontal, vertical = Dimens.screenTop)
    ) {
        CabecalhoSecao("Conversar por voz", "Fale normalmente. Você também pode escrever — as duas formas fazem a mesma coisa.")

        if (modo == ModoVoz.TEMPO_REAL) {
            FaixaAviso(
                "Conversa em tempo real conectada (OpenAI Realtime). A credencial é temporária, criada pelo servidor.",
                TipoAviso.SUCESSO
            )
        } else if (modo == ModoVoz.LOCAL) {
            FaixaAviso(
                "Voz do aparelho: reconhecimento e fala locais, sem chave configurada no servidor. Com a chave da OpenAI configurada, a conversa passa a ser em tempo real.",
                TipoAviso.INFO
            )
        }
        Spacer(Modifier.height(Dimens.space16))

        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val ativo = estado == EstadoVoz.OUVINDO || estado == EstadoVoz.PROCESSANDO || estado == EstadoVoz.FALANDO
                Box(
                    modifier = Modifier
                        .size(132.dp)
                        .testTag("botao-microfone")
                        .semantics { contentDescription = "Microfone. Estado atual: ${estado.descricao}" }
                        .background(
                            if (ativo) MaterialTheme.colorScheme.primary else AppColors.SurfaceMuted,
                            CircleShape
                        )
                        .clickable(role = Role.Button) { vm.alternarMicrofone() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (ativo) Icons.Filled.Mic else Icons.Filled.MicOff,
                        contentDescription = null,
                        tint = if (ativo) MaterialTheme.colorScheme.onPrimary else AppColors.InkMuted,
                        modifier = Modifier.size(52.dp)
                    )
                }
                Spacer(Modifier.height(Dimens.space12))
                Text(
                    estado.descricao,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("estado-voz")
                )
                Spacer(Modifier.height(Dimens.space4))
                Text(
                    if (ativo) "Toque para parar" else "Toque para falar",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppColors.InkMuted
                )
            }
        }

        if (erro != null) {
            Spacer(Modifier.height(Dimens.space12))
            FaixaAviso(erro!!, TipoAviso.ERRO)
        }

        Spacer(Modifier.height(Dimens.space20))
        CabecalhoSecao("Digitar comando")
        CampoTexto(
            rotulo = "O que você quer fazer?",
            valor = comando,
            aoMudar = { comando = it },
            ajuda = "Exemplos: quero ir de São Paulo para o Rio amanhã · minhas viagens · onde eu embarco.",
            testTag = "campo-comando"
        )
        BotaoPrincipal(
            texto = "Enviar comando",
            aoClicar = { vm.processarComando(comando); comando = "" },
            icone = Icons.Filled.Send,
            habilitado = comando.isNotBlank(),
            testTag = "enviar-comando"
        )

        Spacer(Modifier.height(Dimens.space20))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Transcrição", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            BotaoSecundario("Limpar", { vm.voz.limparTranscricao() }, Modifier.weight(1f))
        }
        Spacer(Modifier.height(Dimens.space8))
        if (falas.isEmpty()) {
            Text(
                "A conversa aparece aqui, com o que você disse e o que o assistente respondeu.",
                style = MaterialTheme.typography.bodyMedium,
                color = AppColors.InkMuted
            )
        } else {
            CardTranscricao(falas)
        }
        Spacer(Modifier.height(Dimens.screenBottom))
    }
}

@Composable
private fun CardTranscricao(falas: List<br.fiap.clickbusacessivel.voice.VoiceController.Fala>) {
    Cartao(Modifier.testTag("transcricao")) {
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.space8)) {
            falas.takeLast(12).forEach { fala ->
                Column {
                    Text(
                        if (fala.doUsuario) "Você" else "Assistente",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (fala.doUsuario) MaterialTheme.colorScheme.primary else AppColors.InkMuted,
                        fontWeight = FontWeight.Bold
                    )
                    Text(fala.texto, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
