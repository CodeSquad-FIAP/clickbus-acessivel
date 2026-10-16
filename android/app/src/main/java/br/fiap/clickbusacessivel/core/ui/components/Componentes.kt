package br.fiap.clickbusacessivel.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import br.fiap.clickbusacessivel.core.design.AppColors
import br.fiap.clickbusacessivel.core.design.Dimens

/** Botao principal: alvo grande, estado de carregando e texto sempre visivel. */
@Composable
fun BotaoPrincipal(
    texto: String,
    aoClicar: () -> Unit,
    modifier: Modifier = Modifier,
    habilitado: Boolean = true,
    carregando: Boolean = false,
    icone: ImageVector? = null,
    testTag: String? = null
) {
    val ativo = habilitado && !carregando
    val fundo = if (ativo) MaterialTheme.colorScheme.primary else AppColors.Border
    val conteudo = if (ativo) MaterialTheme.colorScheme.onPrimary else AppColors.InkMuted
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = Dimens.touchTargetLarge)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .background(fundo, RoundedCornerShape(Dimens.radiusMedium))
            .clickable(enabled = ativo, role = Role.Button, onClickLabel = texto, onClick = aoClicar)
            .padding(horizontal = Dimens.space20, vertical = Dimens.space12),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (carregando) {
            CircularProgressIndicator(Modifier.size(Dimens.iconMedium), strokeWidth = 2.dp, color = conteudo)
            Spacer(Modifier.width(Dimens.space12))
        } else if (icone != null) {
            Icon(icone, contentDescription = null, tint = conteudo, modifier = Modifier.size(Dimens.iconMedium))
            Spacer(Modifier.width(Dimens.space8))
        }
        Text(texto, color = conteudo, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
    }
}

/** Botao de contorno: acoes secundarias com o mesmo alvo de toque. */
@Composable
fun BotaoSecundario(
    texto: String,
    aoClicar: () -> Unit,
    modifier: Modifier = Modifier,
    icone: ImageVector? = null,
    habilitado: Boolean = true,
    testTag: String? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = Dimens.touchTarget)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .border(Dimens.borderThick, MaterialTheme.colorScheme.primary, RoundedCornerShape(Dimens.radiusMedium))
            .clickable(enabled = habilitado, role = Role.Button, onClick = aoClicar)
            .padding(horizontal = Dimens.space20, vertical = Dimens.space12),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (icone != null) {
            Icon(icone, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(Dimens.iconMedium))
            Spacer(Modifier.width(Dimens.space8))
        }
        Text(texto, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
    }
}

/**
 * Chip de escolha (data, classe, ordenacao): nao ocupa a largura toda e mostra o estado escolhido.
 * Alvo de toque de 48 dp, como todo elemento acionavel do aplicativo.
 */
@Composable
fun ChipEscolha(texto: String, marcado: Boolean, aoClicar: () -> Unit, testTag: String? = null) {
    Row(
        modifier = Modifier
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .heightIn(min = Dimens.touchTarget)
            .clip(RoundedCornerShape(Dimens.radiusMedium))
            .background(if (marcado) MaterialTheme.colorScheme.primary else AppColors.Surface)
            .border(Dimens.borderThick, MaterialTheme.colorScheme.primary, RoundedCornerShape(Dimens.radiusMedium))
            .clickable(role = Role.Button, onClick = aoClicar)
            .padding(horizontal = Dimens.space16, vertical = Dimens.space8),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            texto,
            color = if (marcado) Color.White else MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.labelLarge
        )
    }
}

@Composable
fun CabecalhoSecao(titulo: String, subtitulo: String? = null) {
    Column(Modifier.padding(bottom = Dimens.space12)) {
        Text(titulo, style = MaterialTheme.typography.titleLarge, color = AppColors.Ink)
        if (!subtitulo.isNullOrBlank()) {
            Spacer(Modifier.height(Dimens.space4))
            Text(subtitulo, style = MaterialTheme.typography.bodyMedium, color = AppColors.InkMuted)
        }
    }
}

enum class TipoAviso { INFO, SUCESSO, ATENCAO, ERRO }

private data class EstiloAviso(val fundo: Color, val texto: Color, val icone: ImageVector, val rotulo: String)

private fun estiloDo(tipo: TipoAviso) = when (tipo) {
    TipoAviso.INFO -> EstiloAviso(AppColors.InfoTint, AppColors.Info, Icons.Filled.Info, "Informação")
    TipoAviso.SUCESSO -> EstiloAviso(AppColors.SuccessTint, AppColors.Success, Icons.Filled.CheckCircle, "Sucesso")
    TipoAviso.ATENCAO -> EstiloAviso(AppColors.WarningTint, AppColors.Warning, Icons.Filled.WarningAmber, "Atenção")
    TipoAviso.ERRO -> EstiloAviso(AppColors.ErrorTint, AppColors.Error, Icons.Filled.ErrorOutline, "Erro")
}

