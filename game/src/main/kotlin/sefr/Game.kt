package sefr

import kotlinx.serialization.*
import java.security.SecureRandom
import java.util.Collections

enum class Role(val title:String,val ability:String) {
    BOSS("پدرخوانده","مثل مافیا یک پیشنهاد داری. در تساوی، رأی تو بین صدرنشینان تعیین‌کننده است. استعلام تو غیرمشکوک است."),
    MOB("مافیا","هر شب یک هدف زنده از شهر پیشنهاد کن. استعلام تو مشکوک است."),
    DOC("دکتر","هر شب یک زنده را نجات بده. خودنجاتی در صورت فعال بودن تنها یک بار مجاز است."),
    DET("کارآگاه","هر شب یک زندهٔ دیگر را بررسی کن. فقط اگر صبح زنده باشی پاسخ می‌گیری. پدرخوانده غیرمشکوک است."),
    TOWN("شهروند","شب فهرست را مرور کن. روز با گفت‌وگو و رأی، مافیا را پیدا کن.");
    val evil get()=this==MOB || this==BOSS
}
enum class Phase(val title:String) {
    LOBBY("میز جلسه"), CARD("پروندهٔ محرمانه"), INTRO("شب معارفه"), DAY("گفت‌وگو"),
    VOTE("رأی‌گیری"), TIE("رأی دوباره"), RESULT("نتیجهٔ رأی"), NIGHT("شب"), DAWN("صبح"), END("پایان بازی")
}
enum class Op { READY, CONFIG, START, SEEN, PICK, SKIP, PAUSE, RESUME, EXTEND, AGAIN, LOCK, RENEW, REMOVE, APPROVE, DENY, RECOVER }
@Serializable data class Rules(
    val counts:List<Int> = listOf(1,1,1,1,4),
    val night:Int=60,val talk:Int=45,val vote:Int=30,
    val intro:Boolean=false,val self:Boolean=true,val reveal:Boolean=false,
    val voice:Boolean=true,val warning:Boolean=true,val buzz:Boolean=false,
    val pause:Boolean=true,val extend:Boolean=true,val volume:Int=80,val awake:Boolean=true
) {
    fun valid()=night in 15..180 && talk in 15..180 && vote in 10..90 && volume in 0..100 &&
        counts.size==5 && counts.all { it in 0..16 } && listOf(0,2,3).all { counts[it]<=1 }
    fun problem(n:Int):String {
        if (!valid()) return "تعداد یا زمان نامعتبر است"
        val d=counts.sum()-n
        val m=counts[0]+counts[1]
        return when {
            d!=0 -> "${counts.sum()} کارت برای $n نفر، ${kotlin.math.abs(d)} کارت "+if(d<0)"کم است" else "زیاد است"
            n !in 5..16 -> "۵ تا ۱۶ بازیکن لازم است"
            counts[1]==0 -> "حداقل یک مافیای عادی لازم است"
            m*2>=n -> "تعداد مافیا باید کمتر از شهر باشد"
            else -> ""
        }
    }
}
@Serializable data class Seat(val no:Int,val name:String,var connected:Boolean=true,var ready:Boolean=false,
    var alive:Boolean=true,var shown:Role?=null)
@Serializable data class Command(val game:String,val stage:String,val seq:Long,val op:Op,val target:Int=0,
    val rules:Rules?=null,val id:String=uid(),val version:Int=VERSION)
