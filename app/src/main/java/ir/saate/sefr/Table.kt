package ir.saate.sefr

import android.app.*
import android.content.*
import android.net.*
import android.net.nsd.*
import android.os.*
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.core.content.edit
import java.net.*
import java.io.IOException
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.serialization.*
import sefr.*

const val NETWORK="android.permission.ACCESS_LOCAL_NETWORK"
fun now()=SystemClock.elapsedRealtime()
fun interfaces()=NetworkInterface.getNetworkInterfaces().toList().filter {
    it.isUp && !it.isLoopback && !it.isPointToPoint &&
        it.name.matches(Regex("(wlan|wifi|ap|swlan|softap|eth|bridge|br|en|hotspot).*"))
}.flatMap { n -> n.inetAddresses.toList().mapNotNull { a -> a.hostAddress?.takeIf(::local) } }.distinct()

class Zero:Application() { val table by lazy { Table(this) } }
class Model(app:Application):AndroidViewModel(app) { val table=(app as Zero).table }
class TableService:Service() {
    override fun onBind(i:Intent?)=null
    override fun onCreate() {
        super.onCreate()
        val nm=getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("local","میزبانی",NotificationManager.IMPORTANCE_LOW))
        startForeground(1,Notification.Builder(this,"local").setContentTitle("اتاق محلی فعال است")
            .setSmallIcon(R.drawable.hat).setOngoing(true).setContentIntent(PendingIntent.getActivity(this,0,
                Intent(this,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE)).build())
    }
    override fun onStartCommand(i:Intent?,flags:Int,startId:Int)=START_NOT_STICKY
}
data class Screen(val v:View?=null,val invite:Invite?=null,val code:String="",val error:String="",
    val status:String="",val busy:Boolean=false,val offline:Boolean=false,val saved:Boolean=false,
    val confirmed:Invite?=null,val offset:Long=0,val caption:String="",val expires:Long=0)
