package ir.saate.sefr

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import com.google.zxing.*
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.delay
import sefr.*

typealias Send=(Command)->Unit
@Composable fun Board(s:Screen,send:Send,test:(Rules)->Unit,exit:()->Unit) {
    val v=s.v!!
    var options by remember(v.stage) { mutableStateOf(false) }
    var time by remember { mutableLongStateOf(now()) }
    LaunchedEffect(Unit) { while(true) {time=now(); delay(180)} }
    val left=v.left(time+s.offset)
    val enabled=!s.busy && v.paused==0L && (v.until==0L || left>0)
    if(options) { SettingsPanel(v,send,test) { options=false }; return }
    Row(Modifier.fillMaxWidth().padding(horizontal=12.dp),verticalAlignment=Alignment.CenterVertically) {
        Text(v.phase.title+if(v.phase in listOf(Phase.NIGHT,Phase.DAY))"  /  "+fa(v.day) else "",
            Modifier.weight(1f),fontWeight=FontWeight.Black,fontSize=21.sp)
        TextButton(exit) { Text(if(v.admin)"بستن اتاق" else "خروج") }
    }
    if(v.frozen!=null) {
        Page { Title("بازی پس از راه‌اندازی مجدد میزبان معلق است")
            if(v.admin) Action("ادامه با زمان ذخیره‌شده") { send(v.command(Op.RECOVER)) } }
        return
    }
    if(s.caption!="") Note(s.caption,gold)
    if(v.phase==Phase.LOBBY) { Lobby(s,send,{options=true},test,time); return }
    key(v.stage) {
        Page {
            if(v.duration>0) Clock(left,v.duration)
            if(v.phase==Phase.NIGHT) {
                if(v.usedPause) Note(if(v.paused>0)"توقف عمومی • حداکثر ۳۰ ثانیه" else "توقف استفاده شد",gold)
                if(v.extended) Note("۱۵ ثانیه تمدید شد",gold)
            }
            when(v.phase) {
                Phase.CARD -> if(v.role!=null && !v.seen) CardView(v,enabled,send) else Title("منتظر تأیید کارت‌ها")
                Phase.INTRO -> { Title("امشب کسی خارج نمی‌شود"); Note("در سکوت با هم آشنا شوید") }
                Phase.DAY -> {
                    Title("نوبت صحبت",20,gold)
                    Title(v.seats.first { it.no==v.speaker }.name,37)
                    if(v.admin) Action("نفر بعد",enabled) {send(v.command(Op.SKIP))}
                }
                Phase.TIE,Phase.VOTE,Phase.NIGHT -> {
                    if(v.phase==Phase.TIE) Note(v.result,gold)
                    Decision(v,enabled,left,s.status,send)
                    if(v.admin && v.phase==Phase.NIGHT) {
                        if(v.paused>0) Action("ادامه",!s.busy,true) {send(v.command(Op.RESUME))}
                        else if(v.rules.pause) Action("توقف تا ۳۰ ثانیه",enabled && !v.usedPause,true) {send(v.command(Op.PAUSE))}
                        if(v.rules.extend) Action("تمدید ۱۵ ثانیه",enabled && !v.extended,true) {send(v.command(Op.EXTEND))}
                    }
                }
                Phase.DAWN -> {
                    City(Modifier.fillMaxWidth().height(155.dp),dawn=true)
                    Title(v.result)
                    PrivatePanel("مشاهدهٔ خصوصی") { Note(v.answer.ifEmpty { "پیام خصوصی ندارید" },gold) }
                }
                Phase.END -> { Title(v.result,31,gold); if(v.admin) Action("بازی دوباره",enabled) {send(v.command(Op.AGAIN))} }
                Phase.RESULT -> Title(v.result,21)
                else -> Unit
            }
            if(v.phase !in listOf(Phase.NIGHT,Phase.VOTE,Phase.TIE,Phase.CARD)) Roster(v)
            if(v.history.isNotEmpty()) {
                var show by remember { mutableStateOf(false) }
                TextButton({show=!show}) {Text("رویدادهای عمومی")}
                if(show) v.history.reversed().forEach { Note(it) }
            }
        }
    }
}
@Composable fun Clock(left:Long,duration:Long) {
    val sec=(left+999)/1000
    Box(Modifier.size(124.dp),contentAlignment=Alignment.Center) {
        CircularProgressIndicator(progress={ (left.toFloat()/duration).coerceIn(0f,1f) },
            modifier=Modifier.fillMaxSize(),color=gold,trackColor=panel,strokeWidth=4.dp)
        CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides LayoutDirection.Ltr) {
            Text(fa((sec/60).toString().padStart(2,'0')+":"+(sec%60).toString().padStart(2,'0')),
                fontFamily=FontFamily.Monospace,fontWeight=FontWeight.Bold,fontSize=25.sp)
        }
    }
}
@Composable fun PrivatePanel(label:String,block:@Composable ()->Unit) {
    var open by remember { mutableStateOf(false) }
    val active=LocalFocused.current
    LaunchedEffect(open,active) { if(active && open)delay(12000); open=false }
    Action(if(open)"پوشاندن" else label,active,true) { open=!open }
    if(active && open) block()
}
@Composable fun CardView(v:View,enabled:Boolean,send:Send) {
    var held by remember { mutableStateOf(false) }
    var timed by remember { mutableStateOf(false) }
    var viewed by remember { mutableStateOf(false) }
    val active=LocalFocused.current
    val visible=(held || timed) && active
    LaunchedEffect(active) { if(!active){held=false; timed=false} }
    LaunchedEffect(timed) { if(timed) {delay(8000); timed=false} }
    val angle by animateFloatAsState(if(visible)0f else 180f,tween(if(visible)300 else 0),label="flip")
    val r=v.role!!
    Box(Modifier.fillMaxWidth().background(panel,curve).border(1.dp,gold.copy(.55f),curve)
        .pointerInput(active) { detectTapGestures(onPress={
            if(active) { held=true; viewed=true; try { tryAwaitRelease() } finally { held=false } }
        }) }.padding(15.dp)) {
        Column(Modifier.fillMaxWidth().heightIn(min=348.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Box(Modifier.graphicsLayer { rotationY=if(angle>90)angle-180 else angle; cameraDistance=12*density }) {
                Portrait(r.takeIf { visible && angle<90 })
            }
            if(visible) {
                Title(r.title,28,gold); Note(if(r.evil)"تیم مافیا" else "تیم شهر",paper); Note(r.ability)
                if(r.evil) Note("هم‌تیمی‌ها • "+v.seats.filter { it.no in v.allies && it.no!=v.me }.joinToString { it.name }.ifEmpty { "ندارید" })
            } else { Title("محرمانه",25,gold); Note("برای دیدن نگه دار") }
        }
    }
    Note("با صفحه‌خوان از هدفون استفاده کنید")
    Action(if(timed)"پوشاندن" else "نمایش ۸ ثانیه‌ای",active,true) { viewed=true;timed=!timed }
    Action("نقشم را دیدم",enabled && viewed && !visible) {send(v.command(Op.SEEN))}
}
@Composable fun Decision(v:View,enabled:Boolean,left:Long,status:String,send:Send) {
    var open by remember { mutableStateOf(false) }
    val active=LocalFocused.current
    var target by remember(v.pick) { mutableStateOf(v.pick) }
    LaunchedEffect(active) { if(!active) open=false }
    val visible=open && active && left>0
    val night=v.phase==Phase.NIGHT
    val passive=v.role==Role.TOWN && night
    Note("برای خواندن خصوصی با صفحه‌خوان، هدفون بزنید")
    Action(if(visible)"پوشاندن" else "تصمیم خصوصی",active && left>0,true) {open=!open}
    if(visible) {
        Note(when {
            v.role==null -> "فقط تماشا"
            !night -> "رأی خود را انتخاب کنید"
            passive -> "فهرست را مرور کنید"
            v.role==Role.DOC -> "نجات یک نفر"
            v.role==Role.DET -> "بررسی یک نفر"
            else -> "پیشنهاد حمله"
        },gold)
    } else Note("پوشش خصوصی فعال است")
    v.seats.forEach { seat ->
        val picked=visible && seat.no==target
        val allowed=visible && enabled && seat.no in v.choices
        Row(Modifier.fillMaxWidth().heightIn(min=50.dp).background(panel,curve)
            .border(1.dp,if(picked)gold else Color.Transparent,curve).clickable(enabled=allowed) { target=seat.no }
            .padding(12.dp),verticalAlignment=Alignment.CenterVertically) {
            Text(fa(seat.no).padStart(2,'۰')+"   |   "+seat.name,Modifier.weight(1f),color=if(!seat.alive || visible && !allowed && !passive)mist else paper)
            if(picked) Text("✓ انتخاب",color=gold)
            else if(visible && night && seat.no in v.allies) Text("هم‌تیمی",color=mist)
        }
    }
    Action(if(visible && passive)"پایان نوبت من" else "ثبت انتخاب",visible && enabled && v.role!=null && (target!=null || passive)) {
        send(v.command(Op.PICK,target?:0))
    }
    Action(if(night)"لغو انتخاب" else "ممتنع",visible && enabled && v.role!=null,true) {
        target=0;send(v.command(Op.PICK,0))
    }
    Note(when {
        left==0L -> "مهلت تمام شد"
        !visible -> "تصمیم شما محرمانه است"
        status=="در انتظار تأیید میزبان" -> status
        target!=v.pick -> "انتخاب محلی • هنوز ارسال نشده"
        v.pick!=null -> "ثبت شد"
        else -> status
    },mint)
}
@Composable fun Roster(v:View,send:Send?=null) {
    v.seats.forEach { seat ->
        Row(Modifier.fillMaxWidth().background(panel,curve).padding(12.dp).heightIn(min=42.dp),verticalAlignment=Alignment.CenterVertically) {
            Text(fa(seat.no).padStart(2,'۰'),color=gold,fontWeight=FontWeight.Black)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(seat.name+if(seat.no==v.me)"  (من)" else "",fontWeight=FontWeight.Bold)
                val host=seat.no==v.manager
                if(host) Text("مدیر",color=gold)
            }
            Text(when {
                seat.shown!=null -> seat.shown!!.title
                !seat.alive -> "خارج"
                !seat.connected -> "قطع"
                v.phase!=Phase.LOBBY -> "متصل"
                seat.ready -> "✓ آماده"
                else -> "متصل"
            },color=if(seat.connected)mint else danger)
            if(v.admin && send!=null && seat.no!=v.me) TextButton({send(v.command(Op.REMOVE,seat.no))}) {Text("حذف")}
        }
    }
}
@Composable fun Lobby(s:Screen,send:Send,edit:()->Unit,test:(Rules)->Unit,time:Long) {
    val v=s.v!!
    Column(Modifier.fillMaxSize().padding(horizontal=14.dp),verticalArrangement=Arrangement.spacedBy(7.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),horizontalAlignment=Alignment.CenterHorizontally,
            verticalArrangement=Arrangement.spacedBy(9.dp)) {
            if(v.admin && s.invite!=null) {
                v.pending.forEach { (i,name) ->
                    Note("درخواست ورود • $name")
                    Row {
                        TextButton({send(v.command(Op.APPROVE,i))}) { Text("پذیرش") }
                        TextButton({send(v.command(Op.DENY,i))}) { Text("رد درخواست") }
                    }
                }
                var details by remember(v.seats.size<5) { mutableStateOf(v.seats.size<5) }
                if(!v.locked && time<s.expires && LocalFocused.current) {
                    TextButton({details=!details}) { Text(if(details)"جمع کردن دعوت" else "نمایش کد و دعوت") }
                    if(details) {
                    val inv=s.invite
                    val qr=remember(inv) { QRCodeWriter().encode(inv.qr(),BarcodeFormat.QR_CODE,512,512) }
                    val image=remember(qr) {
                        val pixels=IntArray(512*512) { if(qr[it%512,it/512])android.graphics.Color.BLACK else android.graphics.Color.WHITE }
                        android.graphics.Bitmap.createBitmap(pixels,512,512,android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
                    }
                    Image(image,"دعوت اتاق",Modifier.size(202.dp),filterQuality=FilterQuality.None)
                    Latin(inv.host+":"+inv.port)
                    Note("تطبیق شناسه روی هر دو گوشی")
                    Latin(inv.pin.take(16).chunked(4).joinToString(" "))
                    Title("کد عضویت  "+s.code,24,gold)
                    }
                } else if(LocalFocused.current) Note(if(v.locked)"لابی قفل است" else "دعوت منقضی شد")
                Row {
                    TextButton({ send(v.command(Op.LOCK)) }) {Text(if(v.locked)"باز کردن" else "قفل لابی")}
                    TextButton({send(v.command(Op.RENEW))},enabled=!v.locked) {Text("دعوت تازه")}
                }
                Action("چیدمان و زمان‌ها",outline=true,click=edit)
                if(details) TextButton({test(v.rules)}) {Text("تست صدای راوی")}
            }
            Title("صندلی‌ها   /   "+v.seats.size,19,gold)
            Roster(v,if(v.admin)send else null)
            Note("کلاسیک • "+Role.entries.joinToString("، ") { it.title+" "+v.rules.counts[it.ordinal] })
            Note("شب ${v.rules.night}  •  صحبت ${v.rules.talk}  •  رأی ${v.rules.vote} ثانیه")
            if(v.admin) Note("قبل از شروع، صدای راوی را در چیدمان امتحان کنید.")
        }
        Note(v.problem.ifEmpty { "همه آماده‌اند" },if(v.problem=="") mint else gold)
        if(v.me!=0) {
            val ready=v.seats.first { it.no==v.me }.ready
            Action(if(ready)"لغو آمادگی" else "آماده‌ام",!s.busy,v.admin) {send(v.command(Op.READY,if(ready)0 else 1))}
        }
        if(v.admin) Action("شروع بازی",v.problem=="" && !s.busy) {send(v.command(Op.START))}
    }
}
@Composable fun SettingsPanel(v:View,send:Send,test:(Rules)->Unit,done:()->Unit) {
    var r by remember { mutableStateOf(v.rules) }
    androidx.activity.compose.BackHandler(onBack=done)
    Page {
        Title("چیدمان کلاسیک")
        Row {
            listOf(listOf(0,1,1,1,2),Rules().counts,listOf(1,2,1,1,7)).forEach { preset ->
                TextButton({ r=r.copy(counts=preset) }) { Text(fa(preset.sum())+" نفر") }
            }
        }
        Role.entries.forEach { role ->
            val k=role.ordinal
            val n=r.counts[k]
            fun set(value:Int) {r=r.copy(counts=r.counts.toMutableList().apply { set(k,value) })}
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Text(role.title,Modifier.weight(1f))
                IconButton({set(n-1)},enabled=n>0) {Text("−")}
                Text(fa(n));IconButton({set(n+1)},enabled=n<if(k in listOf(0,2,3))1 else 16) {Text("+")}
            }
        }
        Note(r.problem(v.seats.size).ifEmpty { "${v.seats.size} کارت • چیدمان درست است" },gold)
        fun sec(n:Int)=fa(n)+" ثانیه"
        Note("شب • "+sec(r.night)); Slider(r.night.toFloat(),{r=r.copy(night=it.toInt())},valueRange=15f..180f)
        Note("صحبت • "+sec(r.talk)); Slider(r.talk.toFloat(),{r=r.copy(talk=it.toInt())},valueRange=15f..180f)
        Note("رأی • "+sec(r.vote)); Slider(r.vote.toFloat(),{r=r.copy(vote=it.toInt())},valueRange=10f..90f)
        Toggle("شب معارفه • ۲۰ ثانیه",r.intro){r=r.copy(intro=it)}
        Toggle("یک بار خودنجاتی",r.self){r=r.copy(self=it)}
        Toggle("افشای نقش پس از خروج",r.reveal){r=r.copy(reveal=it)}
        Toggle("توقف شب",r.pause){r=r.copy(pause=it)}
        Toggle("تمدید شب",r.extend){r=r.copy(extend=it)}
        Toggle("روشن ماندن صفحهٔ مدیر",r.awake){r=r.copy(awake=it)}
        Toggle("راوی",r.voice){r=r.copy(voice=it)}
        Toggle("هشدار ده ثانیهٔ شب",r.warning){r=r.copy(warning=it)}
        Toggle("لرزش عمومی میزبان",r.buzz){r=r.copy(buzz=it)}
        Note("بلندی صدا • ${r.volume}٪")
        Slider(r.volume.toFloat(),{r=r.copy(volume=it.toInt())},valueRange=0f..100f)
        TextButton({test(r)}) {Text("تست صدا")}
        Action("ذخیره و بازنشانی آمادگی‌ها") {send(v.command(Op.CONFIG,r=r)); done()}
        Action("بازنشانی پیش‌فرض",outline=true) {r=Rules()}
        TextButton(done) {Text("انصراف")}
    }
}
