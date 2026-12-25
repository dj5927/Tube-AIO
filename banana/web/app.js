'use strict';
const panel = new URLSearchParams(location.search).get('panel') || 'preview';
const root = document.getElementById('app');
let state, lastLayout='', userError='', playerKey='', apiPlayer=null, apiReady=false, apiLoading=false, frameGeneration=0, lastVideoGain=-1, playerTimeout=null, playerStatus='';
const playerErrors={2:'영상 주소 또는 재생 매개변수가 올바르지 않습니다.',5:'HTML5 영상 재생 오류입니다. 코덱과 네트워크를 확인하세요.',100:'삭제되었거나 비공개인 영상입니다.',101:'영상 소유자가 외부 재생을 허용하지 않습니다.',150:'영상 소유자가 외부 재생을 허용하지 않습니다.',153:'공식 플레이어가 앱 식별 정보를 확인하지 못했습니다.'};
const playerStates={[-1]:'대기 중',0:'재생 완료',1:'재생 중',2:'일시 정지',3:'버퍼링 중',5:'재생 준비'};
function clearPlayerTimer(){if(playerTimeout!==null){clearTimeout(playerTimeout);playerTimeout=null;}}
function reportPlayer(generation,kind,data=null){
    if(generation!==frameGeneration)return;
    let message;
    if(kind==='error'){clearPlayerTimer();message=(playerErrors[data]||'공식 플레이어 오류')+' ('+data+')';}
    else if(kind==='state'){message=playerStates[data]||'플레이어 상태: '+data;}
    else if(kind==='ready'){clearPlayerTimer();message='공식 플레이어 준비 완료';}
    else if(kind==='loading')message='공식 플레이어 연결 중';
    else if(kind==='blocked')message='플레이 버튼을 직접 눌러 주세요.';
    else if(kind==='timeout'){message='공식 플레이어 연결 지연. 네트워크를 확인하세요.';}
    else if(kind==='api-error'){clearPlayerTimer();message='공식 플레이어 API를 불러오지 못했습니다.';}
    else return;
    playerStatus=message;
    const target=document.querySelector('[data-player-status]');if(target)target.textContent=message;
    // Numeric event codes only: do not log the video ID, media URL or account.
    console.info('TUBE_PLAYER',kind,data===null?'':data);
}
function disposePlayer(){frameGeneration++;clearPlayerTimer();playerStatus='';apiReady=false;lastVideoGain=-1;if(apiPlayer){try{apiPlayer.destroy();}catch{}apiPlayer=null;}}
function volumeSync(){if(apiReady&&apiPlayer&&state&&lastVideoGain!==state.gains.video){try{apiPlayer.setVolume(state.gains.video);lastVideoGain=state.gains.video}catch{}}}
function attachOfficialPlayer(frame){
    const generation=frameGeneration;reportPlayer(generation,'loading');
    clearPlayerTimer();playerTimeout=setTimeout(()=>reportPlayer(generation,'timeout'),15000);
    function init(){
        if(generation!==frameGeneration||!frame.isConnected||!window.YT?.Player)return;
        try{apiPlayer=new YT.Player(frame,{events:{
            onReady:()=>{if(generation!==frameGeneration)return;apiReady=true;reportPlayer(generation,'ready');volumeSync();},
            onStateChange:e=>reportPlayer(generation,'state',Number(e.data)),
            onError:e=>reportPlayer(generation,'error',Number(e.data)),
            onAutoplayBlocked:()=>reportPlayer(generation,'blocked')
        }});}catch{reportPlayer(generation,'api-error');}
    }
    if(window.YT?.Player)init();else{
        window.onYouTubeIframeAPIReady=()=>{apiLoading=false;init();};
        if(!apiLoading){apiLoading=true;const script=el('script',{src:'https://www.youtube.com/iframe_api'});script.onerror=()=>{apiLoading=false;reportPlayer(frameGeneration,'api-error');script.remove();};document.head.append(script);}
    }
}
const $=(sel,node=document)=>node.querySelector(sel);
const labels={home:'홈',shorts:'쇼츠',saved:'보관함',history:'기록'};
const audioLabels={game:'게임만',video:'유튜브만',both:'둘 다'};
function el(t,attr={},text=''){const e=document.createElement(t);for(const [k,v] of Object.entries(attr)) {if(k==='class')e.className=v;else e.setAttribute(k,v);}if(text)e.textContent=text;return e;}
function button(text,action,value,cls=''){const b=el('button',{class:cls,type:'button'},text);b.addEventListener('click',()=>send(action,value));return b;}
async function send(action,value){try{const r=await fetch('/api/action',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({action,value})});const s=await r.json();if(!r.ok)throw Error(s.error||'요청 실패');userError='';if(!state||s.revision>=state.revision)state=s;render();return true;}catch(e){userError=e.message;const err=$('.err');if(err)err.textContent=userError;return false;}}
async function refresh(){try{const r=await fetch('/api/state',{cache:'no-store'});if(r.ok){const s=await r.json();if(!state||s.revision>=state.revision){state=s;render();}}}catch{}}
function game(){return el('div',{class:'game'},'상단 · 게임 화면 (미리보기)');}
function player(){return el('div',{class:'player','data-player':'yes'});}
function header(){const h=el('div',{class:'header'});const brand=el('div',{class:'brand'},'Tube ');brand.append(el('b',{},'AIO'));h.append(brand,el('span',{class:'tag'},state.mode==='in-game'?'게임 중 · 하단 전용':'독립 앱 · 듀얼 화면'));if(state.mode==='in-game')h.append(button('닫기','close'));return h;}
function controls(){const c=el('div',{class:'controls'});const input=el('input',{placeholder:'YouTube 링크 또는 영상 ID',type:'text',id:'video-url',autocomplete:'off'});const keyboard=el('div',{class:'keyboard',hidden:''});let shift=false;function drawKeys(){keyboard.replaceChildren();for(const row of ['1234567890','qwertyuiop','asdfghjkl','zxcvbnm','-_.:/?=&']){const line=el('div',{class:'keyrow'});for(const ch of row){const key=shift?ch.toUpperCase():ch;const b=el('button',{type:'button'},key);b.onclick=()=>{input.value+=key;input.focus();};line.append(b);}keyboard.append(line);}const line=el('div',{class:'keyrow'});for(const [label,fn] of [['Shift',()=>{shift=!shift;drawKeys();}],['지움',()=>{input.value=input.value.slice(0,-1);}],['닫기',()=>{keyboard.hidden=true;}]]){const b=el('button',{type:'button'},label);b.onclick=fn;line.append(b);}keyboard.append(line);}drawKeys();const kb=el('button',{type:'button'},'키보드');kb.onclick=async()=>{if(keyboard.hidden&&state.mode==='in-game'&&state.selected&&!(await send('stop')))return;keyboard.hidden=!keyboard.hidden;};const submit=el('button',{type:'button'},'재생');submit.onclick=()=>{keyboard.hidden=true;send('load',input.value);};input.addEventListener('keydown',e=>{if(e.key==='Enter')submit.click();});c.append(input,kb,submit,button('정지','stop'),keyboard);return c;}
function audio(){const a=el('div',{class:'audio'});const buttons=el('div',{class:'buttons'});for(const [key,label] of Object.entries(audioLabels)){const b=button(label,'audio',key,state.audio===key?'active':'');b.dataset.audio=key;b.disabled=state.mode==='standalone'&&key!=='video';buttons.append(b);}a.append(buttons);const gains=el('div',{class:'volumes'});for(const [name,title] of [['game_volume','게임'],['video_volume','유튜브']]){const wrapper=el('label',{},title+' 볼륨');const input=el('input',{type:'range',min:'0',max:'100',value:String(state[name]),'aria-label':title+' 볼륨'});input.dataset.volume=name;input.disabled=state.mode==='standalone'&&name==='game_volume';input.addEventListener('change',()=>send(name,Number(input.value)));wrapper.append(input);gains.append(wrapper);}a.append(gains);return a;}
function nav(){const n=el('nav',{class:'nav'});for(const [key,label] of Object.entries(labels)){const b=button(label,'tab',key,state.tab===key?'active':'');b.dataset.tab=key;n.append(b);}return n;}
function lower(){const screen=el('section',{class:'screen lower'});if(state.mode==='in-game'&&!state.opened){const launch=el('div',{class:'launch'});launch.append(el('div',{class:'brand'},'게임 패널'),el('div',{class:'subtle'},state.available?'하단 화면으로 영상 보기':'듀얼 화면 게임이 하단을 사용 중입니다.'));const b=button('▶ 유튜브 열기','open');b.disabled=!state.available;launch.append(b);screen.append(launch);return screen;}
if(state.mode==='in-game'){screen.classList.add('ingame-controls');screen.append(header(),controls(),player(),audio(),el('div',{class:'err'}));return screen;}
screen.append(header(),controls(),nav());const info=el('div',{class:'info'});info.append(el('h3',{id:'tab-title'},labels[state.tab]),el('div',{class:'empty'},'영상 링크를 입력하면 상단에 공식 플레이어가 열립니다.'),el('p',{class:'subtle'},'이 개발판은 화면 전환·입력·음량 정책 검증용입니다. 추천 및 계정 연동은 아직 연결되지 않았습니다.'));screen.append(info,audio(),el('div',{class:'err'}));return screen;}
function top(){const s=el('section',{class:'screen upper'});if(state.mode==='in-game')s.append(game());else s.append(player());return s;}
function render(){if(!state)return;const layout=[panel,state.mode,state.game_panels,state.opened].join('/');if(lastLayout!==layout){lastLayout=layout;playerKey='';disposePlayer();root.replaceChildren();root.className=panel==='preview'?'preview':'single';if(panel==='preview'){if(state.preview){const bar=el('div',{class:'preview-tools'});for(const [label,mode,game_panels] of [['독립 앱','standalone','none'],['게임 중 · 단일 화면','in-game','single'],['듀얼 화면 게임','in-game','dual']])bar.append(button(label,'preview_mode',{mode,game_panels}));root.append(bar);}root.append(top(),lower());}else if(panel==='top'){if(state.mode==='standalone')root.append(top());}else if(panel==='lower')root.append(lower());}
for(const b of root.querySelectorAll('[data-audio]'))b.classList.toggle('active',b.dataset.audio===state.audio);for(const b of root.querySelectorAll('[data-tab]'))b.classList.toggle('active',b.dataset.tab===state.tab);for(const i of root.querySelectorAll('[data-volume]'))if(document.activeElement!==i)i.value=state[i.dataset.volume];const title=$('#tab-title');if(title)title.textContent=labels[state.tab];const error=$('.err');if(error)error.textContent=userError;
const vp=$('[data-player]');const key=state.video_panel&&state.selected?`${state.video_panel}/${state.sequence}/${state.selected}`:'empty';if(vp&&playerKey!==key){playerKey=key;disposePlayer();vp.replaceChildren();if(key==='empty'){const empty=el('div',{class:'player-empty'});empty.append(el('div',{class:'brand'},'Tube AIO'),el('p',{},'재생할 영상을 선택하세요.'));vp.append(empty);}else{const frame=el('iframe',{title:'YouTube 공식 플레이어',allow:'accelerometer; encrypted-media; picture-in-picture; fullscreen',allowfullscreen:'',referrerpolicy:'strict-origin-when-cross-origin',src:`https://www.youtube.com/embed/${encodeURIComponent(state.selected)}?enablejsapi=1&origin=${encodeURIComponent(location.origin)}`});const wrap=el('div',{class:'player-frame'});wrap.append(frame);vp.append(wrap,el('div',{'data-player-status':'yes',class:'player-status',role:'status'}));attachOfficialPlayer(frame);}}
// Only the video volume is sent to the visible iframe. The game gain is an
// intent for the future native mixer, never a system-volume write here.
volumeSync();}
refresh();setInterval(refresh,350);
