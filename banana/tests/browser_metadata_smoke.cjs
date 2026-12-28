/* Real Chromium DOM / pointer smoke on a local isolated profile. No external playback. */
const assert=require('node:assert/strict'), fs=require('node:fs'), path=require('node:path'), {spawn}=require('node:child_process'), net=require('node:net');
const delay=ms=>new Promise(r=>setTimeout(r,ms));
async function until(fn,label,timeout=9000){const end=Date.now()+timeout;let last;while(Date.now()<end){try{last=await fn();if(last)return last;}catch(e){last=e.message;}await delay(100);}throw Error(label+': '+last);}
async function freePort(){const server=net.createServer();return new Promise((resolve,reject)=>server.once('error',reject).listen(0,'127.0.0.1',()=>{const p=server.address().port;server.close(()=>resolve(p));}));}
async function run(){
 const port=await freePort(),base='http://127.0.0.1:'+port,dir=path.resolve(__dirname,'../build');
 fs.mkdirSync(dir,{recursive:true});const profile=fs.mkdtempSync(path.join(dir,'browser-qa-'));
 const web=spawn(process.env.PYTHON||'python',[path.resolve(__dirname,'browser_metadata_fixture.py'),String(port)],{stdio:'ignore'});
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
  await cmd('Page.enable');await cmd('Runtime.enable');await cmd('Emulation.setDeviceMetricsOverride',{width:640,height:480,deviceScaleFactor:1,mobile:false});
  // Offline player API double: tests transport/DOM contracts without loading
  // any media or authenticating to a third-party provider.
  await cmd('Page.addScriptToEvaluateOnNewDocument',{source:`window.qaPlayerEvents=[];window.YT={Player:class{
    constructor(_,cfg){this.cfg=cfg;this.position=17;setTimeout(()=>cfg.events.onReady(),10);}
    playVideo(){window.qaPlayerEvents.push('play');setTimeout(()=>this.cfg.events.onStateChange({data:1}),10);}
    pauseVideo(){window.qaPlayerEvents.push('pause');setTimeout(()=>this.cfg.events.onStateChange({data:2}),10);}
    setVolume(v){this.volume=v;}seekTo(p){this.position=p;}getCurrentTime(){return this.position;}
    getDuration(){return 90;}destroy(){window.qaPlayerEvents.push('destroy');}
  }};`});
  await cmd('Page.navigate',{url:base+'/?panel=lower'});
  await until(()=>ev("!!document.querySelector('.launch button')"),'lower launch');
  await click('.launch button');
  await until(()=>ev("document.querySelectorAll('.track-row').length===20"),'public rows');
  const rect=await ev("(()=>{const box=document.querySelector('.info').getBoundingClientRect(),search=document.querySelector('.search-metadata').getBoundingClientRect(),rows=[...document.querySelectorAll('.track-row')].map(e=>e.getBoundingClientRect());return {full:rows.filter(r=>r.top>=search.bottom&&r.bottom<=box.bottom).length,visible:rows.filter(r=>r.top<box.bottom&&r.bottom>search.bottom).length,thumb:document.querySelector('.track-thumb').getBoundingClientRect().width,box:box.height,audio:document.querySelector('.audio').getBoundingClientRect().bottom}})()");
  console.log('browse geometry',JSON.stringify(rect));assert.ok(rect.full>=4&&rect.thumb<=110&&rect.audio<=480,JSON.stringify(rect));
  assert.ok(await ev("!document.querySelector('.controls')&&!document.querySelector('#video-url')&&document.querySelector('.category-menu').hidden"),'two permanent rows removed');
  await click('.category-toggle');assert.equal(await ev("document.querySelectorAll('.category-menu [data-tab]').length"),6);
  assert.ok(await ev("!document.querySelector('.category-menu').hidden"),'six choices expanded');
  await click('[data-tab=saved]');await until(async()=>(await state()).tab==='saved','saved selection');
  assert.ok(await ev("document.querySelector('.category-menu').hidden"),'automatically closed');
  await click('.category-toggle');await click('[data-tab=home]');await until(()=>ev("document.querySelectorAll('.track-row').length===20"),'home restored');
  await click('#search-query');await until(()=>ev("!document.querySelector('.keyboard').hidden"),'keyboard open');
  await ev("[...document.querySelectorAll('.keyboard button')].find(x=>x.textContent===String.fromCharCode(0x3131)).click()");
  await ev("[...document.querySelectorAll('.keyboard button')].find(x=>x.textContent===String.fromCharCode(0x314f)).click()");
  assert.equal(await ev("document.querySelector('#search-query').value"),String.fromCharCode(0xac00));
  await val('#search-query','test query');
  await delay(1100);await ev("[...document.querySelectorAll('.keyboard button')].find(x=>x.textContent===String.fromCharCode(0xd655,0xc778)).click()");
  await until(async()=>(await state()).search_query==='test query','search query');
  await until(()=>ev("document.querySelector('.track-copy strong').textContent.startsWith('test query')"),'search result rendering');
  await click('.track-pick');await until(()=>ev("!!document.querySelector('.lower iframe')"),'official embedded player');
  assert.ok(await ev("document.querySelector('.category-menu').hidden&&!document.querySelector('.header-stop').disabled"),'compact controls during video');
  await click('[data-audio=video]');await until(async()=>(await state()).gains.game===0,'video-only mode');
  await click('[data-audio=both]');await until(async()=>(await state()).gains.game===100,'mixed mode');
  await until(async()=>(await state()).playing&&(await state()).position===17,'initial playing position');
  const before=await state();await ev("window.qaFrame=document.querySelector('.lower iframe')");
  await ev("send('qa_menu_suspend')");await until(async()=>(await state()).menu_suspended,'native menu paused');
  await until(()=>ev("window.qaPlayerEvents.includes('pause')"),'official transport pause called');
  const suspended=await state();assert.equal(suspended.sequence,before.sequence);assert.equal(suspended.selected,before.selected);assert.equal(suspended.position,before.position);
  await ev("send('qa_menu_resume')");await until(async()=>!(await state()).menu_suspended&&(await state()).playing,'native menu resume');
  assert.ok(await ev("window.qaFrame===document.querySelector('.lower iframe')&&window.qaPlayerEvents.filter(x=>x==='play').length===2&&!window.qaPlayerEvents.includes('destroy')"),'same iframe resumed without reset');
  console.log('TUBE_RGDS_METADATA_UI_OK offline public-list fixture, Korean keyboard, collapsed menu, search, lower layout, mix and native pause/resume states');
 }finally{if(ws)ws.close();if(chrome)chrome.kill();web.kill();}
}
run().catch(e=>{console.error(e.stack);process.exitCode=1;});
