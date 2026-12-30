"""fetch.py: gets the test plates from Wikimedia Commons, slowly. They are used for measuring only and are not in this repository or the app."""
import json,os,time,urllib.parse,urllib.request
os.makedirs('plates/pics',exist_ok=True)
for x in json.load(open('plates/photos.json',encoding='utf8')):
    f=f"plates/pics/{x['n']}.jpg"
    if os.path.exists(f): continue
    u='https://commons.wikimedia.org/wiki/Special:FilePath/'+urllib.parse.quote(x['title'].removeprefix('File:'))+'?width=1280'
    for k in range(5):
        try: open(f,'wb').write(urllib.request.urlopen(urllib.request.Request(u,headers={'User-Agent':'food-photo-test/1.0'}),timeout=60).read()); break
        except Exception as e: print(x['n'],e); time.sleep(15*(k+1))
    time.sleep(1.5)
print(len(os.listdir('plates/pics')),'photos')
