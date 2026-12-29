"""User-requested public listing/search; no authorized account or media access."""
from __future__ import annotations
from collections import OrderedDict
import json, os, subprocess, threading, time
from pathlib import Path
from urllib.parse import urlparse
from session import ID, bounded_text

RUNTIME = Path('/run/banana/tube-runtime/metadata')


# Shared across listing and playback so a small board runs only one JVM.
java_slot = threading.Lock()

def game_lite(mode):
    if mode != 'in-game':return False
    try:return Path('/etc/banana/board').read_text().strip() == 'rgds-plus'
    except OSError:return False

def memory_sample(phase):
    try:
        values = {}
        for name, keys in [('meminfo', ('MemAvailable:', 'SwapFree:')), ('vmstat', ('oom_kill',))]:
            with open('/proc/'+name) as stream:
                for line in stream:
                    fields = line.split()
                    if fields and fields[0] in keys:
                        values[fields[0].rstrip(':')] = int(fields[1])
        print('Tube game memory', phase, values, flush=True)
    except (ValueError, OSError, IndexError):pass

def java_run(args, lite, **kwargs):
    if not lite:return subprocess.run(args, **kwargs)
    args = ['-Xmx64m' if a.startswith('-Xmx') else '-XX:ActiveProcessorCount=1'
            if a.startswith('-XX:ActiveProcessorCount=') else a for a in args]
    args[1:1] = ['-XX:TieredStopAtLevel=1','-XX:ReservedCodeCacheSize=24m','-Dtube.lite=true']
    with java_slot:
        memory_sample('before-java')
        try:return subprocess.run(args, **kwargs)
        finally:memory_sample('after-java')

class ListingUnavailable(ValueError):pass

class PublicMetadata:
    def __init__(self, runner=None):
        self._runner = runner or self._run
        self._lock = threading.Lock(); self._cache = OrderedDict(); self._last = 0

    @staticmethod
    def available():
        return (RUNTIME/'jre/bin/java').is_file() and (RUNTIME/'jars/tube-public-metadata.jar').is_file()

    def _run(self, tab, query):
        home = os.environ.get('HOME', '/tmp')
        env = {'PATH':'/usr/bin:/bin', 'LANG':'C.UTF-8', 'HOME':home,
               'TMPDIR': os.environ.get('XDG_RUNTIME_DIR', home)}
        args = [str(RUNTIME/'jre/bin/java'), '-Dfile.encoding=UTF-8', '-Xms8m', '-Xmx64m', '-XX:+UseSerialGC',
                '-XX:ActiveProcessorCount=2', '-Djava.awt.headless=true',
                '-Djava.io.tmpdir='+env['TMPDIR'], '-cp', str(RUNTIME/'jars/*'),
                'PublicMetadata', tab, query]
        try:
            result = java_run(args, getattr(self,"lite",False), check=True, capture_output=True, timeout=25, env=env)
            if len(result.stdout)>256*1024:raise ValueError('public metadata response too large')
            data=json.loads(result.stdout)
            if isinstance(data,dict):
                # Log only fixed category/error or row count, not query, URL,
                # returned content, credentials, headers or child output.
                err=data.get('error')
                if isinstance(err,str) and err.startswith('metadata-') and len(err)<80 and all(ch.isalnum() or ch=='-' for ch in err):
                    print(f'Tube metadata: {tab} {err}',flush=True)
                elif isinstance(data.get('rows'),list):print(f'Tube metadata: {tab} rows={len(data["rows"])}',flush=True)
            return data
        except (OSError, subprocess.SubprocessError, json.JSONDecodeError) as exc:
            print(f'Tube metadata: {tab} failure={type(exc).__name__}',flush=True)
            raise ListingUnavailable('공개 영상 목록을 불러오지 못했습니다. 네트워크를 확인하세요.') from None

    def search(self, query, tab):
        if tab not in ('home','music','shorts'):raise ValueError('invalid metadata tab')
        query=bounded_text(query,100) if query else ''
        key=(tab,query)
        with self._lock:
            now=time.monotonic();old=self._cache.get(key)
            if old and now-old[0]<300:return old[1]
            if now-self._last<1:raise ValueError('잠시 후 다시 검색해 주세요.')
            self._last=now
            data=self._runner(tab,query)
            if not isinstance(data,dict):raise ValueError('invalid metadata result')
            if data.get('error'):
                if data['error']=='metadata-refused':raise ValueError('서비스에서 검색 요청을 거부했습니다. 잠시 후 직접 다시 시도해 주세요.')
                raise ListingUnavailable('현재 공개 영상 목록을 제공할 수 없습니다. 링크 재생은 별도로 사용할 수 있습니다.')
            rows={}
            for row in data.get('rows',[])[:20]:
                if not isinstance(row,dict):continue
                ident=row.get('id');kind=row.get('kind')
                if not isinstance(ident,str) or not ID.fullmatch(ident) or kind not in ('video','music','shorts'):continue
                title=''.join(c for c in str(row.get('title') or ident) if ord(c)>=32)[:100].strip() or ident
                channel=''.join(c for c in str(row.get('channel') or '') if ord(c)>=32)[:80]
                views=row.get('views');views=views if type(views) is int and 0<=views<=10**12 else None
                thumb=row.get('thumb','')
                if not isinstance(thumb,str) or len(thumb)>400 or urlparse(thumb).scheme!='https' or urlparse(thumb).hostname!='i.ytimg.com':thumb=''
                rows[ident]={'id':ident,'kind':kind,'title':title,'channel':channel,'views':views,'thumb':thumb,'api_at':int(time.time())}
            self._cache[key]=(time.monotonic(),rows);self._cache.move_to_end(key)
            while len(self._cache)>12:self._cache.popitem(last=False)
            return rows

    def home(self,tab):return self.search('',tab)
