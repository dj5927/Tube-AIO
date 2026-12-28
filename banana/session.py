"""RG DS session model: one visible official player and a local user library."""
from __future__ import annotations
from dataclasses import dataclass, field
from copy import deepcopy
from urllib.parse import urlparse, parse_qs
import random
import re

ID = re.compile(r"^[A-Za-z0-9_-]{11}$")
KINDS = ("video", "shorts", "music")
TABS = ("home", "shorts", "music", "saved", "history", "albums")
MAX_TRACKS, MAX_ALBUMS, MAX_SONGS = 256, 32, 64


def video_id(value: str) -> str:
    value = value.strip()
    if ID.fullmatch(value):
        return value
    u = urlparse(value)
    if u.scheme != "https" or u.username or u.password or u.port not in (None, 443):
        raise ValueError("YouTube HTTPS 링크 또는 영상 ID만 지원합니다.")
    host = (u.hostname or "").lower()
    if host == "youtu.be":
        candidate = u.path.strip("/").split("/")[0]
    elif host in ("youtube.com", "www.youtube.com", "m.youtube.com", "music.youtube.com"):
        if u.path == "/watch":
            candidate = parse_qs(u.query).get("v", [""])[0]
        elif u.path.startswith(("/shorts/", "/embed/", "/live/")):
            candidate = u.path.split("/")[2]
        else:
            candidate = ""
    else:
        candidate = ""
    if not ID.fullmatch(candidate):
        raise ValueError("올바른 YouTube 영상 링크가 아닙니다.")
    return candidate


def bounded_text(value, limit=100):
    if not isinstance(value, str):
        raise ValueError("텍스트를 입력하세요.")
    result = value.strip()
    if not result or len(result) > limit or any(ord(c)<32 and c not in ("\n","\t") for c in result):
        raise ValueError("입력 길이를 확인하세요.")
    return result


