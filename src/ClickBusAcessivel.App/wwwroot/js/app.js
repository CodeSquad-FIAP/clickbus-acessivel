// Fluxo da jornada: pesquisa, escolha, revisao, confirmacao, bilhete, embarque e gestao.
// Toda acao conversacional chama a MESMA API usada pelos botoes (nenhum caminho paralelo).
(function () {
    "use strict";
    const $ = (id) => document.getElementById(id);
    const estado = {
        token: null, cidades: [], viagem: null, assentos: [],
        reserva: null, passageiros: 1, ultimaResposta: "", chaveIdempotencia: null
    };

    // ---------- utilidades de acessibilidade ----------
    function anunciar(texto, urgente) {
        const caixa = urgente ? $("anuncio-urgente") : $("anuncio");
        if (caixa) { caixa.textContent = ""; window.setTimeout(() => { caixa.textContent = texto; }, 40); }
        const visual = $("status-visual");
        if (visual) visual.textContent = texto;
    }
    function responderEmVozAlta(texto) {
        estado.ultimaResposta = texto;
        window.Voz.falar(texto);
        registrarTranscricao(texto, "assistente");
    }
    function registrarTranscricao(texto, quem) {
        const lista = $("transcricao");
        if (!lista) return;
        const item = document.createElement("li");
        const rotulo = document.createElement("span");
        rotulo.className = "fala-pessoa";
        rotulo.textContent = quem === "pessoa" ? "Você: " : "Assistente: ";
        item.appendChild(rotulo);
        item.appendChild(document.createTextNode(texto));
        lista.appendChild(item);
    }
    function mostrarErro(elemento, mensagem) {
        if (!elemento) return;
        elemento.textContent = mensagem;
        elemento.hidden = false;
        anunciar(mensagem, true);
    }
    function limparErro(elemento) { if (elemento) { elemento.hidden = true; elemento.textContent = ""; } }

    async function api(metodo, caminho, corpo, comToken) {
        const opcoes = { method: metodo, headers: { Accept: "application/json" } };
        if (corpo !== undefined && corpo !== null) {
            opcoes.headers["Content-Type"] = "application/json";
            opcoes.body = JSON.stringify(corpo);
        }
        if (comToken && estado.token) opcoes.headers.Authorization = "Bearer " + estado.token;
        const resposta = await fetch(caminho, opcoes);
        const texto = await resposta.text();
        let dados = null;
        try { dados = texto ? JSON.parse(texto) : null; } catch (e) { dados = null; }
        if (!resposta.ok) {
            const mensagem = (dados && (dados.detail || dados.errorMessage || dados.title)) || "Não consegui concluir agora. Tente de novo.";
            const erro = new Error(mensagem);
            erro.status = resposta.status;
            erro.codigo = dados && dados.code;
            throw erro;
        }
        return dados;
    }

    // ---------- conta ----------
    async function entrar(email, senha) {
        const sessao = await api("POST", "/api/auth/login", { email: email, password: senha }, false);
        estado.token = sessao.token;
        $("estado-sessao").textContent = "Sessão ativa de " + sessao.user.displayName + ".";
        anunciar("Sessão iniciada.");
    }
    async function sair() {
        try { await api("POST", "/api/auth/logout", {}, true); } catch (e) { }
        estado.token = null;
        $("estado-sessao").textContent = "Sessão encerrada.";
        anunciar("Sessão encerrada.");
    }
    function exigirSessao() {
        if (estado.token) return true;
        mostrarErro($("erro-busca"), "Entre com a conta de demonstração antes de continuar.");
        return false;
    }

    // ---------- jornada ----------
    async function carregarCidades() {
        const cidades = await api("GET", "/api/trips/cities");
        estado.cidades = cidades;
        preencher($("origem"), cidades);
        preencher($("destino"), cidades);
        $("origem").value = "cidade-sao-paulo";
        $("destino").value = "cidade-rio-de-janeiro";
    }
    function preencher(select, cidades) {
        select.innerHTML = "";
        for (const cidade of cidades) {
            const opcao = document.createElement("option");
            opcao.value = cidade.id;
            opcao.textContent = cidade.label;
            select.appendChild(opcao);
        }
    }

    async function buscar(origem, destino, data, passageiros) {
        limparErro($("erro-busca"));
        const parametros = new URLSearchParams({ origin: origem, destination: destino, date: data, passengers: String(passageiros) });
        const resultado = await api("GET", "/api/trips/search?" + parametros.toString());
        renderizarResultados(resultado);
        const resumo = resultado.count === 0
            ? "Não encontrei viagens nesse dia."
            : `Encontrei ${resultado.count} viagens. A primeira sai às ${resultado.options[0].departureTime} por ${resultado.options[0].priceLabel}.`;
        anunciar(resumo);
        responderEmVozAlta(resumo);
        return resultado;
    }

    function renderizarResultados(resultado) {
        const secao = $("secao-resultados");
        const lista = $("lista-viagens");
        secao.hidden = false;
        $("aviso-simulado").textContent = resultado.disclaimer;
        lista.innerHTML = "";
        $("sem-resultados").hidden = resultado.count !== 0;
        resultado.options.forEach((opcao, indice) => {
            const item = document.createElement("li");
            const titulo = document.createElement("span");
            titulo.className = "titulo-opcao";
            titulo.textContent = `${indice + 1}. ${opcao.departureTime} — ${opcao.company}`;
            const detalhe = document.createElement("span");
            detalhe.className = "detalhe-opcao";
            detalhe.textContent = `${opcao.departureDate}, ${opcao.origin} para ${opcao.destination}, ${opcao.durationLabel}, ${opcao.serviceClass}, ${opcao.priceLabel}. ${opcao.availableSeats} assentos livres.`;
            const botao = document.createElement("button");
            botao.type = "button";
            botao.className = "btn btn-outline-primary botao-grande";
            botao.textContent = "Escolher esta viagem";
            botao.addEventListener("click", () => abrirDetalhes(opcao.tripId));
            item.appendChild(titulo);
            item.appendChild(detalhe);
            item.appendChild(botao);
            lista.appendChild(item);
        });
    }

    async function abrirDetalhes(tripId) {
        const detalhes = await api("GET", "/api/trips/" + encodeURIComponent(tripId));
        estado.viagem = detalhes;
        estado.assentos = [];
        const resumo = $("resumo-viagem");
        resumo.innerHTML = "";
        const linhas = [
            `${detalhes.company}: ${detalhes.origin} para ${detalhes.destination}`,
            `Saída ${detalhes.departureLabel}, chegada ${detalhes.arrivalLabel}.`,
            `Valor por pessoa: ${detalhes.priceLabel}. Classe ${detalhes.serviceClass}.`,
            detalhes.disclaimer
        ];
        linhas.forEach((texto) => { const p = document.createElement("p"); p.textContent = texto; resumo.appendChild(p); });

        const grade = $("grade-assentos");
        grade.innerHTML = "";
        detalhes.seats.forEach((assento) => {
            const botao = document.createElement("button");
            botao.type = "button";
            botao.className = "botao-assento";
            botao.setAttribute("aria-pressed", "false");
            botao.textContent = assento.isAvailable ? `${assento.number}` : `${assento.number} ocupado`;
            if (!assento.isAvailable) botao.disabled = true;
            botao.addEventListener("click", () => alternarAssento(assento.number, botao));
            grade.appendChild(botao);
        });
        $("secao-detalhes").hidden = false;
        $("secao-revisao").hidden = true;
        $("secao-bilhete").hidden = true;
        anunciar("Viagem aberta. Escolha os assentos e informe o nome de quem vai viajar.");
    }

    function alternarAssento(numero, botao) {
        const posicao = estado.assentos.indexOf(numero);
        if (posicao === -1) {
            if (estado.assentos.length >= estado.passageiros) {
                anunciar(`Você escolheu ${estado.passageiros} assento(s), que é o número de passageiros informado. Desmarque um para trocar.`, true);
                return;
            }
            estado.assentos.push(numero);
            botao.setAttribute("aria-pressed", "true");
        } else {
            estado.assentos.splice(posicao, 1);
            botao.setAttribute("aria-pressed", "false");
        }
        anunciar(`Assentos escolhidos: ${estado.assentos.join(", ") || "nenhum"}.`);
    }

    async function prepararReserva() {
        limparErro($("erro-reserva"));
        if (!exigirSessao()) return;
        const nome = $("nome-passageiro").value.trim();
        if (estado.assentos.length === 0) { mostrarErro($("erro-reserva"), "Escolha pelo menos um assento."); return; }
        if (!nome) { mostrarErro($("erro-reserva"), "Informe o nome de quem vai viajar."); return; }

        estado.chaveIdempotencia = "ui-" + Date.now();
        estado.reserva = await api("POST", "/api/bookings/draft", {
            tripId: estado.viagem.tripId, seats: estado.assentos, passengerName: nome,
            idempotencyKey: estado.chaveIdempotencia, passengers: estado.assentos.length
        }, true);
        renderizarRevisao();
    }

    function renderizarRevisao() {
        const reserva = estado.reserva;
        const caixa = $("caixa-revisao");
        caixa.innerHTML = "";
        const resumo = [
            `Trajeto: ${reserva.origin} para ${reserva.destination} (${reserva.company}).`,
            `Saída: ${reserva.departureLabel}. Duração ${reserva.durationLabel}.`,
            `Assentos: ${reserva.seats.join(", ")}. Passageiro: ${$("nome-passageiro").value.trim()}.`,
            `Valor total: ${reserva.priceLabel}.`,
            "Condições: " + reserva.disclaimer,
            "Cancelamento e remarcação seguem regras simuladas, apresentadas antes de qualquer ação."
        ];
        resumo.forEach((texto) => { const p = document.createElement("p"); p.textContent = texto; caixa.appendChild(p); });
        $("secao-revisao").hidden = false;
        caixa.focus();
        const leitura = `Revise: ${reserva.origin} para ${reserva.destination}, ${reserva.departureLabel}, assentos ${reserva.seats.join(" e ")}, total ${reserva.priceLabel}. Para confirmar, diga ou escreva: sim, confirmo.`;
        anunciar(leitura);
        responderEmVozAlta(leitura);
    }

    async function confirmarCompra(fala) {
        limparErro($("erro-confirmacao"));
        if (!estado.reserva) { mostrarErro($("erro-confirmacao"), "Prepare a reserva antes de confirmar."); return; }
        const texto = (fala !== undefined ? fala : $("campo-confirmacao").value) || "";
        try {
            const confirmada = await api("POST", `/api/bookings/${estado.reserva.bookingId}/confirm`, { confirmation: texto }, true);
            $("secao-revisao").hidden = true;
            const aviso = `Compra confirmada (simulada). Código ${confirmada.confirmationCode}. Total ${confirmada.priceLabel}.`;
            anunciar(aviso);
            responderEmVozAlta(aviso);
            await mostrarBilhete(confirmada.bookingId);
        } catch (erro) {
            mostrarErro($("erro-confirmacao"), erro.message);
            responderEmVozAlta(erro.message);
        }
    }

    async function mostrarBilhete(bookingId) {
        const bilhete = await api("GET", `/api/bookings/${bookingId}/ticket`, null, true);
        const caixa = $("caixa-bilhete");
        caixa.innerHTML = "";
        const codigo = document.createElement("p");
        codigo.textContent = `Código ${bilhete.code}. Passageiro: ${bilhete.passenger}.`;
        const viagem = document.createElement("p");
        viagem.textContent = `${bilhete.tripLabel} — ${bilhete.departureLabel}. Assentos ${bilhete.seats.join(", ")}.`;
        const qr = document.createElement("img");
        qr.src = bilhete.qrImageDataUri;
        qr.alt = `Código QR do bilhete ${bilhete.code}, apenas demonstrativo.`;
        qr.width = 180;
        caixa.appendChild(codigo); caixa.appendChild(viagem); caixa.appendChild(qr);
        $("aviso-bilhete").textContent = bilhete.disclaimer;
        $("secao-bilhete").hidden = false;

        const embarque = await api("GET", `/api/trips/${encodeURIComponent(bilhete.tripId || estado.viagem.tripId)}/boarding`);
        $("caixa-embarque").innerHTML = "";
        [embarque.status, `${embarque.platform} — ${embarque.gate}`, embarque.instructions, embarque.disclaimer]
            .forEach((texto) => { const p = document.createElement("p"); p.textContent = texto; $("caixa-embarque").appendChild(p); });
        const leitura = `Bilhete ${bilhete.code}. ${embarque.status}. ${embarque.platform}, ${embarque.gate}. ${embarque.instructions}`;
        anunciar(leitura);
        responderEmVozAlta(leitura);
        $("secao-bilhete").scrollIntoView();
    }

    async function minhasViagens() {
        if (!exigirSessao()) return;
        const lista = await api("GET", "/api/bookings/mine", null, true);
        const destino = $("lista-minhas-viagens");
        destino.innerHTML = "";
        if (lista.length === 0) {
            anunciar("Você ainda não tem viagens compradas.");
            return;
        }
        lista.forEach((reserva) => {
            const item = document.createElement("li");
            const titulo = document.createElement("span");
            titulo.className = "titulo-opcao";
            titulo.textContent = `${reserva.origin} para ${reserva.destination} — ${reserva.departureLabel}`;
            const detalhe = document.createElement("span");
            detalhe.className = "detalhe-opcao";
            detalhe.textContent = `${reserva.statusLabel}. Assentos ${reserva.seats.join(", ")}. ${reserva.priceLabel}. ${reserva.nextStep}`;
            item.appendChild(titulo); item.appendChild(detalhe);

            if (reserva.status === "Confirmed") {
                const bilhete = document.createElement("button");
                bilhete.type = "button"; bilhete.className = "btn btn-outline-primary";
                bilhete.textContent = "Ver bilhete e embarque";
                bilhete.addEventListener("click", () => mostrarBilhete(reserva.bookingId));
                item.appendChild(bilhete);

                const cancelar = document.createElement("button");
                cancelar.type = "button"; cancelar.className = "btn btn-outline-danger";
                cancelar.textContent = "Cancelar viagem";
                cancelar.addEventListener("click", () => prepararCancelamento(reserva.bookingId));
                item.appendChild(cancelar);
            }
            destino.appendChild(item);
        });
        anunciar(`${lista.length} viagens encontradas.`);
    }

    async function prepararCancelamento(bookingId) {
        const cotacao = await api("GET", `/api/bookings/${bookingId}/cancel-quote`, null, true);
        const caixa = $("caixa-gestao");
        caixa.hidden = false;
        caixa.innerHTML = "";
        const texto = `Ao cancelar: taxa simulada de ${cotacao.feeBrl} e reembolso de ${cotacao.refundBrl}. ${cotacao.explanation}`;
        const p = document.createElement("p"); p.textContent = texto; caixa.appendChild(p);
        const campo = document.createElement("input");
        campo.type = "text"; campo.className = "form-control"; campo.id = "campo-cancelamento";
        campo.setAttribute("aria-label", "Escreva sim, confirmo para cancelar");
        const rotulo = document.createElement("label");
        rotulo.className = "rotulo"; rotulo.htmlFor = "campo-cancelamento"; rotulo.textContent = "Escreva sim, confirmo para cancelar";
        const botao = document.createElement("button");
        botao.type = "button"; botao.className = "btn btn-danger botao-grande";
        botao.textContent = "Sim, confirmo o cancelamento";
        botao.addEventListener("click", async () => {
            try {
                const cancelada = await api("POST", `/api/bookings/${bookingId}/cancel`, { confirmation: campo.value }, true);
                anunciar(`${cancelada.statusLabel}. ${cancelada.refundLabel || ""}`);
                responderEmVozAlta(`${cancelada.statusLabel}. ${cancelada.refundLabel || ""}`);
                await minhasViagens();
            } catch (erro) { mostrarErro(caixa.appendChild(document.createElement("p")), erro.message); }
        });
        caixa.appendChild(rotulo); caixa.appendChild(campo); caixa.appendChild(botao);
        anunciar(texto);
        responderEmVozAlta(texto);
    }

    async function orientacaoEmbarque() {
        if (!estado.viagem) { anunciar("Primeiro escolha ou abra uma viagem."); return; }
        const embarque = await api("GET", `/api/trips/${encodeURIComponent(estado.viagem.tripId)}/boarding`);
        const texto = `${embarque.status}. ${embarque.platform}, ${embarque.gate}. ${embarque.instructions}`;
        anunciar(texto);
        responderEmVozAlta(texto);
    }

    // ---------- interpretação de comandos (modo sem chave) ----------
    function normalizar(texto) {
        return (texto || "").toLowerCase().normalize("NFD").replace(/[\u0300-\u036f]/g, "").replace(/[^a-z0-9 ]/g, " ").replace(/\s+/g, " ").trim();
    }
    function acharCidade(nome) {
        const alvo = normalizar(nome);
        return estado.cidades.find((c) => normalizar(c.name) === alvo || normalizar(c.label) === alvo || alvo.includes(normalizar(c.name)));
    }

    async function processarComando(texto) {
        if (!texto || !texto.trim()) return;
        registrarTranscricao(texto, "pessoa");
        const t = normalizar(texto);

        if (/^(sim confirmo|confirmo|pode confirmar)$/.test(t)) return confirmarCompra(t === "sim confirmo" ? "sim, confirmo" : texto);
        if (/(minhas viagens|meus bilhetes|minhas passagens)/.test(t)) return minhasViagens();
        if (/(onde eu embarco|onde embarco|qual plataforma|qual e a plataforma|plataforma|portao)/.test(t)) return orientacaoEmbarque();
        if (/(cancelar|cancela)/.test(t)) {
            const lista = await api("GET", "/api/bookings/mine", null, true);
            const confirmada = lista.find((r) => r.status === "Confirmed");
            if (!confirmada) { anunciar("Não encontrei viagem confirmada para cancelar."); return; }
            return prepararCancelamento(confirmada.bookingId);
        }
        if (/ajuda|socorro|nao sei o que fazer/.test(t)) {
            const texto2 = "Posso pesquisar viagens, escolher assentos, comprar, mostrar seu bilhete, dizer onde você embarca e cancelar. O que você quer fazer?";
            anunciar(texto2); responderEmVozAlta(texto2); return;
        }
        const trajeto = t.match(/de ([a-z ]+?) para ([a-z ]+?)( amanha| hoje|$)/);
        if (trajeto) {
            const origem = acharCidade(trajeto[1]);
            const destino = acharCidade(trajeto[2]);
            if (!origem || !destino) { anunciar("Não reconheci as cidades. Diga, por exemplo: de São Paulo para o Rio."); return; }
            const amanha = /amanha/.test(t);
            const data = new Date();
            if (amanha) data.setDate(data.getDate() + 1);
            const iso = data.toISOString().slice(0, 10);
            $("origem").value = origem.id; $("destino").value = destino.id; $("data").value = iso;
            estado.passageiros = 1; $("passageiros").value = "1";
            return buscar(origem.id, destino.id, iso, 1);
        }
        const resposta = "Não entendi o pedido. Você pode dizer, por exemplo: quero ir de São Paulo para o Rio amanhã; minhas viagens; onde eu embarco; cancelar.";
        anunciar(resposta);
        responderEmVozAlta(resposta);
    }

    // ---------- preferências de acessibilidade ----------
    function aplicarEscala(delta) {
        const atual = parseFloat(document.documentElement.style.getPropertyValue("--escala-texto") || "1");
        const novo = Math.min(2, Math.max(0.85, atual + delta));
        document.documentElement.style.setProperty("--escala-texto", novo.toString());
        try { localStorage.setItem("escala-texto", novo.toString()); } catch (e) { }
        anunciar(`Tamanho do texto em ${Math.round(novo * 100)} por cento.`);
    }
    function alternarVoz(ligar) {
        window.Voz.ligarFala(ligar);
        const botao = $("botao-voz");
        botao.setAttribute("aria-pressed", ligar ? "true" : "false");
        botao.querySelector(".texto-botao").textContent = ligar ? "Respostas faladas ativadas" : "Ativar respostas faladas";
        anunciar(ligar ? "Respostas faladas ativadas." : "Respostas faladas desativadas.");
    }
    function alternarMovimento(reduzir) {
        document.documentElement.classList.toggle("reduzir-movimento", reduzir);
        const botao = $("botao-reduzir-movimento");
        botao.setAttribute("aria-pressed", reduzir ? "true" : "false");
        anunciar(reduzir ? "Animações reduzidas." : "Animações normais.");
    }

    // ---------- inicialização ----------
    async function iniciar() {
        try { const salvo = localStorage.getItem("escala-texto"); if (salvo) document.documentElement.style.setProperty("--escala-texto", salvo); } catch (e) { }
        $("data").value = new Date().toISOString().slice(0, 10);

        $("formulario-busca").addEventListener("submit", async (evento) => {
            evento.preventDefault();
            limparErro($("erro-busca"));
            estado.passageiros = Math.max(1, Math.min(10, parseInt($("passageiros").value || "1", 10)));
            try {
                await buscar($("origem").value, $("destino").value, $("data").value, estado.passageiros);
            } catch (erro) { mostrarErro($("erro-busca"), erro.message); }
        });
        $("botao-preparar-reserva").addEventListener("click", async () => {
            try { await prepararReserva(); } catch (erro) { mostrarErro($("erro-reserva"), erro.message); }
        });
        $("botao-confirmar").addEventListener("click", () => confirmarCompra("sim, confirmo"));
        $("botao-descartar").addEventListener("click", () => {
            estado.reserva = null; $("secao-revisao").hidden = true;
            anunciar("Reserva descartada. Nenhuma cobrança foi feita.");
        });
        $("botao-minhas-viagens").addEventListener("click", () => minhasViagens().catch((e) => anunciar(e.message, true)));
        $("botao-enviar-comando").addEventListener("click", async () => {
            const texto = $("campo-comando").value;
            $("campo-comando").value = "";
            await processarComando(texto);
        });
        $("botao-repetir-resposta").addEventListener("click", () => window.Voz.falar(estado.ultimaResposta));
        $("botao-ajuda-humana").addEventListener("click", async () => {
            const resposta = await api("POST", "/api/voice/tool-calls", { name: "request_human_help", arguments: JSON.stringify({ reason: "pedido de ajuda na tela" }) }, true)
                .catch(() => null);
            const mensagem = resposta && resposta.data ? resposta.data.mensagem : "Atendimento humano não está disponível neste protótipo.";
            $("resposta-ajuda-humana").textContent = mensagem;
            anunciar(mensagem);
        });
        $("botao-aumentar-texto").addEventListener("click", () => aplicarEscala(0.1));
        $("botao-diminuir-texto").addEventListener("click", () => aplicarEscala(-0.1));
        $("botao-voz").addEventListener("click", () => alternarVoz($("botao-voz").getAttribute("aria-pressed") !== "true"));
        $("botao-reduzir-movimento").addEventListener("click", () => alternarMovimento($("botao-reduzir-movimento").getAttribute("aria-pressed") !== "true"));

        window.Voz.definirCallbackTexto((texto) => processarComando(texto));
        window.Voz.definirCallbackEstado((mensagem) => { $("estado-microfone").textContent = mensagem; anunciar(mensagem); });
        $("botao-microfone").addEventListener("click", async () => {
            const ativo = await window.Voz.alternar();
            $("botao-microfone").setAttribute("aria-pressed", ativo ? "true" : "false");
            $("botao-microfone").classList.toggle("btn-danger", ativo);
        });

        $("formulario-login").addEventListener("submit", async (evento) => {
            evento.preventDefault();
            limparErro($("erro-login"));
            try { await entrar($("email").value, $("senha").value); }
            catch (erro) { mostrarErro($("erro-login"), erro.message); }
        });
        $("botao-logout").addEventListener("click", () => sair());

        try {
            await carregarCidades();
            const credencial = await api("POST", "/api/voice/session", {}, false).catch(() => null);
            if (credencial) {
                window.Voz.configurar(credencial);
                $("aviso-voz").textContent = credencial.simulated
                    ? "Voz no modo simulado: a fala usa o próprio navegador, sem chave e sem serviço externo. Digite ou fale no microfone do navegador."
                    : "Voz em tempo real conectada por credencial temporária; nenhuma chave fica no navegador.";
            }
            await entrar("demo@exemplo.com", "demo12345");
        } catch (erro) {
            anunciar("Não consegui iniciar a demonstração: " + erro.message, true);
        }
        $("estado-microfone").textContent = "Microfone desligado.";
    }

    document.addEventListener("DOMContentLoaded", iniciar);
})();
