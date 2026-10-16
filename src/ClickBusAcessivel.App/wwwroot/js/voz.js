// Camada de voz do cliente.
// - Modo "realtime": WebRTC com a OpenAI Realtime API usando credencial efemera emitida pelo backend
//   (POST /v1/realtime/client_secrets no servidor; aqui so trafega a credencial temporaria).
// - Modo "simulado" (sem chave): usa a voz do proprio navegador (fala e escuta local), sem chave e sem
//   servico externo, para a demonstracao continuar funcional.
window.Voz = (function () {
    "use strict";
    const estado = {
        modo: "indisponivel",
        simulado: true,
        callsUrl: "",
        credencial: null,
        ferramentas: [],
        ligado: false,
        escutando: false,
        aoTexto: null,
        aoEstado: null
    };
    let pc = null, canal = null, fluxo = null, reconhecimento = null, audio = null;

    const suportaFala = () => typeof window.speechSynthesis !== "undefined";
    const suportaEscuta = () => !!(window.SpeechRecognition || window.webkitSpeechRecognition);
    const avisar = (msg) => { if (typeof estado.aoEstado === "function") estado.aoEstado(msg); };

    function configurar(credencial) {
        estado.modo = credencial.mode || "simulado";
        estado.simulado = !!credencial.simulated;
        estado.callsUrl = credencial.callsUrl || "";
        estado.credencial = credencial.ephemeralKey || null;
        estado.ferramentas = credencial.tools || [];
    }

    function ligarFala(ligado) {
        estado.ligado = !!ligado;
        if (!ligado && suportaFala()) window.speechSynthesis.cancel();
    }

    function falar(texto) {
        if (!estado.ligado || !suportaFala() || !texto) return;
        window.speechSynthesis.cancel();
        const fala = new window.SpeechSynthesisUtterance(texto);
        fala.lang = "pt-BR";
        fala.rate = 1;
        window.speechSynthesis.speak(fala);
    }

    function pararFala() { if (suportaFala()) window.speechSynthesis.cancel(); }

    // ---- Modo simulado: escuta local do navegador -------------------------------
    function iniciarEscutaLocal() {
        const Reconhecimento = window.SpeechRecognition || window.webkitSpeechRecognition;
        if (!Reconhecimento) {
            avisar("Este navegador não consegue ouvir pelo microfone. Use o campo de texto.");
            return;
        }
        reconhecimento = new Reconhecimento();
        reconhecimento.lang = "pt-BR";
        reconhecimento.interimResults = false;
        reconhecimento.maxAlternatives = 1;
        reconhecimento.onstart = () => avisar("Ouvindo… pode falar.");
        reconhecimento.onerror = (evento) => {
            const mapa = {
                "not-allowed": "O microfone está bloqueado. Libere a permissão ou use o texto.",
                "no-speech": "Não ouvi nada. Aperte o botão e fale de novo.",
                "audio-capture": "Não encontrei um microfone disponível.",
                "network": "Sem conexão para o reconhecimento de voz. Use o campo de texto."
            };
            avisar(mapa[evento.error] || "Não consegui ouvir agora. Tente de novo ou use o texto.");
            estado.escutando = false;
        };
        reconhecimento.onresult = (evento) => {
            const texto = evento.results[0][0].transcript;
            if (texto && typeof estado.aoTexto === "function") estado.aoTexto(texto, "pessoa");
        };
        reconhecimento.onend = () => {
            estado.escutando = false;
            avisar("Microfone desligado.");
        };
        reconhecimento.start();
        estado.escutando = true;
    }

    // ---- Modo realtime: WebRTC + canal de dados de eventos ----------------------
    async function iniciarRealtime() {
        if (!estado.credencial || !estado.callsUrl) {
            avisar("Sessão de voz indisponível. Use o campo de texto.");
            return;
        }
        try {
            pc = new RTCPeerConnection();
            audio = document.createElement("audio");
            audio.autoplay = true;
            pc.ontrack = (e) => { audio.srcObject = e.streams[0]; };

            fluxo = await navigator.mediaDevices.getUserMedia({ audio: true });
            pc.addTrack(fluxo.getTracks()[0], fluxo);

            canal = pc.createDataChannel("oai-events");
            canal.onmessage = (e) => tratarEvento(JSON.parse(e.data));

            const oferta = await pc.createOffer();
            await pc.setLocalDescription(oferta);
            const resposta = await fetch(estado.callsUrl, {
                method: "POST",
                body: oferta.sdp,
                headers: { Authorization: "Bearer " + estado.credencial, "Content-Type": "application/sdp" }
            });
            if (!resposta.ok) {
                avisar("Não consegui abrir a conversa por voz. Você pode continuar digitando.");
                await parar();
                return;
            }
            await pc.setRemoteDescription({ type: "answer", sdp: await resposta.text() });
            estado.escutando = true;
            avisar("Conectado. Pode falar — eu interrompo quando você falar de novo.");
        } catch (erro) {
            avisar("Falha ao ligar o microfone. Continuamos por texto.");
            await parar();
        }
    }

    async function tratarEvento(evento) {
        if (!evento || !evento.type) return;
        if (evento.type === "error") { avisar("Ocorreu um erro na conversa por voz. Tente de novo."); return; }
        if (evento.type === "response.output_audio_transcript.done" && evento.transcript) {
            if (typeof estado.aoTexto === "function") estado.aoTexto(evento.transcript, "assistente");
            return;
        }
        if (evento.type === "response.done") {
            const saida = (evento.response && evento.response.output) || [];
            for (const item of saida) {
                if (item.type === "function_call") await executarFerramenta(item);
            }
        }
    }

    // O modelo pede a ferramenta; quem valida e executa e o backend (nunca o modelo direto).
    async function executarFerramenta(chamada) {
        let resultado;
        try {
            const resposta = await fetch("/api/voice/tool-calls", {
                method: "POST",
                headers: { "Content-Type": "application/json" },
                body: JSON.stringify({ name: chamada.name, arguments: chamada.arguments || "{}" })
            });
            resultado = await resposta.json();
        } catch (erro) {
            resultado = { name: chamada.name, ok: false, errorCode: "falha_rede", errorMessage: "Não consegui falar com o servidor." };
        }
        if (canal && canal.readyState === "open") {
            canal.send(JSON.stringify({
                type: "conversation.item.create",
                item: { type: "function_call_output", call_id: chamada.call_id, output: JSON.stringify(resultado) }
            }));
            canal.send(JSON.stringify({ type: "response.create" }));
        }
    }

    async function iniciarEscuta() {
        if (estado.modo === "realtime" && estado.credencial) return iniciarRealtime();
        iniciarEscutaLocal();
    }

    async function parar() {
        estado.escutando = false;
        if (reconhecimento) { try { reconhecimento.stop(); } catch (e) { } reconhecimento = null; }
        if (canal) { try { canal.close(); } catch (e) { } canal = null; }
        if (pc) { try { pc.close(); } catch (e) { } pc = null; }
        if (fluxo) { fluxo.getTracks().forEach((t) => t.stop()); fluxo = null; }
        avisar("Microfone desligado.");
    }

    async function alternar() {
        if (estado.escutando) { await parar(); return false; }
        await iniciarEscuta();
        return true;
    }

    return {
        configurar, ligarFala, falar, pararFala, alternar, parar,
        emEscuta: () => estado.escutando,
        modo: () => estado.modo,
        simulado: () => estado.simulado,
        suportaEscuta: suportaEscuta,
        suportaFala: suportaFala,
        definirCallbackTexto: (fn) => { estado.aoTexto = fn; },
        definirCallbackEstado: (fn) => { estado.aoEstado = fn; }
    };
})();
