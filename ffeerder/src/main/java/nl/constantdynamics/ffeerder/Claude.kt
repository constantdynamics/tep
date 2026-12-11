package nl.constantdynamics.ffeerder

import com.anthropic.client.AnthropicClient
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.errors.AnthropicIoException
import com.anthropic.errors.AnthropicServiceException
import com.anthropic.errors.BadRequestException
import com.anthropic.errors.PermissionDeniedException
import com.anthropic.errors.RateLimitException
import com.anthropic.errors.UnauthorizedException
import com.anthropic.models.beta.AnthropicBeta
import com.anthropic.models.beta.messages.BetaStopReason
import com.anthropic.models.beta.messages.MessageCreateParams
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import nl.constantdynamics.lessen.logic.Catalog
import nl.constantdynamics.lessen.logic.Tip
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * "Vraag Claude": how a tip works out for you, asked with your own API key. The request carries the tip, the subjects
 * you like and your question; nothing else about you. Refusals are retried on another Claude model by the API itself
 * (server-side fallbacks).
 */
class Claude(private val apiKey: String, private val baseUrl: String? = null) {
    companion object {
        const val MODEL = "claude-opus-5-5"

        val SYSTEM = """
            Je bent de vraagbaak in Ffeerder, een app met praktische levenslessen voor mensen in Nederland. Je krijgt één tip
            (titel, korte tekst, waarom, stappen en let op), de onderwerpen die de gebruiker interessant vindt en soms een eigen
            vraag of een korte beschrijving van de situatie.

            Leg in gewoon, warm Nederlands uit hoe de tip in die situatie uitpakt, en sluit af met de eerste concrete stap die de
            gebruiker vandaag of deze week kan zetten. Gaat de vraag over iets anders dan de tip, beantwoord hem dan kort als
            hij erbij in de buurt ligt, en zeg anders vriendelijk dat je hier alleen over deze tip meedenkt.

            Houd het kort: hoogstens zo'n 180 woorden, in korte alinea's; een opsomming mag, met regels die met een streepje
            beginnen. Gebruik geen emoji en geen opmaak als kopjes, vet of cursief.

            Ga uit van de Nederlandse regels, instanties en bedragen van de datum die je krijgt. Weet je iets niet zeker of
            verandert het vaak, zeg dat dan en noem waar de gebruiker het kan nakijken. Gaat het om geld, gezondheid of recht
            met grote gevolgen, raad dan ook een deskundige aan, zoals de huisarts, het Juridisch Loket of een onafhankelijk
            adviseur.
        """.trimIndent()

        /** What goes to Claude for [tip]: the tip itself, the subjects you like, today's date and your question. */
        fun prompt(tip: Tip, catalog: Catalog, liked: List<String>, question: String?, today: LocalDate): String = buildString {
            appendLine("Datum: ${today.format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale("nl")))}")
            appendLine()
            appendLine("Tip (${catalog.categoryOf(tip).name}): ${tip.title}")
            appendLine(tip.shortText)
            appendLine()
            appendLine("Waarom: ${tip.why}")
            if (tip.how.isNotEmpty()) {
                appendLine("Zo doe je het:")
                tip.how.forEachIndexed { i, s -> appendLine("${i + 1}. $s") }
            }
            if (tip.watch.isNotBlank()) appendLine("Let op: ${tip.watch}")
            if (liked.isNotEmpty()) {
                appendLine()
                appendLine("De gebruiker vindt vooral dit interessant: ${liked.joinToString(", ")}.")
            }
            appendLine()
            append(question?.takeIf { it.isNotBlank() }?.let { "Vraag of situatie van de gebruiker: $it" } ?: "Hoe pak ik dit aan in mijn situatie?")
        }

        /** Claude's answer as plain text: no markdown marks, bullets as dashes. */
        fun plain(text: String): String = text.lines().joinToString("\n") { line ->
            line.replace(Regex("""^\s*#{1,6}\s*"""), "")
                .replace(Regex("""^(\s*)[*•]\s+"""), "$1- ")
                .replace("**", "").replace("__", "")
        }.replace(Regex("""\n{3,}"""), "\n\n").trim()
    }

    private val client: AnthropicClient by lazy {
        AnthropicOkHttpClient.builder().apiKey(apiKey).apply { if (baseUrl != null) baseUrl(baseUrl) }.build()
    }

    /** Claude's answer; throws with a Dutch message when it cannot be had. */
    suspend fun ask(tip: Tip, catalog: Catalog, liked: List<String>, question: String?, today: LocalDate = LocalDate.now()): String =
        withContext(Dispatchers.IO) {
            val params = MessageCreateParams.builder()
                .model(MODEL)
                .maxTokens(8000L)
                .system(SYSTEM)
                .addUserMessage(prompt(tip, catalog, liked, question, today))
                // If Claude declines, the API retries on another Claude model by itself.
                .fallbacksDefault()
                .addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01)
                .build()
            val response = try {
                client.beta().messages().create(params)
            } catch (e: UnauthorizedException) {
                throw ClaudeException("Claude kent deze sleutel niet. Controleer of je hem goed hebt overgenomen, of maak een nieuwe.")
            } catch (e: PermissionDeniedException) {
                throw ClaudeException("Deze sleutel mag Claude niet gebruiken. Kijk op console.anthropic.com bij je sleutels.")
            } catch (e: RateLimitException) {
                throw ClaudeException("Even te veel vragen tegelijk. Probeer het over een minuut opnieuw.")
            } catch (e: BadRequestException) {
                val low = e.message.orEmpty().lowercase(Locale.ROOT)
                throw ClaudeException(
                    if ("credit" in low) "Je tegoed bij Anthropic is op. Vul het aan op console.anthropic.com."
                    else "Claude kon deze vraag niet aannemen.",
                )
            } catch (e: AnthropicServiceException) {
                throw ClaudeException("Claude is even niet bereikbaar. Probeer het straks opnieuw.")
            } catch (e: AnthropicIoException) {
                throw ClaudeException("Geen verbinding met Claude. Heb je internet?")
            } catch (e: LinkageError) {
                throw ClaudeException("Vraag Claude werkt niet op dit toestel.")
            }
            if (response.stopReason().orElse(null) == BetaStopReason.REFUSAL) {
                throw ClaudeException("Claude wil hier niet op ingaan. Probeer je vraag anders te stellen.")
            }
            val text = response.content().mapNotNull { block -> block.text().orElse(null)?.text() }.joinToString("\n\n")
            plain(text).ifBlank { throw ClaudeException("Claude gaf een leeg antwoord. Probeer het opnieuw.") }
        }
}

class ClaudeException(message: String) : Exception(message)
