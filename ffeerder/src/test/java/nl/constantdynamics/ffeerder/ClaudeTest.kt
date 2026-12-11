package nl.constantdynamics.ffeerder

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import nl.constantdynamics.lessen.logic.Catalog
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.time.LocalDate

/** "Vraag Claude" against a local stand-in for the API: what goes out, and how answers and errors come back. */
class ClaudeTest {
    private val catalog = Catalog.parse(File("../lessen/src/main/assets/lessen/tips.json").readText())
    private val tip = catalog.tip(11)!!
    private val server = MockWebServer().apply { start() }
    private var body = ""
    private var headers = mapOf<String, String>()

    private fun respond(status: Int, json: String) =
        server.enqueue(MockResponse().setResponseCode(status).setHeader("Content-Type", "application/json").setBody(json))

    private fun taken() {
        val r = server.takeRequest()
        body = r.body.readUtf8()
        headers = r.headers.toMultimap().mapKeys { it.key.lowercase() }.mapValues { it.value.joinToString(",") }
    }

    @After fun stop() = server.shutdown()

    private val claude get() = Claude("sk-ant-test", server.url("/").toString().trimEnd('/'))

    private fun message(text: String, stop: String = "end_turn") = """
        {"id":"msg_1","type":"message","role":"assistant","model":"claude-opus-5-5",
         "content":[{"type":"thinking","thinking":"","signature":"x"},{"type":"text","text":${JsonPrimitive(text)}}],
         "stop_reason":"$stop","stop_sequence":null,"usage":{"input_tokens":900,"output_tokens":300}}
    """.trimIndent()

    @Test fun asksOpusWithFallbacksAndGetsPlainText() = runBlocking {
        respond(200, message("## Voor jou\n**Begin** zo:\n* Bel de installateur\n* Zet het in je agenda"))
        val answer = claude.ask(tip, catalog, listOf("je koophuis"), "Ik heb een combiketel van 12 jaar", LocalDate.of(2026, 12, 11))
        taken()
        assertEquals("Voor jou\nBegin zo:\n- Bel de installateur\n- Zet het in je agenda", answer)

        val req = Json.parseToJsonElement(body) as JsonObject
        assertEquals("claude-opus-5-5", (req["model"] as JsonPrimitive).content)
        assertEquals("default", (req["fallbacks"] as JsonPrimitive).content)
        assertTrue(headers["anthropic-beta"].orEmpty().contains("server-side-fallback-2026-07-01"))
        // The SDK sends the key itself (as a bearer token since API version 2026-10-21, else as x-api-key).
        assertTrue(headers["authorization"] == "Bearer sk-ant-test" || headers["x-api-key"] == "sk-ant-test")
        assertFalse("thinking" in req)
        val prompt = req.toString()
        assertTrue(prompt.contains(tip.title))
        assertTrue(prompt.contains("combiketel van 12 jaar"))
        assertTrue(prompt.contains("je koophuis"))
        assertTrue(prompt.contains("11 december 2026"))
    }

    @Test fun aRefusalBecomesAMessage() = runBlocking {
        respond(200, message("", stop = "refusal"))
        try {
            claude.ask(tip, catalog, emptyList(), null)
            fail()
        } catch (e: ClaudeException) {
            assertTrue(e.message!!.contains("niet op ingaan"))
        }
    }

    @Test fun aWrongKeyBecomesAMessage() = runBlocking {
        respond(401, """{"type":"error","error":{"type":"authentication_error","message":"invalid x-api-key"}}""")
        try {
            claude.ask(tip, catalog, emptyList(), null)
            fail()
        } catch (e: ClaudeException) {
            assertTrue(e.message!!.contains("sleutel"))
        }
    }

    @Test fun noCreditBecomesAMessage() = runBlocking {
        respond(400, """{"type":"error","error":{"type":"invalid_request_error","message":"Your credit balance is too low to access the Anthropic API."}}""")
        try {
            claude.ask(tip, catalog, emptyList(), null)
            fail()
        } catch (e: ClaudeException) {
            assertTrue(e.message!!.contains("tegoed"))
        }
    }

    @Test fun plainKeepsParagraphs() {
        assertEquals("Een\n\nTwee", Claude.plain("Een\n\n\n\nTwee"))
        assertEquals("- a\n  - b", Claude.plain("* a\n  • b"))
    }
}
