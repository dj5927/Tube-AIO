"""Optional official YouTube Data API metadata. No media URLs or playback access."""
from __future__ import annotations
from collections import OrderedDict
import html, json, re, threading, time
from urllib.parse import urlencode, urlparse
from urllib.request import Request, build_opener, HTTPRedirectHandler
from urllib.error import HTTPError, URLError
from session import ID, bounded_text

class NoRedirect(HTTPRedirectHandler):
    def redirect_request(self,*args,**kwargs):return None

class MetadataAPI:
    def __init__(self,key,request=None):
        if not isinstance(key,str) or not re.fullmatch(r"[A-Za-z0-9_-]{20,128}",key):
            raise ValueError("invalid YouTube Data API key")
        self._key=key;self._request=request or self._fetch
        self._lock=threading.Lock();self._cache=OrderedDict();self._last=0

    def _fetch(self,method,params):
        if method not in ("search","videos","commentThreads"):raise ValueError("invalid metadata endpoint")
        url="https://youtube.googleapis.com/youtube/v3/"+method+"?"+urlencode(params)
        req=Request(url,headers={"X-Goog-Api-Key":self._key,"Accept":"application/json"})
        try:
            with build_opener(NoRedirect).open(req,timeout=8) as result:
                raw=result.read(2*1024*1024+1)
            if len(raw)>2*1024*1024:raise ValueError("metadata response too large")
            data=json.loads(raw)
            if not isinstance(data,dict):raise ValueError("invalid metadata response")
            return data
        except HTTPError as e:raise ValueError("공식 메타데이터 API 오류 ("+str(e.code)+")") from None
        except (URLError,TimeoutError,OSError,json.JSONDecodeError):raise ValueError("공식 메타데이터 연결 실패") from None

    def _cached(self,key,fn):
        with self._lock:
            prior=self._cache.get(key)
            now=time.monotonic()
            if prior and now-prior[0]<300:return prior[1]
            if now-self._last<1:raise ValueError("잠시 후 다시 검색해 주세요.")
            self._last=now
            result=fn()
            self._cache[key]=(now,result);self._cache.move_to_end(key)
            while len(self._cache)>16:self._cache.popitem(last=False)
            return result

    def search(self,query,tab):
        query=bounded_text(query,100)
        if tab not in ("home","music","shorts"):raise ValueError("invalid search tab")
        def load():
            params={"part":"snippet","type":"video","q":query,"maxResults":20,"videoEmbeddable":"true","regionCode":"KR","relevanceLanguage":"ko"}
            if tab=="music":params["videoCategoryId"]="10"
            if tab=="shorts":params["videoDuration"]="short" # <4 min; not a definitive Shorts flag
            result=self._request("search",params)
            ids=[]
            for item in result.get("items",[]):
                k=item.get("id",{}).get("videoId")
                if isinstance(k,str) and ID.fullmatch(k) and k not in ids:ids.append(k)
            if not ids:return {}
            videos=self._request("videos",{"part":"snippet,statistics,status","id":",".join(ids[:20])})
            by_id={}
            for video in videos.get("items",[]):
                key=video.get("id");snippet=video.get("snippet",{})
                if key not in ids or video.get("status",{}).get("embeddable") is False:continue
                title=html.unescape(str(snippet.get("title") or key)).strip()[:100] or key
                title="".join(c for c in title if ord(c)>=32)
                raw=video.get("statistics",{}).get("viewCount")
                count=int(raw) if isinstance(raw,str) and raw.isdigit() and len(raw)<=13 and int(raw)<=10**12 else None
                thumb=snippet.get("thumbnails",{}).get("medium",{}).get("url","")
                if not isinstance(thumb,str) or len(thumb)>400 or urlparse(thumb).scheme!="https" or urlparse(thumb).hostname!="i.ytimg.com":thumb=""
                by_id[key]={"id":key,"title":title,"kind":"music" if tab=="music" else "video","views":count,"thumb":thumb,"api_at":int(time.time())}
            return {k:by_id[k] for k in ids if k in by_id}
        return self._cached(("search",query,tab),load)

    def comments(self,key):
        if not ID.fullmatch(key):raise ValueError("invalid video ID")
        def load():
            data=self._request("commentThreads",{"part":"snippet","videoId":key,"textFormat":"plainText","maxResults":20})
            rows=[]
            for item in data.get("items",[])[:20]:
                snippet=item.get("snippet",{}).get("topLevelComment",{}).get("snippet",{})
                rows.append({"author":str(snippet.get("authorDisplayName",""))[:80],"text":str(snippet.get("textOriginal") or snippet.get("textDisplay") or "")[:1000]})
            return rows
        return self._cached(("comments",key),load)
