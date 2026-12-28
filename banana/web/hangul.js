'use strict';
// Two-beolsik jamo composition for the local on-screen keyboard.
const L=[...'ㄱㄲㄴㄷㄸㄹㅁㅂㅃㅅㅆㅇㅈㅉㅊㅋㅌㅍㅎ'];
const V=[...'ㅏㅐㅑㅒㅓㅔㅕㅖㅗㅘㅙㅚㅛㅜㅝㅞㅟㅠㅡㅢㅣ'];
const T=['',...'ㄱㄲㄳㄴㄵㄶㄷㄹㄺㄻㄼㄽㄾㄿㅀㅁㅂㅄㅅㅆㅇㅈㅊㅋㅌㅍㅎ'];
const VV={'ㅗㅏ':'ㅘ','ㅗㅐ':'ㅙ','ㅗㅣ':'ㅚ','ㅜㅓ':'ㅝ','ㅜㅔ':'ㅞ','ㅜㅣ':'ㅟ','ㅡㅣ':'ㅢ'};
const TT={'ㄱㅅ':'ㄳ','ㄴㅈ':'ㄵ','ㄴㅎ':'ㄶ','ㄹㄱ':'ㄺ','ㄹㅁ':'ㄻ','ㄹㅂ':'ㄼ','ㄹㅅ':'ㄽ','ㄹㅌ':'ㄾ','ㄹㅍ':'ㄿ','ㄹㅎ':'ㅀ','ㅂㅅ':'ㅄ'};
const SPLIT=Object.fromEntries(Object.entries(TT).map(([k,v])=>[v,[...k]]));
function composeHangul(raw){
    let out='',l='',v='',t='';
    function flush(){if(l&&v)out+=String.fromCharCode(0xac00+(L.indexOf(l)*21+V.indexOf(v))*28+T.indexOf(t));else out+=l+v; l=v=t='';}
    for(const c of raw){
        if(V.includes(c)){
            if(l&&v&&t){const parts=SPLIT[t]||['',t];t=parts[0];const next=parts[1];flush();l=next;v=c;}
            else if(v){if(VV[v+c])v=VV[v+c];else{flush();v=c;}}
            else v=c;
        }else if(L.includes(c)){
            if(l&&v&&!t&&T.includes(c))t=c;
            else if(l&&v&&t&&TT[t+c])t=TT[t+c];
            else{flush();l=c;}
        }else{flush();out+=c;}
    }
    flush();return out;
}
if(typeof module!=='undefined')module.exports={composeHangul};
