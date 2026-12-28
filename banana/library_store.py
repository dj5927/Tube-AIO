"""Bounded local library storage, never writes media, credentials or signed URLs."""
from __future__ import annotations
import json
import os
import stat
import secrets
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
        self._decode(s,data)

    def _decode(self,target:Session,data:bytes):
        if len(data)>LIMIT:raise ValueError("library too large")
        # Decode into an independent session. A damaged SD file must not
        # partially alter the user's existing library or be overwritten.
        s=Session()
        value=json.loads(data)
        if not isinstance(value,dict) or value.get("version")!=1:raise ValueError("unsupported library")
        tracks=value.get("tracks")
        if not isinstance(tracks,dict) or len(tracks)>MAX_TRACKS:raise ValueError("invalid catalog")
        for key,row in tracks.items():
            if not isinstance(key,str) or not ID.fullmatch(key) or not isinstance(row,dict) or row.get("id")!=key or row.get("kind") not in KINDS:
                raise ValueError("invalid catalog item")
            api_at=row.get("api_at")
            expired=api_at is not None and (type(api_at) is not int or not 0<=time.time()-api_at<=30*86400)
            s._track({"url":key,"title":key if expired else row.get("title"),"kind":row["kind"],"views":None if expired else row.get("views"),"channel":'' if expired else row.get('channel',''),"thumb":'' if expired else row.get('thumb','')})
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
        for key in ("tracks","albums","history","saved","liked","lyrics"):
            setattr(target,key,getattr(s,key))
        target.library_revision+=1
        self.last=self._encoded(target)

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


class SdLibraryStore(LibraryStore):
    """Bounded non-secret library data on the user's FAT/exFAT SD.

    Not trusted as code/credentials/owner state. Require the actual /data
    mount, keep directory descriptors, and do everything as the app UID.
    FAT cannot enforce private Unix permissions, so do not put secrets here.
    """
    def __init__(self):
        self.dirfd=-1
        if os.geteuid()==0:
            raise ValueError("SD library requires app user")
        rows=Path("/proc/self/mountinfo").read_text().splitlines()
        matches=[]
        for row in rows:
            head,sep,tail=row.partition(" - ")
            a,b=head.split(),tail.split()
            if sep and len(a)>=6 and len(b)>=3 and a[4]=="/data":
                matches.append((a,b))
        if len(matches)!=1 or matches[0][1][0] not in ("exfat","vfat") or "rw" not in matches[0][0][5].split(","):
            raise ValueError("writable SD data mount unavailable")
        flags=os.O_RDONLY|os.O_DIRECTORY|os.O_NOFOLLOW|os.O_CLOEXEC
        data=os.open("/data",flags)
        try:
            banana=os.open("banana",flags,dir_fd=data)
            try:
                try:os.mkdir("tube-library",0o700,dir_fd=banana)
                except FileExistsError:pass
                self.dirfd=os.open("tube-library",flags,dir_fd=banana)
                if os.fstat(data).st_dev!=os.fstat(self.dirfd).st_dev:
                    os.close(self.dirfd);self.dirfd=-1;raise ValueError("nested non-SD library mount")
            finally:os.close(banana)
        finally:os.close(data)
        self.last=None

    def close(self):
        if getattr(self,"dirfd",-1)>=0:
            os.close(self.dirfd);self.dirfd=-1

    def __del__(self):
        self.close()

    def load(self,s:Session):
        try:fd=os.open("library.json",os.O_RDONLY|os.O_NOFOLLOW|os.O_NONBLOCK|os.O_CLOEXEC,dir_fd=self.dirfd)
        except FileNotFoundError:return
        with os.fdopen(fd,"rb") as f:
            st=os.fstat(f.fileno())
            if not stat.S_ISREG(st.st_mode) or st.st_size>LIMIT:raise ValueError("invalid SD library file")
            data=f.read(LIMIT+1)
        self._decode(s,data)

    def save(self,s:Session):
        data=self._encoded(s)
        if data==self.last:return
        if len(data)>LIMIT:raise ValueError("library too large")
        name=".tube-library-"+secrets.token_hex(12)
        fd=os.open(name,os.O_WRONLY|os.O_CREAT|os.O_EXCL|os.O_NOFOLLOW|os.O_CLOEXEC,0o600,dir_fd=self.dirfd)
        try:
            with os.fdopen(fd,"wb") as f:
                f.write(data);f.flush();os.fsync(f.fileno())
            os.replace(name,"library.json",src_dir_fd=self.dirfd,dst_dir_fd=self.dirfd)
            os.fsync(self.dirfd)
            self.last=data
        finally:
            try:os.unlink(name,dir_fd=self.dirfd)
            except FileNotFoundError:pass
