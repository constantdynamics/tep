package nl.constantdynamics.tep.ui

import nl.constantdynamics.tep.system.InstallState
import nl.constantdynamics.tep.system.News
import nl.constantdynamics.tep.system.Update
import org.junit.Assert.assertEquals
import org.junit.Test

class UpdateBannerTest {
    private val plain = Update("1.15.0", "tep-1.15.0.apk", "p")
    private val circled = Update(
        "1.15.1", "tep-1.15.1.apk", "p",
        listOf(News("Een duidelijke update-banner", false), News("Words of Wisdom wisselt weer", true)),
    )

    @Test
    fun `a plain update`() {
        assertEquals("Tep 1.15.0 staat klaar" to "Tik om te installeren", bannerText(plain, InstallState.Idle))
    }

    @Test
    fun `a circled change comes first, with how many more`() {
        assertEquals(
            "Je omcirkeling is verwerkt · Tep 1.15.1" to "Words of Wisdom wisselt weer (en nog 1)",
            bannerText(circled, InstallState.Idle),
        )
    }

    @Test
    fun `the second line follows the install`() {
        assertEquals("Downloaden…", bannerText(plain, InstallState.Downloading(null)).second)
        assertEquals("Downloaden… 42%", bannerText(plain, InstallState.Downloading(42)).second)
        assertEquals("Tik in het scherm van Android op Installeren", bannerText(plain, InstallState.Confirm).second)
        assertEquals("Geen verbinding · tik om het via de browser te doen", bannerText(plain, InstallState.Failed("Geen verbinding")).second)
    }
}
