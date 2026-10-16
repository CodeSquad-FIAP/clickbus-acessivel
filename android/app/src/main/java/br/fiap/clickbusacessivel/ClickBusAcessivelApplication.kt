package br.fiap.clickbusacessivel

import android.app.Application
import br.fiap.clickbusacessivel.core.config.AppConfig
import br.fiap.clickbusacessivel.data.ServiceLocator

/** Ponto unico de inicializacao: configura cliente HTTP, repositorios e preferencias. */
class ClickBusAcessivelApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        AppConfig.init(this)
        ServiceLocator.init(this)
    }
}
