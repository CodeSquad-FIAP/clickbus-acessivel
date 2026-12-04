# ClickBus Acessível — protótipo acadêmico FIAP NEXT 2026

Aplicativo **voice-first, acessível e mobile-first** para comprar e gerenciar passagens rodoviárias por
conversa em português do Brasil, pensado para quem tem dificuldade ou impossibilidade de digitar.

> **Protótipo acadêmico.** Não existe parceria comercial homologada, acesso autorizado a sistemas internos
> da ClickBus nem integração com APIs oficiais dela. Horários, preços, assentos e plataformas são
> **sintéticos**. O pagamento é **sempre simulado**: nenhuma transação financeira acontece e nenhum dado
> de cartão é coletado. Este repositório não altera nem substitui o protótipo original
> (`kimurinhakiki/prototipo_clickbus`), usado apenas como referência.

## Stack — decidida a partir dos materiais do ano letivo

| Decisão | Base nos materiais FIAP 2026 |
|---|---|
| ASP.NET Core MVC + Razor Views + Bootstrap | Fase 3-10 (Desenvolvimento Web: MVC, Views, Tag Helpers, Bootstrap) |
| Web API REST com sessão **Bearer/JWT** | Fase 5-03 (APIs e Integração de Sistemas: WebAPI, Bearer Token, Swagger) |
| EF Core, DDL/migrações e dados reproduzíveis | Fase 4-03 e 4-04 (Persistência de Dados, EF Core, CRUD) |
| Injeção de dependência, camada de serviços e de repositório/adaptador | Fase 4-04 (Padrões e Práticas Avançadas) |
| xUnit com mocks, casos de limite e negativos | Fases 4-04 e 4-11 (Testes sem sofrimento) |
| Monólito modular (microserviços só se justificados) | Fase 5-02 (Conceitos de Serviços, SOA, microservices) |
| Validação de entrada e textos em pt-BR | Fase 4-06 (Internacionalização e Validação) |
| Android/Kotlin observado como referência de UX mobile | Fases 1 e 3 (Mobile Development, Gestão de Estado com Compose) |

## Aplicativo Android (foco principal do produto)

O app é **nativo em Kotlin + Jetpack Compose (Material 3)**, com navegação por barra inferior e
uma jornada de compra em telas dedicadas — não é um site responsivo.

```
android/
  app/src/main/java/br/fiap/clickbusacessivel/
    core/design/      tokens: cores, tipografia (Nunito Sans), espaçamentos, tema (claro/escuro)
    core/ui/components/  componentes reutilizáveis (cartões, botões grandes, faixas de aviso,
                         estados de carregando/vazio/erro, grade de assentos, campo de texto)
    data/             Ktor + DTOs + mapeadores + repositórios + ServiceLocator (DI manual)
    domain/           modelos de tela e ApiException (RFC 7807 traduzido para pt-BR)
    feature/          home, search, results, seats, review, ticket, trips, voice, profile
    navigation/       NavHost + barra inferior + barra superior com voltar
    voice/            RealtimeVoiceClient (WebRTC) + LocalVoiceEngine + VoiceController
  app/src/test/       79 testes unitários (paleta/contraste, período, erros, contratos da API)
```

### Como compilar e rodar o app

```bash
cd android
./gradlew :app:assembleDebug          # APK em app/build/outputs/apk/debug/
./gradlew :app:testDebugUnitTest      # 79 testes unitários (sem emulador)
```

Por padrão o app **não usa servidor nenhum**: ele roda em modo local, com catálogo, compras e voz
dentro do aparelho (ver `AppConfig.kt` e `ServiceLocator.kt`). A API só entra se o build for feito
com `-PapiBaseUrl=...`. Nesse caso, com a API rodando no host (porta 5199), aponte o emulador para
ela com `-PapiBaseUrl=http://10.0.2.2:5199` (rota padrão do emulador para o host). Se o firewall do
Windows bloquear, use o encaminhamento do adb, que não exige administrador:

```bash
adb reverse tcp:5199 tcp:5199
./gradlew :app:assembleDebug -PapiBaseUrl=http://127.0.0.1:5199
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n br.fiap.clickbusacessivel/.MainActivity
```

### Identidade visual

Combinação das duas marcas, com contraste verificado por teste automatizado (WCAG AA, 4,5:1):

- **ClickBus** conduz a ação (roxo elétrico `#A528FF`, mauve `#DCADFF`, azul `#085DA8`, verde `#20B16D`);
- **FIAP** entra como acento institucional (magenta `#ED145B`, preto `#0E0F10`, cinzas `#75838B`/`#ACC1CC`);
- tipografia **Nunito Sans** em quatro pesos; espaçamentos em múltiplos de 4 dp; alvos de toque ≥ 48 dp.

### Voz em tempo real no app

