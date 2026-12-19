package sefr

import java.net.Socket
import java.util.concurrent.FutureTask
import okhttp3.tls.*
import org.junit.Assert.*
import org.junit.Test

class AdmissionTest {
    @Test fun approvalBadCodeLockExpiryAndRotation() {
        var now=10L
        val data=RoomState(Game(true)).apply { renew(now) }
        val host=Host(data,{now},{})
        val certificate=HeldCertificate.Builder().commonName("local").build()
        val context=HandshakeCertificates.Builder().heldCertificate(certificate).build().sslContext()
        Listener(context,"127.0.0.1",0,host::serve).use { l ->
            fun dial()=connect(Socket(),"127.0.0.1",l.bound,Pinned(pin(certificate.certificate)))
            fun attempt(h:Hello)=dial().use { it.send(h);it.receive<Reply>() }
            fun admin(op:Op,n:Int=0)=host.update(data.g.view(0).command(op,n))
            val old=Hello(name="سارا",ticket=data.ticket,room=data.room)
            assertNull(attempt(Hello(name="سارا",pass="invalid")).v)
            assertEquals("",admin(Op.RENEW).error)
            assertNull(attempt(old).v)
            admin(Op.LOCK)
            assertNull(attempt(Hello(name="سارا",pass=data.pass)).v)
            admin(Op.LOCK)
            val correct=Hello(name="سارا",pass=data.pass)
            val task=FutureTask { attempt(correct) }
            Thread(task).start()
            val limit=System.nanoTime()+4000000000
            while(host.update().v!!.pending.isEmpty() && System.nanoTime()<limit) Thread.sleep(20)
            admin(Op.APPROVE,host.update().v!!.pending.keys.single())
            assertEquals(1,task.get().v!!.me)
            assertNull(attempt(correct.copy(next=uid())).v)
            now=data.expires
            assertNull(attempt(Hello(name="مینا",pass=data.pass)).v)
            assertNull(attempt(Hello(version=2)).v)
        }
    }
    @Test fun failedPinNeverAuthenticates() {
        val cert=HeldCertificate.Builder().commonName("local").build()
        val probe=Pinned("")
        assertThrows(java.security.cert.CertificateException::class.java) {
            probe.checkServerTrusted(arrayOf(cert.certificate),"EC")
        }
        assertEquals(pin(cert.certificate),probe.observed)
    }
}
