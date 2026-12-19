package ir.saate.sefr

import android.Manifest
import android.content.*
import android.content.pm.PackageManager
import androidx.core.net.toUri
import android.os.*
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.*
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.*
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.*
import com.journeyapps.barcodescanner.*
import sefr.*

class SecureScan:CaptureActivity() {
    override fun onCreate(savedInstanceState:Bundle?) {
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        super.onCreate(savedInstanceState)
    }
}
const val CAMERA_DENIED="دوربین مجاز نیست. ورود دستی همچنان فعال است."
val LocalFocused=compositionLocalOf { false }
class MainActivity:ComponentActivity() {
    private var active by mutableStateOf(false)
    private var resumed=false
    override fun onPause() { active=false; resumed=false; super.onPause() }
    override fun onResume() { super.onResume(); resumed=true; active=hasWindowFocus() }
    override fun onWindowFocusChanged(hasFocus:Boolean) { super.onWindowFocusChanged(hasFocus); active=hasFocus && resumed }
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        if(Build.VERSION.SDK_INT>=33) setRecentsScreenshotEnabled(false)
        enableEdgeToEdge()
        setContent {
            val table=viewModel<Model>().table
            val screen by table.screen.collectAsState()
            val awake=screen.v?.let { it.admin && it.rules.awake }==true
            SideEffect {
                if(awake) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
            Noir { CompositionLocalProvider(LocalFocused provides active) { Root(table,screen) } }
        }
    }
}
@Composable fun Field(label:String,value:String,numeric:Boolean=false,ltr:Boolean=false,change:(String)->Unit) {
    val content:@Composable ()->Unit={
        OutlinedTextField(value,{ change(if(numeric || ltr) digits(it) else it) },label={ Text(label) },
            textStyle=LocalTextStyle.current.copy(fontFamily=font),singleLine=true,modifier=Modifier.fillMaxWidth(),
            keyboardOptions=KeyboardOptions(keyboardType=if(numeric)KeyboardType.Number else KeyboardType.Text,autoCorrectEnabled=false))
    }
    if(ltr || numeric) CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides LayoutDirection.Ltr,content=content)
    else content()
}
@Composable fun Toggle(text:String,on:Boolean,set:(Boolean)->Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min=49.dp).clickable { set(!on) },verticalAlignment=Alignment.CenterVertically) {
        Text(text,Modifier.weight(1f)); Switch(on,set)
    }
}
@Composable fun Page(block:@Composable ColumnScope.()->Unit) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement=Arrangement.spacedBy(12.dp),horizontalAlignment=Alignment.CenterHorizontally,content=block)
}
@Composable fun Root(t:Table,s:Screen) {
    val nav=rememberNavController()
    val ctx=LocalContext.current
    var confirm by remember { mutableStateOf(false) }
    var destination by rememberSaveable { mutableStateOf("") }
    var denied by rememberSaveable { mutableStateOf(false) }
    fun go(to:String) { if(to=="restore") t.begin(restore=true) else nav.navigate(to) }
    val permission=rememberLauncherForActivityResult(RequestPermission()) { ok ->
        denied=!ok
        if(ok) go(destination)
    }
    fun route(to:String) {
        t.error("")
        if(Build.VERSION.SDK_INT>=37 && ctx.checkSelfPermission(NETWORK)!=PackageManager.PERMISSION_GRANTED) {
            destination=to; permission.launch(NETWORK)
        } else { denied=false; go(to) }
    }
    val entered=s.v!=null || s.offline || s.saved
    BackHandler(entered) { confirm=true }
    val day=s.v?.phase in listOf(Phase.DAY,Phase.DAWN,Phase.VOTE,Phase.RESULT,Phase.TIE)
    val bg by androidx.compose.animation.animateColorAsState(if(day)ColorDay else ink,androidx.compose.animation.core.tween(600),label="dawn")
    Column(Modifier.fillMaxSize().background(bg).safeDrawingPadding().imePadding()) {
        if(s.error!="") TextButton({t.error("")},Modifier.fillMaxWidth()) { Note(s.error,danger) }
        if(denied) TextButton({ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,("package:"+ctx.packageName).toUri()))}) {
            Note("برای بازی، دسترسی شبکهٔ محلی را در تنظیمات برنامه فعال کنید",gold)
        }
        when {
            s.offline || s.v==null && s.busy && s.status!="بررسی کلید میزبان" -> Page {
                CircularProgressIndicator(); Title(s.status.ifEmpty { "در حال آماده‌سازی" })
                if(s.status!="") Action(if(s.offline)"خروج" else "انصراف",outline=true) { confirm=true }
            }
            s.v!=null -> Board(s,t::command,t::test) { confirm=true }
            s.saved -> Page {
                Title("پروندهٔ باز"); Action("بازگشت به اتاق") { route("restore") }
                Action("پاک کردن پرونده",outline=true) { confirm=true }
            }
            else -> NavHost(nav,"home") {
                composable("home") { Home({route("host")},{route("join")},{nav.navigate("guide")}) }
                composable("guide") { Page {
                    Title("راهنمای ساعتِ صفر")
                    Note("یک نفر نقطهٔ اتصال را روشن کند. دیگران از تنظیمات به آن وصل شوند. کد تصویری بازی را بعد از اتصال به وای‌فای اسکن کنید. اینترنت لازم نیست.")
                    Note("کارت را خصوصی بخوانید. پس از معارفهٔ اختیاری، به ترتیب صندلی صحبت کنید. بیشترین رأی مثبت یکتا باعث خروج است. فقط یک دور تساوی بین صدرنشینان داریم.")
                    Role.entries.forEach { Title(it.title,20,gold); Note(it.ability) }
                    Note("همه هم‌زمان تصمیم می‌گیرند. در تساوی حمله بدون رأی تعیین‌کننده، کسی خارج نمی‌شود. آخرین انتخاب تأییدشده ملاک است. با خروج آخرین مافیا شهر و با برابری تعداد یا اکثریت مافیا، مافیا می‌برد.")
                    Action("خانه") { nav.popBackStack() }
                } }
                composable("host") { Entry(t,s,true) { nav.popBackStack() } }
                composable("join") { Entry(t,s,false) { nav.popBackStack() } }
            }
        }
    }
    if(confirm) AlertDialog(onDismissRequest={confirm=false},title={ Text("پرونده بسته شود؟") },
        text={Text("با بستن، دسترسی این گوشی پاک می‌شود. خروج میزبان اتاق را برای همه می‌بندد.")},
        confirmButton={ TextButton({confirm=false;t.clear()}) { Text("بستن و پاک کردن",color=danger) } },
        dismissButton={TextButton({confirm=false}) { Text("بازگشت") }})
}
val ColorDay=androidx.compose.ui.graphics.Color(0xFF26313B)
@Composable fun Entry(t:Table,s:Screen,host:Boolean,back:()->Unit) {
    val ctx=LocalContext.current
    var name by rememberSaveable { mutableStateOf("") }
    var only by rememberSaveable { mutableStateOf(false) }
    var addresses by remember { mutableStateOf(runCatching { interfaces() }.getOrDefault(emptyList())) }
    var ip by rememberSaveable { mutableStateOf(addresses.firstOrNull().orEmpty().takeIf { host }.orEmpty()) }
    var port by rememberSaveable { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    val found by t.found.collectAsState()
    val scan=rememberLauncherForActivityResult(ScanContract()) { result ->
        result.contents?.let { qr -> runCatching { Invite.parse(qr) }.onSuccess { t.join(it,cleanName(name),"") }
            .onFailure { t.error("دعوت معتبر نیست. کد داخل لابی را اسکن کنید.") } }
    }
    fun scanner() { scan.launch(ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE).setBeepEnabled(false).setCaptureActivity(SecureScan::class.java)
        .setBarcodeImageEnabled(false).setPrompt("کد تصویری لابی را روبه‌روی دوربین بگیرید")) }
    val camera=rememberLauncherForActivityResult(RequestPermission()) {
        if(it) scanner() else t.error(CAMERA_DENIED)
    }
    DisposableEffect(Unit) { onDispose { t.stopSearch() } }
    Page {
        Title(if(host)"ساخت اتاق" else "پیوستن به اتاق")
        Note(if(host)"نقطهٔ اتصال را از تنظیمات روشن کنید یا همه به یک روتر وصل شوید." else "ابتدا به وای‌فای میزبان وصل شوید. در صورت هشدار، اتصال بدون اینترنت را حفظ کنید.")
        TextButton({
            runCatching { ctx.startActivity(Intent(if(host)"android.settings.TETHER_SETTINGS" else Settings.ACTION_WIFI_SETTINGS)) }
                .onFailure { ctx.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS)) }
        }) { Text("باز کردن تنظیمات شبکه") }
        if(!only) Field("نام روی صندلی",name) { name=it.take(20) }
        val ok=nameOK(cleanName(name))
        if(host) {
            Toggle("فقط مدیریت می‌کنم",only) { only=it }
            if(addresses.isEmpty()) Note("رابط محلی پیدا نشد. پس از روشن کردن هات‌اسپات، تازه‌سازی کنید.")
            addresses.forEach { a -> OutlinedButton({ip=a},Modifier.fillMaxWidth().heightIn(min=48.dp)) { Latin((if(ip==a)"✓ " else "")+a) } }
            TextButton({ addresses=runCatching { interfaces() }.getOrDefault(emptyList()); ip=addresses.firstOrNull().orEmpty() }) { Text("تازه‌سازی نشانی‌ها") }
            Action("ساخت اتاق",(only || ok) && ip in addresses) { t.begin(ip,cleanName(name),only) }
        } else {
            Action("اسکن دعوت بازی",ok && !s.busy) { camera.launch(Manifest.permission.CAMERA) }
            Note("این کد با رمز وای‌فای فرق دارد. اگر کشف کار نکرد، اسکن یا ورود دستی را امتحان کنید.")
            Action("جست‌وجوی اتاق",outline=true) { t.discover() }
            found.forEach { (a,p) -> TextButton({ip=a;port=p.toString();t.probe(a,p)}) { Latin("$a:$p") } }
            Field("نشانی میزبان",ip,ltr=true) { ip=it.take(15) }
            Field("پورت",port,true) { port=it.take(5) }
            val inv=s.confirmed
            if(s.busy) Note(s.status)
            else if(inv==null || ip!=inv.host || port!=inv.port.toString()) {
                Action("بررسی میزبان",ok) { t.probe(ip,port.toIntOrNull()?:0) }
            } else {
                Note("این شناسه باید دقیقاً با گوشی مدیر یکی باشد")
                Latin(inv.pin.take(16).chunked(4).joinToString(" "))
                Field("کد عضویت",pass,true) { pass=it.take(6) }
                Action("شناسه یکسان است، درخواست ورود",ok && pass.length==6) { t.join(inv,cleanName(name),pass) }
            }
        }
        TextButton(back) { Text("بازگشت") }
    }
}
