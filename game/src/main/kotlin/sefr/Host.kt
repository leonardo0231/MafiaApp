package sefr

import java.net.Socket
import java.security.SecureRandom
import kotlinx.serialization.*

fun code()=(100000+SecureRandom().nextInt(900000)).toString()
@Serializable data class RoomState(
    val g:Game,val room:String=uid(),var pass:String=code(),var ticket:String=uid(),var expires:Long=0,
    val tokens:MutableMap<Int,String> = mutableMapOf(),val chairs:MutableMap<Int,String> = mutableMapOf(),
    var warned:String="",var boot:Int=0,var remaining:Long=0
) {
    fun renew(now:Long) { pass=code(); ticket=uid(); expires=now+900000 }
    fun restore(currentBoot:Int,now:Long) {
        g.seats.filter { it.no!=g.admin }.forEach { it.connected=false }
        if(boot!=currentBoot) {
            if(g.phase !in listOf(Phase.LOBBY,Phase.END)) { g.frozen=remaining; g.paused=0 }
            renew(now); boot=currentBoot
        }
        g.tick(now); g.rev++
    }
}
@Serializable data class Hello(val version:Int=VERSION,val name:String="",val pass:String="",val room:String="",
    val ticket:String="",val chair:String="",val token:String="",val next:String=uid())
@Serializable data class Request(val command:Command?=null)
@Serializable data class Reply(val error:String="",val v:View?=null,val now:Long=0,val chair:String="",val ack:String="")
fun cleanName(s:String)=s.trim().replace('ي','ی').replace('ك','ک').replace(Regex(" +")," ")
fun nameOK(s:String)=s.length in 1..20 && s.matches(Regex("[\\p{L}\\p{N} \\u200C]+")) && s.any { it.isLetterOrDigit() }