@dataclass
class Session:
    mode: str = "standalone"
    game_panels: str = "none"
    opened: bool = True
    selected: str = ""
    sequence: int = 0
    revision: int = 0
    library_revision: int = 0
    audio: str = "video"
    game_volume: int = 100
    video_volume: int = 100
    tab: str = "home"
    search_rows: dict = field(default_factory=dict)
    search_query: str = ""
    search_tab: str = ""
    comment_rows: list = field(default_factory=list)
    comment_sequence: int = -1
    tracks: dict = field(default_factory=dict)
    albums: dict = field(default_factory=dict)
    history: list = field(default_factory=list)
    saved: list = field(default_factory=list)
    liked: list = field(default_factory=list)
    lyrics: dict = field(default_factory=dict)
    queue: list = field(default_factory=list)
    queue_index: int = -1
    queue_album: str = ""
    queue_order: list = field(default_factory=list)
    shuffle: bool = False
    repeat: str = "off"
    refused: list = field(default_factory=list)
    focus: bool = False
    playing: bool = False
    resume_intent: bool = False
    menu_suspended: bool = False
    menu_resume_intent: bool = False
    player_status: str = ""
    position: int = 0
    duration: int = 0
    transport: dict = field(default_factory=lambda: {"serial":0,"sequence":0,"op":"","value":0})

    def configure(self, mode: str, game_panels: str) -> None:
        if (mode, game_panels) not in (("standalone", "none"), ("in-game", "single"), ("in-game", "dual")):
            raise ValueError("unsupported display policy")
        changed = (mode, game_panels) != (self.mode, self.game_panels)
        self.mode, self.game_panels = mode, game_panels
        if changed:
            self.opened = mode == "standalone"
            self._stop()
            self.revision += 1;self.library_revision+=1
            self.audio = "both" if mode == "in-game" else "video"
        if game_panels == "dual":
            self.opened = False
            self.selected = ""

    @property
    def available(self) -> bool:
        return self.mode == "standalone" or self.game_panels == "single"

    @property
    def video_panel(self) -> str | None:
        if not self.available or not self.opened:
            return None
        return "top" if self.mode == "standalone" else "lower"

    @property
    def input_policy(self) -> dict:
        return {"top_game": self.mode == "in-game", "pad_to_game": self.mode == "in-game",
                "tube_touch": self.opened and self.available and not self.menu_suspended, "video_panel": self.video_panel}

    @property
    def gains(self) -> dict:
        game = self.game_volume if self.mode == "in-game" and self.audio in ("game", "both") else 0
        video = self.video_volume if self.opened and self.available and self.audio in ("video", "both") else 0
        if self.mode == "in-game" and not self.opened:
            game = self.game_volume
        if self.menu_suspended:video=0
        return {"game": game, "video": video}

    def _require_panel(self):
        if not self.opened or not self.available or self.menu_suspended:
            raise ValueError("player panel unavailable")

    def menu_suspend(self, on: bool):
        """Trusted native UI only. Retain the exact player and playback queue."""
        if self.mode != "in-game" or not self.available or not self.opened:
            raise ValueError("single-screen owner session required")
        if self.menu_suspended == on:return
        self.menu_suspended=on
        if on:
            self.menu_resume_intent=bool(self.selected and self.resume_intent and self.selected not in self.refused)
            self.playing=False
            if self.selected:self._transport("pause")
        else:
            resume=self.menu_resume_intent and self.selected and self.selected not in self.refused
            self.menu_resume_intent=False
            self.resume_intent=bool(resume)
            if resume:self._transport("play")
        self.revision+=1

    def _transport(self, op, value=0):
        self.transport={"serial":self.transport["serial"]+1,"sequence":self.sequence,"op":op,"value":value}

    def _track(self, value) -> str:
        if isinstance(value, str):
            value = {"url":value}
        if not isinstance(value, dict) or not isinstance(value.get("url"), str):
            raise ValueError("영상 링크가 필요합니다.")
        url=value["url"]
        key=video_id(url)
        kind=value.get("kind") or ("music" if self.tab=="music" or urlparse(url).hostname=="music.youtube.com" else "shorts" if self.tab=="shorts" or "/shorts/" in url else "video")
        if kind not in KINDS:
            raise ValueError("invalid media kind")
        prior=self.tracks.get(key)
        found=self.search_rows.get(key)
        if found:
            value={**value,**found}
            kind=found["kind"]
        if prior and any(key in members for members in self.albums.values()):kind="music"
        title=value.get("title")
        if title:
            title=bounded_text(title)
        else:
            title=prior["title"] if prior else key
        if prior is None and len(self.tracks)>=MAX_TRACKS:
            raise ValueError("보관할 수 있는 영상 수를 초과했습니다.")
        # Counts are unknown unless supplied as local metadata. Never infer 0/1.
        views=value.get("views",prior.get("views") if prior else None)
        if views is not None and (type(views) is not int or views<0 or views>10**12):
            raise ValueError("invalid view count")
        self.tracks[key]={"id":key,"title":title,"kind":kind,"views":views}
        source=found or prior or value
        channel=source.get('channel','');thumb=source.get('thumb','')
        if isinstance(channel,str) and 0<len(channel)<=80:self.tracks[key]['channel']=''.join(c for c in channel if ord(c)>=32)
        if isinstance(thumb,str) and len(thumb)<=400 and urlparse(thumb).scheme=='https' and urlparse(thumb).hostname=='i.ytimg.com':self.tracks[key]['thumb']=thumb
        if found:self.tracks[key]["api_at"]=found["api_at"]
        elif prior and "api_at" in prior:self.tracks[key]["api_at"]=prior["api_at"]
        return key

    def _activate(self, index, autoplay=False):
        self._require_panel()
        if not 0<=index<len(self.queue):
            raise ValueError("재생할 곡이 없습니다.")
        self.queue_index=index
        self.selected=self.queue[index]
        self.sequence+=1
        self.comment_rows=[];self.comment_sequence=-1
        self.position=self.duration=0
        self.playing=False
        self.player_status="연결 중"
        self.resume_intent=bool(autoplay)
        if self.selected in self.history:self.history.remove(self.selected)
        self.history.insert(0,self.selected)
        del self.history[64:]

    def _stop(self):
        self.selected=""
        self.queue=[]
        self.comment_rows=[];self.comment_sequence=-1
        self.queue_order=[]
        self.queue_index=-1
        self.queue_album=""
        self.refused=[]
        self.shuffle=False
        self.repeat="off"
        self.focus=False
        self.playing=False
        self.resume_intent=False
        self.menu_suspended=False
        self.menu_resume_intent=False
        self.position=self.duration=0
        self.player_status=""
        self.sequence+=1

    def _next(self, delta, natural=False, after_error=False):
        size=len(self.queue)
        if size==0 or not 0<=self.queue_index<size:return False
        if natural and not after_error and self.selected not in self.refused and (self.repeat=="one" or self.repeat=="all" and size==1):
            self._activate(self.queue_index,True);return True
        for step in range(1,size+1):
            at=self.queue_index+delta*step
            if not 0<=at<size:
                if self.repeat!="all" or after_error:return False
                at%=size
            if at==self.queue_index:return False
            if self.queue[at] not in self.refused:
                self._activate(at,True);return True
        return False

    def _event(self,value):
        if not isinstance(value,dict) or type(value.get("sequence")) is not int:
            raise ValueError("invalid player event")
        if not self.selected or value["sequence"]!=self.sequence:
            return False
        kind=value.get("event")
        if kind=="position":
            p,d=value.get("position"),value.get("duration")
            if type(p) is not int or type(d) is not int or not 0<=p<=86400 or not 0<=d<=86400:
                raise ValueError("invalid position")
            if (p,d)==(self.position,self.duration):return False
            self.position,self.duration=p,d
        elif kind=="state":
            code=value.get("code")
            if type(code) is not int or code not in (-1,0,1,2,3,5):raise ValueError("invalid player state")
            # A late state event during the owner menu must not advance the
            # queue or overwrite transport intent captured before the pause.
            if self.menu_suspended:
                return False
            self.playing=code==1
            if code==1:self.resume_intent=True
            elif code in (0,2):self.resume_intent=False
            self.player_status={-1:"대기 중",0:"재생 완료",1:"재생 중",2:"일시 정지",3:"버퍼링 중",5:"재생 준비"}[code]
            if code==0 and self.selected not in self.refused:
                self._next(1,natural=True)
        elif kind=="error":
            code=value.get("code")
            if type(code) is not int or code not in (2,5,100,101,150,153):raise ValueError("invalid player error")
            self.playing=False
            self.resume_intent=False
            self.menu_resume_intent=False
            self.player_status="재생할 수 없습니다 ("+str(code)+")"
            if code in (100,101,150):
                if self.selected not in self.refused:self.refused.append(self.selected)
                if self.queue_album and not self.menu_suspended:self._next(1,natural=True,after_error=True)
        else:raise ValueError("unknown player event")
        return True

    def action(self, name: str, value=None) -> None:
        old_sequence=self.sequence
        if name == "open":
            if not self.available:
                raise ValueError("듀얼 화면 게임에서는 하단 영상 실행이 제한됩니다.")
            self.opened = True
        elif name == "close":
            self.opened = False
            self._stop()
        elif name == "load":
            self._require_panel()
            key=self._track(value)
            self.queue=[key];self.queue_order=[key]
            self.queue_album="";self.refused=[];self.shuffle=False
            self._activate(0,True)
        elif name == "stop":
            self._stop()
        elif name == "audio":
            if value not in ("game", "video", "both"):
                raise ValueError("invalid audio mode")
            if self.mode == "standalone" and value != "video":
                raise ValueError("no game audio in standalone mode")
            self.audio = value
        elif name in ("game_volume", "video_volume"):
            if type(value) is not int or not 0 <= value <= 100:
                raise ValueError("volume out of range")
            setattr(self, name, value)
        elif name == "tab":
            if value not in TABS:raise ValueError("invalid tab")
            self.tab = value
        elif name == "album_add":
            if not isinstance(value,dict):raise ValueError("invalid album")
            album=bounded_text(value.get("name"),48)
            key=video_id(str(value.get("id") or self.selected))
            if key not in self.tracks and key in self.search_rows:self._track({"url":key})
            if key not in self.tracks or self.tracks[key]["kind"]!="music":raise ValueError("뮤직 곡만 추가할 수 있습니다.")
            if album not in self.albums:
                if len(self.albums)>=MAX_ALBUMS:raise ValueError("앨범 한도 초과")
                self.albums[album]=[]
            if key not in self.albums[album]:
                if len(self.albums[album])>=MAX_SONGS:raise ValueError("앨범 곡 한도 초과")
                self.albums[album].append(key)
        elif name == "album_remove":
            if not isinstance(value,dict) or value.get("name") not in self.albums:raise ValueError("앨범을 선택하세요.")
            key=video_id(str(value.get("id")))
            if key in self.albums[value["name"]]:self.albums[value["name"]].remove(key)
        elif name == "album_play":
            self._require_panel()
            if not isinstance(value,dict) or value.get("name") not in self.albums:raise ValueError("앨범을 선택하세요.")
            order=list(self.albums[value["name"]])
            if not order:raise ValueError("빈 앨범입니다.")
            self.queue_order=list(order)
            self.shuffle=value.get("shuffle") is True
            if self.shuffle:random.shuffle(order)
            self.queue=order
            self.queue_album=value["name"];self.refused=[]
            key=value.get("id")
            if key is not None and key not in order:raise ValueError("앨범에 없는 곡입니다.")
            self._activate(order.index(key) if key in order else 0,True)
        elif name == "queue_select":
            self._require_panel()
            if type(value) is not int or not 0<=value<len(self.queue):raise ValueError("invalid track")
            # Explicit reselection starts a new official embed; it does not retry in background.
            key=self.queue[value]
            if key in self.refused:self.refused.remove(key)
            self._activate(value,True)
        elif name == "skip":
            self._require_panel()
            if type(value) is not int or value not in (-1,1):raise ValueError("invalid skip")
            self._next(value)
        elif name == "repeat":
            self.repeat={"off":"all","all":"one","one":"off"}[self.repeat]
        elif name == "shuffle":
            if self.selected and len(self.queue)>1:
                self.shuffle=not self.shuffle
                if self.shuffle:
                    others=[k for k in self.queue if k!=self.selected];random.shuffle(others);self.queue=[self.selected]+others
                else:self.queue=list(self.queue_order)
                self.queue_index=self.queue.index(self.selected)
        elif name in ("save","like"):
            key=video_id(str(value or self.selected))
            if key not in self.tracks:raise ValueError("영상이 없습니다.")
            target=self.saved if name=="save" else self.liked
            if key in target:target.remove(key)
            else:target.append(key)
        elif name == "lyrics":
            if not isinstance(value,dict):raise ValueError("invalid lyrics")
            key=video_id(str(value.get("id") or self.selected))
            if key not in self.tracks:raise ValueError("영상이 없습니다.")
            raw=value.get("text")
            if not isinstance(raw,str) or len(raw)>2400:raise ValueError("가사 길이를 확인하세요.")
            if raw.strip():self.lyrics[key]=raw
            else:self.lyrics.pop(key,None)
        elif name == "focus":
            self._require_panel()
            if type(value) is not bool:raise ValueError("invalid focus")
            self.focus=value
        elif name == "transport":
            self._require_panel()
            if not self.selected or self.selected in self.refused or not isinstance(value,dict):raise ValueError("재생할 영상이 없습니다.")
            op=value.get("op");v=value.get("value",0)
            if op not in ("play","pause","seek") or type(v) is not int or not 0<=v<=86400:raise ValueError("invalid transport")
            if op in ("play","pause"):self.resume_intent=op=="play"
            self._transport(op,v)
        elif name == "player_event":
            if not self._event(value):return
        else:raise ValueError("unknown action")
        self.revision += 1
        if self.sequence!=old_sequence or name in ('album_add','album_remove','save','like','lyrics'):self.library_revision+=1

    def library(self):
        return {k:getattr(self,k) for k in ("tracks","albums","history","saved","liked","lyrics")}

    def snapshot(self, known_library=None) -> dict:
        # Frequently polled playback and audio changes never copy the user's
        # potentially large local catalog again when its revision is unchanged.
        heavy={"tracks","albums","history","saved","liked","lyrics","search_rows","search_query","search_tab","comment_rows","comment_sequence"}
        data={k:deepcopy(v) for k,v in vars(self).items() if known_library!=self.library_revision or k not in heavy}
        return {**data, "available":self.available,"video_panel":self.video_panel,
                "input":self.input_policy,"gains":self.gains,"hardware_verified":False}
