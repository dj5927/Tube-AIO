"""Optional Playwright UI smoke; no external request or video playback."""
from pathlib import Path
import subprocess, sys, time, urllib.request, socket, os
from playwright.sync_api import sync_playwright, expect

with socket.socket() as sock:
    sock.bind(('127.0.0.1',0));port=sock.getsockname()[1]
base=f'http://127.0.0.1:{port}'
host=subprocess.Popen([sys.executable,str(Path(__file__).resolve().parents[1]/'preview.py'),'--port',str(port),'--preview'],stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
try:
    for _ in range(100):
        try:urllib.request.urlopen(base+'/api/state',timeout=.2).close();break
        except OSError:time.sleep(.04)
    else:raise RuntimeError('preview host failed')
    with sync_playwright() as pw:
        browser=pw.chromium.launch(executable_path=os.environ.get('CHROMIUM') or None,headless=True,args=['--no-sandbox'])
        page=browser.new_page(viewport={'width':1050,'height':1500});page.route('**/*', lambda route:route.continue_() if route.request.url.startswith(base+'/') else route.abort())
        page.goto(base+'/?panel=preview');expect(page.locator('.upper .player')).to_have_count(1)
        page.locator('#video-url').fill('AbcdefG1234');page.get_by_role('button',name='재생',exact=True).click()
        expect(page.locator('.upper iframe')).to_have_attribute('src',f'https://www.youtube.com/embed/AbcdefG1234?enablejsapi=1&origin=http%3A%2F%2F127.0.0.1%3A{port}')
        page.get_by_role('button',name='게임 중 · 단일 화면',exact=True).click();expect(page.locator('.upper iframe')).to_have_count(0)
        page.get_by_role('button',name='▶ 유튜브 열기').click();expect(page.locator('.lower .player')).to_have_count(1)
        page.locator('#video-url').fill('AbcdefG1234');page.get_by_role('button',name='재생',exact=True).click();expect(page.locator('.lower iframe')).to_have_count(1);expect(page.locator('.upper iframe')).to_have_count(0)
        lower=browser.new_page(viewport={'width':640,'height':480})
        lower.route('**/*', lambda route:route.continue_() if route.request.url.startswith(base+'/') else route.abort())
        lower.goto(base+'/?panel=lower');expect(lower.locator('.lower iframe')).to_have_count(1)
        dims=lower.locator('.lower iframe').bounding_box()
        assert dims and dims['width']>=200 and dims['height']>=200, dims
        # Dedicated lower screen test: official player is never covered by an app overlay.
        assert lower.locator('.lower iframe').evaluate("(el)=>{const r=el.getBoundingClientRect();return document.elementFromPoint(r.x+r.width/2,r.y+r.height/2)===el}")
        lower.close()
        for mode in ('게임만','유튜브만','둘 다'):
            page.get_by_role('button',name=mode,exact=True).click();expect(page.get_by_role('button',name=mode,exact=True)).to_have_class('active')
        # Make a non-playing visual for the review, without loading a real video.
        page.get_by_role('button',name='정지',exact=True).click();expect(page.locator('iframe')).to_have_count(0)
        if out:=os.environ.get('TUBE_TEST_SCREENSHOT'):page.screenshot(path=out,full_page=True)
        page.get_by_role('button',name='듀얼 화면 게임',exact=True).click();expect(page.get_by_role('button',name='▶ 유튜브 열기')).to_be_disabled();expect(page.locator('iframe')).to_have_count(0)
        browser.close()
    print('browser UI smoke PASS (network blocked; no real media playback)')
finally:host.terminate();host.wait(timeout=5)
