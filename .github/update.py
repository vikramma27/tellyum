"""The version people have, with something in its diary; then the new one over it. Nothing may be lost."""
import subprocess, sys, time
exec(open('.github/walk.py').read().split("\nsh(f'am start")[0])
def install(f):
    r = subprocess.run(['adb', 'install', '-r', f], capture_output=True, text=True, timeout=300); print(f, r.stdout.strip(), r.stderr.strip(), flush=True)
    if 'Success' not in r.stdout: sys.exit('could not be installed: ' + f)
start = lambda: sh(f'am start -W -n {PKG}/tellyum.app.Main')
install('old.apk'); start(); touch('Begin', s=90); write('Meena'); back(); touch('Next'); touch('Vegetarian'); touch('Next', scroll=True); touch('Start with a bare leaf', scroll=True)
touch('Tell what you ate'); wait('What did you eat?'); write('2 idli and 1 cup sambar'); touch('Send'); wait('Log it'); touch('Log it'); time.sleep(3); shot('old-logged'); print(sh(f'dumpsys package {PKG} | grep versionName').strip())
install('new.apk'); print(sh(f'dumpsys package {PKG} | grep versionName').strip()); start(); wait('Meena', part=True, s=90); wait('Tellyum is now', part=True, scroll=True); shot('new-today'); touch('Good', scroll=True); wait('kcal so far', part=True, scroll=True)
touch('Diary'); wait('Idli', part=True, scroll=True); shot('new-diary')
touch('You'); touch('Medicines', scroll=True); wait('Which tablets do you take?'); back(); touch('You'); touch('Steps', scroll=True); time.sleep(2); shot('new-steps'); dead()
print('updated, and nothing is lost')
