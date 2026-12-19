package ir.saate.sefr

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import java.net.Socket
import org.junit.*
import org.junit.Assert.*
import sefr.*

class HostTest {
    @get:Rule val ui=createAndroidComposeRule<MainActivity>()
    @Test fun tableOverWifi() {
        androidx.test.platform.app.InstrumentationRegistry.getArguments().getString("side")?.let { return pairedDevice(it) }
        val table=(ui.activity.application as Zero).table
        val clients=mutableMapOf<Int,Socket>()
        fun current()=table.screen.value.v!!
        fun waitFor(check:()->Boolean) {
            val end=now()+25000
            while(!check()) {
                clients.values.forEach { it.send(Request()); it.receive<Reply>() }
                check(now()<end) { "مرحله به‌موقع عوض نشد" }
                Thread.sleep(280)
            }
        }
        try {
            ui.waitUntil(8000) { !table.screen.value.busy }
            ui.onNodeWithText("ساخت اتاق").performScrollTo().performClick()
            ui.onNodeWithText("فقط مدیریت می‌کنم").performScrollTo().performClick()
            ui.onAllNodesWithText("ساخت اتاق").onLast().performScrollTo().performClick()
            ui.waitUntil(12000) { table.screen.value.v!=null || table.screen.value.error.isNotEmpty() }
            val s=table.screen.value
            val inv=requireNotNull(s.invite) { s.error }
            val pins=mutableMapOf<Int,Hello>()
            fun join(i:Int) {
                val client=connect(Socket(),inv.host,inv.port,Pinned(inv.pin))
                val h=pins[i] ?: Hello(name="مهمان$i",ticket=inv.ticket,room=inv.room)
                client.send(h)
                val reply=client.receive<Reply>()
                assertEquals("",reply.error)
                clients[i]=client;pins[i]=Hello(chair=reply.chair,token=h.next)
            }
            fun request(i:Int,c:Command?=null):View {
                val socket=clients.getValue(i)
                socket.send(Request(c))
                val r=socket.receive<Reply>()
                assertEquals("",r.error)
                return r.v!!
            }
            fun act(i:Int,op:Op,target:Int=0)=request(i,request(i).command(op,target))
            fun host(op:Op,settings:Rules?=null) {
                val cmd=current().command(op,r=settings)
                table.command(cmd)
                waitFor { current().seq>=cmd.seq }
            }
            for(i in 1..8) join(i)
            host(Op.CONFIG,Rules(night=15,vote=10,voice=false))
            for(i in 1..8) act(i,Op.READY,1)
            waitFor {current().problem==""}
            host(Op.START)
            val cards=(1..8).associateWith { request(it).role!! }
            for(i in 1..8) act(i,Op.SEEN)
            waitFor {current().phase==Phase.DAY}
            repeat(8) {host(Op.SKIP)}
            for(i in 1..8) act(i,Op.PICK)
            waitFor {current().phase==Phase.RESULT}
            waitFor {current().phase==Phase.NIGHT}
            val person=cards.filterValues {it==Role.TOWN}.keys.first()
            for((i,r) in cards) act(i,Op.PICK,when(r) {
                Role.DOC,Role.BOSS,Role.MOB -> person
                Role.DET -> cards.entries.first {it.value==Role.BOSS}.key
                else -> 0
            })
            val doctor=cards.entries.first {it.value==Role.DOC}.key
            clients[doctor]!!.close();join(doctor)
            assertEquals(person,request(doctor).pick)
            assertEquals(Role.DOC,request(doctor).role)
            waitFor { current().phase==Phase.DAWN }
            assertEquals("دیشب کسی از بازی خارج نشد",current().result)
            for((i,r) in cards) assertEquals(r==Role.DET,request(i).answer.endsWith("غیرمشکوک"))
        } finally {
            clients.values.forEach { it.close() }
            table.clear()
            ui.waitUntil(9000) { !table.screen.value.busy }
        }
    }
    private fun pairedDevice(side:String) {
        val table=(ui.activity.application as Zero).table
        val file=java.io.File(ui.activity.cacheDir,"pair.txt")
        val sockets=mutableListOf<Socket>()
        var relay:java.net.ServerSocket?=null
        fun current()=table.screen.value.v!!
        fun until(ok:()->Boolean) {
            val end=now()+65000
            while(!ok()) {
                check(now()<end) { "انتظار اتصال دو دستگاه تمام شد" }
                sockets.forEach { it.send(Request()); it.receive<Reply>() }
                Thread.sleep(230)
            }
        }
        fun submit(op:Op,target:Int=0,rules:Rules?=null) {
            val c=current().command(op,target,rules)
            table.command(c);until {current().seq>=c.seq}
        }
        try {
            ui.waitUntil(9000) { !table.screen.value.busy }
            if(side=="guest") {
                until { file.exists() && file.length()>0 }
                val inv=Invite.parse(file.readText().trim())
                table.probe(inv.host,inv.port)
                until { !table.screen.value.busy }
                assertTrue(inv.pin==table.screen.value.confirmed?.pin)
                table.join(inv,"مینا","")
                until { table.screen.value.v!=null }
                submit(Op.READY,1)
                until {current().phase==Phase.CARD}
                val role=current().role
                assertNotNull(role)
                submit(Op.SEEN)
                until {current().phase==Phase.VOTE}
                submit(Op.PICK,0)
                until {current().phase==Phase.NIGHT}
                val choice=current().choices.firstOrNull()?:0
                submit(Op.PICK,choice)
                assertEquals(choice,current().pick)
                assertEquals(role,current().role)
                until {current().phase==Phase.DAWN}
            } else {
                table.begin(interfaces().first(),"",true)
                until {table.screen.value.invite!=null}
                submit(Op.CONFIG,rules=Rules(counts=listOf(0,1,1,1,2),night=15,vote=10,voice=false))
                val inv=table.screen.value.invite!!

                fun call(s:Socket,c:Command?=null):View {
                    s.send(Request(c));return s.receive<Reply>().v!!
                }
                repeat(4) {
                    val s=connect(Socket(),inv.host,inv.port,Pinned(inv.pin))
                    s.send(Hello(name="بازیکن$it",room=inv.room,ticket=inv.ticket))
                    assertNotNull(s.receive<Reply>().v)
                    sockets.add(s)
                }
                // ADB forwards only to loopback. Relay TLS records unchanged in this fixture.
                val bridge=java.net.ServerSocket(39183,2,java.net.InetAddress.getByName("127.0.0.1"))
                relay=bridge
                kotlin.concurrent.thread(isDaemon=true) {
                    runCatching {
                        repeat(2) {
                            val front=bridge.accept()
                            val back=Socket(inv.host,inv.port)
                            for((src,dst) in listOf(front to back,back to front)) kotlin.concurrent.thread(isDaemon=true) {
                                runCatching { src.getInputStream().copyTo(dst.getOutputStream()) }
                                runCatching { dst.shutdownOutput(); src.shutdownInput() }
                            }
                        }
                    }
                }
                file.writeText(inv.copy(host="10.0.2.2",port=39183).qr())
                until {current().seats.size==5}
                for(s in sockets) call(s,call(s).command(Op.READY,1))
                until { current().problem=="" }
                submit(Op.START)
                for(s in sockets) call(s,call(s).command(Op.SEEN))
                until {current().phase==Phase.DAY}
                repeat(5) { submit(Op.SKIP) }
                until {current().phase==Phase.DAWN}
                Thread.sleep(1500)
            }
        } finally {
            relay?.close()
            file.delete()
            sockets.forEach {it.close()}
            table.clear();ui.waitUntil(9000) { !table.screen.value.busy }
        }
    }

}
