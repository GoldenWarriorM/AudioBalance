package gwm.audiobalance

import android.app.Application
import gwm.audiobalance.system.BalanceController

class AudioBalanceApp : Application() {
    lateinit var controller: BalanceController
        private set

    override fun onCreate() {
        super.onCreate()
        controller = BalanceController(this)
        controller.start()
    }
}