const val BLOCKED="اتصال ممکن نشد. وای‌فای و نشانی را بررسی کنید. اگر ارتباط دستگاه‌ها بسته است، میزبان را عوض کنید یا از روتر مشترک استفاده کنید."
class Table(private val app:Application,private val audio:Speech=Narrator(app)) {
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.IO)
    private val vault=Vault(app)
    private val prefs=app.getSharedPreferences("rules",0)
    val screen=MutableStateFlow(Screen(busy=true))
    val found=MutableStateFlow<List<Pair<String,Int>>>(emptyList())
    private val nsd=app.getSystemService(NsdManager::class.java)
    private val cm=app.getSystemService(ConnectivityManager::class.java)
    private var ad:NsdManager.RegistrationListener?=null
    private var search:NsdManager.DiscoveryListener?=null
    private val service=Intent(app,TableService::class.java)
    private var server:Listener?=null
    @Volatile private var socket:Socket?=null
    private var loop:Job?=null
    private val pending=java.util.concurrent.atomic.AtomicReference<Command?>()
    private val boot get()=Settings.Global.getInt(app.contentResolver,Settings.Global.BOOT_COUNT,0)
    init {
        scope.launch {
            screen.value=try { Screen(saved=vault.read()!=null) }
            catch(_:Exception) { Screen(error="بازیابی پرونده ممکن نیست",saved=true) }
        }
    }
    fun error(s:String) { screen.update { it.copy(error=s) } }
    fun test(r:Rules)=audio.play("cards",r.volume)
    fun command(c:Command) {
        if(!screen.value.busy && pending.compareAndSet(null,c))
            screen.update { it.copy(status="در انتظار تأیید میزبان",busy=true,error="") }
    }
    private fun render(r:Reply,offset:Long=0,inv:Invite?=null,state:RoomState?=null) {
        val v=r.v ?: return
        screen.update { old ->
            val ack=r.ack.isNotEmpty()
            val status=when {
                ack && r.error!="" -> r.error
                v.pick!=null && (ack || old.offline || old.v==null) -> "ثبت شد"
                old.v?.stage!=v.stage -> ""
                ack -> ""
                else -> old.status
            }
            Screen(v,inv,state?.pass.orEmpty(),if(ack)r.error else old.error,status,
                !ack && pending.get()!=null,offset=offset,caption=old.caption,expires=state?.expires?:0)
        }
    }
    fun begin(ip:String="",name:String="",only:Boolean=false,restore:Boolean=false) {
        if(screen.value.busy) return
        stopSearch()
        screen.value=Screen(busy=true,saved=restore,status="آماده‌سازی اتاق")
        loop=scope.launch {
            try {
                val old=if(restore) requireNotNull(vault.read()) else null
                if(old!=null && old.host==null) { client(old,Hello(),true); return@launch }
                val address=old?.invite?.host ?: ip
                require(address in interfaces())
                val rules=prefs.getString("last",null)?.let { wire.decodeFromString<Rules>(it) } ?: Rules()
                val state=old?.host?.apply { restore(this@Table.boot,now()) } ?: RoomState(Game(only,rules),boot=boot).apply {
                    if(!only) { require(nameOK(name)); g.seats.add(Seat(1,name)) }
                    renew(now())
                }
                val (ctx,key)=vault.identity(!restore)
                require(old==null || old.invite.pin==key)
                var port=old?.invite?.port ?: 0
                fun invite()=Invite(address,port,key,state.room,state.ticket)
                val host=Host(state,::now,{ vault.put(Saved(invite(),it)) })
                val listener=Listener(ctx,address,port,host::serve)
                server=listener; port=listener.bound
                Socket().use { connect(it,address,port,Pinned(key)).close() }
                vault.put(Saved(invite(),state))
                ensureActive()
                app.startForegroundService(service)
                advertise(port)
                var prev=old?.host?.g?.stage
                var caption=""
                var captionEnd=0L
                var morningAt=0L
                try {
                    while(isActive) {
                        val c=pending.getAndSet(null)
                        val r=host.update(c)
                        val v=r.v!!
                        if(c?.op==Op.CONFIG && r.error=="") prefs.edit { putString("last",wire.encodeToString(v.rules)) }
                        render(r,inv=invite(),state=state)
                        var cue:String?=null
                        if(prev!=v.stage) {
                            prev=v.stage
                            audio.stop()
                            cue=cue(v)
                            morningAt=0
                            if(v.phase==Phase.DAWN) { cue="stop"; morningAt=now()+2600 }
                            caption=""
                        }
                        if(morningAt>0 && now()>=morningAt) { cue=cue(v); morningAt=0 }
                        if(v.phase==Phase.NIGHT && v.rules.warning && v.left(now()) in 1..10000 &&
                            v.frozen==null && v.paused==0L && host.markWarning(v.stage)) cue="ten"
                        if(cue!=null) {
                            caption=lines.getValue(cue); captionEnd=now()+5200
                            if(v.rules.voice) audio.play(cue,v.rules.volume)
                            if(v.rules.buzz) runCatching {
                                app.getSystemService(Vibrator::class.java).vibrate(VibrationEffect.createOneShot(100,90))
                            }
                        }
                        screen.update { it.copy(caption=if(now()<captionEnd)caption else "") }
                        delay(140)
                    }
                } finally { host.close() }
            } catch(e:CancellationException) { throw e }
            catch(_:Exception) {
                release()
                screen.value=Screen(saved=restore || runCatching { vault.read()!=null }.getOrDefault(true),
                    error=if(restore)"بازیابی ممکن نشد. همان شبکه و نشانی میزبان را برگردانید." else "میزبانی آماده نشد. رابط محلی و مجوز شبکه را بررسی کنید.")
            }
        }
    }
    @Suppress("DEPRECATION")
    private fun dial(inv:Invite,p:Pinned):Socket {
        require(local(inv.host) && inv.port in 1..65535)
        val wifi=cm.allNetworks.firstOrNull { cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)==true }
            ?: throw IOException()
        val raw=wifi.socketFactory.createSocket()
        socket=raw
        return try { connect(raw,inv.host,inv.port,p) } catch(e:Exception) { raw.close(); throw e }
    }
    fun probe(ip:String,port:Int) {
        if(!local(ip) || port !in 1..65535) return error("نشانی خصوصی یا پورت درست نیست")
        screen.value=Screen(busy=true,status="بررسی کلید میزبان")
        loop=scope.launch {
            val pin=Pinned("")
            val inv=Invite(ip,port,"","","")
            runCatching { dial(inv,pin).close() }
            ensureActive()
            screen.value=if(pin.observed=="") Screen(error=BLOCKED) else Screen(confirmed=inv.copy(pin=pin.observed))
        }
    }
    fun join(inv:Invite,name:String,pass:String) {
        stopSearch()
        screen.value=Screen(busy=true,status="در انتظار پذیرش میزبان")
        loop=scope.launch { client(Saved(inv),Hello(name=name,room=inv.room,ticket=inv.ticket,pass=pass),false) }
    }
    private suspend fun client(initial:Saved,hello:Hello,recover:Boolean) {
        var saved=initial
        var wait=500L
        var existing=recover
        val sync=Sync()
        while(currentCoroutineContext().isActive) {
            try {
                dial(saved.invite,Pinned(saved.invite.pin)).use { s ->
                    s.soTimeout=if(existing)8500 else 68000
                    val h=if(existing) Hello(chair=saved.chair,token=saved.token) else hello
                    val before=saved
                    if(existing) {
                        saved=before.copy(token=h.next,previous=h.token)
                        vault.put(saved)
                    }
                    s.send(h)
                    val first=s.receive<Reply>()
                    if(first.v==null) {
                        if(existing && before.previous!="" && first.error.startsWith("مجوز")) {
                            saved=before.copy(token=before.previous,previous="")
                            vault.put(saved)
                            throw IOException()
                        }
                        screen.value=Screen(error=first.error,saved=existing); return
                    }
                    saved=Saved(saved.invite.copy(ticket=""),chair=first.chair,token=h.next)
                    vault.put(saved)
                    existing=true; wait=500; s.soTimeout=5500
                    var samples=0
                    while(currentCoroutineContext().isActive) {
                        val c=pending.getAndSet(null)
                        val sent=now()
                        s.send(Request(c))
                        val r=s.receive<Reply>()
                        if(r.v==null) { screen.value=Screen(error=r.error,saved=true); return }
                        sync.add(sent,now(),r.now)
                        if(++samples>=3) render(r,sync.offset)
                        delay(if(samples<3)60 else 350)
                    }
                }
            } catch(e:CancellationException) { throw e }
            catch(e:Exception) {
                currentCoroutineContext().ensureActive()
                if(!existing) { screen.value=Screen(error=if(e is javax.net.ssl.SSLHandshakeException)"تأیید کلید ناموفق بود. دعوت را دوباره بگیرید." else BLOCKED); return }
                pending.set(null)
                screen.value=Screen(offline=true,status="در حال اتصال دوباره",error=if(wait>=4000)BLOCKED else "")
                delay(wait); wait=minOf(wait*2,8000)
            }
        }
    }
    private fun release() {
        runCatching { server?.close() }; server=null
        runCatching { socket?.close() }; socket=null
        runCatching { ad?.let(nsd::unregisterService) }; ad=null
        stopSearch(); app.stopService(service); audio.stop()
    }
    fun clear() {
        screen.value=Screen(busy=true)
        val old=loop
        old?.cancel(); runCatching { socket?.close() }
        scope.launch {
            old?.join(); release(); pending.set(null)
            screen.value=try { vault.clear(); Screen() } catch(_:Exception) { Screen(error="پاک‌سازی کامل نشد",saved=true) }
        }
    }
    private fun advertise(port:Int) {
        val l=object:NsdManager.RegistrationListener {
            override fun onRegistrationFailed(s:NsdServiceInfo,c:Int) { error("کشف در دسترس نیست. از کد تصویری استفاده کنید.") }
            override fun onUnregistrationFailed(s:NsdServiceInfo,c:Int) {}
            override fun onServiceRegistered(s:NsdServiceInfo) {}
            override fun onServiceUnregistered(s:NsdServiceInfo) {}
        }
        ad=l
        runCatching { nsd.registerService(NsdServiceInfo().apply {
            serviceName="Zero Hour"; serviceType="_sefr._tcp."; this.port=port
        },NsdManager.PROTOCOL_DNS_SD,l) }
    }
    fun stopSearch() { runCatching { search?.let(nsd::stopServiceDiscovery) }; search=null; found.value=emptyList() }
    @Suppress("DEPRECATION")
    fun discover() {
        stopSearch()
        val l=object:NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(t:String) {}
            override fun onDiscoveryStopped(t:String) {}
            override fun onServiceLost(s:NsdServiceInfo) { found.value=emptyList() }
            override fun onStopDiscoveryFailed(t:String,c:Int) {}
            override fun onStartDiscoveryFailed(t:String,c:Int) { error("کشف مسدود است. اسکن یا ورود دستی را امتحان کنید.") }
            override fun onServiceFound(s:NsdServiceInfo) {
                nsd.resolveService(s,object:NsdManager.ResolveListener {
                    override fun onResolveFailed(s:NsdServiceInfo,c:Int) {}
                    override fun onServiceResolved(s:NsdServiceInfo) {
                        val ip=s.host?.hostAddress ?: return
                        if(local(ip)) found.update { (it+(ip to s.port)).distinct() }
                    }
                })
            }
        }
        search=l
        runCatching { nsd.discoverServices("_sefr._tcp.",NsdManager.PROTOCOL_DNS_SD,l) }.onFailure { error("از اسکن یا ورود دستی استفاده کنید") }
    }
}
