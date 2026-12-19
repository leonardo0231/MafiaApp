"""python scripts/narrate.py path/to/fa_IR-amir-medium.onnx (Piper 1.9.2, Python 3.12)"""
import sys, wave, audioop
from pathlib import Path
from piper_tts import PiperVoice, SynthesisConfig

voice = PiperVoice.load(sys.argv[1])
config = SynthesisConfig(length_scale=1.09,noise_scale=.45,noise_w_scale=.3)
folder = Path('app/src/main/res/raw')
folder.mkdir(exist_ok=True, parents=True)
for name,line in {
    "cards": "کارتت رو ببین و بعد، گوشی رو روی میز بذار.",
    "intro": "شب معارفه‌ست. امشب کسی از بازی خارج نمی‌شه.",
    "night": "شب شد. بی‌صدا تصمیم بگیرید.",
    "ten": "ده ثانیه فرصت دارید.",
    "stop": "وقت تموم شد. گوشی‌ها روی میز.",
    "quiet": "صبح شد. دیشب کسی از بازی خارج نشد.",
    "morning": "صبح شد. نتیجه روی صفحه‌ست.",
    "vote": "وقت رأی‌گیریه.",
    "city": "بازی تموم شد. شهر برنده شد.",
    "mob": "بازی تموم شد. مافیا برنده شد."
}.items():
    parts = list(voice.synthesize(line, syn_config=config))
    rate = parts[0].sample_rate
    pcm = bytes(round(rate*.13)*2).join(chunk.audio_int16_bytes for chunk in parts)
    scale = min(31000/audioop.max(pcm,2),3200/audioop.rms(pcm,2))
    with wave.open(str(folder/(name+'.wav')), 'wb') as out:
        out.setparams((1,2,rate,0,'NONE',''))
        out.writeframes(audioop.mul(pcm,2,scale))
