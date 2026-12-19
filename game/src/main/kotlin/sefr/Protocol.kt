package sefr

import java.io.Closeable
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.*
import java.security.*
import java.security.cert.*
import java.util.UUID
import javax.net.ssl.*
import kotlinx.serialization.*
import kotlinx.serialization.json.Json

const val VERSION = 1
val wire = Json { encodeDefaults = true }
fun uid() = UUID.randomUUID().toString()
fun digits(s: String) = s.map { it.digitToIntOrNull()?.digitToChar() ?: it }.joinToString("")
fun local(s: String): Boolean {
    val a = s.split('.').map { if(it.length !in 1..3 || it.any { c -> c !in '0'..'9' }) return false else it.toInt() }
    return a.size == 4 && a.all { it in 0..255 } &&
        (a[0]==10 || a[0]==172 && a[1] in 16..31 || a[0]==192 && a[1]==168)
}
@Serializable data class Invite(val host:String, val port:Int, val pin:String, val room:String, val ticket:String, val version:Int=VERSION) {
    fun qr() = "sefr1:" + wire.encodeToString(this)
    companion object {
        fun parse(s:String):Invite {
            require(s.length < 700 && s.startsWith("sefr1:"))
            return wire.decodeFromString<Invite>(s.substring(6)).also {
                require(it.version==VERSION && local(it.host) && it.port in 1..65535 && it.pin.matches(Regex("[a-f0-9]{64}")))
                require(listOf(it.room,it.ticket).all { id -> UUID.fromString(id).toString()==id })
            }
        }
    }
}
fun pin(cert:X509Certificate) = MessageDigest.getInstance("SHA-256").digest(cert.publicKey.encoded)
    .joinToString("") { (it.toInt() and 255).toString(16).padStart(2,'0') }

// Empty expected pin is a probe. It always aborts TLS before application data.
class Pinned(private val expected:String):X509TrustManager {
    var observed = ""
    override fun checkServerTrusted(chain:Array<X509Certificate>, authType:String) {
        val cert = chain.singleOrNull() ?: throw CertificateException()
        cert.checkValidity()
        cert.verify(cert.publicKey)
        observed=pin(cert)
        if (expected!=observed) throw CertificateException()
    }
    override fun getAcceptedIssuers() = emptyArray<X509Certificate>()
    override fun checkClientTrusted(chain:Array<X509Certificate>,authType:String):Unit = throw CertificateException()
}
fun connect(socket:Socket, host:String, port:Int, trust:Pinned):SSLSocket {
    socket.connect(InetSocketAddress(host,port),4500)
    socket.soTimeout=6500
    val ctx=SSLContext.getInstance("TLS")
    ctx.init(null,arrayOf(trust),null)
    val ssl=ctx.socketFactory.createSocket(socket,host,port,true) as SSLSocket
    ssl.enabledProtocols=ssl.supportedProtocols.filter { it=="TLSv1.2" || it=="TLSv1.3" }.toTypedArray()
    ssl.startHandshake()
    return ssl
}
inline fun <reified T> Socket.send(msg:T) {
    val b=wire.encodeToString(msg).encodeToByteArray()
    require(b.size in 1..65536)
    DataOutputStream(getOutputStream()).apply { writeInt(b.size); write(b); flush() }
}
inline fun <reified T> Socket.receive():T {
    val input=DataInputStream(getInputStream())
    val n=input.readInt()
    require(n in 1..65536)
    return wire.decodeFromString(ByteArray(n).also(input::readFully).decodeToString(throwOnInvalidSequence=true))
}
class Listener(ctx:SSLContext, ip:String, port:Int, val serve:(Socket)->Unit):Closeable {
    private val gate=java.util.concurrent.Semaphore(32)
    private val active=java.util.concurrent.ConcurrentHashMap.newKeySet<Socket>()
    private val server=(ctx.serverSocketFactory.createServerSocket() as SSLServerSocket).apply {
        enabledProtocols=supportedProtocols.filter { it=="TLSv1.2" || it=="TLSv1.3" }.toTypedArray()
        reuseAddress=true
        bind(InetSocketAddress(ip,port))
    }
    val bound get()=server.localPort
    init {
        kotlin.concurrent.thread(isDaemon=true) {
            while (!server.isClosed) {
                val s=try { server.accept() } catch(_:IOException) { break }
                if(!gate.tryAcquire()) { s.close(); continue }
                active.add(s)
                kotlin.concurrent.thread(isDaemon=true) {
                    try { s.use { it.soTimeout=8000; serve(it) } }
                    catch(_:Exception) { /* Never log payloads. */ }
                    finally { active.remove(s); gate.release() }
                }
            }
        }
    }
    override fun close() { server.close(); active.forEach { runCatching { it.close() } } }
}

class Sync {
    private val samples=ArrayDeque<Pair<Long,Long>>()
    var offset=0L
        private set
    fun add(sent:Long,received:Long,host:Long) {
        samples.addLast((received-sent) to (host-(sent+(received-sent)/2)))
        if(samples.size>12) samples.removeFirst()
        offset=samples.sortedBy { it.first }.take(5).map { it.second }.sorted().let { it[it.size/2] }
    }
}
