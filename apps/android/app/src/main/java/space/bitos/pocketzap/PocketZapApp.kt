package space.bitos.pocketzap

import android.app.Application
import space.bitos.pocketzap.core.rustbridge.RustCore

class PocketZapApp : Application() {
    override fun onCreate() {
        super.onCreate()
        RustCore.initialize(this)
    }
}
