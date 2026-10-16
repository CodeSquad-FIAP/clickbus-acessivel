package br.fiap.clickbusacessivel.feature.profile

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Login
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import br.fiap.clickbusacessivel.core.design.AppColors
import br.fiap.clickbusacessivel.core.design.Dimens
import br.fiap.clickbusacessivel.core.ui.components.BotaoPrincipal
import br.fiap.clickbusacessivel.core.ui.components.BotaoSecundario
import br.fiap.clickbusacessivel.core.ui.components.CabecalhoSecao
import br.fiap.clickbusacessivel.core.ui.components.CampoTexto
import br.fiap.clickbusacessivel.core.ui.components.Cartao
import br.fiap.clickbusacessivel.core.ui.components.FaixaAviso
import br.fiap.clickbusacessivel.core.ui.components.LinhaResumo
import br.fiap.clickbusacessivel.core.ui.components.TipoAviso
import br.fiap.clickbusacessivel.ui.AppViewModel
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

@Composable
fun ProfileScreen(vm: AppViewModel) {
    var email by remember { mutableStateOf("demo@exemplo.com") }
    var senha by remember { mutableStateOf("demo12345") }

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Dimens.screenHorizontal, vertical = Dimens.screenTop)
    ) {
        CabecalhoSecao("Perfil e preferências", "Ajuste a experiência do jeito que funciona para você.")

        Cartao {
            Column {
                Text("Conta", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(Dimens.space8))
                val usuario = vm.usuario
                if (usuario != null) {
                    LinhaResumo("Nome", usuario.nome)
                    LinhaResumo("E-mail", usuario.email)
                    LinhaResumo("Canal", usuario.canalPreferido)
                } else {
                    FaixaAviso("Sessão não iniciada. Entre para ver e gerenciar suas viagens.", TipoAviso.ATENCAO)
                }
                Spacer(Modifier.height(Dimens.space12))
                if (usuario == null) {
                    BotaoPrincipal(
                        texto = if (vm.entrando) "Entrando…" else "Entrar como visitante",
                        aoClicar = { vm.entrarComo("demo@exemplo.com", "demo12345") },
                        carregando = vm.entrando,
                        icone = Icons.Filled.Login,
                        testTag = "botao-entrar-visitante"
                    )
                    Spacer(Modifier.height(Dimens.space12))
                    Text("Ou entre com a sua conta:", style = MaterialTheme.typography.bodyMedium, color = AppColors.InkMuted)
                    Spacer(Modifier.height(Dimens.space8))
                    CampoTexto("E-mail", email, { email = it }, testTag = "campo-email")
                    CampoTexto("Senha", senha, { senha = it })
                    BotaoPrincipal(
                        texto = if (vm.entrando) "Entrando…" else "Entrar",
                        aoClicar = { vm.entrarComo(email, senha) },
                        carregando = vm.entrando,
                        testTag = "botao-entrar"
                    )
                } else {
                    BotaoSecundario("Sair da conta", { vm.sair() }, testTag = "botao-sair")
                }
                if (vm.erroSessao != null) {
                    Spacer(Modifier.height(Dimens.space8))
                    FaixaAviso(vm.erroSessao!!, TipoAviso.ERRO)
                }
            }
        }

        Spacer(Modifier.height(Dimens.space16))
        CabecalhoSecao("Acessibilidade")
        Cartao {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.space8)) {
                Opcao(
                    titulo = "Texto maior",
                    descricao = "Aumenta o tamanho de todos os textos do app.",
                    marcado = vm.prefs.largeText,
                    testTag = "opcao-texto-grande",
                    aoAlternar = { vm.alternarTextoGrande() }
                )
                Opcao(
                    titulo = "Reduzir animações",
                    descricao = "Diminui movimentos e transições na interface.",
                    marcado = vm.prefs.reduceMotion,
                    testTag = "opcao-reduzir-movimento",
                    aoAlternar = { vm.alternarReduzirMovimento() }
                )
                Opcao(
                    titulo = "Respostas faladas",
                    descricao = "O app lê em voz alta o que responde na tela.",
                    marcado = vm.prefs.speakResponses,
                    testTag = "opcao-falar",
                    aoAlternar = { vm.alternarFalarEmVozAlta() }
                )
                Opcao(
                    titulo = "Preferir interação por voz",
                    descricao = "Abre o app priorizando a conversa por voz.",
                    marcado = vm.prefs.preferVoiceInput,
                    testTag = "opcao-voz-primeiro",
                    aoAlternar = { vm.alternarEntradaPorVoz() }
                )
                Spacer(Modifier.height(Dimens.space8))
                Text(
                    "Suas escolhas valem na hora e ficam salvas na sua conta.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AppColors.InkMuted
                )
            }
        }

        Spacer(Modifier.height(Dimens.space16))
        CabecalhoSecao("Sobre o aplicativo")
        Cartao {
            Column {
                FaixaAviso(
                    "Horários, valores e assentos são ilustrativos e não vêm de sistemas internos de nenhuma empresa. Nenhum pagamento real é processado por este aplicativo.",
                    TipoAviso.ATENCAO
                )
                Spacer(Modifier.height(Dimens.space8))
                Text(
                    "Modo de voz: " + when (vm.modoDeVoz()) {
                        br.fiap.clickbusacessivel.voice.ModoVoz.TEMPO_REAL -> "tempo real (voz natural)"
                        br.fiap.clickbusacessivel.voice.ModoVoz.LOCAL -> "voz do aparelho"
                        null -> "iniciando"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppColors.InkMuted
                )
                Spacer(Modifier.height(Dimens.space4))
                Text(
                    "Ferramentas de voz executadas no servidor garantem que nenhuma compra, alteração ou cancelamento aconteça sem confirmação explícita.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AppColors.InkMuted
                )
            }
        }
        Spacer(Modifier.height(Dimens.space16))
        CabecalhoSecao("Entendimento da fala", "Como o assistente entende o que você fala.")
        Cartao {
            Column {
                FaixaAviso(
                    if (vm.modeloConfigurado) "Modelo gratuito ligado: o assistente entende a fala do seu jeito."
                    else "Usando as regras locais. Cole abaixo a chave gratuita para entender qualquer jeito de falar.",
                    if (vm.modeloConfigurado) TipoAviso.SUCESSO else TipoAviso.ATENCAO
                )
                Spacer(Modifier.height(Dimens.space12))
                CampoTexto(
                    valor = vm.chaveDoModelo,
                    aoMudar = { vm.definirChaveDoModelo(it) },
                    rotulo = "Chave gratuita (Groq)",
                    ajuda = "console.groq.com/keys",
                    testTag = "campo-chave-modelo"
                )
                Spacer(Modifier.height(Dimens.space4))
                Text(
                    "A chave fica só neste aparelho e é usada apenas para entender a fala. Sem internet, o assistente segue pelas regras.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AppColors.InkMuted
                )
                Spacer(Modifier.height(Dimens.space12))
                BotaoPrincipal(
                    texto = if (vm.mexendoNoModelo) "Testando…" else "Salvar chave e testar",
                    aoClicar = { vm.salvarChaveDoModelo(); vm.testarEntendimento() },
                    carregando = vm.mexendoNoModelo,
                    testTag = "botao-salvar-chave"
                )
                if (vm.chaveDoModelo.isNotBlank()) {
                    Spacer(Modifier.height(Dimens.space4))
                    Opcao(
                        titulo = "Usar o modelo para entender a fala",
                        descricao = "Desligue para comparar com as regras locais.",
                        marcado = vm.modeloConfigurado,
                        testTag = "switch-modelo",
                        aoAlternar = { vm.alternarUsoDoModelo() }
                    )
                    Spacer(Modifier.height(Dimens.space4))
                    BotaoSecundario("Remover chave", { vm.removerChaveDoModelo() }, testTag = "botao-remover-chave")
                }
                vm.resultadoDoModelo?.let { resultado ->
                    Spacer(Modifier.height(Dimens.space12))
                    FaixaAviso(resultado, TipoAviso.INFO)
                }
            }
        }
        Spacer(Modifier.height(Dimens.space16))
        CabecalhoSecao("O que o assistente ouviu", "Para entender o que está acontecendo quando algo falhar.")
        Cartao {
            Column {
                if (vm.historicoDeVoz.isEmpty()) {
                    Text(
                        "Nada registrado ainda. Fale com o assistente e volte aqui: aparece a frase que ele ouviu e a resposta dada.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = AppColors.InkMuted
                    )
                } else {
                    vm.historicoDeVoz.reversed().forEach { turno ->
                        Text(
                            (if (turno.erro) "⚠ " else "") + "Você disse: " + turno.ouviu,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "Ação: " + turno.acao + " · " + turno.resposta,
                            style = MaterialTheme.typography.bodySmall,
                            color = AppColors.InkMuted
                        )
                        Spacer(Modifier.height(Dimens.space8))
                    }
                    BotaoSecundario("Limpar histórico", { vm.limparHistoricoDeVoz() }, testTag = "limpar-historico")
                }
            }
        }
        Spacer(Modifier.height(Dimens.screenBottom))
    }
}

@Composable
private fun Opcao(titulo: String, descricao: String, marcado: Boolean, testTag: String, aoAlternar: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = Dimens.space4), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(titulo, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(descricao, style = MaterialTheme.typography.bodySmall, color = AppColors.InkMuted)
        }
        Switch(checked = marcado, onCheckedChange = { aoAlternar() }, modifier = Modifier.testTag(testTag))
    }
}
