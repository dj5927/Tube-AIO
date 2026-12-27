"""Bounded local library storage, never writes media, credentials or signed URLs."""
from __future__ import annotations
import json
import os
import stat
import tempfile
import time
from pathlib import Path
from session import Session, ID, KINDS, MAX_TRACKS, MAX_ALBUMS, MAX_SONGS, bounded_text

LIMIT = 1024*1024

class LibraryStore:
    def __init__(self,path:Path):
        self.path=path.absolute()
        info=self.path.parent.lstat()
        if not stat.S_ISDIR(info.st_mode) or info.st_uid!=os.getuid() or info.st_mode & 0o077:
            raise ValueError("library directory must be private and owned by app")
        self.last=None
        if self.path.exists() or self.path.is_symlink():
            info=self.path.lstat()
            if not stat.S_ISREG(info.st_mode) or info.st_uid!=os.getuid() or info.st_mode&0o077 or info.st_size>LIMIT:
                raise ValueError("invalid private library file")

    def load(self,s:Session):
        try:
            fd=os.open(self.path,os.O_RDONLY|os.O_NOFOLLOW)
        except FileNotFoundError:return
        with os.fdopen(fd,"rb") as f:
            data=f.read(LIMIT+1)
        if len(data)>LIMIT:raise ValueError("library too large")
        value=json.loads(data)
        if not isinstance(value,dict) or value.get("version")!=1:raise ValueError("unsupported library")
        tracks=value.get("tracks")
        if not isinstance(tracks,dict) or len(tracks)>MAX_TRACKS:raise ValueError("invalid catalog")
        for key,row in tracks.items():
            if not isinstance(key,str) or not ID.fullmatch(key) or not isinstance(row,dict) or row.get("id")!=key or row.get("kind") not in KINDS:
                raise ValueError("invalid catalog item")
            api_at=row.get("api_at")
            expired=api_at is not None and (type(api_at) is not int or not 0<=time.time()-api_at<=30*86400)
            s._track({"url":key,"title":key if expired else row.get("title"),"kind":row["kind"],"views":None if expired else row.get("views")})
            if api_at is not None and not expired:s.tracks[key]["api_at"]=api_at
        def entries(arr,limit,kind=None):
            if not isinstance(arr,list) or len(arr)>limit or any(not isinstance(x,str) or x not in s.tracks or kind and s.tracks[x]["kind"]!=kind for x in arr):
                raise ValueError("invalid library entries")
            if len(set(arr))!=len(arr):raise ValueError("duplicate library entry")
            return arr
        albums=value.get("albums")
        if not isinstance(albums,dict) or len(albums)>MAX_ALBUMS:raise ValueError("invalid albums")
        for name,rows in albums.items():
            if bounded_text(name,48)!=name:raise ValueError("invalid album name")
            s.albums[name]=entries(rows,MAX_SONGS,"music")
        for key,limit in (("history",64),("saved",MAX_TRACKS),("liked",MAX_TRACKS)):
            setattr(s,key,entries(value.get(key),limit))
        lyrics=value.get("lyrics")
        if not isinstance(lyrics,dict) or len(lyrics)>MAX_TRACKS:raise ValueError("invalid lyrics")
        for key,raw in lyrics.items():
            if key not in s.tracks or not isinstance(raw,str) or len(raw)>2400:raise ValueError("invalid lyrics")
            s.lyrics[key]=raw
        self.last=self._encoded(s)

    @staticmethod
    def _encoded(s):
        return json.dumps({"version":1,**s.library()},ensure_ascii=False,separators=(",",":"),sort_keys=True).encode("utf-8")

    def save(self,s:Session):
        data=self._encoded(s)
        if data==self.last:return
        if len(data)>LIMIT:raise ValueError("library too large")
        fd,tmp=tempfile.mkstemp(prefix=".tube-library-",dir=self.path.parent)
        try:
            with os.fdopen(fd,"wb") as f:
                f.write(data);f.flush();os.fsync(f.fileno())
            os.replace(tmp,self.path)
            self.last=data
        finally:
            if os.path.exists(tmp):os.unlink(tmp)
