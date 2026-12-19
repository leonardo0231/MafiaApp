package sefr

import java.net.Socket
import kotlin.concurrent.thread

/** Optional participants for a private hardware test. Never in the Android source set. */
object Guests {
    @JvmStatic fun main(args:Array<String>) {
        require(args.size==3) { "Expected local IPv4, port and guest count" }
        val ip=digits(args[0])
        val port=digits(args[1]).toInt()
        val count=digits(args[2]).toInt()
        require(local(ip) && port in 1..65535 && count in 1..15)
        val probe=Pinned("")
        Socket().use { socket -> runCatching { connect(socket,ip,port,probe) } }
        check(probe.observed.isNotBlank()) { "Could not verify local server" }
        print("Enter the 16 hex characters displayed on the host, then press Enter: ")
        val confirmed=readln().replace(" ","").lowercase()
        require(confirmed==probe.observed.take(16)) { "Host mismatch" }
        print("Enter the invitation code locally: ")
        val pass=digits(readln().trim())
        require(pass.matches(Regex("[0-9]{6}")))
        (1..count).map { index ->
            thread {
                try {
                    Socket().use { raw ->
                        val client=connect(raw,ip,port,Pinned(probe.observed))
                        client.soTimeout=65000
                        client.send(Hello(name="آزمایش$index",pass=pass))
                        var v=client.receive<Reply>().v ?: error("denied")
                        client.soTimeout=8000
                        println("Seat ${v.me} joined")
                        while(v.phase!=Phase.END) {
                            val seat=v.seats.first { it.no==v.me }
                            val cmd=when {
                                v.frozen!=null || v.paused>0 || !seat.alive -> null
                                v.phase==Phase.LOBBY && !seat.ready -> v.command(Op.READY,1)
                                v.phase==Phase.CARD && !v.seen -> v.command(Op.SEEN)
                                v.phase in listOf(Phase.NIGHT,Phase.VOTE,Phase.TIE) && v.pick==null ->
                                    v.command(Op.PICK,v.choices.randomOrNull()?:0)
                                else -> null
                            }
                            client.send(Request(cmd))
                            v=client.receive<Reply>().v ?: break
                            Thread.sleep(450)
                        }
                    }
                } catch(_:Exception) { println("Test guest $index stopped") }
            }
        }.forEach { it.join() }
    }
}
