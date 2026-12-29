'use strict';
const panel = new URLSearchParams(location.search).get('panel') || 'preview';
const root = document.getElementById('app');
let state, lastLayout='', userError='', playerKey='', apiPlayer=null, apiReady=false, apiLoading=false, frameGeneration=0, lastVideoGain=-1, playerTimeout=null, playerStatus='';
let officialSequence=-1,lastTransport=-1,lastPosition=-1,viewKey='',albumTab='',albumTarget='',showQueue=false,showLyrics=false,expandedEditor=false,showComments=false;
let browseOpen=false,feedRequested='',feedPending='',menuOpen=false,manualOpen=false,keyboardTarget=null,keyboardSubmit=null,keyboardLang='ko',keyboardShift=false,keyboardBase='',keyboardRaw='';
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
function disposePlayer(){frameGeneration++;officialSequence=-1;lastPosition=-1;clearPlayerTimer();playerStatus='';apiReady=false;lastVideoGain=-1;if(apiPlayer){try{apiPlayer.destroy();}catch{}apiPlayer=null;}}
function volumeSync(){const gain=state?.mode==='in-game'?100:state?.gains.video;if(apiReady&&apiPlayer&&state&&lastVideoGain!==gain){try{apiPlayer.setVolume(gain);lastVideoGain=gain}catch{}}}
// The local UI stays mounted. WPE hands MP4/M4A directly to GStreamer.
function attachDirectPlayer(vp,resume=0,refreshedAt=null){
    const generation=frameGeneration;
    officialSequence=state.sequence;
    lastTransport=state.transport?.serial??-1;
    const controller=new AbortController();
    const video=el('video',{playsinline:'',preload:'metadata'});
    const status=el('div',{'data-player-status':'yes',class:'player-status',role:'status'});
    const wrap=el('div',{class:'player-frame direct'});
    wrap.append(video);vp.append(wrap,status);
    const live=()=>generation===frameGeneration&&state.sequence===officialSequence;
    let audio=null,wanted=!!state.resume_intent,failed=false,last=-1,started=false;
    let native=false, audioTimer=null, serial=0, audible=false, audioError=false;
    let refreshing=false,refreshTimer;
    function refresh(){
        if(!live()||failed)return false;
        if(refreshing)return true;
        if(refreshedAt!==null&&performance.now()-refreshedAt<60000)return false;
        refreshing=true;
        const position=video.currentTime||resume;
        pause();
        status.hidden=false;status.textContent='영상 주소 갱신 중…';
        refreshTimer=setTimeout(()=>{
            if(!live())return;
            disposePlayer();vp.replaceChildren();
            attachDirectPlayer(vp,position,performance.now());
        },900);
        return true;
    }
    function heartbeat(playing=audible){
        if(!native||!live()||audioError)return;
        audible=playing;
        const value={sequence:officialSequence,serial:++serial,ms:Math.round(video.currentTime*1000),
            playing:playing&&wanted&&!video.paused&&!video.seeking&&!state.menu_suspended};
        fetch('/api/action',{method:'POST',headers:{'Content-Type':'application/json'},
            body:JSON.stringify({action:'sound',value}),signal:controller.signal})
            .then(r=>r.json()).then(r=>{
                if(!live()||!r.audio_error)return;
                if([-11,-13,10].includes(r.audio_error)&&refresh())return;
                audioError=true;status.hidden=false;status.textContent='오디오 연결 실패 ('+r.audio_error+')';
            }).catch(()=>{});
    }
    const tracks=()=>audio?[video,audio]:[video];
    function event(code){
        if(!live()||failed||refreshing||last===code)return;
        last=code;status.hidden=code===1;
        reportPlayer(generation,'state',code);
        notifyOfficial(generation,'state',code);
    }
    function pause(){heartbeat(false);for(const m of tracks())m.pause();}
    function fail(){
        if(!live()||failed)return;
        failed=true;wanted=false;pause();status.hidden=false;
        reportPlayer(generation,'error',5);notifyOfficial(generation,'error',5);
    }
    function play(){
        if(!live()||failed||refreshing||state.menu_suspended||!wanted||!started)return;
        Promise.all(tracks().map(m=>m.play())).catch(e=>{
            if(!live()||!wanted||e.name==='AbortError')return;
            if(e.name==='NotAllowedError'){
                wanted=false;pause();event(2);reportPlayer(generation,'blocked');
            }
            else fail();
        });
    }
    function sync(){
        if(!live()||failed||!wanted||state.menu_suspended||video.seeking||video.paused)return;
        if(audio){
            if(audio.readyState<2||audio.paused||audio.seeking)return;
            // Audio is the clock. Never seek audio on periodic time updates.
            if(Math.abs(video.currentTime-audio.currentTime)>.35){
                video.currentTime=audio.currentTime;return;
            }
        }
        if(video.readyState>=2)event(1);
    }
    apiPlayer={
        playVideo(){wanted=true;play();},
        pauseVideo(){wanted=false;pause();event(2);},
        seekTo(t){for(const m of tracks())m.currentTime=t;},
        getCurrentTime:()=>video.currentTime,getDuration:()=>video.duration,
        setVolume(g){if(native)return;const out=audio||video;out.muted=false;out.volume=Math.max(0,Math.min(1,g/100));},
        destroy(){clearTimeout(refreshTimer);clearInterval(audioTimer);controller.abort();pause();for(const m of tracks()){m.removeAttribute('src');m.load();}}
    };
    if(state.mode==='in-game'){
        const toggle=()=>send('focus',!state.focus);
        wrap.append(icon('⛶','전체 화면 전환',toggle,'panel-toggle'));
        video.addEventListener('click',()=>state.focus?toggle():send('transport',{op:state.playing?'pause':'play'}));
    }
    status.textContent='영상 연결 중…';
    fetch('/api/playback?sequence='+officialSequence,{headers:{'X-Tube-Playback':'1'},signal:controller.signal})
    .then(r=>r.ok?r.json():Promise.reject()).then(source=>{
        if(!live())return;
        native=!!source.native;
        if(native){
            video.defaultMuted=true;video.muted=true;video.autoplay=!!state.resume_intent&&!state.menu_suspended;
            video.addEventListener('playing',()=>heartbeat(true));
            for(const evt of ['pause','waiting','seeking','ended'])video.addEventListener(evt,()=>heartbeat(false));
            video.addEventListener('seeked',()=>heartbeat(!video.paused));
            audioTimer=setInterval(()=>{if(audible)heartbeat();},300);
        }
        if(source.audio){audio=el('audio',{preload:'metadata'});video.muted=true;}
        for(const m of tracks()){
            m.addEventListener('error',()=>{
                if([2,4].includes(m.error?.code)&&refresh())return;
                fail();
            });
            m.addEventListener('playing',sync);
            m.addEventListener('waiting',()=>{if(wanted)event(3);});
        }
        video.addEventListener('timeupdate',sync);
        video.addEventListener('ended',()=>{if(live()){wanted=false;pause();event(0);}});
        video.src=source.video;
        if(resume>0)video.addEventListener('loadedmetadata',()=>{
            if(live()&&Number.isFinite(video.duration)&&resume<video.duration)
                for(const m of tracks())m.currentTime=resume;
        },{once:true});
        if(audio)audio.src=source.audio;
        started=true;apiReady=true;volumeSync();
        wanted=!!state.resume_intent&&!state.menu_suspended;
        transportSync();
        if(wanted&&video.paused)play();else if(!wanted)event(5);
    }).catch(()=>{if(live()){fail();status.textContent='영상 주소를 가져오지 못했습니다. 네트워크를 확인해 주세요.';}});
}

