"""A phone with version 1.3.0, a meal in its diary and its two listeners on it; then the new version over it. EarsUpdateTest does the rest."""
import subprocess, sys, time
exec(open('.github/walk.py').read().split("\nsh(f'am start")[0])
src = open('.github/walk.py').read(); exec(src[src.index('def fetch('):src.index("\nsh(f'am start")]) if 'fetch' not in globals() else None
def install(*a):
    r = subprocess.run(['adb', 'install', '-r', *a], capture_output=True, text=True, timeout=300); print(a, r.stdout.strip(), r.stderr.strip(), flush=True)
    if 'Success' not in r.stdout: sys.exit('could not be installed')
def test(c):
    r = subprocess.run(['adb', 'shell', f'am instrument -w -r -e class {c} {PKG}.test/androidx.test.runner.AndroidJUnitRunner'], capture_output=True, text=True, timeout=900).stdout; print('\n'.join(l for l in r.splitlines() if 'stream=' not in l)[-3000:], flush=True)
    if '\nOK (' not in r: shot('failed'); subprocess.run(['adb', 'pull', f'/sdcard/Android/data/{PKG}/files/shots', '.']); sys.exit(c)
install('-g', 'old.apk'); sh(f'am start -W -n {PKG}/tellyum.app.Main'); touch('Begin', s=90); write('Meena'); back(); touch('Next'); touch('Vegetarian'); touch('Next', scroll=True); touch('Start with a bare leaf', scroll=True)
touch('Tell what you ate'); wait('What did you eat?'); write('2 idli and 1 cup sambar'); touch('Send'); wait('Log it', s=150); touch('Log it'); time.sleep(3)
touch('You'); touch('AI and voice', scroll=True); fetch('Understands spoken English'); fetch('Understands spoken Tamil'); shot('old-ready'); print(sh(f'dumpsys package {PKG} | grep versionName').strip())
install('-g', 'new.apk'); install('test.apk'); test('tellyum.app.EarsUpdateTest#a_theOldOneStaysUntilTheNewOneWorks'); test('tellyum.app.EarsUpdateTest#b_afterAnotherStart')
# Each in a process of its own, so that the memory can be compared.
test('tellyum.app.EarsUpdateTest#c_theOldTamilOneToo'); test('tellyum.app.EarsUpdateTest#d_tamilAfterAnotherStart')
sh(f'am start -W -n {PKG}/tellyum.app.Main'); wait('Meena', part=True, s=90); touch('Diary'); wait('Idli', part=True, scroll=True); shot('new-diary'); dead()
subprocess.run(['adb', 'pull', f'/sdcard/Android/data/{PKG}/files/shots', '.']); print(open('shots/ears.txt', encoding='utf-8').read())
