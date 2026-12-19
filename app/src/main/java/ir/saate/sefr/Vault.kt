package ir.saate.sefr

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties.*
import androidx.room.*
import java.net.Socket
import java.security.*
import java.security.cert.X509Certificate
import javax.crypto.*
import javax.crypto.spec.GCMParameterSpec
import javax.net.ssl.*
import kotlinx.serialization.*
import sefr.*

@Entity data class Snapshot(@PrimaryKey val id:Int=1,val sealedData:ByteArray)
@Dao interface Records {
    @Query("SELECT * FROM Snapshot LIMIT 1") fun load():Snapshot?
    @Insert(onConflict=OnConflictStrategy.REPLACE) fun put(item:Snapshot)
    @Query("DELETE FROM Snapshot") fun clear()
}
@Database(entities=[Snapshot::class],version=1,exportSchema=false)
abstract class LocalDb:RoomDatabase() { abstract fun records():Records }
@Serializable data class Saved(val invite:Invite,val host:RoomState?=null,val chair:String="",val token:String="",val previous:String="")
class Vault(c:Context) {
    private val records=Room.databaseBuilder(c,LocalDb::class.java,"table.db").build().records()
    private val keys=KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    private val aes="table-wrap"
    private val tls="table-server"
    @Synchronized fun put(s:Saved) {
        val key=keys.getKey(aes,null) ?: KeyGenerator.getInstance("AES","AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(aes,PURPOSE_ENCRYPT or PURPOSE_DECRYPT)
                .setBlockModes(BLOCK_MODE_GCM).setEncryptionPaddings(ENCRYPTION_PADDING_NONE).setKeySize(256).build())
            generateKey()
        }
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE,key)
        records.put(Snapshot(sealedData=cipher.iv+cipher.doFinal(wire.encodeToString(s).encodeToByteArray())))
    }
    @Synchronized fun read():Saved? {
        val b=records.load()?.sealedData ?: return null
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE,keys.getKey(aes,null),GCMParameterSpec(128,b,0,12))
        return wire.decodeFromString(cipher.doFinal(b,12,b.size-12).decodeToString())
    }
    @Synchronized fun clear() {
        records.clear()
        listOf(tls,aes).forEach { if(keys.containsAlias(it)) keys.deleteEntry(it) }
    }
    fun identity(new:Boolean):Pair<SSLContext,String> {
        if(new) KeyPairGenerator.getInstance("EC","AndroidKeyStore").apply {
            initialize(KeyGenParameterSpec.Builder(tls,PURPOSE_SIGN or PURPOSE_VERIFY)
                .setDigests(DIGEST_NONE,DIGEST_SHA256,DIGEST_SHA384,DIGEST_SHA512)
                .setAlgorithmParameterSpec(java.security.spec.ECGenParameterSpec("secp256r1")).build())
            generateKeyPair()
        }
        val cert=keys.getCertificate(tls) as X509Certificate
        val key=keys.getKey(tls,null) as PrivateKey
        val km=object:X509ExtendedKeyManager() {
            override fun chooseEngineServerAlias(type:String,issuers:Array<out Principal>?,engine:SSLEngine?)=tls.takeIf { type.startsWith("EC") }
            override fun chooseServerAlias(type:String,issuers:Array<out Principal>?,socket:Socket?)=tls.takeIf { type.startsWith("EC") }
            override fun getServerAliases(type:String,issuers:Array<out Principal>?)=arrayOf(tls)
            override fun getCertificateChain(alias:String)=arrayOf(cert)
            override fun getPrivateKey(alias:String)=key
            override fun getClientAliases(type:String,issuers:Array<out Principal>?):Array<String>?=null
            override fun chooseClientAlias(types:Array<out String>?,issuers:Array<out Principal>?,socket:Socket?):String?=null
        }
        return SSLContext.getInstance("TLS").apply { init(arrayOf(km),null,null) } to pin(cert)
    }
}