function attachOfficialPlayer(frame){
    const generation=frameGeneration;officialSequence=state?.sequence??-1;lastTransport=state?.transport?.serial??-1;reportPlayer(generation,'loading');
    clearPlayerTimer();playerTimeout=setTimeout(()=>reportPlayer(generation,'timeout'),15000);
    function init(){
        if(generation!==frameGeneration||!frame.isConnected||!window.YT?.Player)return;
        try{apiPlayer=new YT.Player(frame,{events:{
            onReady:()=>{if(generation!==frameGeneration)return;apiReady=true;reportPlayer(generation,'ready');volumeSync();if(state?.menu_suspended){try{apiPlayer.pauseVideo();}catch{}}else if(state?.resume_intent&&state.sequence===officialSequence){try{apiPlayer.playVideo();}catch{}}transportSync();},
            onStateChange:e=>{if(generation!==frameGeneration)return;const v=Number(e.data);if(state?.menu_suspended&&v===1){try{apiPlayer.pauseVideo();}catch{}return;}reportPlayer(generation,'state',v);notifyOfficial(generation,'state',v);},
            onError:e=>{reportPlayer(generation,'error',Number(e.data));notifyOfficial(generation,'error',Number(e.data));},
            onAutoplayBlocked:()=>reportPlayer(generation,'blocked')
        }});}catch{reportPlayer(generation,'api-error');}
    }
    if(window.YT?.Player)init();else{
        window.onYouTubeIframeAPIReady=()=>{apiLoading=false;init();};
        if(!apiLoading){apiLoading=true;const script=el('script',{src:'https://www.youtube.com/iframe_api'});script.onerror=()=>{apiLoading=false;reportPlayer(frameGeneration,'api-error');script.remove();};document.head.append(script);}
    }
}
const $=(sel,node=document)=>node.querySelector(sel);
const labels={home:'홈',shorts:'쇼츠',music:'뮤직',albums:'마이앨범',saved:'보관함',history:'기록'};
const audioLabels={game:'게임만',video:'유튜브만',both:'둘 다'};
function el(t,attr={},text=''){const e=document.createElement(t);for(const [k,v] of Object.entries(attr)) {if(k==='class')e.className=v;else e.setAttribute(k,v);}if(text)e.textContent=text;return e;}
function button(text,action,value,cls=''){const b=el('button',{class:cls,type:'button'},text);b.addEventListener('click',()=>send(action,value));return b;}
async function send(action,value){try{const r=await fetch('/api/action?lib='+String(state?.library_revision??-1),{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({action,value})});const s=await r.json();if(!r.ok)throw Error(s.error||'요청 실패');userError='';if(!state||s.revision>=state.revision)state={...state,...s};render();return true;}catch(e){userError=e.message;const err=$('.err');if(err)err.textContent=userError;return false;}}
async function refresh(){try{const r=await fetch('/api/state?since='+String(state?.revision??-1)+'&lib='+String(state?.library_revision??-1),{cache:'no-store'});if(r.status===204)return;if(r.ok){const s=await r.json();if(!state||s.revision>=state.revision){state={...state,...s};render();}}}catch{}}
function game(){return el('div',{class:'game'},'상단 · 게임 화면 (미리보기)');}
function player(){return el('div',{class:'player','data-player':'yes'});}
async function enterBrowse(){if(state.mode==='in-game'&&state.selected&&!(await send('stop')))return false;browseOpen=true;showQueue=false;viewKey='';return true;}
function header(){
    const h=el('div',{class:'header compact-header'}),menu=icon('☰ '+labels[state.tab],'메뉴',async()=>{if(!menuOpen&&!(await enterBrowse()))return;closeKeyboard();manualOpen=false;menuOpen=!menuOpen;viewKey='';render();},'category-toggle');
    menu.setAttribute('aria-expanded','false');
    const brand=el('div',{class:'brand'},'Tube ');brand.append(el('b',{},'AIO'));
    const actions=el('div',{class:'header-actions'});
    if(state.mode==='in-game')actions.append(icon('⌕','영상 찾기',async()=>{if(!(await enterBrowse()))return;menuOpen=false;manualOpen=false;if(!['home','music','shorts'].includes(state.tab))await send('tab','home');viewKey='';render();const input=$('#search-query');if(input)input.click();},'find-video'));
    actions.append(icon('▶','재생/일시정지',()=>send('transport',{op:state.playing?'pause':'play'}),'header-play'),icon('■','정지',()=>{closeKeyboard();menuOpen=false;manualOpen=false;send('stop');},'header-stop'));
    if(state.mode==='in-game')actions.append(icon('×','닫기',()=>send('close'),'header-close'));
    h.append(menu,brand,actions);return h;
}
function categoryMenu(){
    const n=el('nav',{class:'category-menu',hidden:'','aria-label':'영상 메뉴'});
    for(const [key,label] of Object.entries(labels)){
        const b=el('button',{type:'button','data-tab':key},label);
        b.onclick=async()=>{menuOpen=false;manualOpen=false;showQueue=false;albumTab='';closeKeyboard();viewKey='';await send('tab',key);render();};
        n.append(b);
    }
    n.append(icon('＋ 영상 링크 직접 열기','영상 링크 직접 열기',()=>{menuOpen=false;manualOpen=true;viewKey='';render();const input=$('#video-url');if(input)input.click();},'manual-link-option'));return n;
}
function notifyOfficial(generation,event,code){
    if(generation!==frameGeneration||officialSequence<0||!state?.selected||state.sequence!==officialSequence)return;
    send('player_event',{sequence:officialSequence,event,code});
}
function transportSync(){
    const t=state?.transport;
    if(!apiReady||!apiPlayer||!t||t.sequence!==officialSequence||lastTransport===t.serial)return;
    lastTransport=t.serial;
    try{if(t.op==='play'&&!state.menu_suspended)apiPlayer.playVideo();else if(t.op==='pause'||state.menu_suspended)apiPlayer.pauseVideo();else if(t.op==='seek')apiPlayer.seekTo(t.value,true);}catch{}
}
function collectPosition(){
    if(!apiReady||!apiPlayer||!state?.selected||state.sequence!==officialSequence)return;
    try{
        const p=Math.floor(apiPlayer.getCurrentTime()),d=Math.floor(apiPlayer.getDuration());
        if(Number.isFinite(p)&&Number.isFinite(d)&&p>=0&&d>=0&&p<=86400&&d<=86400&&p!==lastPosition){lastPosition=p;send('player_event',{sequence:officialSequence,event:'position',position:p,duration:d});}
    }catch{}
}
function closeKeyboard(){const k=$('.keyboard');if(k)k.hidden=true;keyboardTarget=null;keyboardSubmit=null;keyboardRaw='';}
function openKeyboard(input,lang,submit){const k=$('.keyboard');if(!k||!input.isConnected)return;keyboardTarget=input;keyboardLang=lang;keyboardShift=false;keyboardBase=input.value;keyboardRaw='';keyboardSubmit=submit;k.hidden=false;input.focus();drawKeyboard(k);}
function drawKeyboard(k){k.replaceChildren();const rows=keyboardLang==='ko'?['1234567890',keyboardShift?'ㅃㅉㄸㄲㅆㅛㅕㅑㅒㅖ':'ㅂㅈㄷㄱㅅㅛㅕㅑㅐㅔ','ㅁㄴㅇㄹㅎㅗㅓㅏㅣ','ㅋㅌㅊㅍㅠㅜㅡ','-_.:/?=&']:['1234567890','qwertyuiop','asdfghjkl','zxcvbnm','-_.:/?=&'];
    function put(value){if(!keyboardTarget)return;keyboardRaw+=value;keyboardTarget.value=keyboardBase+composeHangul(keyboardRaw);}
    function key(line,label,fn){const b=el('button',{type:'button'},label);b.onpointerdown=e=>e.preventDefault();b.onclick=fn;line.append(b);}
    for(const row of rows){const line=el('div',{class:'keyrow'});for(const ch of row){const v=keyboardLang==='en'&&keyboardShift?ch.toUpperCase():ch;key(line,v,()=>put(v));}k.append(line);}
    const line=el('div',{class:'keyrow'});key(line,keyboardLang==='ko'?'한/영':'EN/한',()=>{keyboardLang=keyboardLang==='ko'?'en':'ko';keyboardShift=false;drawKeyboard(k);});key(line,'Shift',()=>{keyboardShift=!keyboardShift;drawKeyboard(k);});key(line,'띄어쓰기',()=>put(' '));key(line,'지움',()=>{if(keyboardRaw)keyboardRaw=[...keyboardRaw].slice(0,-1).join('');else keyboardBase=[...keyboardBase].slice(0,-1).join('');if(keyboardTarget)keyboardTarget.value=keyboardBase+composeHangul(keyboardRaw);});key(line,'확인',()=>{const fn=keyboardSubmit;closeKeyboard();fn?.();});key(line,'닫기',closeKeyboard);k.append(line);
}
function manualLinkBox(){
    const c=el('div',{class:'manual-link-box'}),input=el('input',{placeholder:'영상 링크 / ID',type:'text',id:'video-url',autocomplete:'off'});
    const submit=el('button',{type:'button'},'재생');
    submit.onclick=async()=>{const url=input.value;closeKeyboard();manualOpen=false;viewKey='';if(!(await send('load',{url})))manualOpen=true;render();};
    input.onclick=()=>openKeyboard(input,'en',()=>submit.click());input.addEventListener('keydown',e=>{if(e.key==='Enter')submit.click();});
    c.append(input,submit,icon('×','링크 닫기',()=>{closeKeyboard();manualOpen=false;viewKey='';render();}));return c;
}
function audio(){const a=el('div',{class:'audio'});const buttons=el('div',{class:'buttons'});for(const [key,label] of Object.entries(audioLabels)){const b=button(label,'audio',key,state.audio===key?'active':'');b.dataset.audio=key;b.disabled=state.mode==='standalone'&&key!=='video';buttons.append(b);}a.append(buttons);const gains=el('div',{class:'volumes'});for(const [name,title] of [['game_volume','게임'],['video_volume','유튜브']]){const wrapper=el('label',{},title+' 볼륨');const input=el('input',{type:'range',min:'0',max:'100',value:String(state[name]),'aria-label':title+' 볼륨'});input.dataset.volume=name;input.disabled=state.mode==='standalone'&&name==='game_volume';input.addEventListener('change',()=>send(name,Number(input.value)));wrapper.append(input);gains.append(wrapper);}a.append(gains);return a;}
// Original geometry; icons never depend on the device's symbol/emoji fonts.
const glyphs={
    '⏮':{fill:'M5 5h3v14H5zM19 5v14L9 12z'},
    '⏭':{fill:'M16 5h3v14h-3zM5 5l10 7-10 7z'},
    '▶':{fill:'M7 4.5v15l13-7.5z'},
    'Ⅱ':{fill:'M7 5h4v14H7zM14 5h4v14h-4z'},
    '■':{fill:'M5 5h14v14H5z'},
    '☰':{d:'M4 5h16M4 12h16M4 19h16'},
    '⌕':{d:'M16.5 10a6.5 6.5 0 1 1-13 0 6.5 6.5 0 1 1 13 0M15 15l5.5 5.5'},
    '↻':{d:'M20 8a8 8 0 1 0 0 8M20 3v5h-5'},
    '↻¹':{d:'M20 8a8 8 0 1 0 0 8M20 3v5h-5M10 10l2-1v7M10 16h4'},
    '🔀':{d:'M3 6h3c5 0 7 12 12 12h3m-4-4 4 4-4 4M3 18h3c1 0 2-2 3-3m5-5c1-2 3-4 4-4h3m-4-4 4 4-4 4'},
    '▤':{d:'M4 5h2m4 0h10M4 12h2m4 0h10M4 19h2m4 0h10'},
    '⛶':{d:'M3 9V3h6m6 0h6v6m0 6v6h-6m-6 0H3v-6'},
    '▣':{d:'M3 5h18v14H3zM10 8.5l5 3.5-5 3.5z'},
    'comment':{d:'M4 4.5h16v12H10l-6 4v-16zM8 9h8M8 12h5'},
    '♥':{d:'M12 20l-7.1-7.3C-.1 7.4 6.2 2 12 7.2c5.8-5.2 12.1.2 7.1 5.5z'},
    '★':{d:'M12 2.8l2.8 5.8 6.4.9-4.6 4.5 1.1 6.4-5.7-3-5.7 3 1.1-6.4L2.8 9.5l6.4-.9z'},
    '♪':{d:'M10 17V5l9-2v12M10 17a3 3 0 1 1-6 0 3 3 0 0 1 6 0M19 15a3 3 0 1 1-6 0 3 3 0 0 1 6 0'},
    '♫':{d:'M10 17V5l9-2v12M10 17a3 3 0 1 1-6 0 3 3 0 0 1 6 0M19 15a3 3 0 1 1-6 0 3 3 0 0 1 6 0'},
    '✎':{d:'M4 16L17 3l4 4L8 20l-5 1zM14 6l4 4'},
    '↗':{d:'M5 19L19 5M7 5h12v12'},
    '×':{d:'M5 5l14 14M5 19L19 5'},
    '＋':{d:'M4 12h16M12 4v16'},
    '−':{d:'M4 12h16'},
    '✓':{d:'M3 12l6 6L21 5'},
    '…':{fill:'M4 10a2 2 0 1 0 0 4 2 2 0 1 0 0-4M12 10a2 2 0 1 0 0 4 2 2 0 1 0 0-4M20 10a2 2 0 1 0 0 4 2 2 0 1 0 0-4'}
};
function makeIcon(symbol){
    const shape=glyphs[symbol];if(!shape)return null;
    const ns='http://www.w3.org/2000/svg',svg=document.createElementNS(ns,'svg');
    svg.setAttribute('class','vector-icon');
    svg.setAttribute('viewBox','0 0 24 24');svg.setAttribute('aria-hidden','true');svg.setAttribute('focusable','false');
    for(const [key,value] of Object.entries(shape)){
        const path=document.createElementNS(ns,'path');path.setAttribute('d',value);
        if(key==='fill'){path.setAttribute('fill','currentColor');path.setAttribute('stroke','none');}
        svg.append(path);
    }
    return svg;
}
function paintIcon(b,label){
    if(b.dataset.glyph===label)return;
    b.dataset.glyph=label;
    const symbol=label.startsWith('☰ ')?'☰':label.startsWith('＋ ')?'＋':label.startsWith('▶ ')?'▶':label;
    const svg=makeIcon(symbol);
    if(!svg){b.textContent=label;return;}
    b.replaceChildren(svg);
    if(label!==symbol)b.append(el('span',{class:'icon-label'},label.slice(symbol.length+1)));
}

