/* Real Chromium DOM / pointer smoke on a local isolated profile. No external playback. */
const assert=require('node:assert/strict'), fs=require('node:fs'), path=require('node:path'), {spawn}=require('node:child_process'), net=require('node:net');
const delay=ms=>new Promise(r=>setTimeout(r,ms));
async function until(fn,label,timeout=9000){const end=Date.now()+timeout;let last;while(Date.now()<end){try{last=await fn();if(last)return last;}catch(e){last=e.message;}await delay(100);}throw Error(label+': '+last);}
async function freePort(){const server=net.createServer();return new Promise((resolve,reject)=>server.once('error',reject).listen(0,'127.0.0.1',()=>{const p=server.address().port;server.close(()=>resolve(p));}));}
async function run(){
 const port=await freePort(),base='http://127.0.0.1:'+port,dir=path.resolve(__dirname,'../build');
 fs.mkdirSync(dir,{recursive:true});const profile=fs.mkdtempSync(path.join(dir,'browser-qa-'));
 const web=spawn(process.env.PYTHON||'python',[path.resolve(__dirname,'../preview.py'),'--port',String(port),'--preview'],{stdio:'ignore'});
 let chrome,ws;
 try{
  await until(async()=>{const r=await fetch(base+'/api/state');return r.ok},'preview host');
  const exe=process.env.CHROMIUM;if(!exe)throw Error('CHROMIUM executable required');
  chrome=spawn(exe,['--headless=new','--disable-background-networking','--disable-sync','--no-first-run','--no-default-browser-check','--disable-component-update','--disable-features=MediaRouter','--host-resolver-rules=MAP * ~NOTFOUND, EXCLUDE localhost, EXCLUDE 127.0.0.1','--remote-debugging-address=127.0.0.1','--remote-debugging-port=0','--user-data-dir='+profile,'about:blank'],{stdio:'ignore'});
  const debug=await until(()=>{const f=path.join(profile,'DevToolsActivePort');return fs.existsSync(f)?Number(fs.readFileSync(f,'utf8').split(/\r?\n/)[0]):0},'DevTools');
  const targets=await until(async()=>{const r=await fetch('http://127.0.0.1:'+debug+'/json/list');return (await r.json()).find(t=>t.type==='page')},'page');
  ws=new WebSocket(targets.webSocketDebuggerUrl);await new Promise((res,rej)=>{ws.onopen=res;ws.onerror=rej;});
  let seq=0;const pending=new Map();
  ws.onmessage=e=>{const msg=JSON.parse(e.data);if(msg.method==="Runtime.exceptionThrown")console.error(msg.params.exceptionDetails.exception?.description||msg.params.exceptionDetails.text);const next=pending.get(msg.id);if(next){pending.delete(msg.id);msg.error?next.reject(Error(JSON.stringify(msg.error))):next.resolve(msg.result);}};
  function cmd(method,params={}){return new Promise((resolve,reject)=>{const id=++seq;pending.set(id,{resolve,reject});ws.send(JSON.stringify({id,method,params}));});}
  async function ev(expression){const r=await cmd('Runtime.evaluate',{expression,returnByValue:true,awaitPromise:true});if(r.exceptionDetails)throw Error(r.exceptionDetails.text+' '+(r.exceptionDetails.exception?.description||''));return r.result.value;}
  const state=()=>fetch(base+'/api/state').then(r=>r.json());
  const click=selector=>ev('document.querySelector('+JSON.stringify(selector)+').click()');
  const val=(selector,value)=>ev('document.querySelector('+JSON.stringify(selector)+').value='+JSON.stringify(value));
  await cmd('Network.enable');await cmd('Network.setBlockedURLs',{urls:['https://*']});
  await cmd('Page.enable');await cmd('Runtime.enable');await cmd('Emulation.setDeviceMetricsOverride',{width:820,height:1460,deviceScaleFactor:1,mobile:false});
  await cmd('Page.navigate',{url:base+'/?panel=preview'});
  await until(()=>ev("!!document.querySelector('[data-tab=music]')"),'music tab').catch(async e=>{console.error(await ev('location.href+"\\n"+document.body.innerText'));throw e;});
  await click('[data-tab=music]');await until(async()=>(await state()).tab==='music','music selected');
  await val('#video-url','qaAlbum0001');await val('.track-title-input','QA song one');
  await ev("[...document.querySelectorAll('button')].find(b=>b.textContent==='재생').click()");
  await until(()=>ev("!!document.querySelector('.upper iframe')"),'official upper iframe');
  await click('.add-track');await until(()=>ev("!!document.querySelector('.composer input')"),'album composer');
  await val('.composer input','QA 앨범');await click('[aria-label="앨범 추가"]');
  await until(async()=>(await state()).albums['QA 앨범']?.length===1,'album adds song');
  await val('#video-url','qaAlbum0002');await val('.track-title-input','QA song two');
  await ev("[...document.querySelectorAll('button')].find(b=>b.textContent==='재생').click()");
  await until(async()=>(await state()).selected==='qaAlbum0002','second song');
  await click('.add-track');await until(()=>ev("!!document.querySelector('.composer select')"),'second composer');
  await val('.composer select','QA 앨범');await ev("document.querySelector('.composer select').dispatchEvent(new Event('change'))");await click('[aria-label="앨범 추가"]');
  await until(async()=>(await state()).albums['QA 앨범']?.length===2,'existing album');
  await click('[data-tab=albums]');await until(()=>ev("!!document.querySelector('[aria-label=\"QA 앨범\"]')"),'album tabs');
  await click('[aria-label="QA 앨범"]');await ev("[...document.querySelectorAll('button')].find(b=>b.textContent==='전체 듣기').click()");
  await until(async()=>(await state()).queue_album==='QA 앨범'&&(await state()).selected==='qaAlbum0001','play album');
  async function swipe(dx,dy){
   const r=await ev("(()=>{const r=document.querySelector('.now-touch').getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()");
   await cmd('Input.dispatchMouseEvent',{type:'mousePressed',x:r.x,y:r.y,button:'left',clickCount:1});
   for(let i=1;i<=5;i++)await cmd('Input.dispatchMouseEvent',{type:'mouseMoved',x:r.x+dx*i/5,y:r.y+dy*i/5,button:'left',buttons:1});
   await cmd('Input.dispatchMouseEvent',{type:'mouseReleased',x:r.x+dx,y:r.y+dy,button:'left',clickCount:1});
  }
  await swipe(100,0);await until(async()=>(await state()).selected==='qaAlbum0002','right next');
  await swipe(-100,0);await until(async()=>(await state()).selected==='qaAlbum0001','left previous');
  await click('.repeat');await until(async()=>(await state()).repeat==='all','repeat all');
  await click('.repeat');await until(async()=>(await state()).repeat==='one','repeat one');
  await swipe(0,-90);await until(()=>ev("document.querySelector('.lower').classList.contains('focus-mode')"),'up focus');await delay(200);
  await swipe(0,90);await until(()=>ev("!document.querySelector('.lower').classList.contains('focus-mode')"),'down return');
  await ev("[...document.querySelectorAll('button')].find(b=>b.textContent==='게임 중 · 단일 화면').click()");
  await until(()=>ev("!!document.querySelector('.launch button')"),'game launch');await click('.launch button');
  await until(()=>ev("!!document.querySelector('#video-url')"),'lower input');await val('#video-url','qaAlbum0001');
  await ev("[...document.querySelectorAll('button')].find(b=>b.textContent==='재생').click()");
  await until(()=>ev("!!document.querySelector('.lower iframe')"),'lower official iframe');
  await cmd('Emulation.setDeviceMetricsOverride',{width:640,height:480,deviceScaleFactor:1,mobile:false});
  await cmd('Page.navigate',{url:base+'/?panel=lower'});
  await until(()=>ev("!!document.querySelector('.lower iframe')"),'lower separate page');
  const frame=await ev("(()=>{const e=document.querySelector('.lower iframe'),r=e.getBoundingClientRect();return {w:r.width,h:r.height,uncovered:document.elementFromPoint(r.x+r.width/2,r.y+r.height/2)===e}})()");
  assert.ok(frame.w>=200&&frame.h>=200&&frame.uncovered,JSON.stringify(frame));
  const layout=await ev("[...document.querySelector('.lower').children].map(x=>({cls:x.className,top:x.getBoundingClientRect().top,h:x.getBoundingClientRect().height,b:x.getBoundingClientRect().bottom}))"); console.log('layout',JSON.stringify(layout));assert.ok(layout.find(x=>x.cls==='audio').b<=480,'audio controls visible without scrolling at 640x480');
  await click('[data-audio=game]');await until(async()=>(await state()).gains.video===0,'game-only sound');
  await click('[data-audio=both]');await until(async()=>(await state()).gains.video===100,'both sound');
  if(process.env.TUBE_TEST_SCREENSHOT){const {data}=await cmd('Page.captureScreenshot',{format:'png'});fs.writeFileSync(process.env.TUBE_TEST_SCREENSHOT,Buffer.from(data,'base64'));}
  assert.equal((await state()).video_panel,'lower');
  console.log('TUBE_RGDS_BROWSER_MUSIC_OK albums, tabs, real pointer track/focus swipes, repeat and lower 640x480 visible player, local audio policy; no external playback');
 }finally{if(ws)ws.close();if(chrome)chrome.kill();web.kill();}
}
run().catch(e=>{console.error(e.stack);process.exitCode=1;});