- **Voz gratuita (padrão quando há chave do Google)**: com `GEMINI_API_KEY` no `.env`, o servidor
  cria um **token efêmero** (`POST /v1beta/auth_tokens`) e o app conecta por **WebSocket** no
  **Gemini Live API** (`BidiGenerateContent`), com áudio PCM 16 kHz na entrada e 24 kHz na saída,
  interrupção (barge-in), transcrição dos dois lados e chamadas de ferramenta. É o modo **sem custo**;
  a chave fica só no servidor e o aparelho recebe apenas o token curto. Chave gratuita em
  <https://aistudio.google.com/apikey>, colada no `.env` desta máquina.
- **OpenAI Realtime (opcional, pago)**: com `OPENAI_API_KEY` (e sem a chave do Gemini), o app recebe a
  credencial efêmera e conecta por **WebRTC** em `POST /v1/realtime/calls`, canal `oai-events`.
- **Sem chave nenhuma**: o app usa a voz do próprio aparelho (reconhecimento e síntese locais) e
  continua funcional, deixando claro na tela qual modo está ativo.

Os três caminhos usam o mesmo contrato (`MotorDeVozTempoReal` no app, `IVoiceSessionProvider` na API):
quem decide é o modo devolvido por `POST /api/voice/session`, nunca a tela.

### Experiência: voz primeiro, sem digitar

- **Nada de teclado no fluxo principal**: trajeto, data, passageiros, assento, confirmação e
  cancelamento são escolhidos por voz ou por toque (atalhos de fala, trajetos mais buscados, botões
  "Hoje/Amanhã/Depois" e grade de assentos). O único campo de texto é o login alternativo; a entrada
  normal é o botão **Entrar como visitante**, de um toque só.
- **Confirmação sempre explícita**: compra, remarcação e cancelamento só acontecem com
  "sim, confirmo" (falado ou no botão). Nenhuma compra é concluída por engano.
- **Um único estilo visual**: o app não segue o modo claro/escuro do sistema; usa sempre a identidade
  da marca, o que mantém contraste e legibilidade previsíveis (WCAG 2.2 AA verificado por teste).

### Acessibilidade do app

- todo elemento interativo tem rótulo falado (`contentDescription`), estado descrito em texto
  (“Assento 28, ocupado”; “Microfone: ouvinte”) e alvo ≥ 48 dp;
- estados de carregamento, vazio, erro e sem conexão em todas as listas e fluxos;
- preferências no Perfil: texto maior, reduzir animações, respostas faladas e preferir voz;
- a jornada inteira existe em texto/toque — a voz nunca é o único caminho.

## API opcional (.NET)

> **Opcional.** O app Android funciona sozinho, sem servidor, banco, chave ou internet — veja
> [COMO-TESTAR.md](COMO-TESTAR.md). Esta seção só é necessária se você quiser rodar a API .NET
> (por exemplo, para testar o backend ou a voz em tempo real via servidor) e compilar o app com
> `-PapiBaseUrl=...`.

Pré-requisito: **.NET SDK 10**.

```bash
dotnet restore
dotnet run --project src/ClickBusAcessivel.App --urls http://localhost:5199
```

Depois abra `http://localhost:5199`. O banco SQLite é criado e alimentado automaticamente em
`src/ClickBusAcessivel.App/App_Data/clickbus-demo.db` (dados de demonstração dos próximos 14 dias).

## Como rodar os testes

```bash
dotnet test
```

A suíte do backend tem **79 casos** (`tests/`, 8 arquivos: 52 `[Fact]` + 27 `[InlineData]` em 7 `[Theory]`).
Os testes do app Android são **79 testes unitários** (`./gradlew :app:testDebugUnitTest`, sem emulador).

## Modo de demonstração

- Conta pronta: **demo@exemplo.com** / **demo12345** (a interface já entra automaticamente).
- Cidades, viações (fictícias), horários, preços e assentos são **sintéticos e reproduzíveis**.
- Toda resposta da API inclui um aviso indicando que o dado é de demonstração
  (campo `disclaimer` / `simulated`), e a interface repete esse aviso na tela.

## Base de viagens do app

- **148 rotas entre 67 cidades brasileiras**, **24 operadoras reais** que atuam nessas ligações e
  **6 partidas por dia por rota**, em classes diferentes (Convencional, Executivo, Semi-leito, Leito,
  Cama), com preços na faixa praticada nessas rotas — por exemplo São Paulo → Rio de Janeiro de
  **R$ 183,99** (Convencional) a **R$ 365,99** (Cama).
- As durações de referência e os nomes das operadoras vieram de **informação pública de rotas
  rodoviárias** (páginas públicas de rota): Belo Horizonte → Rio de Janeiro com 33 opções no dia
  (Util 08:00, Executivo; Cometa 22:00, Convencional), Campinas → Rio de Janeiro ~8h15,
  Rio de Janeiro → Vitória ~9h50 e Curitiba → Florianópolis ~4h40.
