package tw.edu.ntut.csl.lightcontrol

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import tw.edu.ntut.csl.lightcontrol.data.bluetooth.ClassicBluetoothController
import tw.edu.ntut.csl.lightcontrol.data.preferences.DataStorePreferencesRepository
import tw.edu.ntut.csl.lightcontrol.data.preferences.PreferencesRepository
import tw.edu.ntut.csl.lightcontrol.data.repository.LightControllerRepository

class LightControlApp : Application() {

    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    lateinit var preferencesRepository: PreferencesRepository
        private set

    lateinit var lightControllerRepository: LightControllerRepository
        private set

    override fun onCreate() {
        super.onCreate()
        preferencesRepository = DataStorePreferencesRepository(applicationContext)
        val bluetoothController = ClassicBluetoothController(applicationContext)
        lightControllerRepository = LightControllerRepository(
            bluetoothController = bluetoothController,
            preferencesRepository = preferencesRepository,
            externalScope = applicationScope,
        )
    }
}
