"""Pure Tube-AIO Banana session contract, independent of the firmware and DRM."""
from __future__ import annotations
from dataclasses import dataclass, asdict
from urllib.parse import urlparse, parse_qs
import re

ID = re.compile(r"^[A-Za-z0-9_-]{11}$")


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
    elif host in ("youtube.com", "www.youtube.com", "m.youtube.com"):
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


@dataclass
class Session:
    mode: str = "standalone"  # set by trusted host, not an ordinary app command
    game_panels: str = "none"
    opened: bool = True
    selected: str = ""
    sequence: int = 0
    revision: int = 0
    audio: str = "video"
    game_volume: int = 100
    video_volume: int = 100
    tab: str = "home"

    def configure(self, mode: str, game_panels: str) -> None:
        if (mode, game_panels) not in (("standalone", "none"), ("in-game", "single"), ("in-game", "dual")):
            raise ValueError("unsupported display policy")
        changed = (mode, game_panels) != (self.mode, self.game_panels)
        self.mode, self.game_panels = mode, game_panels
        if changed:
            # A panel ownership change destroys the old playback instance.
            self.opened = mode == "standalone"
            self.selected = ""
            self.sequence += 1
            self.revision += 1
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
                "tube_touch": self.opened and self.available, "video_panel": self.video_panel}

    @property
    def gains(self) -> dict:
        game = self.game_volume if self.mode == "in-game" and self.audio in ("game", "both") else 0
        video = self.video_volume if self.opened and self.available and self.audio in ("video", "both") else 0
        # Closing the app must return game sound to its normal gain.
        if self.mode == "in-game" and not self.opened:
            game = self.game_volume
        return {"game": game, "video": video}

    def action(self, name: str, value=None) -> None:
        if name == "open":
            if not self.available:
                raise ValueError("듀얼 화면 게임에서는 하단 영상 실행이 제한됩니다.")
            self.opened = True
        elif name == "close":
            self.opened = False
            self.selected = ""
            self.sequence += 1
        elif name == "load":
            if not self.opened or not self.available:
                raise ValueError("player panel unavailable")
            self.selected = video_id(str(value))
            self.sequence += 1
        elif name == "stop":
            self.selected = ""
            self.sequence += 1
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
            if value not in ("home", "shorts", "saved", "history"):
                raise ValueError("invalid tab")
            self.tab = value
        else:
            raise ValueError("unknown action")
        self.revision += 1

    def snapshot(self) -> dict:
        return {**asdict(self), "available": self.available, "video_panel": self.video_panel,
                "input": self.input_policy, "gains": self.gains, "hardware_verified": False}
