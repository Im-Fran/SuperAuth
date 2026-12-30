package cl.franciscosolis.superauth.global.attack

import java.net.InetAddress
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

class AttackGateTest {

    private val time = TestTimeSource()
    private var mode = AttackMode.ON
    private val limits = AttackLimits(
        autoPerMinute = 5,
        autoTime = 10.minutes,
        minPlaytime = 30.minutes,
        maxOnline = 2,
        maxPerMinute = 3,
        queueTime = 60.seconds,
    )
    private val gate = AttackGate(limits, { mode }, time)
    private val online = mutableListOf<Pair<String, InetAddress>>()

    private fun ip(last: Int, net: Int = 7) = InetAddress.getByName("203.0.$net.$last")

    private fun join(name: String, address: InetAddress = ip(1), playtime: kotlin.time.Duration? = 60.minutes) =
        gate.check(name, address, playtime, online)

    @Test
    fun `lets everyone in when it is off`() {
        mode = AttackMode.OFF
        repeat(20) { assertEquals(Verdict.Allowed, join("p$it", playtime = null)) }
    }

    @Test
    fun `refuses who has no account or too little playtime`() {
        assertEquals(Verdict.Unknown, join("new", playtime = null))
        assertEquals(Verdict.Unknown, join("fresh", playtime = 29.minutes))
        assertEquals(Verdict.Allowed, join("old", playtime = 30.minutes))
    }

    @Test
    fun `counts those admitted who are not online yet`() {
        assertEquals(Verdict.Allowed, join("a"))
        assertEquals(Verdict.Allowed, join("b"))
        assertEquals(Verdict.Queued(1), join("c"))
    }

    @Test
    fun `limits how many of a range are online, and no other range`() {
        online += "a" to ip(1)
        online += "b" to ip(2)
        assertEquals(Verdict.Queued(1), join("c", ip(3)))
        assertEquals(Verdict.Allowed, join("d", ip(3, net = 8)))
    }

    @Test
    fun `keeps the turn of who comes back`() {
        online += "a" to ip(1)
        online += "b" to ip(2)
        assertEquals(Verdict.Queued(1), join("first"))
        assertEquals(Verdict.Queued(2), join("second"))
        online.removeLast()
        assertEquals(Verdict.Queued(2), join("second"))
        assertEquals(Verdict.Allowed, join("first"))
    }

    @Test
    fun `forgets who stops trying`() {
        online += "a" to ip(1)
        online += "b" to ip(2)
        join("gone")
        time += 40.seconds
        assertEquals(Verdict.Queued(2), join("waiting"))
        time += 40.seconds
        assertEquals(Verdict.Queued(1), join("waiting"))
    }

    @Test
    fun `limits the entries per minute of a range`() {
        repeat(3) {
            assertEquals(Verdict.Allowed, join("p$it"))
            time += 1.seconds
            online.clear()
            // Their reservation ends when they leave.
            gate.left("p$it")
        }
        assertEquals(Verdict.Queued(1), join("p3"))
        time += 60.seconds
        assertEquals(Verdict.Allowed, join("p3"))
    }

    @Test
    fun `turns on by itself under many connections and off when they stop`() {
        mode = AttackMode.AUTO
        repeat(4) { assertEquals(Verdict.Allowed, join("p$it", ip(1, net = it), playtime = null)) }
        assertEquals(Verdict.Unknown, join("p4", ip(1, net = 4), playtime = null))
        time += 9.minutes
        assertEquals(Verdict.Unknown, join("later", playtime = null))
        time += 2.minutes
        assertEquals(Verdict.Allowed, join("later", playtime = null))
    }

    @Test
    fun `is not turned on or kept on by one who retries`() {
        mode = AttackMode.AUTO
        repeat(20) { assertEquals(Verdict.Allowed, join("same", playtime = null)) }
        repeat(4) { join("p$it", ip(1, net = it), playtime = null) }
        assertEquals(Verdict.Unknown, join("new", playtime = null))
        repeat(66) {
            time += 10.seconds
            join("same", playtime = null)
        }
        assertEquals(Verdict.Allowed, join("same", playtime = null))
    }

    @Test
    fun `says when it turns on by itself and how long it has left`() {
        mode = AttackMode.AUTO
        val told = mutableListOf<Pair<Boolean, kotlin.time.Duration>>()
        val gate = AttackGate(limits, { mode }, time) { starting, left -> told += starting to left }
        var bots = 0
        fun bot() = gate.check("bot${bots++}", ip(1), null, online)

        repeat(4) { bot() }
        assertEquals(emptyList(), told)
        repeat(3) { bot() }
        assertEquals(listOf(true to 10.minutes), told)
        time += 20.seconds
        bot()
        assertEquals(false to 10.minutes, told.last())
        time += 11.minutes
        repeat(5) { bot() }
        assertEquals(true to 10.minutes, told.last())
    }
}
