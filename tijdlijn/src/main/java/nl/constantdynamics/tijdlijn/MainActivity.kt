package nl.constantdynamics.tijdlijn

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import nl.constantdynamics.geschiedenis.data.EventsAsset
import nl.constantdynamics.geschiedenis.data.TijdlijnPrefs
import nl.constantdynamics.geschiedenis.model.Catalog
import nl.constantdynamics.geschiedenis.ui.Night
import nl.constantdynamics.geschiedenis.ui.phone.AppUpdate
import nl.constantdynamics.geschiedenis.ui.phone.TijdlijnPhone

class MainActivity : ComponentActivity() {
    private val inter by lazy {
        FontFamily(
            Font(R.font.inter_regular, FontWeight.Normal),
            Font(R.font.inter_medium, FontWeight.Medium),
            Font(R.font.inter_semibold, FontWeight.SemiBold),
            Font(R.font.inter_bold, FontWeight.Bold),
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        val prefs = TijdlijnPrefs(applicationContext)
        setContent {
            val catalog by produceState<Catalog?>(EventsAsset.peek()) { value = EventsAsset.load(applicationContext) }
            val update by produceState<AppUpdate?>(null) { value = Updates.check(BuildConfig.VERSION_NAME) }
            val scheme = remember {
                darkColorScheme(
                    primary = Night.Gold,
                    onPrimary = Night.Sky,
                    background = Night.Sky,
                    surface = Night.Panel,
                    onSurface = Night.Text,
                    onBackground = Night.Text,
                )
            }
            MaterialTheme(colorScheme = scheme) {
                Box(Modifier.fillMaxSize().background(Night.Sky)) {
                    TijdlijnPhone(
                        catalog = catalog,
                        prefs = prefs,
                        version = BuildConfig.VERSION_NAME,
                        onOpenUrl = ::open,
                        update = update,
                        font = inter,
                    )
                }
            }
        }
    }

    private fun open(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, "Geen app om deze link te openen", Toast.LENGTH_SHORT).show()
        }
    }
}
