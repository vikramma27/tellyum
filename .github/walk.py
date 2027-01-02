"""Walks through the finished, shrunken app the way a finger does. The other tests use the test build; only this one sees what people install."""
import re, subprocess, sys, time, xml.etree.ElementTree as X
PKG = 'io.github.vikramma27.tellyum'
def adb(*a, t=60): return subprocess.run(['adb', *a], capture_output=True, timeout=t).stdout
def sh(c, t=60): return adb('shell', c, t=t).decode('utf-8', 'replace')
def tree():
    for _ in range(6):
        s = sh('uiautomator dump /sdcard/w.xml > /dev/null 2>&1; cat /sdcard/w.xml')
        try: return list(X.fromstring(s[s.index('<?xml'):] if '<?xml' in s else s).iter('node'))
        except Exception: time.sleep(1)
    return []
def box(n): return [int(v) for v in re.findall(r'\d+', n.get('bounds'))]
def words(n): return [n.get('text') or '', n.get('content-desc') or '']
def find(w, part=False, last=False):
    l = [n for n in tree() if any((w in x) if part else x == w for x in words(n)) and box(n)[3] > box(n)[1]]
    return (l[-1] if last else l[0]) if l else None
k = 0
def shot(n):
    global k; k += 1; open(f'shots/{k:02d}-{n}.png', 'wb').write(adb('exec-out', 'screencap', '-p'))
def dead():
    if not sh(f'pidof {PKG}').strip(): shot('stopped'); sys.exit('the app is not running any more')
def wait(w, part=False, s=30, scroll=False, last=False):
    end = time.time() + s; i = 0
    while time.time() < end:
        n = find(w, part, last)
        if n is not None: return n
        x = next((n for n in tree() if n.get('text') in ('Wait', 'Close app')), None)   # somebody else's app hangs on this slow phone
        if x is not None: tap(x); continue
        dead()
        if scroll: sh(f'input swipe 540 1500 540 {900 if i < 12 else 2100} 300'); i += 1
        time.sleep(.6)
    shot('missing'); sys.exit(f'never saw "{w}". On screen: ' + ' | '.join(x for n in tree() for x in words(n) if x))
def tap(n): a = box(n); sh(f'input tap {(a[0]+a[2])//2} {(a[1]+a[3])//2}'); time.sleep(1.2)
def touch(w, **q): tap(wait(w, **q)); print('touched', w, flush=True)
def write(t, s=30):
    end = time.time() + s
    while True:   # the page may still be turning
        dead(); e = [n for n in tree() if n.get('class', '').endswith('EditText')]
        if e: break
        if time.time() > end: shot('missing'); sys.exit('nowhere to write. On screen: ' + ' | '.join(x for n in tree() for x in words(n) if x))
        time.sleep(.6)
    tap(e[0]); sh("input text '" + t.replace(' ', '%s') + "'"); time.sleep(.8)
def back(): sh('input keyevent 4'); time.sleep(1)
def fetch(name, s=420):
    """Touches the button on the card with this name and waits until the card says Ready."""
    wait(name, scroll=True); sh('input swipe 540 1500 540 1100 400'); time.sleep(1); n = wait(name); y = box(n)[1]
    b = [m for m in tree() if 'Download' in words(m) and box(m)[1] > y]; tap(b[0]); time.sleep(1)
    m = find('Use mobile data')
    if m is not None: tap(m)
    end = time.time() + s
    while time.time() < end:
        dead(); l = tree(); y = [box(m)[1] for m in l if name in words(m)]
        if y and any('Ready' in words(m) and 0 < box(m)[1] - y[0] < 600 for m in l): print('got', name, round(s - end + time.time()), 's', flush=True); return
        if any('Try again' in words(m) for m in l): break
        time.sleep(2)
    shot('no-download'); sys.exit('download failed: ' + name)

sh(f'am start -W -n {PKG}/tellyum.app.Main'); touch('Begin', s=60); write('Meena'); back(); touch('Next'); touch('Vegetarian'); touch('Next', scroll=True); touch('Start with a bare leaf', scroll=True); wait('What was the first thing you ate?', scroll=True); shot('begin')
touch('Tell what you ate'); wait('What did you eat?'); write('2 idli and 1 cup sambar'); touch('Send'); wait('Log it'); shot('card'); touch('Log it'); time.sleep(2); shot('logged')
sh(f'am force-stop {PKG}'); sh(f'am start -W -n {PKG}/tellyum.app.Main'); wait('kcal so far', part=True, s=40); shot('after-a-restart')
touch('You'); touch('Keep a copy', scroll=True); touch('Sign in or sign up', scroll=True); time.sleep(1); shot('account'); back(); back()
touch('You'); touch('About', scroll=True); touch('Licences', scroll=True); time.sleep(2); shot('licences'); dead(); back(); back()
touch('You'); touch('AI and voice', scroll=True); wait('These run on your phone', part=True); shot('downloads')
fetch('Sees every food on the plate'); fetch('Speaks English'); shot('got-two')
back(); touch('You'); touch('Settings', scroll=True); touch('Choose a voice', scroll=True); touch('Indian English, woman', scroll=True); time.sleep(8); dead(); shot('voice'); back(); back()
# A real photograph, shared to the app from the gallery.
adb('push', 'idli.jpg', '/sdcard/Pictures/idli.jpg'); sh('am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Pictures/idli.jpg'); time.sleep(3)
i = re.search(r'_id=(\d+)', sh('content query --uri content://media/external/images/media --projection _id:_display_name | grep idli')); assert i, 'the picture is not in the gallery'
sh(f'am start -n {PKG}/tellyum.app.Main -a android.intent.action.SEND -d content://media/external/images/media/{i[1]} -t image/jpeg --eu android.intent.extra.STREAM content://media/external/images/media/{i[1]} --grant-read-uri-permission'); wait('Idli', s=90); shot('photo')
back(); touch('You'); touch('AI and voice', scroll=True); fetch('Question helper', 900); back(); touch('Tell what you ate'); wait('What did you eat?'); write('Why is fibre good for me'); touch('Send')
end = time.time() + 600; said = ''; done = 'AI, can be wrong'   # this line stands under a finished answer only
while time.time() < end:
    dead(); l = [w for n in tree() for w in words(n) if w]
    if done in l: said = l[l.index(done) - 1]; break
    time.sleep(5)
else: shot('missing'); sys.exit('the language model never finished')
shot('answer'); print('it said:', said, flush=True); assert len(said) > 40 and re.search('fib(re|er)', said, re.I) and 'so far' not in said, 'no answer'
print('the finished app walked the whole way')
