package ir.saate.sefr

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.*
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.net.Socket
import org.junit.*
import org.junit.Assert.*
import sefr.*

class DeviceTest {
    private val ctx get()=InstrumentationRegistry.getInstrumentation().targetContext
    @Test fun keystoreSocket() {
        val vault=Vault(ctx)
        val (tls,key)=vault.identity(true)
        val g=Game(managerOnly=true)
        val state=RoomState(g).apply { renew(now()) }
        val inv=Invite("10.0.2.15",22222,key,state.room,state.ticket)
        val host=Host(state,::now,{vault.put(Saved(inv,it))})
        try {
            Listener(tls,"127.0.0.1",0,host::serve).use { listener ->
                Socket().use { raw ->
                    connect(raw,"127.0.0.1",listener.bound,Pinned(key)).use { client ->
                        client.send(Hello(name="سارا",ticket=state.ticket,room=state.room))
                        val v=client.receive<Reply>().v!!
                        client.send(Request(v.command(Op.READY,1)))
                        assertTrue(client.receive<Reply>().v!!.seats.single().ready)
                        assertEquals(key,vault.identity(false).second)
                        assertTrue(vault.read()!!.host!!.g.seats.single().ready)
                    }
                }
            }
        } finally { host.close(); vault.clear() }
    }
}
class DisplayTest {
    @get:Rule val ui=createComposeRule()
    private val game=Game(seats=(1..16).map { Seat(it,listOf("آرش","سمیرا","مهتاب","رضا")[(it-1)%4]+fa(it),ready=it%2==1) }.toMutableList())
    private fun screen(phase:Phase):Screen {
        val duration=when(phase) { Phase.NIGHT->60000L;Phase.DAWN->14000L;else->0L }
        val v=game.view(1).copy(phase=phase,role=Role.DET,choices=(2..16).toList(),duration=duration,until=now()+duration,
            result=when(phase) {
                Phase.DAWN -> "دیشب کسی از بازی خارج نشد"
                Phase.TIE -> "تساوی"
                else -> "شهر برنده شد"
            })
        return Screen(v,Invite("192.168.1.4",35000,"a".repeat(64),uid(),uid()),"835091",expires=now()+100000)
    }
    @Test fun persianAndDenial() {
        ui.setContent {
            Noir {
                Column {
                    var x by remember { mutableStateOf("") }
                    Field("پورت",x,true) {x=digits(it)}
                    Note(CAMERA_DENIED)
                }
            }
        }
        ui.onNode(hasSetTextAction()).performTextInput("۳۲١")
        ui.onNodeWithText("321").assertExists()
        ui.onNodeWithText("ورود دستی",substring=true).assertExists()
    }
    @Test fun flows() {
        var phase by mutableStateOf(Phase.LOBBY)
        var focus by mutableStateOf(true)
        ui.setContent { Noir { CompositionLocalProvider(LocalFocused provides focus) {
            key(phase) { val s=remember { screen(phase) };Column { Board(s,{},{},{}) } }
        }}}
        ui.onNodeWithText("شروع بازی").assertIsNotEnabled()
        ui.runOnIdle { phase=Phase.CARD }
        ui.onNodeWithText("کارآگاه").assertDoesNotExist()
        ui.onNodeWithText("نمایش ۸ ثانیه‌ای").performScrollTo().performClick()
        ui.onNodeWithText("کارآگاه").assertExists()
        ui.runOnIdle { focus=false }
        ui.onNodeWithText("کارآگاه").assertDoesNotExist()
        ui.runOnIdle { focus=true;phase=Phase.NIGHT }
        ui.onNodeWithText("تصمیم خصوصی").performClick()
        ui.onNodeWithText("بررسی یک نفر").assertExists()
        ui.runOnIdle { phase=Phase.TIE }
        ui.onNodeWithText("تساوی").assertExists()
        ui.runOnIdle { phase=Phase.END }
        ui.onNodeWithText("بازی دوباره").assertExists()
    }
    @Test fun gallery() {
        var layout by mutableStateOf(Triple(320,1f,"home"))
        ui.setContent {
            val (w,f,p)=layout
            CompositionLocalProvider(LocalDensity provides Density(2f,f), LocalFocused provides true) {
                Noir {
                    key(layout) {
                        Column(Modifier.requiredSize(w.dp,(w*2).dp).background(ink).testTag("frame")) {
                            if(p=="home") Home({},{},{})
                            else { val s=remember {screen(Phase.valueOf(p))}; Board(s,{},{},{}) }
                        }
                    }
                }
            }
        }
        val dir=InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        for(w in listOf(320,412)) for(f in listOf(1f,1.35f)) for(p in listOf("home","LOBBY","CARD","NIGHT","DAWN")) {
            ui.runOnIdle { layout=Triple(w,f,p) }
            if(p=="CARD") {
                ui.onNodeWithText("نمایش ۸ ثانیه‌ای").performScrollTo().performClick()
                ui.mainClock.advanceTimeBy(400)
            }
            fun capture(attempt:Int=0):android.graphics.Bitmap {
                ui.waitForIdle()
                return try { ui.onNodeWithTag("frame").captureToImage().asAndroidBitmap() }
                catch(e:ComposeTimeoutException) {
                    if(attempt>=2) throw e
                    Thread.sleep(500)
                    return capture(attempt+1)
                }
            }
            val image=capture()
            File(dir,"$p-$w-$f.png").outputStream().use {
                image.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)
            }
        }
    }
}
