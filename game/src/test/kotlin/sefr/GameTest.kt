package sefr

import org.junit.Assert.*
import org.junit.Test
import kotlinx.serialization.*
import java.net.Socket
import okhttp3.tls.*

private val fixed=object:java.util.Random() { override fun nextInt(bound:Int)=bound-1 }
class GameTest {
    private var t=300L
    private val g=Game(seats=(1..8).map { Seat(it,"نفر$it",ready=true) }.toMutableList())
    private fun ok(i:Int,op:Op,n:Int=0) = assertEquals("",g.apply(i,g.view(i).command(op,n),t,fixed))
    private fun advance() {t=g.until;g.tick(t)}
    private fun vote() {
        ok(1,Op.START);(1..8).forEach {ok(it,Op.SEEN)}
        repeat(8){ok(1,Op.SKIP)}
    }
    private fun night() {vote();advance();advance();assertEquals(Phase.NIGHT,g.phase)}
    @Test fun composition() {
        assertFalse(Rules().problem(7).isEmpty())
        assertTrue(Rules(counts=listOf(0,1,1,1,2)).problem(5).isEmpty())
        assertTrue(Rules(counts=listOf(1,2,1,1,7)).problem(12).isEmpty())
        assertFalse(Rules(counts=listOf(1,0,1,1,5)).problem(8).isEmpty())
        assertFalse(Rules(counts=listOf(1,3,1,1,2)).problem(8).isEmpty())
        g.seats[1].connected=false
        val c=g.view(1).command(Op.START)
        assertNotEquals("",g.apply(1,c,t))
        g.seats[1].connected=true; ok(1,Op.START)
        val deck=g.roles.toMap()
        assertEquals(g.rules.counts,Role.entries.map { g.roles.values.count { r->r==it } })
        assertNotEquals("",g.apply(1,c,t)); assertEquals(deck,g.roles)
    }
    @Test fun resetAndTiming() {
        ok(1,Op.READY,1)
        val r=g.rules.copy(intro=true)
        assertEquals("",g.apply(1,g.view(1).command(Op.CONFIG,r=r),t))
        assertFalse(g.seats.any { it.ready })
        (1..8).forEach { ok(it,Op.READY,1) }
        ok(1,Op.START);(1..8).forEach {ok(it,Op.SEEN)}
        assertEquals(Phase.INTRO,g.phase);assertEquals(20000L,g.duration)
        advance();assertEquals(Phase.DAY,g.phase)
    }
    @Test fun boundaryAndReplay() {
        night()
        val a=g.view(1).command(Op.PICK,5)
        val b=a.copy(seq=a.seq+1,id=uid(),target=6)
        t=g.until-1
        assertEquals("",g.apply(1,b,t))
        assertNotEquals("",g.apply(1,b,t));assertNotEquals("",g.apply(1,a,t))
        val c=g.view(1).command(Op.PICK,7)
        assertNotEquals("",g.apply(1,c,++t));val stage=g.stage
        assertNotEquals("",g.apply(1,c,++t));assertEquals(stage,g.stage)
        assertFalse(g.seats[5].alive);assertEquals(1,g.seats.count { !it.alive })
    }
    @Test fun pauseAndSync() {
        night();val end=g.until;ok(1,Op.PAUSE)
        assertNotEquals("",g.apply(3,g.view(3).command(Op.PICK,3),t))
        t+=5000;ok(1,Op.RESUME);ok(1,Op.EXTEND)
        assertEquals(end+20000,g.until)
        for(op in listOf(Op.EXTEND,Op.PAUSE)) assertNotEquals("",g.apply(1,g.view(1).command(op),t))
        val sync=Sync()
        repeat(5) {sync.add(80000,80020,2010)}
        sync.add(80000,89000,2100);assertEquals(-78000L,sync.offset)
    }
    @Test fun selfAndRecovery() {
        night();ok(3,Op.PICK,3);ok(1,Op.PICK,5);ok(2,Op.PICK,6);ok(4,Op.PICK,2)
        val copy=wire.decodeFromString<RoomState>(wire.encodeToString(RoomState(g)))
        copy.restore(0,g.until+1)
        assertEquals("نفر2 • مشکوک",copy.g.view(4).answer)
        assertFalse(copy.g.seats[4].alive)
        copy.restore(0,g.until+2);assertEquals(1,copy.g.seats.count { !it.alive })
        advance();assertTrue(g.savedSelf);advance()
        repeat(7){ok(1,Op.SKIP)};advance();advance()
        assertFalse(3 in g.view(3).choices)
        val state=RoomState(g,remaining=12345)
        state.restore(1,10);g.tick(999999);assertEquals(12345L,g.frozen)
        t=999999;ok(1,Op.RECOVER);assertEquals(12345L,g.until-t)
    }
    @Test fun deadDetective() {
        night();ok(1,Op.PICK,4);ok(4,Op.PICK,1);advance()
        assertEquals("",g.view(4).answer);assertNull(g.view(4).role)
    }
    @Test fun tiesHostEliminationAndParity() {
        vote();ok(3,Op.PICK,1);ok(4,Op.PICK,2);advance()
        assertEquals(listOf(1,2),g.view(4).choices)
        ok(3,Op.PICK,1);ok(4,Op.PICK,2);advance()
        assertTrue(g.seats.all { it.alive });advance();advance();advance()
        repeat(8){ok(1,Op.SKIP)};ok(3,Op.PICK,1);advance()
        assertFalse(g.seats.first().alive);advance();advance();advance();ok(1,Op.SKIP)
        assertNotEquals("",g.apply(1,g.view(1).command(Op.PICK,3),t))
    }
    @Test fun autoResume() {
        night();ok(1,Op.PAUSE);t+=30000;g.tick(t);assertEquals(0L,g.paused)
        ok(2,Op.PICK,6);ok(2,Op.PICK,0);advance();assertTrue(g.seats.all { it.alive })
    }
    @Test fun input() {
        assertEquals("1234",digits("۱٢۳4"));assertFalse(local("8.8.8.8"))
        assertTrue(runCatching {Invite.parse("https://example.org")}.isFailure)
        val inv=Invite("10.0.0.2",3213,"a".repeat(64),uid(),uid())
        assertEquals(inv,Invite.parse(inv.qr()))
    }
}

