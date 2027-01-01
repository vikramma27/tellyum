"""page.py [--check]: makes the privacy page of the website from the text inside the app, so that the two never say different things."""
import html,re,sys
src='app/src/main/assets/papers/privacy.md'; out='site/privacy.html'
old=open(out,encoding='utf-8').read(); a='<main id="main" class="paper">\n'; i=old.index(a)+len(a); j=old.index('</main>'); body=[]
back=re.search(r'<p[^>]*><a[^>]*href="\./"[^>]*>.*?</a></p>\n',old[i:j])
for b in re.split(r'\n\s*\n',open(src,encoding='utf-8').read().strip()):
    t=html.escape(' '.join(b.split()),quote=False); m=re.match(r'(#+) (.*)',t)
    t=re.sub(r'\bgithub\.com/vikramma27/tellyum\b','<a href="https://github.com/vikramma27/tellyum">github.com/vikramma27/tellyum</a>',t)
    body.append(f'<h{len(m[1])}>{m[2]}</h{len(m[1])}>' if m else f'<p>{t}</p>')
new=old[:i]+'\n'.join(body)+'\n'+(back[0] if back else '')+old[j:]
if '--check' in sys.argv: sys.exit(0 if new==old else 'site/privacy.html is older than the text in the app: run python3 .github/page.py')
open(out,'w',encoding='utf-8',newline='\n').write(new)
