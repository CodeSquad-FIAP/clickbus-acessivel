package br.fiap.clickbusacessivel.data

import android.content.Context
import br.fiap.clickbusacessivel.core.config.AppConfig
import br.fiap.clickbusacessivel.data.local.ArmazemEmArquivo
import br.fiap.clickbusacessivel.data.local.PreferenciasDeModelo
import br.fiap.clickbusacessivel.data.local.QrComZxing
import br.fiap.clickbusacessivel.data.local.RegistroDaConversa
import br.fiap.clickbusacessivel.data.remote.ApiClient
import br.fiap.clickbusacessivel.data.repository.AuthLocais
import br.fiap.clickbusacessivel.data.repository.AuthRemotos
import br.fiap.clickbusacessivel.data.repository.AuthRepository
import br.fiap.clickbusacessivel.data.repository.BookingsLocais
import br.fiap.clickbusacessivel.data.repository.BookingsRemotos
import br.fiap.clickbusacessivel.data.repository.BookingsRepository
import br.fiap.clickbusacessivel.data.repository.TripsLocais
import br.fiap.clickbusacessivel.data.repository.TripsRemotos
import br.fiap.clickbusacessivel.data.repository.TripsRepository
import br.fiap.clickbusacessivel.data.repository.VoiceLocal
import br.fiap.clickbusacessivel.data.repository.VoiceRemoto
import br.fiap.clickbusacessivel.data.repository.VoiceRepository
import br.fiap.clickbusacessivel.domain.model.SessaoVoz
import br.fiap.clickbusacessivel.local.CerebroDeModelo
import br.fiap.clickbusacessivel.local.MotorLocal
import br.fiap.clickbusacessivel.local.TranscritorGroq
import br.fiap.clickbusacessivel.voice.GeminiVoiceClient
import br.fiap.clickbusacessivel.voice.GravadorDeVoz
import br.fiap.clickbusacessivel.voice.LocalVoiceEngine
import br.fiap.clickbusacessivel.voice.MotorDeVozTempoReal
import br.fiap.clickbusacessivel.voice.RealtimeVoiceClient
import br.fiap.clickbusacessivel.voice.VoiceController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File

/**
 * Montagem unica das dependencias. Sem `-PapiBaseUrl=...` no build o aplicativo roda em MODO LOCAL:
 * catalogo, regras de compra, bilhete (QR) e a conversa por voz ficam no aparelho, sem servidor.
 */
object ServiceLocator {

    private val escopo = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    lateinit var api: ApiClient private set
    lateinit var trips: TripsRepository private set
    lateinit var auth: AuthRepository private set
    lateinit var bookings: BookingsRepository private set
    lateinit var voiceRepo: VoiceRepository private set
    lateinit var voice: VoiceController private set

    /** true = tudo no aparelho (padrao); false = API .NET configurada no build. */
    var modoLocal: Boolean = true
        private set

    /** Chave do modelo de entendimento (vem do build, fora do repositorio). */
    lateinit var modelo: PreferenciasDeModelo
        private set

    /** Registro da conversa em arquivo, para diagnostico (nao aparece na interface). */
    var registro: RegistroDaConversa? = null
        private set

    private var realtime: MotorDeVozTempoReal? = null
    private var gemini: MotorDeVozTempoReal? = null
    private var local: LocalVoiceEngine? = null
    private var gravador: GravadorDeVoz? = null

    fun init(context: Context) {
        if (::trips.isInitialized) return
        val app = context.applicationContext
        AppConfig.init(app)   // idempotente

        api = ApiClient()
        voice = VoiceController(escopo)
        local = LocalVoiceEngine(app)
        gravador = GravadorDeVoz(app)
        modoLocal = !AppConfig.modoOnline

        if (AppConfig.modoOnline) {
            trips = TripsRemotos(api)
            auth = AuthRemotos(api)
            bookings = BookingsRemotos(api)
            voiceRepo = VoiceRemoto(api)
            realtime = RealtimeVoiceClient(app, voiceRepo, escopo)
            gemini = GeminiVoiceClient(app, voiceRepo, escopo)
        } else {
            val armazem = ArmazemEmArquivo(File(app.filesDir, "reservas.json"))
            // a cada abertura o aplicativo comeca limpo (nenhuma compra, reserva ou bilhete anterior)
            armazem.limpar()
            val motor = MotorLocal(armazem = armazem, gerarQr = QrComZxing())
            val preferenciasDoModelo = PreferenciasDeModelo(app)
            registro = RegistroDaConversa(app)
            trips = TripsLocais(motor)
            auth = AuthLocais(app)
            bookings = BookingsLocais(motor)
            voiceRepo = VoiceLocal(
                motor = motor,
                cerebro = CerebroDeModelo(preferenciasDoModelo.provedor()),
                modeloAtivo = { preferenciasDoModelo.emUso },
                transcritor = TranscritorGroq(chave = { preferenciasDoModelo.chave })
            )
            modelo = preferenciasDoModelo
        }
    }

    /**
     * Define o modo de voz. No modo local a conversa e por regras no proprio aparelho; no modo online
     * usa a sessao devolvida pelo backend (Gemini Live gratuito, OpenAI Realtime pago ou regras).
     */
    fun configurarVoz(sessao: SessaoVoz, transcricaoNoServidor: Boolean = false) {
        val motorTempoReal = if (sessao.modo.contains("gemini", ignoreCase = true)) gemini else realtime
        voice.configurar(sessao, motorTempoReal, local, gravador, transcricaoNoServidor)
    }
}