class TableTest {
    @Test fun cityWins()=simulate(true)
    @Test fun mafiaWins()=simulate(false)
    private fun simulate(city:Boolean) {
        var now=10L
        val state=RoomState(Game(managerOnly=true)); state.renew(now)
        val host=Host(state,{now},{},fixed)
        val cert=HeldCertificate.Builder().commonName("table").build()
        val ctx=HandshakeCertificates.Builder().heldCertificate(cert).build().sslContext()
        Listener(ctx,"127.0.0.1",0,host::serve).use { server ->
            fun dial()=connect(Socket(),"127.0.0.1",server.bound,Pinned(pin(cert.certificate)))
            val clients=mutableMapOf<Int,Socket>()
            val credentials=mutableMapOf<Int,Hello>()
            val g=state.g
            fun enter(i:Int) {
                val h=credentials[i] ?: Hello(name="نفر$i",room=state.room,ticket=state.ticket)
                val s=dial();s.send(h)
                val r=s.receive<Reply>();assertEquals("",r.error);assertEquals(i,r.v!!.me)
                credentials[i]=Hello(chair=r.chair,token=h.next);clients[i]=s
            }
            fun call(i:Int,c:Command?=null):Reply {
                if(i==0) return host.update(c)
                val s=clients.getValue(i);s.send(Request(c));return s.receive()
            }
            fun v(i:Int)=call(i).v!!
            fun act(i:Int,op:Op,n:Int=0)=assertEquals("",call(i,v(i).command(op,n)).error)
            fun advance() {now=g.until;host.update()}
            fun toVote() {while(g.phase==Phase.DAY) act(0,Op.SKIP)}
            for(i in 1..8) enter(i)
            for(i in 1..8) act(i,Op.READY,1)
            assertNotEquals("",call(5,v(5).command(Op.START)).error)
            act(0,Op.START); assertNull(v(0).role)
            val deal=g.roles.toMap()
            assertEquals(listOf(Role.BOSS,Role.MOB,Role.DOC,Role.DET),deal.values.take(4))
            assertEquals(listOf(1,2),v(2).allies)
            for(i in 1..8) act(i,Op.SEEN)
            toVote()
            for(i in 1..8) act(i,Op.PICK,0)
            advance();advance()
            act(1,Op.PICK,5);act(2,Op.PICK,5);act(3,Op.PICK,5);act(4,Op.PICK,1)
            val old=credentials.getValue(3)
            clients[3]!!.close();enter(3);assertEquals(5,v(3).pick)
            dial().use { it.send(old.copy(next=uid()));assertNull(it.receive<Reply>().v) }
            val citizen=wire.encodeToString(v(6))
            assertFalse(citizen.contains("BOSS") || citizen.contains("MOB") || citizen.contains("DOC"))
            assertNull(v(6).pick);assertTrue(v(6).choices.isEmpty())
            assertNotEquals("",call(6,v(6).command(Op.PICK,5)).error)
            advance()
            assertEquals(deal,g.roles);assertEquals("دیشب کسی از بازی خارج نشد",g.result)
            for(i in 0..8) assertEquals(if(i==4)"نفر1 • غیرمشکوک" else "",v(i).answer)
            assertFalse(g.history.any { it.contains("نجات") || it.contains("استعلام") })
            advance()
            for(target in if(city)listOf(1,2) else listOf(5,6,7,8)) {
                toVote(); act(3,Op.PICK,target);advance();advance()
                if(g.phase==Phase.END) break
                assertNotEquals("",call(target,v(target).command(Op.PICK,0)).error)
                advance();advance()
            }
            assertEquals(Phase.END,g.phase)
            assertEquals(if(city)"شهر برنده شد" else "مافیا برنده شد",v(6).result)
            assertTrue(v(1).seats.all { it.shown!=null })
            val id=g.game;act(0,Op.AGAIN)
            assertNotEquals(id,g.game);assertTrue(g.roles.isEmpty() && g.seen.isEmpty() && g.actions.isEmpty())
            assertTrue(v(5).seats.all { it.alive && !it.ready && it.shown==null })
            clients.values.forEach { it.close() }
        }
    }
}