@Serializable data class View(
    val game:String,val stage:String,val rev:Long,val phase:Phase,val rules:Rules,val seats:List<Seat>,
    val me:Int,val admin:Boolean,val role:Role?,val allies:List<Int>,val choices:List<Int>,val pick:Int?,
    val answer:String,val seen:Boolean,val seq:Long,val speaker:Int,val day:Int,val history:List<String>,
    val until:Long,val duration:Long,val paused:Long,val frozen:Long?,val usedPause:Boolean,val extended:Boolean,
    val locked:Boolean,val problem:String,val result:String,val pending:Map<Int,String> = emptyMap(),val manager:Int=1
) {
    fun left(now:Long) = frozen ?: if(until==0L) 0L else (until-maxOf(paused,now)).coerceAtLeast(0)
    fun command(op:Op,target:Int=0,r:Rules?=null)=Command(game,stage,seq+1,op,target,r)
}
@Serializable data class Game(
    val managerOnly:Boolean=false,var rules:Rules=Rules(),val seats:MutableList<Seat> = mutableListOf(),
    var game:String=uid(),var stage:String=uid(),var rev:Long=0,var phase:Phase=Phase.LOBBY,
    var locked:Boolean=false,var day:Int=1,var speaker:Int=0,var until:Long=0,var duration:Long=0,
    var paused:Long=0,var frozen:Long?=null,var usedPause:Boolean=false,var extended:Boolean=false,
    var savedSelf:Boolean=false,var answer:String="",var result:String="",var dealt:Boolean=false,
    val roles:MutableMap<Int,Role> = mutableMapOf(),val seen:MutableSet<Int> = mutableSetOf(),
    val actions:MutableMap<Int,Int> = mutableMapOf(),val candidates:MutableList<Int> = mutableListOf(),
    val seq:MutableMap<Int,Long> = mutableMapOf(),val ids:MutableMap<Int,String> = mutableMapOf(),
    val history:MutableList<String> = mutableListOf()
) {
    val admin get()=if(managerOnly) 0 else 1
    private fun live()=seats.filter { it.alive }.map { it.no }.sorted()
    private fun evil(i:Int)=roles[i]?.evil==true
    private fun name(i:Int)=seats.first { it.no==i }.name
    fun resetReady()=seats.forEach { it.ready=false }
    fun issue()=rules.problem(seats.size).ifEmpty {
        when {
            seats.any { !it.connected } -> "اتصال همه لازم است"
            seats.any { !it.ready } -> "منتظر آمادگی همه"
            else -> ""
        }
    }
    private fun options(i:Int):List<Int> {
        if(i !in live()) return emptyList()
        return when(phase) {
            Phase.VOTE -> live()-i
            Phase.TIE -> candidates-i
            Phase.NIGHT -> when(roles[i]) {
                Role.MOB,Role.BOSS -> live().filterNot(::evil)
                Role.DOC -> if(rules.self && !savedSelf) live() else live()-i
                Role.DET -> live()-i
                else -> emptyList()
            }
            else -> emptyList()
        }
    }
    fun view(i:Int):View {
        require(i==admin || seats.any { it.no==i })
        val private=i in live() && phase!=Phase.END
        return View(game,stage,rev,phase,rules,seats.sortedBy { it.no }.map { it.copy() },i,i==admin,
            roles[i].takeIf { private },if(private && evil(i)) roles.keys.filter(::evil) else emptyList(),
            options(i),actions[i].takeIf { private },if(private && phase==Phase.DAWN && roles[i]==Role.DET) answer else "",
            i in seen,seq[i]?:0,speaker,day,history.toList(),until,duration,paused,frozen,usedPause,extended,
            locked,if(phase==Phase.LOBBY) issue() else "",result,manager=admin)
    }
    private fun enter(p:Phase,t:Long,seconds:Int=0) {
        phase=p; stage=uid(); rev++; duration=seconds*1000L; until=if(seconds>0)t+duration else 0
        paused=0; actions.clear(); answer=""; usedPause=false; extended=false
        if(p!=Phase.DAY) speaker=0
    }
    private fun say(s:String) {
        result=s; history.add(s)
        while(history.size>24) history.removeAt(0)
    }
    private fun startDay(t:Long) { speaker=live().first(); enter(Phase.DAY,t,rules.talk) }
    private fun next(t:Long) {
        val n=live().firstOrNull { it>speaker }
        if(n==null) enter(Phase.VOTE,t,rules.vote) else { speaker=n; enter(Phase.DAY,t,rules.talk) }
    }
    private fun remove(i:Int?):String {
        if(i==null) return ""
        val s=seats.first { it.no==i }
        s.alive=false
        if(rules.reveal) s.shown=roles[i]
        return s.name+" از بازی خارج شد"+(s.shown?.let { " • "+it.title }?:"")
    }
    private fun leaders(v:List<Int>):List<Int> {
        val totals=v.filter { it>0 }.groupingBy { it }.eachCount()
        return totals.filterValues { it==totals.values.maxOrNull() }.keys.sorted()
    }
    private fun vote(t:Long) {
        val votes=actions.values.toList()
        val top=leaders(votes)
        val summary=(if(phase==Phase.TIE)candidates else live()).joinToString("، ") { "${name(it)} ${votes.count { v -> v==it }}" }+
            " • ممتنع ${live().size-votes.count { it>0 }}"
        if(top.size>1 && phase==Phase.VOTE) {
            candidates.clear(); candidates.addAll(top)
            say("تساوی • $summary"); enter(Phase.TIE,t,rules.vote)
        } else {
            say(remove(top.singleOrNull()).ifEmpty { "کسی حذف نشد" }+"\n"+summary)
            enter(Phase.RESULT,t,8)
        }
    }
    private fun night(t:Long) {
        // Alive membership cannot change between entering NIGHT and this resolution.
        val alive=live()
        fun target(r:Role)=actions[alive.firstOrNull { roles[it]==r }]?.takeIf { it>0 }
        val top=leaders(alive.filter(::evil).mapNotNull { actions[it] })
        val hit=top.singleOrNull() ?: target(Role.BOSS)?.takeIf { it in top }
        val safe=target(Role.DOC)
        if(safe!=null && roles[safe]==Role.DOC) savedSelf=true
        val check=target(Role.DET)
        val victim=hit?.takeUnless { it==safe }
        say(remove(victim).ifEmpty { "دیشب کسی از بازی خارج نشد" })
        enter(Phase.DAWN,t,14)
        if(check!=null && live().any { roles[it]==Role.DET }) answer=name(check)+" • "+if(roles[check]==Role.MOB)"مشکوک" else "غیرمشکوک"
    }
    private fun won(t:Long):Boolean {
        val n=live().count(::evil)
        if(n>0 && n*2<live().size) return false
        say(if(n==0)"شهر برنده شد" else "مافیا برنده شد")
        enter(Phase.END,t)
        seats.forEach { it.shown=roles[it.no] }
        return true
    }
    fun tick(t:Long) {
        if(frozen!=null) return
        if(paused!=0L && t>=paused) { paused=0; rev++ }
        if(until==0L || t<until) return
        when(phase) {
            Phase.INTRO -> startDay(t)
            Phase.DAY -> next(t)
            Phase.VOTE,Phase.TIE -> vote(t)
            Phase.RESULT -> if(!won(t)) enter(Phase.NIGHT,t,rules.night)
            Phase.NIGHT -> night(t)
            Phase.DAWN -> if(!won(t)) { day++; startDay(t) }
            else -> Unit
        }
    }
    fun apply(i:Int,c:Command,t:Long,random:java.util.Random=SecureRandom()):String {
        tick(t)
        if(c.version!=VERSION) return "نسخهٔ برنامه متفاوت است"
        if(c.game!=game || c.stage!=stage) return "مهلت تمام شد"
        if(c.seq<=(seq[i]?:0) || c.id==ids[i] || c.id.length!=36) return "فرمان تکراری است"
        val s=seats.find { it.no==i }
        val no="این کار اکنون مجاز نیست"
        if((s==null || !s.connected) && i!=admin) return no
        if(i!=admin && c.op !in listOf(Op.READY,Op.SEEN,Op.PICK)) return no
        if((frozen!=null && c.op!=Op.RECOVER) || (paused>0 && c.op!=Op.RESUME)) return no
        val lobby=phase==Phase.LOBBY
        when(c.op) {
            Op.READY -> if(lobby && s!=null) s.ready=c.target==1 else return no
            Op.LOCK -> if(lobby) locked=!locked else return no
            Op.CONFIG -> if(lobby && c.rules?.valid()==true) { rules=c.rules; resetReady() } else return no
            Op.START -> {
                if(!lobby || dealt) return no
                issue().takeIf { it.isNotEmpty() }?.let { return it }
                val deck=Role.entries.flatMap { r -> List(rules.counts[r.ordinal]) { r } }.toMutableList()
                Collections.shuffle(deck,random)
                roles.putAll(live().zip(deck)); dealt=true; locked=true; enter(Phase.CARD,t)
            }
            Op.SEEN -> {
                if(phase!=Phase.CARD || s==null || !seen.add(i)) return no
                if(seen.size==seats.size) { if(rules.intro) enter(Phase.INTRO,t,20) else startDay(t) }
            }
            Op.SKIP -> if(phase==Phase.DAY) next(t) else return no
            Op.PICK -> {
                if(phase !in listOf(Phase.VOTE,Phase.TIE,Phase.NIGHT) || s?.alive!=true) return no
                if(c.target!=0 && c.target !in options(i)) return no
                actions[i]=c.target
            }
            Op.PAUSE -> if(phase==Phase.NIGHT && rules.pause && !usedPause) {
                usedPause=true; paused=t+30000; until+=30000
            } else return no
            Op.RESUME -> if(paused>t) { until-=paused-t; paused=0 } else return no
            Op.EXTEND -> if(phase==Phase.NIGHT && rules.extend && !extended) {
                until+=15000; duration+=15000; extended=true
            } else return no
            Op.RECOVER -> {
                val remaining=frozen ?: return no
                if(until!=0L) until=t+remaining
                paused=0; frozen=null; history.add("بازی پس از راه‌اندازی میزبان ادامه یافت")
            }
            Op.AGAIN -> {
                if(phase!=Phase.END) return no
                seats.forEach { it.alive=true; it.shown=null }; resetReady()
                game=uid(); roles.clear(); seen.clear(); candidates.clear(); history.clear(); seq.clear(); ids.clear()
                day=1; savedSelf=false; dealt=false; locked=false; result=""; enter(Phase.LOBBY,t); return ""
            }
            else -> return no
        }
        seq[i]=c.seq; ids[i]=c.id; rev++
        return ""
    }
}
