package ir.saate.sefr

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import sefr.*
import kotlin.random.Random

val ink=Color(0xFF0B0E13)
val paper=Color(0xFFF5EBDD)
val mist=Color(0xFFB8B6B2)
val gold=Color(0xFFD9B574)
val wine=Color(0xFFA62436)
val mint=Color(0xFF76C6AD)
val panel=Color(0xFF191E27)
val danger=Color(0xFFFF817C)
val font=FontFamily(Font(R.font.vazir_regular),Font(R.font.vazir_bold,FontWeight.Bold),Font(R.font.vazir_black,FontWeight.Black))
val curve=RoundedCornerShape(15.dp)
@Composable fun Noir(block:@Composable ()->Unit) {
    val base=TextStyle(fontFamily=font,fontSize=16.sp,lineHeight=26.sp)
    MaterialTheme(colorScheme=darkColorScheme(primary=gold,onPrimary=ink,background=ink,onBackground=paper,
        surface=panel,onSurface=paper,onSurfaceVariant=mist,outline=mist,error=danger),
        typography=Typography(bodyLarge=base,bodyMedium=base,labelLarge=base.copy(fontWeight=FontWeight.Bold),
            titleLarge=base.copy(fontSize=24.sp,fontWeight=FontWeight.Black)),content={
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl,LocalContentColor provides paper,content=block)
        })
}
fun fa(s:Any)=s.toString().map { if(it in '0'..'9') '۰'+(it-'0') else it }.joinToString("")
@Composable fun Title(s:String,size:Int=25,color:Color=paper) {
    Text(fa(s),fontFamily=font,fontWeight=FontWeight.Black,fontSize=size.sp,lineHeight=(size+12).sp,
        color=color,textAlign=TextAlign.Center,modifier=Modifier.fillMaxWidth())
}
@Composable fun Note(s:String,color:Color=mist) {
    Text(fa(s),color=color,fontFamily=font,fontSize=16.sp,lineHeight=25.sp,textAlign=TextAlign.Center,modifier=Modifier.fillMaxWidth())
}
@Composable fun Latin(s:String) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Text(s,modifier=Modifier.fillMaxWidth(),textAlign=TextAlign.Center,fontFamily=FontFamily.Monospace,color=gold,fontSize=17.sp)
    }
}
@Composable fun Action(label:String,enabled:Boolean=true,outline:Boolean=false,click:()->Unit) {
    Button(onClick=click,enabled=enabled,shape=curve,modifier=Modifier.fillMaxWidth().heightIn(min=53.dp),
        border=if(outline) BorderStroke(1.dp,gold.copy(.55f)) else null,
        colors=ButtonDefaults.buttonColors(containerColor=if(outline)Color.Transparent else wine,contentColor=paper)) {
        Text(fa(label),fontFamily=font,fontWeight=FontWeight.Bold,fontSize=17.sp,textAlign=TextAlign.Center)
    }
}
private fun DrawScope.poly(color:Color,vararg v:Int) {
    drawPath(Path().apply { moveTo(v[0].toFloat(),v[1].toFloat()); for(i in 2 until v.size step 2)lineTo(v[i].toFloat(),v[i+1].toFloat());close() },color)
}
private fun DrawScope.box(c:Color,x:Int,y:Int,w:Int,h:Int)=drawRect(c,Offset(x.toFloat(),y.toFloat()),Size(w.toFloat(),h.toFloat()))
private fun DrawScope.hat(x:Int,y:Int) {
    translate(x.toFloat(),y.toFloat()) {
        poly(ink,-56,4,-34,-4,-24,-33,3,-26,25,-31,37,0,62,12,3,9)
        poly(gold,-33,-7,34,-3,36,0,-34,-3)
        poly(mist,-24,-33,3,-26,25,-31,1,-23)
    }
}
@Composable fun City(modifier:Modifier,dawn:Boolean=false,home:Boolean=false) {
    val drift=if(home) rememberInfiniteTransition(label="mist").animateFloat(0f,28f,infiniteRepeatable(tween(14000),RepeatMode.Reverse),label="drift").value else 0f
    Canvas(modifier) {
        scale(size.width/360f,size.height/360f,Offset.Zero) {
            val sun=if(dawn)gold else wine
            drawRect(Brush.verticalGradient(listOf(ink,if(dawn)Color(0xffa36d50) else Color(0xff38212a),ink),0f,360f),size=Size(360f,360f))
            val rng=Random(803)
            repeat(65) { drawCircle(paper.copy(rng.nextFloat()*.42f),rng.nextFloat(),Offset(rng.nextFloat()*360,rng.nextFloat()*144)) }
            val center=Offset(186f,124f)
            drawCircle(Brush.radialGradient(listOf(sun.copy(.65f),Color.Transparent),center,151f),151f,center)
            scale(1f,if(dawn)size.width/size.height else 1f,center) {
                drawCircle(Brush.verticalGradient(listOf(if(dawn)paper else Color(0xffd74a47),sun,Color(0xff68172a)),50f,210f),if(dawn)49f else 77f,center)
            }
            if(!dawn) drawCircle(gold.copy(.38f),83f,center,style=Stroke(.6f))
            repeat(35) { val x=rng.nextInt(0,320);box(ink.copy(.12f),x,rng.nextInt(70,190),rng.nextInt(12,95),rng.nextInt(1,4)) }
            repeat(3) { k ->
                val wall=listOf(Color(0xff492d36),Color(0xff251e2a),ink)[k]
                var x=-10
                while(x<360) {
                    val w=rng.nextInt(13,36);val y=143+rng.nextInt(0,75)+k*19
                    box(wall,x,y,w,282-y);box(wall,x+4,y-5,w/2,6);box(wall,x+8,y-16,1,16)
                    for(a in x+3..x+w-4 step 5) for(b in y+5..268 step 8)
                        if(rng.nextInt(6)==0)box(gold.copy(rng.nextFloat()*.68f),a,b,2,4)
                    x+=w+1
                }
                if(k==0) {
                    poly(panel,79,235,89,100,95,100,105,235)
                    poly(panel,77,118,107,118,99,140,85,140)
                    box(panel,90,51,3,65);box(gold,90,51,3,3);box(panel,83,109,17,11);box(gold,80,121,24,2)
                }
            }
            box(ink,0,276,360,84)
            repeat(120) { val y=rng.nextInt(275,352); box(if(it%3==0) gold.copy(.24f) else sun.copy(.35f),rng.nextInt(360),y,rng.nextInt(3,26),1) }
            if(home) {
                drawOval(Brush.radialGradient(listOf(mist.copy(.13f),Color.Transparent),Offset(120f+drift,239f),125f),Offset(-40f+drift,187f),Size(320f,108f))
                poly(ink,99,352,111,261,153,238,162,210,197,210,210,240,247,262,272,360)
                poly(gold,111,261,155,237,127,255,99,352)
                poly(panel,153,238,176,257,160,241,160,219,203,215,200,190,152,190)
                hat(179,192)
                poly(gold,204,235,229,248,208,241,196,264)
            }
            drawRect(Brush.verticalGradient(listOf(Color.Transparent,ink),275f,360f),Offset(0f,275f),Size(360f,85f))
        }
    }
}
@Composable fun Portrait(role:Role?) {
    Canvas(Modifier.fillMaxWidth().height(181.dp)) {
        translate(size.width/2-size.height*.7f,0f) {
            scale(size.height/200f,size.height/200f,Offset.Zero) {
                val center=Offset(140f,99f)
                drawCircle(if(role==null)wine else Color(0xff743141),81f,center)
                listOf(75f,86f,91f).forEach { drawCircle(gold.copy(.6f),it,center,style=Stroke(1f)) }
                repeat(60) { rotate(6f*it,center) { box(gold,140,9,1,if(it%5==0)9 else 3) } }
                when(role) {
                    null -> {
                        drawCircle(ink,59f,center)
                        drawLine(gold,center,Offset(140f,50f),4f);drawLine(gold,center,Offset(111f,85f),4f)
                        drawCircle(gold,6f,center)
                        poly(gold,125,155,112,194,141,182,169,194,154,155)
                    }
                    Role.TOWN -> {
                        box(ink,83,37,114,130);box(gold,95,48,90,104);box(ink,137,44,6,114);box(ink,90,90,101,6)
                        poly(panel,95,48,121,48,111,100,119,152,95,152)
                        drawCircle(ink,11f,Offset(162f,119f));box(ink,150,128,24,24);box(ink,71,155,138,7)
                    }
                    Role.DOC -> {
                        drawRoundRect(ink,Offset(112f,46f),Size(56f,44f),CornerRadius(10f),style=Stroke(9f))
                        drawRoundRect(ink,Offset(67f,72f),Size(146f,79f),CornerRadius(12f))
                        box(gold,68,102,144,2);box(gold,85,94,10,16);box(gold,185,94,10,16)
                        drawCircle(wine,30f,Offset(140f,109f));box(paper,134,89,12,40);box(paper,120,103,40,12)
                    }
                    Role.DET -> {
                        poly(gold,43,134,219,31,237,77,49,157)
                        poly(ink,66,169,119,132,110,80,171,83,166,105,177,118,165,120,158,134,197,169)
                        hat(138,78);poly(mist,93,132,130,155,110,125);box(gold,149,99,12,2)
                    }
                    Role.BOSS,Role.MOB -> {
                        rotate(-19f,center) {
                            drawRoundRect(ink,Offset(98f,79f),Size(80f,79f),CornerRadius(28f))
                            for(j in 0..3) {
                                val y=listOf(48f,27f,36f,57f)[j]
                                drawRoundRect(ink,Offset(98f+j*20,y),Size(18f,94f-y),CornerRadius(9f))
                                box(mist.copy(.45f),102+j*20,y.toInt()+8,1,24)
                            }
                            poly(ink,102,136,72,88,77,76,115,101,155,133,170,178,107,178)
                            box(panel,103,149,66,17);box(gold,103,147,66,2)
                            if(role==Role.BOSS) {
                                box(gold,115,67,25,14);drawCircle(gold,15f,Offset(127f,74f));drawCircle(wine,11f,Offset(127f,74f))
                                poly(paper,120,70,130,66,123,73)
                            } else repeat(3) { box(mist.copy(.48f),117+it*17,94,1,33) }
                        }
                    }
                }
            }
        }
    }
}
@Composable fun Home(create:()->Unit,join:()->Unit,guide:()->Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()),horizontalAlignment=Alignment.CenterHorizontally) {
        City(Modifier.fillMaxWidth().aspectRatio(1.05f),home=true)
        Column(Modifier.padding(horizontal=24.dp).offset(y=(-26).dp),verticalArrangement=Arrangement.spacedBy(11.dp)) {
            Title("ساعتِ صفر",48)
            Note("مـــافـــیـــا    /    دور یک میز",gold)
            Spacer(Modifier.height(10.dp))
            Action("ساخت اتاق",click=create)
            Action("پیوستن به اتاق",outline=true,click=join)
            Note("همه به وای‌فای یکسان وصل شوید")
            TextButton(guide,Modifier.fillMaxWidth()) { Text("راهنمای بازی و اتصال") }
        }
    }
}
