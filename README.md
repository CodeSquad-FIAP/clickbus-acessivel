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

## Como instalar e executar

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

## Modo de demonstração

- Conta pronta: **demo@exemplo.com** / **demo12345** (a interface já entra automaticamente).
- Cidades, viações (fictícias), horários, preços e assentos são **sintéticos e reproduzíveis**.
- Toda resposta da API inclui um aviso indicando que o dado é de demonstração
  (campo `disclaimer` / `simulated`), e a interface repete esse aviso na tela.

## Voz

- **Sem chave configurada:** o app roda no **modo simulado** — a fala e a escuta usam os recursos do
  próprio navegador e o interpretador simples de comandos em português. Nenhuma chamada externa é feita.
- **Com `OPENAI_API_KEY` configurada:** o backend cria uma **credencial efêmera** na OpenAI Realtime API
  (`POST https://api.openai.com/v1/realtime/client_secrets`, com `OpenAI-Safety-Identifier` opaco) e o
  navegador conecta por **WebRTC** em `POST https://api.openai.com/v1/realtime/calls`. A chave padrão
  nunca sai do servidor.
- O modelo **não executa regra de negócio**: ele pede uma **ferramenta tipada** e o backend valida
  identidade, permissões, argumentos, disponibilidade e estado antes de executar
  (`POST /api/voice/tool-calls`). Ferramentas: `search_trips`, `get_trip_details`, `select_seat`,
  `create_booking_draft`, `confirm_purchase`, `list_my_trips`, `get_ticket`, `change_booking`,
  `cancel_booking`, `get_boarding_info`, `get_terminal_directions`, `request_human_help`.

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