- A grade é gerada de forma **determinística para os próximos 7 dias** e **não é um instantâneo de
  sistema interno da ClickBus** (não há acesso autorizado). Horários e valores mudam no site real a
  cada dia; aqui servem para a simulação de compra por voz.
- A ocupação dos assentos também é determinística: a mesma viagem mostra sempre o mesmo mapa, e
  nenhuma reserva vem criada — a pessoa entra, pesquisa por voz e compra do zero.

## Voz

- **Sem chave configurada:** o app roda no **modo simulado** — a fala e a escuta usam os recursos do
  próprio aparelho (ou do navegador) e o interpretador simples de comandos em português. Nenhuma
  chamada externa é feita.
- **Com `GEMINI_API_KEY` (gratuita, recomendada):** o backend cria um **token efêmero** no Gemini Live
  (`POST https://generativelanguage.googleapis.com/v1beta/auth_tokens`) e o **app Android** conecta por
  **WebSocket** em `BidiGenerateContent`, com áudio PCM 16 kHz/24 kHz, barge-in e transcrição dos dois
  lados. A chave permanente nunca sai do servidor. Sem custo.
- **Com `OPENAI_API_KEY` (paga, opcional):** o backend cria uma **credencial efêmera** na OpenAI Realtime
  API (`POST https://api.openai.com/v1/realtime/client_secrets`, com `OpenAI-Safety-Identifier` opaco) e
  o cliente conecta por **WebRTC** em `POST https://api.openai.com/v1/realtime/calls`.
- O modelo **não executa regra de negócio**: ele pede uma **ferramenta tipada** e o backend valida
  identidade, permissões, argumentos, disponibilidade e estado antes de executar
  (`POST /api/voice/tool-calls`). Ferramentas: `search_trips`, `get_trip_details`, `select_seat`,
  `create_booking_draft`, `confirm_purchase`, `list_my_trips`, `get_ticket`, `change_booking`,
  `cancel_booking`, `get_boarding_info`, `get_terminal_directions`, `request_human_help`.

O caminho gratuito (Gemini Live) está implementado no **app Android**, que é o foco do produto; a tela
web continua usando o fluxo de credencial efêmera da OpenAI.

## Confirmação obrigatória

Compra, remarcação e cancelamento só acontecem com **“sim, confirmo”** (falado, digitado ou no botão).
Respostas genéricas como “tá”, “ok”, “beleza” ou silêncio são **recusadas** com HTTP **428** e uma
mensagem que explica como confirmar. Repetição de fala e reconexão não duplicam a compra
(chave de idempotência + verificação de estado).

## Acessibilidade (meta WCAG 2.2 AA)

- voz **nunca** é o único caminho: toda ação existe em texto, botão e teclado;
- foco visível, ordem lógica, `lang="pt-BR"`, marcos (`header`/`nav`/`main`/`footer`) e link “pular para o conteúdo”;
- rótulos em todos os campos, erros em texto simples ligados por `aria-describedby`/`aria-invalid`;
- regiões `aria-live` para anunciar estado (ouvindo, processando, respondendo, falha);
- transcrição visível da conversa, com repetição da última resposta;
- alvos de toque ≥ 44 px, contraste alto, informação nunca só por cor;
- aumento/diminuição do tamanho do texto e respeito a “reduzir movimento”;
- estados de carregamento, erro, sem resultado e microfone negado com mensagem clara.

## Integrações simuladas (adaptadores substituíveis)

| Porta | Implementação atual | Troca futura |
|---|---|---|
| `ITripCatalog` (viagens, assentos, embarque) | `DemoTripCatalog` (base sintética) | API autorizada da ClickBus, sem reescrever a aplicação |
| `IVoiceSessionProvider` | `MockVoiceSessionProvider` (sem chave) e `OpenAiRealtimeVoiceProvider` | credencial efêmera já implementada conforme documentação oficial |
| Pagamento | simulado (`PaymentIsSimulated = true`) | gateway autorizado |
| Orientação no terminal | textual simulada (plataforma/portão derivados) | mapa/beacons reais |
| Atendimento humano | indisponível, informado ao usuário | canal real |

## Segurança e privacidade

- senhas com PBKDF2-SHA256 + salt; token JWT com chave vinda de `Jwt:Key`/`JWT__KEY` (sem chave
  configurada é gerada uma chave efêmera de desenvolvimento, nunca versionada);
- autorização por dono: um pedido só é acessível pela conta que o criou (404 para as demais);
- `.env.example` traz apenas nomes e valores fictícios; nenhum segredo é versionado nem registrado em log;
- sem reconhecimento facial ou dado biométrico.

## Limitações conhecidas

- o **modo realtime** está implementado conforme a documentação oficial vigente, mas **não foi executado**
  neste ambiente por ausência de chave da OpenAI (o modo simulado é o que roda aqui);
- validação de QR/NFC é demonstrativa: mostra o bilhete, sem leitor físico;
- o app exige JavaScript para a jornada interativa (a estrutura e os textos seguem acessíveis).
