from pathlib import Path
import wave, array
for name in 'cards intro night ten stop quiet morning vote city mob'.split():
    with wave.open(str(Path('app/src/main/res/raw')/(name+'.wav'))) as f:
        duration = f.getnframes()/f.getframerate()
        data=array.array('h',f.readframes(f.getnframes()))
        rms=(sum(x*x for x in data)/len(data))**0.5
        assert 0.8 < duration < 10 and 600 < rms < 6000 and f.getnchannels()==1, name
        print(name,round(duration,2),round(rms))
