package nl.constantdynamics.ffeerder

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import nl.constantdynamics.lessen.logic.Catalog
import nl.constantdynamics.tep.sync.Rpc
import java.io.File

/** One store for the whole app: the screen and the reminder read and write the same documents. */
class FfeerderApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val catalog: Catalog by lazy { Catalog.load(this) }
    val store: FfeerderStore by lazy { FfeerderStore(File(filesDir, "ffeerder"), catalog, Rpc(), scope).also { it.load() } }
    val vault: KeyVault by lazy { KeyVault(this) }
}