/** Faixa de aviso: icone + texto, nunca sinalizada apenas por cor. */
@Composable
fun FaixaAviso(texto: String, tipo: TipoAviso = TipoAviso.INFO, modifier: Modifier = Modifier) {
    val estilo = estiloDo(tipo)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(estilo.fundo, RoundedCornerShape(Dimens.radiusMedium))
            .padding(Dimens.space12)
            .semantics { contentDescription = "${estilo.rotulo}: $texto" },
        verticalAlignment = Alignment.Top
    ) {
        Icon(estilo.icone, contentDescription = null, tint = estilo.texto, modifier = Modifier.size(Dimens.iconMedium))
        Spacer(Modifier.width(Dimens.space8))
        Text(texto, style = MaterialTheme.typography.bodyMedium, color = estilo.texto)
    }
}

@Composable
fun EstadoCarregando(mensagem: String = "Carregando…") {
    Column(Modifier.fillMaxWidth().padding(Dimens.space32), horizontalAlignment = Alignment.CenterHorizontally) {
        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(Dimens.space12))
        Text(mensagem, style = MaterialTheme.typography.bodyMedium, color = AppColors.InkMuted, textAlign = TextAlign.Center)
    }
}

@Composable
fun EstadoErro(mensagem: String, aoTentarNovamente: (() -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().padding(Dimens.space16), horizontalAlignment = Alignment.CenterHorizontally) {
        FaixaAviso(mensagem, TipoAviso.ERRO)
        if (aoTentarNovamente != null) {
            Spacer(Modifier.height(Dimens.space12))
            BotaoSecundario("Tentar novamente", aoTentarNovamente, icone = Icons.Filled.Refresh, testTag = "tentar-novamente")
        }
    }
}

@Composable
fun EstadoVazio(titulo: String, mensagem: String, textoAcao: String? = null, aoAcao: (() -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().padding(Dimens.space24), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Filled.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(Dimens.iconLarge))
        Spacer(Modifier.height(Dimens.space12))
        Text(titulo, style = MaterialTheme.typography.titleMedium, color = AppColors.Ink, textAlign = TextAlign.Center)
        Spacer(Modifier.height(Dimens.space4))
        Text(mensagem, style = MaterialTheme.typography.bodyMedium, color = AppColors.InkMuted, textAlign = TextAlign.Center)
        if (textoAcao != null && aoAcao != null) {
            Spacer(Modifier.height(Dimens.space16))
            BotaoSecundario(textoAcao, aoAcao)
        }
    }
}

@Composable
fun LinhaResumo(rotulo: String, valor: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = Dimens.space4), verticalAlignment = Alignment.Top) {
        Text(rotulo, style = MaterialTheme.typography.bodyMedium, color = AppColors.InkMuted, modifier = Modifier.width(118.dp))
        Text(valor, style = MaterialTheme.typography.bodyMedium, color = AppColors.Ink, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun CampoTexto(
    rotulo: String,
    valor: String,
    aoMudar: (String) -> Unit,
    modifier: Modifier = Modifier,
    ajuda: String? = null,
    erro: String? = null,
    teclado: KeyboardType = KeyboardType.Text,
    testTag: String? = null
) {
    Column(modifier.fillMaxWidth().padding(bottom = Dimens.space12)) {
        Text(rotulo, style = MaterialTheme.typography.titleSmall, color = AppColors.Ink)
        Spacer(Modifier.height(Dimens.space4))
        OutlinedTextField(
            value = valor,
            onValueChange = aoMudar,
            modifier = Modifier.fillMaxWidth().then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
            singleLine = true,
            isError = erro != null,
            keyboardOptions = KeyboardOptions(keyboardType = teclado),
            shape = RoundedCornerShape(Dimens.radiusMedium)
        )
        val explicacao = erro ?: ajuda
        if (!explicacao.isNullOrBlank()) {
            Spacer(Modifier.height(Dimens.space4))
            Text(explicacao, style = MaterialTheme.typography.bodySmall, color = if (erro != null) AppColors.Error else AppColors.InkMuted)
        }
    }
}

@Composable
fun Cartao(modifier: Modifier = Modifier, conteudo: @Composable () -> Unit) {
    Box(
        modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(Dimens.radiusLarge))
            .border(Dimens.borderThin, AppColors.Divider, RoundedCornerShape(Dimens.radiusLarge))
            .padding(Dimens.space16)
    ) { conteudo() }
}

