# COMO TESTAR — ClickBus Acessível

Aplicativo Android **voice-first** de compra de passagens rodoviárias. O app funciona **sozinho**:
catálogo, assentos, compra, bilhete com QR e a conversa por voz rodam **dentro do aparelho**.
**Não precisa de servidor, banco, chave ou internet** para testar o fluxo completo.

> Projeto acadêmico (FIAP NEXT 2026). Rotas, horários, valores e assentos são **ilustrativos**,
> gerados por um catálogo determinístico próprio. **Não há** integração, parceria ou acesso a
> sistemas internos de nenhuma empresa de transporte, e **nenhum pagamento real** é processado.

## 1. Jeito mais rápido: gerar e instalar o APK

- O APK **não é versionado** (o build antigo carregava a chave do modelo dentro do `classes.dex`).
  Gere o seu: `cd android && ./gradlew assembleDebug` → sai em
  `android/app/build/outputs/apk/debug/app-debug.apk`.
- Sem `android/secrets.properties` (git-ignored) o app roda no **modo de voz simulado**, sem
  chamada externa: dá para testar o fluxo inteiro do mesmo jeito.
- No Android: abra o arquivo e autorize "instalar de fontes desconhecidas" se ele pedir.
- Requisito: Android 7.0 ou superior (o app foi validado até o Android 16).
- Ao abrir, conceda a permissão de **microfone** ("Permitir enquanto usa o app").

## 2. O que testar (roteiro de 3 minutos)

**Por voz** (toque no círculo luminoso e fale; o microfone volta sozinho depois da resposta):

1. *"Quero uma passagem de São Paulo para o Rio amanhã"* → ele lê as opções com horário,
   empresa, classe, preço e quantos assentos estão livres.
2. *"Escolha a mais barata"* ou *"Pegue a da Cometa"* → abre os assentos, dizendo **todos** os livres.
3. *"Eu quero o assento 12"* (ou só *"12"*, quando ele perguntar) → guarda o assento.
4. *"Prepare a compra"* → mostra o **resumo** e pergunta se pode concluir.
5. *"Sim, confirmo"* → conclui e mostra o **bilhete com QR** e o local de embarque.
6. *"Quero cancelar a viagem"* → informa taxa e reembolso e pede a confirmação exata.

Recursos que valem testar: **ida e volta**, os filtros (*"só as diretas"*, *"pela manhã"*,
*"só leito"*), *"quais assentos estão livres?"*, *"onde eu embarco"*, *"meu bilhete"*,
*"minhas viagens"* e *"quero remarcar para amanhã"*.

**Sem falar** (aba **Buscar**): origem, destino, data de ida, data de volta opcional, passageiros,
classe e o botão pesquisar. A voz e a busca manual usam **os mesmos resultados**.

## 3. Regras de segurança do fluxo

- Nada é comprado, cancelado ou remarcado sem a frase explícita **"sim, confirmo"**.
- A compra **sempre** passa pela tela de revisão; não existe compra automática.
- O assistente **nunca inventa** horário, preço ou assento: ele lê os dados do catálogo do aparelho.
- A cada abertura o app começa **limpo** (nenhuma compra ou reserva anterior).

## 4. Compilar o código-fonte (opcional)

- **App Android**: abra a pasta **`android/`** no Android Studio (JDK 21, SDK 34+).
  No terminal: `cd android && ./gradlew :app:assembleDebug` → APK em
  `android/app/build/outputs/apk/debug/app-debug.apk`.
- **API opcional (.NET 10)**: `dotnet run --project src/ClickBusAcessivel.App --no-launch-profile`
  (porta 5199) e `dotnet test` para a suíte do backend (79 casos: 52 `[Fact]` + 27 `[InlineData]` em 7 `[Theory]`). O app só usa a API se for compilado com
  `-PapiBaseUrl=...`; **por padrão ele não usa servidor algum**.
- Testes do app: `cd android && ./gradlew :app:testDebugUnitTest` (79 testes).

## 5. Observação sobre o APK

O APK **não é versionado neste repositório**: gere sempre o seu (`cd android && ./gradlew assembleDebug`).
Um APK antigo, distribuído fora do repositório, trazia embutida a chave gratuita do provedor de
entendimento de fala, para funcionar sem nenhum cadastro. Por isso esse APK antigo **não deve ser
publicado em loja ou repositório público**; para uso fora do contexto acadêmico, gere o seu próprio
APK com uma chave sua (ver `android/secrets.properties`).
