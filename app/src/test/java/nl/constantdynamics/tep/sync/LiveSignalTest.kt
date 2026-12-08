package nl.constantdynamics.tep.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LiveSignalTest {
    @Test
    fun `the topic matches the server's appsync live_topic`() {
        // Known answer from the server: appsync.live_topic(sha256(convert_to(auth, 'UTF8'))).
        assertEquals("as-d3dacfe35bed5d23ba4646128ccb8046", LiveSignal.topic("TepLiveTestAuthAAAAAAAAAAAAAAAAAAAAAAAAAAAA"))
    }

    @Test
    fun `only a changed broadcast on a joined topic is a signal`() {
        val joined = mapOf("as-1" to SourceId.HABITBATTLE)
        val msg = """{"event":"broadcast","topic":"realtime:as-1","ref":null,"payload":{"type":"broadcast","event":"changed","payload":{"id":"x","rev":42}}}"""
        assertEquals(SourceId.HABITBATTLE to 42L, LiveSignal.parse(msg, joined))
        assertNull(LiveSignal.parse(msg.replace("as-1", "as-2"), joined))
        assertNull(LiveSignal.parse(msg.replace("\"changed\"", "\"other\""), joined))
        assertNull(LiveSignal.parse("""{"event":"phx_reply","topic":"realtime:as-1","payload":{"status":"ok"}}""", joined))
        assertNull(LiveSignal.parse("not json", joined))
    }
}
