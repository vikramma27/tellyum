// node render.mjs [ids...|all] [--spp N] [--final] : renders one picture at a time in headless Edge/Chrome, over a DevTools pipe-less socket.
import {spawn,spawnSync,execFileSync} from 'node:child_process';import fs from 'node:fs';import path from 'node:path';import os from 'node:os';import {pathToFileURL,fileURLToPath} from 'node:url';
const here=path.dirname(fileURLToPath(import.meta.url)),out=path.join(here,'build');fs.mkdirSync(out,{recursive:true});
const av=process.argv.slice(2);let spp;const k=av.indexOf('--spp');if(k>=0){spp=+av[k+1];av.splice(k,2);}
const fi=av.indexOf('--final'),final=fi>=0;if(final)av.splice(fi,1);
const exe=[process.env.BROWSER_EXE,'C:/Program Files/Google/Chrome/Application/chrome.exe','C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe','C:/Program Files/Microsoft/Edge/Application/msedge.exe'].find(p=>p&&fs.existsSync(p));
const prof=fs.mkdtempSync(path.join(os.tmpdir(),'tellyum-'));
const ch=spawn(exe,['--headless=new','--remote-debugging-port=0','--user-data-dir='+prof,'--no-first-run','--no-default-browser-check','--disable-extensions','--disable-sync','--mute-audio','--disable-background-networking','--force_high_performance_gpu','--ignore-gpu-blocklist','--use-angle='+(process.env.ANGLE||'vulkan'),'--allow-file-access-from-files',...(process.env.DBG?['--enable-logging=stderr']:[]),'about:blank'],{windowsHide:true,stdio:process.env.DBG?'inherit':'ignore'});
if(process.env.DBG)setTimeout(()=>{},0);const kill=()=>{try{spawnSync('taskkill',['/pid',String(ch.pid),'/T','/F'],{windowsHide:true,stdio:'ignore'});}catch{}try{fs.rmSync(prof,{recursive:true,force:true,maxRetries:5,retryDelay:200});}catch{}};
process.on('SIGINT',()=>{kill();process.exit(1);});
let code=0;try{
 const pf=path.join(prof,'DevToolsActivePort');for(let i=0;i<150&&!fs.existsSync(pf);i++)await new Promise(r=>setTimeout(r,100));
 const port=fs.readFileSync(pf,'utf8').split('\n')[0].trim();
 const tg=(await(await fetch(`http://127.0.0.1:${port}/json`)).json()).find(t=>t.type==='page');
 const ws=new WebSocket(tg.webSocketDebuggerUrl);await new Promise((r,j)=>{ws.onopen=r;ws.onerror=j;});
 let n=0;const w=new Map();ws.onmessage=e=>{const m=JSON.parse(e.data);if(w.has(m.id)){w.get(m.id)(m);w.delete(m.id);}};
 const cmd=(method,params={})=>new Promise(r=>{const id=++n;w.set(id,r);ws.send(JSON.stringify({id,method,params}));});
 const ev=async x=>{const r=await cmd('Runtime.evaluate',{expression:x,awaitPromise:true,returnByValue:true});if(r.result?.exceptionDetails)throw Error(r.result.exceptionDetails.exception?.description||JSON.stringify(r.result.exceptionDetails));return r.result?.result?.value;};
 await cmd('Page.enable');await cmd('Page.navigate',{url:pathToFileURL(path.join(here,'render.html')).href});
 for(let i=0;i<100;i++){if(await ev("typeof DISHES!=='undefined'&&document.readyState==='complete'"))break;await new Promise(r=>setTimeout(r,100));}
 console.log('GPU',await ev('init()'));
 const ids=!av.length||av[0]==='all'?await ev('Object.keys(DISHES)'):av;
 for(const id of ids){try{const r=await ev(`render(${JSON.stringify(id)},${JSON.stringify({spp})})`);fs.writeFileSync(path.join(out,id+'.png'),Buffer.from(r.url.split(',')[1],'base64'));if(final)console.log(execFileSync('python',[path.join(here,'export.py'),id],{windowsHide:true}).toString().trim());console.log(id,`compile ${r.compile} total ${r.ms} ms`,r.err||'');}
  catch(e){code=1;console.log(id,'FAILED',String(e.message).slice(0,1500));}}
 ws.close();
}finally{kill();}
process.exit(code);
