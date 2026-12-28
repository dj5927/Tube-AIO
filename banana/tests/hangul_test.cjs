const assert=require('node:assert/strict');
const {composeHangul}=require('../web/hangul');
assert.equal(composeHangul('ㅎㅏㄴㄱㅡㄹ'),'한글');
assert.equal(composeHangul('ㄹㅔㅌㅡㄹㅗ ㄱㅔㅇㅣㅁ'),'레트로 게임');
assert.equal(composeHangul('ㅇㅣㄹㄱㅇㅓ'),'읽어');
assert.equal(composeHangul('ㄱㅗㅏㄴㅏ'),'과나');
assert.equal(composeHangul('ㄱㅏㄴㅏ'),'가나');
assert.equal(composeHangul('Ab-1 ㅎㅏㄴ'),'Ab-1 한');
console.log('TUBE_HANGUL_KEYBOARD_OK');