class Host(val state:RoomState, val clock:()->Long,val save:(RoomState)->Unit,
    private val random:java.util.Random=SecureRandom()) {
    private val g get()=state.g
    private val sessions=mutableMapOf<Int,String>()
    private val pending=mutableMapOf<Int,String>()
    private val approved=mutableSetOf<Int>()
    private val failed=mutableMapOf<String,ArrayDeque<Long>>()
    private var serial=0
    var closed=false
        private set
    private var lastSave=0L
    @Synchronized fun close() { closed=true; sessions.clear() }
    private fun commit(t:Long) {
        check(!closed)
        state.remaining=g.view(g.admin).left(t)
        try { save(state); lastSave=t } catch(e:Exception) { closed=true; throw e }
    }
    @Synchronized fun update(cmd:Command?=null,seat:Int=g.admin,session:String=""):Reply {
        check(!closed)
        val t=clock()
        if(seat!=g.admin && sessions[seat]!=session) return Reply("نشست معتبر نیست")
        val before=g.rev
        g.tick(t)
        var error=""
        if(cmd!=null) {
            if(cmd.op in listOf(Op.RENEW,Op.REMOVE,Op.APPROVE,Op.DENY)) {
                if(seat!=g.admin || g.phase!=Phase.LOBBY || cmd.stage!=g.stage || cmd.game!=g.game ||
                    cmd.seq<=(g.seq[seat]?:0) || cmd.version!=VERSION || cmd.id==g.ids[seat]) error="فرمان نامعتبر"
                else {
                    when(cmd.op) {
                        Op.RENEW -> { state.renew(t); pending.clear(); approved.clear() }
                        Op.REMOVE -> if(cmd.target!=seat) {
                            g.seats.removeAll { it.no==cmd.target }; state.tokens.remove(cmd.target)
                            state.chairs.remove(cmd.target); sessions.remove(cmd.target); g.seq.remove(cmd.target)
                            g.ids.remove(cmd.target); g.resetReady()
                        }
                        Op.APPROVE -> if(cmd.target in pending) approved.add(cmd.target)
                        Op.DENY -> pending.remove(cmd.target)
                        else -> Unit
                    }
                    g.seq[seat]=cmd.seq; g.ids[seat]=cmd.id; g.rev++
                }
            } else {
                error=g.apply(seat,cmd,t,random)
                if(error.isEmpty() && cmd.op in listOf(Op.START,Op.AGAIN,Op.LOCK)) {
                    pending.clear(); approved.clear()
                    if(g.locked) { state.ticket=""; state.pass=""; state.expires=0 } else state.renew(t)
                }
            }
        }
        if(before!=g.rev || (g.until>0 && t-lastSave>=3000)) commit(t)
        val v=g.view(seat)
        return Reply(error,if(seat==g.admin) v.copy(pending=pending.toMap()) else v,t,ack=cmd?.id.orEmpty())
    }
    @Synchronized fun markWarning(stage:String):Boolean {
        if(state.warned==stage || stage!=g.stage) return false
        state.warned=stage; commit(clock()); return true
    }
    private fun reject(h:Hello):String {
        if(g.phase!=Phase.LOBBY || g.locked) return "لابی قفل است"
        if(clock()>=state.expires) return "دعوت منقضی شده، دعوت تازه بگیرید"
        if(h.ticket.isNotEmpty()) {
            if(h.ticket!=state.ticket || h.room!=state.room) return "دعوت معتبر نیست"
        } else if(h.pass!=state.pass) return "کد عضویت اشتباه است"
        if(g.seats.size>=16) return "اتاق پر است"
        if(!nameOK(h.name) || h.name!=cleanName(h.name) || g.seats.any { it.name.equals(h.name,true) }) return "نام نامعتبر یا تکراری است"
        return ""
    }
    private fun enroll(h:Hello,ip:String,session:String):Pair<Int,String> {
        var request=0
        synchronized(this) {
            if(closed || h.version!=VERSION) return 0 to "نسخهٔ برنامه متفاوت است"
            val list=failed.getOrPut(ip) { ArrayDeque() }
            val t=clock()
            while(list.isNotEmpty() && list.first()<t-60000) list.removeFirst()
            if(list.size>=6) return 0 to "تلاش زیاد، یک دقیقه صبر کنید"
            list.addLast(t)
            if(runCatching { java.util.UUID.fromString(h.next).toString()==h.next }.getOrDefault(false).not() ||
                h.next==h.token || h.next in state.tokens.values) return 0 to "نشست نامعتبر"
            if(h.chair.isNotEmpty()) {
                val i=state.chairs.entries.find { it.value==h.chair }?.key
                if(i==null || state.tokens[i]!=h.token) return 0 to "مجوز بازگشت نامعتبر است"
                list.removeLast()
                return attach(i,h,session)
            }
            val error=reject(h)
            if(error!="") return 0 to error
            list.removeLast()
            if(h.ticket.isNotEmpty()) return attach(null,h,session)
            request=++serial; pending[request]=h.name
        }
        repeat(240) {
            Thread.sleep(250)
            synchronized(this) {
                if(closed || request !in pending) return 0 to "ورود تأیید نشد"
                if(approved.remove(request)) {
                    pending.remove(request)
                    val e=reject(h)
                    return if(e=="") attach(null,h,session) else 0 to e
                }
            }
        }
        synchronized(this) { pending.remove(request); approved.remove(request) }
        return 0 to "زمان تأیید مدیر تمام شد"
    }
    private fun attach(old:Int?,h:Hello,session:String):Pair<Int,String> {
        val i=old ?: (1..16).first { n -> g.seats.none { it.no==n } }
        if(old==null) {
            g.seats.add(Seat(i,h.name)); state.chairs[i]=uid(); g.resetReady()
        }
        sessions[i]=session; state.tokens[i]=h.next
        g.seats.first { it.no==i }.connected=true
        g.rev++; commit(clock()); return i to ""
    }
    fun serve(socket:Socket) {
        val session=uid()
        val (i,e)=enroll(socket.receive(),socket.inetAddress.hostAddress.orEmpty(),session)
        if(e!="") { socket.send(Reply(e)); return }
        try {
            socket.send(synchronized(this) { update(null,i,session).copy(chair=state.chairs[i].orEmpty()) })
            var window=clock(); var n=0
            while(true) {
                val r=socket.receive<Request>()
                if(clock()-window>=1000) { window=clock(); n=0 }
                if(++n>12) return
                val reply=update(r.command,i,session)
                socket.send(reply)
                if(reply.v==null) return
            }
        } finally {
            synchronized(this) {
                if(!closed && sessions[i]==session) {
                    sessions.remove(i); g.seats.first { it.no==i }.connected=false; g.rev++; commit(clock())
                }
            }
        }
    }
}
