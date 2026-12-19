"""Test-only. Use two dedicated Android emulators and an ADB tunnel for TLS."""
import subprocess as sp
import time,sys,atexit

host,guest=sys.argv[1:3]
assert host!=guest and all(x.startswith('emulator-') for x in (host,guest))
app='ir.saate.sefr.debug'
def adb(device,*args):
    return ['adb','-s',device,*args]
def start(device,side):
    return sp.Popen(adb(device,'shell','am','instrument','-w','-e','class',
        'ir.saate.sefr.HostTest','-e','side',side,app+'.test/androidx.test.runner.AndroidJUnitRunner'),
        stdout=sp.PIPE,stderr=sp.STDOUT)
for device in [host,guest]:
    for path in ['debug/app-debug.apk','androidTest/debug/app-debug-androidTest.apk']:
        sp.check_call(adb(device,'install','-r','-t','app/build/outputs/apk/'+path))
    sp.check_call(adb(device,'shell','run-as',app,'rm','-f','cache/pair.txt'))
sp.check_call(adb(host,'forward','--no-rebind','tcp:39183','tcp:39183'))
atexit.register(sp.call,adb(host,'forward','--remove','tcp:39183'))
a=start(host,'host')
b=start(guest,'guest')
for _ in range(70):
    time.sleep(1)
    invite=sp.run(adb(host,'exec-out','run-as',app,'cat','cache/pair.txt'),capture_output=True)
    if invite.stdout.startswith(b'sefr1:'):
        sp.run(adb(guest,'shell','-T','run-as',app,'sh','-c',"'cat > cache/pair.txt'"),input=invite.stdout,check=True)
        break
success=True
for p in [a,b]:
    result=p.communicate(timeout=135)[0]
    print(result.decode('utf-8','replace'))
    success &= b'OK (1 test)' in result
sys.exit(0 if success else 1)
