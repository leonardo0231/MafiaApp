package ir.saate.sefr

import android.content.Context
import android.media.*
import android.os.*
import android.speech.tts.TextToSpeech
import sefr.*
import java.util.Locale

val lines=mapOf(
    "cards" to "کارتت رو ببین و بعد، گوشی رو روی میز بذار.",
    "intro" to "شب معارفه‌ست. امشب کسی از بازی خارج نمی‌شه.",
    "night" to "شب شد. بی‌صدا تصمیم بگیرید.",
    "ten" to "ده ثانیه فرصت دارید.",
    "stop" to "وقت تموم شد. گوشی‌ها روی میز.",
    "quiet" to "صبح شد. دیشب کسی از بازی خارج نشد.",
    "morning" to "صبح شد. نتیجه روی صفحه‌ست.",
    "vote" to "وقت رأی‌گیریه.",
    "city" to "بازی تموم شد. شهر برنده شد.",
    "mob" to "بازی تموم شد. مافیا برنده شد."
)
private val clips=mapOf(
    "cards" to R.raw.cards,
    "intro" to R.raw.intro,
    "night" to R.raw.night,
    "ten" to R.raw.ten,
    "stop" to R.raw.stop,
    "quiet" to R.raw.quiet,
    "morning" to R.raw.morning,
    "vote" to R.raw.vote,
    "city" to R.raw.city,
    "mob" to R.raw.mob
)
fun cue(v:View)=when(v.phase) {
    Phase.CARD -> "cards"
    Phase.INTRO -> "intro"
    Phase.NIGHT -> "night"
    Phase.VOTE,Phase.TIE -> "vote"
    Phase.RESULT -> "stop"
    Phase.DAWN -> if(v.result.startsWith("دیشب")) "quiet" else "morning"
    Phase.END -> if(v.result.startsWith("شهر")) "city" else "mob"
    else -> null
}
interface Speech { fun play(name:String,volume:Int); fun stop() }
class Narrator(private val context:Context):Speech {
    private val handler=Handler(Looper.getMainLooper())
    private val manager=context.getSystemService(AudioManager::class.java)
    private var player:MediaPlayer?=null
    private var engine:TextToSpeech?=null
    private var generation=0
    private val attrs=AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    private val request=AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        .setAudioAttributes(attrs).setOnAudioFocusChangeListener { if(it<0) stop() }.build()
    private fun reset() {
        generation++
        runCatching { player?.release(); engine?.shutdown(); manager.abandonAudioFocusRequest(request) }
        player=null; engine=null
    }
    override fun stop() { handler.post { reset() } }
    override fun play(name:String,volume:Int) {
        handler.post {
            reset()
            if(volume==0) return@post
            val id=generation
            val level=volume/100f
            runCatching {
                if(manager.requestAudioFocus(request)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return@post
                val p=requireNotNull(MediaPlayer.create(context,clips.getValue(name),attrs,0))
                player=p; p.setVolume(level,level)
                p.setOnCompletionListener { if(generation==id) reset() }
                p.setOnErrorListener { _,_,_-> if(generation==id) fallback(name,level,id); true }
                p.start()
            }.onFailure { runCatching { fallback(name,level,id) } }
            handler.postDelayed({ if(generation==id) reset() },6000)
        }
    }
    private fun fallback(name:String,volume:Float,id:Int) {
        player?.release(); player=null
        engine=TextToSpeech(context) { status ->
            handler.post {
                if(generation!=id) return@post
                runCatching {
                    val t=requireNotNull(engine)
                    require(status==TextToSpeech.SUCCESS)
                    t.voice=t.voices.first { it.locale.language=="fa" && !it.isNetworkConnectionRequired &&
                        "notInstalled" !in it.features }
                    check(t.speak(lines[name],TextToSpeech.QUEUE_FLUSH,Bundle().apply {
                        putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME,volume)
                    },name)==TextToSpeech.SUCCESS)
                }.onFailure {
                    runCatching {
                        val tone=ToneGenerator(AudioManager.STREAM_MUSIC,(volume*80).toInt())
                        tone.startTone(ToneGenerator.TONE_PROP_BEEP,260)
                        handler.postDelayed({ tone.release() },400)
                    }
                }
            }
        }
    }
}