function icon(text,title,fn,cls=''){
    const b=el('button',{class:'icon '+cls,type:'button','aria-label':title,title});paintIcon(b,text);b.onclick=fn;return b;
}
function timeText(n){return Math.floor((n||0)/60)+':'+String((n||0)%60).padStart(2,'0');}
function views(n){if(n===null||n===undefined)return '';if(n>=10000)return (n/10000).toFixed(n%10000?1:0)+'만회';if(n>=1000)return (n/1000).toFixed(n%1000?1:0)+'천회';return n+'회';}
function currentTrack(){return state?.tracks?.[state.selected]||null;}
function selectTrack(key){const row=state.search_rows?.[key]||state.tracks[key];if(row){closeKeyboard();browseOpen=false;send('load',{url:row.id,title:row.title,kind:row.kind,views:row.views});}}
function changeAlbum(key){albumTarget=key;viewKey='';render();}
function trackRow(key,options={}){
    const row=state.search_rows?.[key]||state.tracks?.[key];if(!row)return el('div');
    const line=el('div',{class:'track-row'+(state.selected===key?' selected':'')});
    const pick=el('button',{class:'track-pick'},'');
    const thumb=el('span',{class:'track-thumb'});thumb.append(makeIcon(row.kind==='music'?'♫':row.kind==='shorts'?'▶':'▣'));if(row.thumb){thumb.replaceChildren(el('img',{src:row.thumb,alt:'',loading:'lazy'}));}pick.append(thumb);
    const copy=el('span',{class:'track-copy'});copy.append(el('strong',{},row.title),el('small',{},[row.channel,views(row.views)|| (row.kind==='music'?'뮤직':row.kind==='shorts'?'쇼츠':'동영상')].filter(Boolean).join(' · ')));pick.append(copy);
    pick.onclick=()=>{if(options.album)send('album_play',{name:options.album,id:key});else if(options.queueIndex!==undefined)send('queue_select',options.queueIndex);else selectTrack(key);};line.append(pick);
    if(row.kind==='music'&&!options.album&&options.queueIndex===undefined)line.append(icon('＋','마이앨범에 추가',()=>changeAlbum(key)));
    if(options.album)line.append(icon('−','앨범에서 제거',()=>send('album_remove',{name:options.album,id:key})));
    return line;
}
function albumComposer(){
    const box=el('div',{class:'composer'});box.append(el('strong',{},'마이앨범에 추가'));
    const select=el('select',{'aria-label':'기존 앨범'});select.append(el('option',{value:''},'새 앨범 만들기'));
    for(const name of Object.keys(state.albums||{}))select.append(el('option',{value:name},name));
    const input=el('input',{placeholder:'새 앨범 이름',maxlength:'48'});
    select.onchange=()=>{input.hidden=!!select.value;};
    box.append(select,input,icon('✓','앨범 추가',async()=>{if(await send('album_add',{name:select.value||input.value,id:albumTarget})){albumTarget='';viewKey='';renderLibrary();}}),icon('×','닫기',()=>{albumTarget='';viewKey='';renderLibrary();}));
    return box;
}
function lyricText(raw,pos){
    const timed=[];const plain=[];
    for(const line of (raw||'').split(/\r?\n/)){
        const stamps=[...line.matchAll(/\[(\d{1,3}):(\d{2})(?:\.(\d{1,3}))?\]/g)];
        const text=line.replace(/\[\d{1,3}:\d{2}(?:\.\d{1,3})?\]/g,'').trim();
        if(!text)continue;if(!stamps.length)plain.push(text);
        for(const m of stamps)timed.push({at:Number(m[1])*60+Number(m[2])+Number('0.'+(m[3]||'0')),text});
    }
    timed.sort((a,b)=>a.at-b.at);if(!timed.length)return plain.slice(0,2).join('\n');
    let at=-1;for(let i=0;i<timed.length&&timed[i].at<=pos;i++)at=i;
    if(at<0)return '';return timed.filter(t=>t.at===timed[at].at).slice(0,2).map(t=>t.text).join('\n');
}
function playerStrip(){
    const box=el('div',{class:'music-strip'});
    const head=el('div',{class:'now-touch','aria-label':'재생 화면 제스처'});head.append(el('span',{id:'now-title'},''),el('small',{id:'now-time'},''));box.append(head);
    let start=null;
    head.addEventListener('pointerdown',e=>{start={x:e.clientX,y:e.clientY,id:e.pointerId};head.setPointerCapture(e.pointerId);});
    head.addEventListener('pointercancel',()=>start=null);
    head.addEventListener('pointerup',e=>{
        if(!start||e.pointerId!==start.id)return;const dx=e.clientX-start.x,dy=e.clientY-start.y;start=null;
        if(Math.abs(dx)>=72&&Math.abs(dx)>Math.abs(dy)*1.35)send('skip',dx>0?1:-1);
        else if(Math.abs(dy)>=65&&Math.abs(dy)>Math.abs(dx)*1.3)send('focus',dy<0);
    });
    const seek=el('input',{type:'range',min:'0',max:'1',value:'0','aria-label':'재생 위치',id:'music-seek'});
    seek.onchange=()=>send('transport',{op:'seek',value:Number(seek.value)});box.append(seek);
    const buttons=el('div',{class:'strip-actions'});
    buttons.append(icon('⏮','이전 곡',()=>send('skip',-1)),icon('▶','재생/일시정지',()=>send('transport',{op:state.playing?'pause':'play'}),'primary'),icon('⏭','다음 곡',()=>send('skip',1)),icon('🔀','셔플',()=>send('shuffle'),'shuffle'),icon('↻','반복',()=>send('repeat'),'repeat'),icon('▤','재생 목록',()=>{showQueue=!showQueue;viewKey='';render();}),icon('⛶','큰 화면',()=>send('focus',!state.focus)));
    const extras=el('div',{class:'extra-controls',hidden:''});
    extras.append($('.shuffle',buttons),$('.repeat',buttons));
    const more=icon('…','추가 기능',()=>{extras.hidden=!extras.hidden;more.setAttribute('aria-expanded',String(!extras.hidden));},'more');
    more.setAttribute('aria-expanded','false');
    buttons.append(more);
    box.append(buttons);
    const actions=el('div',{class:'strip-actions secondary'});if(state.comments_available)actions.append(icon('comment','댓글 보기',async()=>{showComments=!showComments;if(showComments)await send('comments');viewKey='';render();}));
    actions.append(icon('＋','마이앨범에 추가',()=>changeAlbum(state.selected),'add-track'),icon('♥','좋아요 (기기 내)',()=>send('like',state.selected),'like-track'),icon('★','보관함',()=>send('save',state.selected),'save-track'),icon('♪','사용자 가사',()=>{showLyrics=!showLyrics;viewKey='';renderLibrary();},'lyric-toggle'),icon('✎','가사 편집',()=>{expandedEditor=!expandedEditor;viewKey='';renderLibrary();}),icon('↗','공유 링크',()=>{const e=$('#share-link');e.hidden=!e.hidden;e.value='https://www.youtube.com/watch?v='+state.selected;e.select();}));
    const share=el('input',{id:'share-link',readonly:'',hidden:'','aria-label':'공유 링크'});extras.append(actions);box.append(extras,share,el('div',{id:'lyrics-now',class:'lyric-now',hidden:''}));return box;
}
function refreshStrip(){
    const box=$('.music-strip');if(!box)return;
    const row=currentTrack();box.hidden=!row;
    if(!row){$('.extra-controls',box).hidden=true;$('.more',box).setAttribute('aria-expanded','false');$('#share-link').hidden=true;return;}
    $('#now-title').textContent=row.title;$('#now-time').textContent=timeText(state.position)+' / '+timeText(state.duration);
    const seek=$('#music-seek');seek.max=String(Math.max(1,state.duration||1));if(document.activeElement!==seek)seek.value=String(state.position||0);seek.disabled=!state.duration;
    const play=$('.primary',box);paintIcon(play,state.playing?'Ⅱ':'▶');play.disabled=state.refused?.includes(state.selected);
    const repeat=$('.repeat',box);paintIcon(repeat,state.repeat==='one'?'↻¹':'↻');repeat.classList.toggle('active',state.repeat!=='off');repeat.title=({off:'반복 끔',all:'전체 반복',one:'한 곡 반복'})[state.repeat];repeat.setAttribute('aria-label',repeat.title);repeat.setAttribute('aria-pressed',String(state.repeat!=='off'));
    $('.shuffle',box).classList.toggle('active',state.shuffle);$('.shuffle',box).setAttribute('aria-pressed',String(!!state.shuffle));
    $('.add-track',box).hidden=row.kind!=='music'||!!state.queue_album;
    $('.like-track',box).classList.toggle('active',state.liked?.includes(row.id));$('.save-track',box).classList.toggle('active',state.saved?.includes(row.id));$('.lyric-toggle',box).classList.toggle('active',showLyrics);
    const lyrics=$('#lyrics-now');lyrics.hidden=!showLyrics;lyrics.textContent=showLyrics?(lyricText(state.lyrics?.[row.id],state.position)||'사용자가 추가한 가사가 없습니다.'):'';
}
function renderLibrary(){
    const info=$('.info');if(!info||!state)return;
    if(keyboardTarget?.isConnected&&info.contains(keyboardTarget))return;
    const key=JSON.stringify([state.tab,state.selected,state.library_revision,state.queue,state.queue_index,state.queue_album,showComments,albumTab,albumTarget,showQueue,expandedEditor,manualOpen,feedPending]);
    if(viewKey===key)return;viewKey=key;info.replaceChildren();
    if(manualOpen)info.append(manualLinkBox());
    if(albumTarget){info.append(albumComposer());}
    if(showComments){const comments=el('div',{class:'local-comments'});comments.append(el('strong',{},'댓글'),icon('×','댓글 닫기',()=>{showComments=false;viewKey='';render();}));for(const row of state.comment_rows||[]){comments.append(el('b',{},row.author),el('p',{},row.text));}info.append(comments);}
    if(expandedEditor&&state.selected){const edit=el('textarea',{placeholder:'직접 입력한 가사 또는 LRC (최대 2400자)',maxlength:'2400','aria-label':'가사 입력'});edit.value=state.lyrics?.[state.selected]||'';info.append(edit,icon('✓','가사 저장',async()=>{if(await send('lyrics',{id:state.selected,text:edit.value})){expandedEditor=false;showLyrics=true;viewKey='';renderLibrary();}}));}
    if(showQueue||state.tab==='albums'){
        const tabs=el('div',{class:'album-tabs'});tabs.append(icon('현재 재생','현재 재생',()=>{albumTab='';viewKey='';renderLibrary();},!albumTab?'active':''));
        for(const name of Object.keys(state.albums||{}))tabs.append(icon(name,name,()=>{albumTab=name;viewKey='';renderLibrary();},albumTab===name?'active':''));
        info.append(tabs);
        if(albumTab&&state.albums?.[albumTab]){
            const bar=el('div',{class:'strip-actions'});bar.append(button('전체 듣기','album_play',{name:albumTab}),button('랜덤 재생','album_play',{name:albumTab,shuffle:true}));info.append(bar);
            for(const id of state.albums[albumTab])info.append(trackRow(id,{album:albumTab}));
        }else for(let i=0;i<(state.queue||[]).length;i++)info.append(trackRow(state.queue[i],{queueIndex:i}));
    }else{
        if(state.metadata_available&&['home','music','shorts'].includes(state.tab)){
            const bar=el('div',{class:'search-metadata'}),input=el('input',{placeholder:state.tab==='home'?'공개 영상 검색 (인기 동영상)':'YouTube 검색',maxlength:'100',id:'search-query'});
            input.value=state.search_tab===state.tab?state.search_query:'';
            const run=()=>{const q=input.value.trim();closeKeyboard();if(q){feedRequested=state.tab;send('search',{query:q});}else requestHome();};
            input.onclick=()=>openKeyboard(input,'ko',run);input.onkeydown=e=>{if(e.key==='Enter')run();};bar.append(input,icon('⌕','검색',run),icon('↻','목록 새로고침',requestHome));info.append(bar);
            if(state.search_tab===state.tab){const keys=Object.keys(state.search_rows||{});for(const id of keys)info.append(trackRow(id));if(!keys.length)info.append(el('p',{class:'empty'},'표시할 공개 영상이 없습니다. 다시 검색해 주세요.'));}
            else if(feedRequested!==state.tab){feedRequested=state.tab;info.append(el('p',{class:'subtle'},'영상 목록 불러오는 중…'));setTimeout(requestHome,0);}
            else if(feedPending===state.tab)info.append(el('p',{class:'subtle'},'영상 목록 불러오는 중…'));
            else info.append(el('p',{class:'subtle'},'목록을 불러오지 못했습니다. 검색하거나 새로고침해 주세요.'));
        }
        const ids=state.tab==='history'?state.history:state.tab==='saved'?state.saved:Object.keys(state.tracks||{}).filter(k=>state.tab==='music'?state.tracks[k].kind==='music':state.tab==='shorts'?state.tracks[k].kind==='shorts':true);
        for(const id of ids||[])if(!state.search_rows?.[id]||state.search_tab!==state.tab)info.append(trackRow(id));
        if(!ids?.length&&!albumTarget&&!expandedEditor&&!state.metadata_available)info.append(el('p',{class:'empty'},'영상 링크를 추가해 주세요.'));
    }
    if(!state.library_persistent)info.append(el('small',{class:'subtle'},'현재 세션 보관함 · 저장 위치 연결 시 유지됩니다.'));
}
async function requestHome(){const tab=state.tab;if(feedPending===tab)return;feedRequested=tab;feedPending=tab;viewKey='';renderLibrary();await send('home',{});if(feedPending===tab)feedPending='';viewKey='';render();}
function lower(){const screen=el('section',{class:'screen lower'});if(state.mode==='in-game'&&!state.opened){const launch=el('div',{class:'launch'});launch.append(el('div',{class:'brand'},'게임 패널'),el('div',{class:'subtle'},state.available?'하단 화면으로 영상 보기':'듀얼 화면 게임이 하단을 사용 중입니다.'));const b=icon('▶ 유튜브 열기','유튜브 열기',()=>send('open'),'launch-open');b.disabled=!state.available;launch.append(b);screen.append(launch);return screen;}
if(state.mode==='in-game'){screen.classList.add('ingame-controls');screen.append(header(),categoryMenu(),player(),playerStrip(),el('div',{class:'info'}),audio(),el('div',{class:'err'}),el('div',{class:'keyboard',hidden:''}));return screen;}
screen.append(header(),categoryMenu(),el('div',{class:'info'}),playerStrip(),audio(),el('div',{class:'err'}),el('div',{class:'keyboard',hidden:''}));return screen;}
function upperPanel(){const s=el('section',{class:'screen upper'});if(state.mode==='in-game')s.append(game());else s.append(player());return s;}
function render(){if(!state)return;const layout=[panel,state.mode,state.game_panels,state.opened].join('/');if(lastLayout!==layout){lastLayout=layout;playerKey='';viewKey='';albumTarget='';showQueue=false;showComments=false;feedRequested='';feedPending='';menuOpen=false;manualOpen=false;browseOpen=false;closeKeyboard();disposePlayer();root.replaceChildren();root.className=panel==='preview'?'preview':'single';if(panel==='preview'){if(state.preview){const bar=el('div',{class:'preview-tools'});for(const [label,mode,game_panels] of [['독립 앱','standalone','none'],['게임 중 · 단일 화면','in-game','single'],['듀얼 화면 게임','in-game','dual']])bar.append(button(label,'preview_mode',{mode,game_panels}));root.append(bar);}root.append(upperPanel(),lower());}else if(panel==='top'){if(state.mode==='standalone')root.append(upperPanel());}else if(panel==='lower')root.append(lower());}
const category=$('.category-toggle');if(category){paintIcon(category,'☰ '+labels[state.tab]);category.setAttribute('aria-expanded',String(menuOpen));}const popup=$('.category-menu');if(popup)popup.hidden=!menuOpen;
const hp=$('.header-play');if(hp){paintIcon(hp,state.playing?'Ⅱ':'▶');hp.disabled=!state.selected||state.refused?.includes(state.selected);}const hs=$('.header-stop');if(hs)hs.disabled=!state.selected;
for(const b of root.querySelectorAll('[data-audio]'))b.classList.toggle('active',b.dataset.audio===state.audio);for(const b of root.querySelectorAll('[data-tab]'))b.classList.toggle('active',b.dataset.tab===state.tab);for(const i of root.querySelectorAll('[data-volume]'))if(document.activeElement!==i)i.value=state[i.dataset.volume];const title=$('#tab-title');if(title)title.textContent=labels[state.tab];const error=$('.err');if(error)error.textContent=userError;
const vp=$('[data-player]');const key=state.video_panel&&state.selected?`${state.video_panel}/${state.sequence}/${state.selected}`:'empty';if(vp&&playerKey!==key){playerKey=key;disposePlayer();vp.replaceChildren();if(key==='empty'){const empty=el('div',{class:'player-empty'});empty.append(el('div',{class:'brand'},'Tube AIO'),el('p',{},'재생할 영상을 선택하세요.'));vp.append(empty);}else if(!state.preview){attachDirectPlayer(vp);}else{const frame=el('iframe',{title:'YouTube 공식 플레이어',allow:'autoplay; accelerometer; encrypted-media; picture-in-picture; fullscreen',allowfullscreen:'',referrerpolicy:'strict-origin-when-cross-origin',src:`https://www.youtube.com/embed/${encodeURIComponent(state.selected)}?enablejsapi=1&origin=${encodeURIComponent(location.origin)}`});const wrap=el('div',{class:'player-frame'});wrap.append(frame);vp.append(wrap,el('div',{'data-player-status':'yes',class:'player-status',role:'status'}));attachOfficialPlayer(frame);}}
// Only the video volume is sent to the visible iframe. The game gain is an
// intent for the future native mixer, never a system-volume write here.
volumeSync();transportSync();const lowerScreen=$('.lower');if(lowerScreen){lowerScreen.classList.toggle('focus-mode',!!state.focus);lowerScreen.classList.toggle('details-open',showQueue||!!albumTarget||expandedEditor||showComments);lowerScreen.classList.toggle('browse-open',state.mode==='in-game'&&!state.selected);}refreshStrip();renderLibrary();}
refresh();setInterval(refresh,350);setInterval(collectPosition,1000);
