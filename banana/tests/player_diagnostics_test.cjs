// Offline event contract test. No YouTube request or media playback.
const assert=require('node:assert/strict'),fs=require('node:fs'),vm=require('node:vm');
const status={textContent:''},logs=[],timers=new Map();let token=0, events, gain;
const context={URLSearchParams,location:{search:'?panel=top'},document:{
 getElementById:()=>({}),querySelector:s=>s==='[data-player-status]'?status:null
},window:{YT:{Player:class {constructor(frame,options){events=options.events;}setVolume(v){gain=v;}destroy(){}}}},
 console:{info:(...v)=>logs.push(v)},fetch:async()=>{throw Error('network disabled')},
 setInterval:()=>{},setTimeout:(fn)=>{timers.set(++token,fn);return token;},clearTimeout:id=>timers.delete(id)};
context.YT=context.window.YT;
vm.createContext(context);vm.runInContext(fs.readFileSync(require('node:path').join(__dirname,'../web/app.js'),'utf8'),context);
const invoke=code=>vm.runInContext(code,context);
invoke('state={gains:{video:75}}; attachOfficialPlayer({isConnected:true})');
assert.match(status.textContent,/연결 중/);assert.equal(timers.size,1);
events.onReady();assert.equal(gain,75);assert.match(status.textContent,/준비 완료/);assert.equal(timers.size,0);
events.onStateChange({data:1});assert.equal(status.textContent,'재생 중');
events.onError({data:153});assert.match(status.textContent,/식별.*153/);
events.onError({data:5});assert.match(status.textContent,/코덱.*5/);
const old=events;invoke('disposePlayer(); attachOfficialPlayer({isConnected:true})');old.onStateChange({data:1});assert.match(status.textContent,/연결 중/);
[...timers.values()][0]();assert.match(status.textContent,/연결 지연/);
events.onAutoplayBlocked();assert.match(status.textContent,/직접/);
assert.ok(logs.every(v=>v.length===3 && v[0]==='TUBE_PLAYER'));console.log('TUBE_OFFICIAL_PLAYER_EVENTS_OK (mock only)');
