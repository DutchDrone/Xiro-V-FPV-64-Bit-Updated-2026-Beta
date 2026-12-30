#!/usr/bin/env python3
"""
Mock XIRO Xplorer V for local loopback tests.

This process is test tooling only. It is not packaged in the Android app.
TCP and most UDP frames are SYNTHETIC and labeled as such. UDP :6800
emits checksum-valid 98-byte Dam Square test frames for the live decoder.

Default bind addresses keep camera and repeater on different loopback IPs
so both can use HTTP port 80 when the process has permission:
  camera   127.0.0.1
  repeater 127.0.0.2
  flight   127.0.0.1  (HTTP index.htm, TCP 6666/6662/6660; TCP 7088 closed)
"""

from __future__ import annotations

import argparse
import datetime
import json
import math
import os
import socket
import struct
import subprocess
import sys
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import parse_qs, urlparse

ROOT = Path(__file__).resolve().parent
FIXTURES = ROOT / "fixtures"

# Minimal 1x1 JPEG
MINI_JPEG = bytes.fromhex(
    "ffd8ffe000104a46494600010100000100010000"
    "ffdb004300080606070605080707070909080a0c140d0c0b0b0c1912130f141d1a1f1e1d1a1c1c"
    "20242e2720222c231c1c2837292c30313434341f27393d38323c2e333432"
    "ffdb0043010909090c0b0c180d0d1832211c213232323232323232323232323232323232323232"
    "32323232323232323232323232323232323232323232323232323232323232"
    "ffc00011080001000103011100021100031101"
    "ffc40014000100000000000000000000000000000008"
    "ffc40014100100000000000000000000000000000000"
    "ffda000c03010002110311003f00bf8000ffd9"
)


def xml_function(cmd, status="0", value=None, string=None, extra=""):
    parts = [
        '<?xml version="1.0" encoding="UTF-8" ?>',
        "<Function>",
        "<Cmd>%s</Cmd>" % cmd,
        "<Status>%s</Status>" % status,
    ]
    if value is not None:
        parts.append("<Value>%s</Value>" % value)
    if string is not None:
        parts.append("<String>%s</String>" % string)
    if extra:
        parts.append(extra)
    parts.append("</Function>")
    return "\n".join(parts)


VERIFIED_COMMANDS = [
    1001, 1002, 1003, 2016, 2017, 2018, 2001, 2002, 2003, 2004, 2005,
    2030, 2031, 2032, 2033, 2034, 2035, 2036, 3080, 3081, 1020,
    2006, 2007, 2008, 2009, 2010, 2011, 2012, 2013, 2014, 2015,
    3001, 3002, 3003, 3004, 3005, 3006, 3007, 3008, 3009, 3010, 3011,
    3012, 3013, 3014, 3015, 3016, 3017, 3018, 3019,
    3021, 3022, 3023, 3024, 3025, 3026, 3028,
    4001, 4002, 4003, 4004,
]

FIRMWARE = "UG3300_C_FW_4.9.1_150827_H"
RTSP_DATE = "Wed, Dec 31 1969 23:59:59 GMT"

FC_ROOT_HTML = """<html>
<head>
<meta http-equiv="Content-Type" content="text/html">
<meta http-equiv="Pragma" content="no-cache">
<meta HTTP-equiv="Cache-Control" content="no-cache">
<meta HTTP-EQUIV="Expires" CONTENT="Mon, 01 Jan 1990 00:00:01 GMT">
<meta http-equiv="refresh" content="0; url=index.htm">
<title>XIRO</title>
</head>
</html>
"""

FC_INDEX_HTML = """<html>
<head><title>XIRO</title></head>
<body>
<h1>XIRO</h1>
<p>Virtual flightcontroller index.htm for loopback tests. Not a real ZeroTech UI dump.</p>
</body>
</html>
"""

CAMERA_ROOT_HTML = """<html>
<body>
<div id=folderlabel>folder</div>
<div id=folder></div>
<div id=body>
<table cellpadding=5>
<th>Filename
<th>Filesize
<th>Filetime
<tr><td><a href="/DCIM"><b>DCIM</b></a><td align=center><i>folder</i><td align=right>2017/07/10 09:30:10
<tr><td colspan="4"><hr size=1 noshade align=top></td></tr></table>
<form name=frm action="" method=post enctype="multipart/form-data"><input name=fileupload1 size=70 type=file><br/><input name=upbtn type=submit value="Upload files"></form></div>
</body>
</html>
"""


def xml_3002():
    body = ['<?xml version="1.0" encoding="UTF-8" ?>', "<Function>"]
    for cmd in VERIFIED_COMMANDS:
        body.append("<Cmd>%d</Cmd>" % cmd)
    body.append("</Function>")
    return "\n".join(body)


def max_record_seconds():
    try:
        bitrate = int(STATE.get("movie_bitrate", "800") or 800)
    except (TypeError, ValueError):
        bitrate = 800
    if bitrate <= 0:
        bitrate = 800
    return max(60, int(3600 * 800 / bitrate))


def xml_3014():
    pairs = [
        (1002, 0), (2016, 0), (2002, int(STATE.get("movie_size", 0))), (2003, 0), (2004, 0), (2005, 6),
        (2030, int(STATE.get("iso", 0))), (2031, int(STATE.get("digital_zoom", 0))),
        (2032, int(STATE.get("wb", 0))), (2033, int(STATE.get("sharpness", 0))),
        (2034, int(STATE.get("metering", 1))), (2035, int(STATE.get("burst", 0))), (2036, 0),
        (3080, int(STATE.get("anti_flicker", 1))), (1020, int(STATE.get("photo_format", 2))),
        (2006, 0), (2007, 0), (2008, 0), (2009, max_record_seconds()),
        (2010, int(STATE.get("live_size", 3))), (2011, 0), (2012, 0), (3007, 0), (3008, 0), (3009, 1),
    ]
    body = ['<?xml version="1.0" encoding="UTF-8" ?>', "<Function>"]
    for cmd, status in pairs:
        body.append("<Cmd>%d</Cmd>" % cmd)
        body.append("<Status>%d</Status>" % status)
    body.append("</Function>")
    return "\n".join(body)


def xml_3015():
    files = [
        ("2014_0101_000202_003.MOV", "A:\\DCIM\\MOVIE\\2014_0101_000202_003.MOV", 351035857, "1143013554", "2014/01/01 00:05:36"),
        ("2017_1016_163455_003.MOV", "A:\\DCIM\\MOVIE\\2017_1016_163455_003.MOV", 245440289, "1263568044", "2017/10/16 16:37:24"),
        ("2017_1016_170911_004.MOV", "A:\\DCIM\\MOVIE\\2017_1016_170911_004.MOV", 141254013, "1263569234", "2017/10/16 17:10:36"),
        ("2017_1016_171111_005.MOV", "A:\\DCIM\\MOVIE\\2017_1016_171111_005.MOV", 90979033, "1263569281", "2017/10/16 17:12:02"),
    ]
    with FAULT_LOCK:
        large = FAULT.get("file_list") == "large"
    if large:
        for i in range(250):
            name = "CLIP_%03d.MOV" % i
            files.append((name, "A:\\DCIM\\MOVIE\\%s" % name, 1000 + i, str(1143013554 + i), "2026/12/25 10:00:00"))
    parts = ['<?xml version="1.0" encoding="UTF-8" ?>', "<LIST>"]
    for name, fpath, size, timecode, time in files:
        fixture = FIXTURES / name
        listed = fixture.stat().st_size if fixture.exists() else size
        parts.append("<ALLFile><File>")
        parts.append("<NAME>%s</NAME>" % name)
        parts.append("<FPATH>%s</FPATH>" % fpath)
        parts.append("<SIZE>%d</SIZE>" % listed)
        parts.append("<TIMECODE>%s</TIMECODE>" % timecode)
        parts.append("<TIME>%s</TIME>" % time)
        parts.append("<ATTR>32</ATTR></File>")
        parts.append("</ALLFile>")
    parts.append("</LIST>")
    return "\n".join(parts)


def fault_snapshot():
    with FAULT_LOCK:
        return dict(FAULT)


def reset_faults():
    with FAULT_LOCK:
        FAULT.update({
            "status_cmd": None,
            "status": None,
            "slow_ms": 0,
            "fail_2015_stop": False,
            "file_list": "default",
            "drop_download": False,
            "etag": '"mov-v1"',
            "last_modified": "Fri, 25 Dec 2026 08:00:00 GMT",
            "rtsp_udp": "normal",
            "rtsp_rtp": "normal",
            "udp6800": "normal",
            "battery_pct": 44,
        })
    global DRAIN_SEQ
    with DRAIN_LOCK:
        DRAIN_SEQ = 0


def log_cmd(cmd, par, string):
    with CMD_LOG_LOCK:
        CMD_LOG.append({"cmd": cmd, "par": par, "str": string, "t": time.time()})


def cmd_log_snapshot():
    with CMD_LOG_LOCK:
        return list(CMD_LOG)


def fixture_size(name):
    path = FIXTURES / name
    return path.stat().st_size if path.exists() else 0


def ensure_fixtures():
    FIXTURES.mkdir(parents=True, exist_ok=True)
    jpg = FIXTURES / "FILE0001.JPG"
    jpg.write_bytes(MINI_JPEG)
    mp4 = FIXTURES / "FILE0002.MP4"
    if not mp4.exists() or mp4.stat().st_size < 32:
        try:
            subprocess.check_call(
                [
                    "ffmpeg", "-y", "-f", "lavfi", "-i", "testsrc=duration=1:size=320x240:rate=10",
                    "-pix_fmt", "yuv420p", str(mp4),
                ],
                stdout=subprocess.DEVNULL,
                stderr=subprocess.DEVNULL,
            )
        except Exception:
            mp4.write_bytes(b"SYNTHETIC-MP4-PLACEHOLDER")
    for name in (
        "2014_0101_000202_003.MOV",
        "2017_1016_163455_003.MOV",
        "2017_1016_170911_004.MOV",
        "2017_1016_171111_005.MOV",
    ):
        mov = FIXTURES / name
        if not mov.exists():
            mov.write_bytes(b"SYNTHETIC-MOV-PLACEHOLDER-" + name.encode("ascii"))
    hj = FIXTURES / "synthetic_flight.hj"
    hj.write_bytes(build_synthetic_hj())
    return hj


# Anonymized Dam Square vectors only. Never real user GPS.
DAM_LAT = 52.37310
DAM_LON = 4.89250
HOME_LAT = 52.37280
HOME_LON = 4.89960
MUX_SLOTS = {
    1: (1.07925, 0.86785),
    2: (-83.5, 57.5),
    3: (0.0088, 0.0),
    4: (0.0, 0.0),
    5: (1.0, 1.0),
}


def udp6800_frame(seq):
    """Valid 98-byte UDP 6800 flight-state frame with Dam Square synthetic coords."""
    now = datetime.datetime.now(datetime.timezone.utc)
    mux = (int(now.timestamp()) // 3) % 5 + 1  # mux cycles 1..5 every 3 s
    buf = bytearray(98)
    buf[0] = 0x0A
    buf[1] = 0x62
    buf[2] = 0x01
    struct.pack_into("<f", buf, 3, DAM_LAT)
    struct.pack_into("<f", buf, 7, DAM_LON)
    if now.second % 3 == 0:
        mux_a, mux_b = MUX_SLOTS[mux]
    else:
        mux_a, mux_b = HOME_LON, HOME_LAT  # lon first, lat second
    struct.pack_into("<f", buf, 11, mux_a)
    struct.pack_into("<f", buf, 15, mux_b)
    heading_deg = -178.02
    struct.pack_into("<f", buf, 19, math.radians(heading_deg))
    buf[23] = 5
    buf[24] = (now.year - 2000) & 0xFF
    buf[25] = now.month
    buf[26] = now.day
    buf[27] = now.hour
    buf[28] = now.minute
    buf[29] = now.second
    # Sweep RC channels around the verified ×10 scale. Dam Square coords only.
    phase = (seq % 40) / 40.0
    ch = [
        150 + int(40 * math.sin(phase * 2 * math.pi)),
        150 + int(40 * math.sin(phase * 2 * math.pi + 1.2)),
        150 + int(40 * math.cos(phase * 2 * math.pi)),
        149 + int(35 * math.sin(phase * 2 * math.pi + 0.4)),
    ]
    out = [
        max(135, min(165, ch[0])),
        max(135, min(165, ch[1])),
        max(138, min(170, ch[2])),
    ]
    for i, value in enumerate(ch):
        buf[31 + i] = max(110, min(193, value))
    for i, value in enumerate(out):
        buf[35 + i] = value
    buf[43] = mux
    with FAULT_LOCK:
        battery = int(FAULT.get("battery_pct", 44))
        udp_mode = FAULT.get("udp6800", "normal")
    if udp_mode == "drain":
        global DRAIN_SEQ
        with DRAIN_LOCK:
            battery = max(15, 100 - DRAIN_SEQ)
            DRAIN_SEQ += 1
    buf[52] = max(0, min(255, battery))  # candidate battery %, Capture 3 idle value
    buf[54] = 1 if (int(now.timestamp()) // 8) % 2 else 3
    buf[69] = 12 if now.second % 2 == 0 else 13
    buf[70] = 9  # b[69..70] u16 LE candidate, Capture 4
    buf[74] = 11 if seq % 25 == 0 else 0
    buf[82] = (-1, 0, 1)[seq % 3] & 0xFF
    buf[83] = (29, 5, 4, 3)[(int(now.timestamp()) // 3) % 4]  # independent of b[54]
    buf[84] = 0
    buf[92] = (-1, 0, 1)[(seq // 2) % 3] & 0xFF
    struct.pack_into("<h", buf, 86, int(round(heading_deg * 100)))
    buf[97] = sum(buf[:97]) & 0xFF
    return bytes(buf)


def synthetic_payload(length, seq, kind):
    """Clearly labeled synthetic frame. Not a real XIRO protocol layout."""
    buf = bytearray(length)
    label = b"SYNTHETIC"
    buf[0] = 0x53  # 'S' marker for tooling, not a claimed sync byte
    copy = min(len(label), max(0, length - 2))
    if copy:
        buf[1:1 + copy] = label[:copy]
    if length > 12:
        buf[12] = kind & 0xFF
    if length > 13:
        buf[13] = seq & 0xFF
    if length >= 2:
        buf[-1] = sum(buf[:-1]) & 0xFF
    return bytes(buf)


def build_synthetic_hj():
    # Hypothesis layout only: 1 prefix byte + N records of 99 bytes.
    out = bytearray([0x00])
    for i in range(4):
        rec = bytearray(99)
        rec[0] = 0x11
        payload = synthetic_payload(98, i, 98)
        rec[1:] = payload
        out.extend(rec)
    return bytes(out)


class Stats:
    def __init__(self):
        self.lock = threading.Lock()
        self.tcp_app_bytes = {}
        self.udp_app_bytes = {}
        self.http_hits = 0
        self.rtsp_play = 0
        self.rtsp_pause = 0

    def add_tcp(self, port, n):
        with self.lock:
            self.tcp_app_bytes[str(port)] = self.tcp_app_bytes.get(str(port), 0) + n

    def add_udp(self, port, n):
        with self.lock:
            self.udp_app_bytes[str(port)] = self.udp_app_bytes.get(str(port), 0) + n

    def add_rtsp(self, method):
        with self.lock:
            if method == "PLAY":
                self.rtsp_play += 1
            elif method == "PAUSE":
                self.rtsp_pause += 1

    def snapshot(self):
        with self.lock:
            return {
                "http_hits": self.http_hits,
                "rtsp_play": self.rtsp_play,
                "rtsp_pause": self.rtsp_pause,
                "tcp_application_bytes_received": dict(self.tcp_app_bytes),
                "udp_application_bytes_received": dict(self.udp_app_bytes),
                "tcp_application_bytes_total": sum(self.tcp_app_bytes.values()),
                "udp_application_bytes_total": sum(self.udp_app_bytes.values()),
            }


STATS = Stats()
FAULT_LOCK = threading.Lock()
FAULT = {
    "status_cmd": None,
    "status": None,
    "slow_ms": 0,
    "fail_2015_stop": False,
    "file_list": "default",
    "drop_download": False,
    "etag": '"mov-v1"',
    "last_modified": "Fri, 25 Dec 2026 08:00:00 GMT",
    "rtsp_udp": "normal",
    "rtsp_rtp": "normal",
    "udp6800": "normal",
    "battery_pct": 44,
}
CMD_LOG = []
CMD_LOG_LOCK = threading.Lock()
DRAIN_SEQ = 0
DRAIN_LOCK = threading.Lock()
STATE = {
    "recording": False,
    "mode": "1",
    "date": "2026-12-25",
    "time": "08:00:00",
    "live_size": "3",
    "liveview": "1",
    "movie_size": "0",
    "photo_size": "0",
    "live_bitrate": "800",
    "movie_bitrate": "800",
    "digital_zoom": "0",
    "anti_flicker": "1",
    "iso": "0",
    "wb": "0",
    "sharpness": "0",
    "metering": "1",
    "burst": "0",
    "photo_format": "2",
}


class CameraHandler(BaseHTTPRequestHandler):
    server_version = "XIRO-Virtual-Novatek/1.1"

    def log_message(self, fmt, *args):
        sys.stderr.write("[camera-http] " + (fmt % args) + "\n")

    def do_GET(self):
        STATS.http_hits += 1
        parsed = urlparse(self.path)
        qs = parse_qs(parsed.query)
        path = parsed.path

        if path in ("/", "/index.html") and "cmd" not in qs:
            self._send(200, "text/html", CAMERA_ROOT_HTML.encode("utf-8"))
            return
        if path == "/virtual/stats":
            snap = STATS.snapshot()
            snap["fault"] = fault_snapshot()
            snap["cmd_log"] = cmd_log_snapshot()[-80:]
            self._send(200, "application/json", json.dumps(snap).encode())
            return
        if path == "/virtual/cmdlog":
            self._send(200, "application/json", json.dumps(cmd_log_snapshot()).encode())
            return
        if path == "/virtual/fault":
            if qs.get("reset", ["0"])[0] in ("1", "true", "yes"):
                reset_faults()
            with FAULT_LOCK:
                if "status_cmd" in qs:
                    raw = qs["status_cmd"][0]
                    FAULT["status_cmd"] = int(raw) if raw not in ("", "none") else None
                if "status" in qs:
                    FAULT["status"] = qs["status"][0]
                if "slow_ms" in qs:
                    FAULT["slow_ms"] = int(qs["slow_ms"][0])
                if "fail_2015_stop" in qs:
                    FAULT["fail_2015_stop"] = qs["fail_2015_stop"][0] in ("1", "true", "yes")
                if "file_list" in qs:
                    FAULT["file_list"] = qs["file_list"][0]
                if "drop_download" in qs:
                    FAULT["drop_download"] = qs["drop_download"][0] in ("1", "true", "yes")
                if "etag" in qs:
                    FAULT["etag"] = qs["etag"][0]
                if "rtsp_udp" in qs:
                    FAULT["rtsp_udp"] = qs["rtsp_udp"][0]
                if "rtsp_rtp" in qs:
                    FAULT["rtsp_rtp"] = qs["rtsp_rtp"][0]
                if "udp6800" in qs:
                    FAULT["udp6800"] = qs["udp6800"][0]
                if "battery_pct" in qs:
                    FAULT["battery_pct"] = int(qs["battery_pct"][0])
            self._send(200, "application/json", json.dumps(fault_snapshot()).encode())
            return
        if path.startswith("/DCIM/PHOTO/"):
            name = path.rsplit("/", 1)[-1]
            data = (FIXTURES / name).read_bytes() if (FIXTURES / name).exists() else MINI_JPEG
            ctype = "image/jpeg"
            if "cmd" in qs and qs["cmd"][0] in ("4001", "4002"):
                data = MINI_JPEG
            self._send(200, ctype, data)
            return
        if path.startswith("/DCIM/MOVIE/"):
            name = path.rsplit("/", 1)[-1]
            file_path = FIXTURES / name
            data = file_path.read_bytes() if file_path.exists() else b"SYNTHETIC"
            self._send_movie(data)
            return

        cmd = qs.get("cmd", [None])[0]
        par = qs.get("par", [None])[0]
        string = qs.get("str", [None])[0]
        if cmd is None:
            self._send(404, "text/plain", b"missing cmd\n")
            return
        fault = fault_snapshot()
        if fault.get("slow_ms"):
            time.sleep(max(0, int(fault["slow_ms"])) / 1000.0)
        log_cmd(int(cmd), par, string)
        if fault.get("status_cmd") == int(cmd) and fault.get("status") is not None:
            body = xml_function(int(cmd), status=str(fault["status"]))
            self._send(200, "text/xml", body.encode("utf-8"))
            return
        body = self._handle_cmd(int(cmd), par, string)
        self._send(200, "text/xml", body.encode("utf-8"))

    def _handle_cmd(self, cmd, par, string):
        if cmd == 3002:
            return xml_3002()
        if cmd == 3012:
            return xml_function(3012, string=FIRMWARE)
        if cmd == 3014:
            return xml_3014()
        if cmd == 3015:
            return xml_3015()
        if cmd == 3017:
            return xml_function(3017, value="7131168768")
        if cmd == 1003:
            return xml_function(1003, value="1958")
        if cmd == 3019:
            # Live Xplorer V log: Value=1 (medium). Not a flight-battery percentage.
            return xml_function(3019, value="1")
        if cmd == 3005:
            if string:
                STATE["date"] = string
            return xml_function(3005, string=STATE["date"])
        if cmd == 3006:
            if string:
                STATE["time"] = string
            return xml_function(3006, string=STATE["time"])
        if cmd == 3016:
            return xml_function(3016)
        if cmd == 3010:
            if par == "1":
                return xml_function(3010, status="0")
            return xml_function(3010, status="-1")
        if cmd == 1001:
            return xml_function(1001, value="0")
        if cmd == 2001:
            STATE["recording"] = par == "1"
            return xml_function(2001, value="1" if STATE["recording"] else "0")
        if cmd == 2015:
            fault = fault_snapshot()
            if par == "0" and fault.get("fail_2015_stop"):
                return xml_function(2015, status="-1")
            if par is not None:
                STATE["liveview"] = par
            return xml_function(2015, value=STATE.get("liveview", "1"))
        if cmd == 2017:
            if not STATE.get("recording"):
                return xml_function(2017, status="-13")
            return xml_function(2017, value="0")
        if cmd in (2030, 2031, 2032, 2033, 2034, 2035, 1020, 3080):
            key = {
                2030: "iso",
                2031: "digital_zoom",
                2032: "wb",
                2033: "sharpness",
                2034: "metering",
                2035: "burst",
                1020: "photo_format",
                3080: "anti_flicker",
            }[cmd]
            if par is not None:
                STATE[key] = par
            return xml_function(cmd, value=STATE.get(key, "0"))
        if cmd == 3001:
            if par is not None:
                STATE["mode"] = par
            return xml_function(3001, value=STATE["mode"])
        if cmd in (2023, 2025):
            return xml_function(cmd, status="-256")
        if cmd == 2013:
            if string:
                STATE["movie_bitrate"] = string
                return xml_function(2013, string=STATE["movie_bitrate"])
            if par is not None:
                return xml_function(2013, status="-256")
            return xml_function(2013, string=STATE.get("movie_bitrate", "800"))
        if cmd == 2009:
            return xml_function(2009, value=str(max_record_seconds()))
        if cmd == 2014:
            if string:
                STATE["live_bitrate"] = string
                return xml_function(2014, string=STATE["live_bitrate"])
            if par is not None:
                return xml_function(2014, status="-256")
            return xml_function(2014, string=STATE.get("live_bitrate", "800"))
        if cmd == 2010:
            if par is not None:
                STATE["live_size"] = par
            return xml_function(2010, value=STATE.get("live_size", "3"))
        if cmd in (2002, 1002, 2004, 2005, 2016):
            if cmd == 2002 and par is not None:
                STATE["movie_size"] = par
            if cmd == 1002 and par is not None:
                STATE["photo_size"] = par
            current = {
                2002: STATE.get("movie_size", "0"),
                1002: STATE.get("photo_size", "0"),
            }.get(cmd, par or "0")
            return xml_function(cmd, value=par or current)
        if cmd in (4001, 4002):
            return xml_function(cmd, value="0")
        if cmd in VERIFIED_COMMANDS:
            return xml_function(cmd, value=par or "0")
        return xml_function(cmd, status="-256")

    def _send(self, code, ctype, data, extra_headers=None):
        self.send_response(code)
        self.send_header("Content-Type", ctype)
        self.send_header("Content-Length", str(len(data)))
        if extra_headers:
            for key, value in extra_headers.items():
                self.send_header(key, value)
        self.end_headers()
        self.wfile.write(data)

    def _send_movie(self, data):
        fault = fault_snapshot()
        etag = fault.get("etag") or '"mov-v1"'
        last_modified = fault.get("last_modified") or "Fri, 25 Dec 2026 08:00:00 GMT"
        headers = {
            "Accept-Ranges": "bytes",
            "ETag": etag,
            "Last-Modified": last_modified,
        }
        start = 0
        end = max(0, len(data) - 1)
        code = 200
        range_header = self.headers.get("Range")
        if_range = self.headers.get("If-Range")
        if range_header and range_header.startswith("bytes=") and (not if_range or if_range == etag):
            spec = range_header.split("=", 1)[1]
            left, _, right = spec.partition("-")
            try:
                start = int(left) if left else 0
                end = int(right) if right else (len(data) - 1)
            except ValueError:
                start, end = 0, len(data) - 1
            if start >= len(data) or start < 0:
                self.send_response(416)
                self.send_header("Content-Range", "bytes */%d" % len(data))
                self.send_header("ETag", etag)
                self.end_headers()
                return
            end = min(end, len(data) - 1)
            code = 206
            headers["Content-Range"] = "bytes %d-%d/%d" % (start, end, len(data))
        body = data[start:end + 1]
        if fault.get("drop_download"):
            self.send_response(code)
            self.send_header("Content-Type", "video/mp4")
            self.send_header("Content-Length", str(len(body)))
            for key, value in headers.items():
                self.send_header(key, value)
            self.end_headers()
            cut = max(1, len(body) // 3)
            try:
                self.wfile.write(body[:cut])
                self.wfile.flush()
            except OSError:
                pass
            try:
                self.connection.close()
            except OSError:
                pass
            return
        self._send(code, "video/mp4", body, extra_headers=headers)


class FlightHandler(BaseHTTPRequestHandler):
    server_version = "XIRO-Virtual-FC/1.2"

    def log_message(self, fmt, *args):
        sys.stderr.write("[flight-http] " + (fmt % args) + "\n")

    def do_GET(self):
        STATS.http_hits += 1
        parsed = urlparse(self.path)
        if parsed.path in ("/", "/index.html"):
            self._send(200, "text/html", FC_ROOT_HTML.encode("utf-8"))
            return
        if parsed.path == "/index.htm":
            self._send(200, "text/html", FC_INDEX_HTML.encode("utf-8"))
            return
        self._send(404, "text/plain", b"not found\n")

    def _send(self, code, ctype, data):
        self.send_response(code)
        self.send_header("Content-Type", ctype)
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)


class RepeaterHandler(BaseHTTPRequestHandler):
    server_version = "XIRO-Virtual-Repeater/1.1"

    def log_message(self, fmt, *args):
        sys.stderr.write("[repeater-http] " + (fmt % args) + "\n")

    def do_GET(self):
        parsed = urlparse(self.path)
        if parsed.path in ("/", "/index.html"):
            body = b"XIRO virtual range extender (loopback mock)\n"
            self.send_response(200)
            self.send_header("Content-Type", "text/plain")
            self.send_header("Content-Length", str(len(body)))
            self.end_headers()
            self.wfile.write(body)
            return
        if parsed.path == "/get_xplorer_4k_zhongji_version.json":
            body = b"not found\n"
            self.send_response(404)
            self.send_header("Content-Type", "text/plain")
            self.send_header("Content-Length", str(len(body)))
            self.end_headers()
            self.wfile.write(body)
            return
        self.send_response(404)
        self.end_headers()


def serve_http(handler, host, port):
    httpd = ThreadingHTTPServer((host, port), handler)
    thread = threading.Thread(target=httpd.serve_forever, daemon=True)
    thread.start()
    return httpd


def tcp_telemetry_server(host, port, frame_len, stop):
    sock = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
    sock.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    sock.bind((host, port))
    sock.listen(8)
    sock.settimeout(0.5)
    seq = 0
    clients = []  # (socket, connected_at)
    print("[tcp] synthetic telemetry on %s:%d frame=%d" % (host, port, frame_len), flush=True)
    try:
        while not stop.is_set():
            try:
                client, addr = sock.accept()
                client.settimeout(0.2)
                clients.append((client, time.time()))
                print("[tcp] %s connected to %d" % (addr, port), flush=True)
            except socket.timeout:
                pass
            alive = []
            for client, connected_at in clients:
                if port == 6660 and (time.time() - connected_at) >= 5.1:
                    try:
                        client.close()
                    except OSError:
                        pass
                    print("[tcp] 6660 peer close after ~5.1 s", flush=True)
                    continue
                try:
                    data = client.recv(4096)
                    if data:
                        STATS.add_tcp(port, len(data))
                    elif data == b"":
                        client.close()
                        continue
                except socket.timeout:
                    pass
                except OSError:
                    try:
                        client.close()
                    except OSError:
                        pass
                    continue
                try:
                    frame = synthetic_payload(frame_len, seq, frame_len)
                    client.sendall(frame)
                    alive.append((client, connected_at))
                except OSError:
                    try:
                        client.close()
                    except OSError:
                        pass
            clients = alive
            seq += 1
            time.sleep(0.25)
    finally:
        for client, _connected_at in clients:
            try:
                client.close()
            except OSError:
                pass
        sock.close()


def udp_telemetry_server(host, dest_port, frame_len, stop):
    """Send unsolicited datagrams to the listener bind port. Do not occupy that port."""
    sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    sock.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    sock.bind((host, 0))
    sock.settimeout(0.01)
    seq = 0
    print("[udp] synthetic telemetry from %s -> dest port %d" % (host, dest_port), flush=True)
    try:
        while not stop.is_set():
            try:
                data, addr = sock.recvfrom(4096)
                if data:
                    STATS.add_udp(dest_port, len(data))
            except socket.timeout:
                pass
            if dest_port == 6800:
                frame = udp6800_frame(seq)
                mode = fault_snapshot().get("udp6800", "normal")
                if mode == "corrupt":
                    broken = bytearray(frame)
                    broken[40] = broken[40] ^ 0x01
                    frame = bytes(broken)
                elif mode == "trunc":
                    frame = frame[:40]
                elif mode == "oversize":
                    frame = frame + (b"\x00" * 20)
            else:
                frame = synthetic_payload(frame_len, seq, frame_len)
            try:
                sock.sendto(frame, ("127.0.0.1", dest_port))
            except OSError:
                pass
            seq += 1
            time.sleep(0.2 if dest_port == 6800 else 0.3)
    finally:
        sock.close()


class RtspServer:
    def __init__(self, host, port):
        self.host = host
        self.port = port
        self.stop = threading.Event()
        self.sock = None
        self.ffmpeg = None
        self._tcp_rtp_stop = threading.Event()
        self._tcp_session = False

    def start(self):
        self.sock = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
        self.sock.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
        self.sock.bind((self.host, self.port))
        self.sock.listen(8)
        self.sock.settimeout(0.5)
        threading.Thread(target=self._loop, daemon=True).start()
        print("[rtsp] listening on rtsp://%s:%d/xxx.mov" % (self.host, self.port), flush=True)

    def close(self):
        self.stop.set()
        if self.ffmpeg is not None:
            self.ffmpeg.terminate()
        if self.sock is not None:
            self.sock.close()

    def _loop(self):
        while not self.stop.is_set():
            try:
                client, addr = self.sock.accept()
            except socket.timeout:
                continue
            except OSError:
                break
            threading.Thread(target=self._client, args=(client, addr), daemon=True).start()

    def _client(self, client, addr):
        client.settimeout(5)
        buf = b""
        session = "1"
        tcp_session = False
        self._tcp_session = False
        try:
            while not self.stop.is_set():
                try:
                    chunk = client.recv(4096)
                except socket.timeout:
                    continue
                if not chunk:
                    break
                buf += chunk
                while b"\r\n\r\n" in buf:
                    raw, buf = buf.split(b"\r\n\r\n", 1)
                    text = raw.decode("ascii", "replace")
                    lines = text.split("\r\n")
                    request = lines[0]
                    headers = {}
                    for line in lines[1:]:
                        if ":" in line:
                            k, v = line.split(":", 1)
                            headers[k.strip().lower()] = v.strip()
                    cseq = headers.get("cseq", "1")
                    method = request.split(" ", 1)[0]
                    if method in ("PLAY", "PAUSE"):
                        STATS.add_rtsp(method)
                    if method == "OPTIONS":
                        resp = (
                            "RTSP/1.0 200 OK\r\nCSeq: %s\r\n"
                            "Date: %s\r\n"
                            "Public: OPTIONS, DESCRIBE, SETUP, TEARDOWN, PLAY, PAUSE, GET_PARAMETER, SET_PARAMETER\r\n"
                            "Server: XIRO-Virtual\r\n\r\n" % (cseq, RTSP_DATE)
                        )
                        client.sendall(resp.encode())
                    elif method == "DESCRIBE":
                        try:
                            live_kbps = int(STATE.get("live_bitrate", "800") or 800)
                        except (TypeError, ValueError):
                            live_kbps = 800
                        as_kbps = max(1, live_kbps * 8)
                        sdp = (
                            "v=0\r\n"
                            "o=- 421467000 1 IN IP4 0.0.0.0\r\n"
                            "s=H.264 Video, streamed by the LIVE555 Media Server\r\n"
                            "i=xxx.mov\r\n"
                            "t=0 0\r\n"
                            "a=tool:LIVE555 Streaming Media v2013.07.03\r\n"
                            "a=type:broadcast\r\n"
                            "a=control:*\r\n"
                            "a=range:npt=0-\r\n"
                            "m=video 0 RTP/AVP 96\r\n"
                            "c=IN IP4 0.0.0.0\r\n"
                            "b=AS:%d\r\n" % as_kbps
                            + "a=rtpmap:96 H264/90000\r\n"
                            "a=fmtp:96 packetization-mode=1;profile-level-id=4D001F;sprop-parameter-sets=Z00AH42kBQF/ywBA,aO48gA==\r\n"
                            "a=control:track1\r\n"
                        )
                        resp = (
                            "RTSP/1.0 200 OK\r\nCSeq: %s\r\n"
                            "Date: %s\r\n"
                            "Content-Base: rtsp://%s/xxx.mov/\r\n"
                            "Content-Type: application/sdp\r\n"
                            "Content-Length: %d\r\n\r\n%s" % (cseq, RTSP_DATE, self.host, len(sdp), sdp)
                        )
                        client.sendall(resp.encode())
                    elif method == "SETUP":
                        transport = headers.get("transport", "")
                        use_tcp = "TCP" in transport.upper() or "interleaved" in transport.lower()
                        client_port = None
                        for part in transport.split(";"):
                            if part.startswith("client_port="):
                                client_port = int(part.split("=", 1)[1].split("-", 1)[0])
                        if use_tcp:
                            resp = (
                                "RTSP/1.0 200 OK\r\nCSeq: %s\r\n"
                                "Transport: RTP/AVP/TCP;unicast;interleaved=0-1\r\n"
                                "Session: %s\r\n\r\n" % (cseq, session)
                            )
                            client.sendall(resp.encode())
                            tcp_session = True
                        else:
                            resp = (
                                "RTSP/1.0 200 OK\r\nCSeq: %s\r\n"
                                "Transport: RTP/AVP;unicast;client_port=%s;server_port=20000-20001\r\n"
                                "Session: %s\r\n\r\n" % (cseq, client_port or 0, session)
                            )
                            client.sendall(resp.encode())
                            blackhole = fault_snapshot().get("rtsp_udp") == "blackhole"
                            if client_port and not blackhole:
                                self._send_udp_rtp_burst(addr[0], client_port)
                                self._start_ffmpeg(addr[0], client_port)
                    elif method == "PLAY":
                        resp = "RTSP/1.0 200 OK\r\nCSeq: %s\r\nSession: %s\r\n\r\n" % (cseq, session)
                        client.sendall(resp.encode())
                        if tcp_session:
                            self._start_tcp_rtp(client)
                    elif method == "PAUSE":
                        resp = "RTSP/1.0 200 OK\r\nCSeq: %s\r\nSession: %s\r\n\r\n" % (cseq, session)
                        client.sendall(resp.encode())
                    elif method == "TEARDOWN":
                        resp = "RTSP/1.0 200 OK\r\nCSeq: %s\r\nSession: %s\r\n\r\n" % (cseq, session)
                        client.sendall(resp.encode())
                        self._stop_tcp_rtp()
                        return
                    else:
                        resp = "RTSP/1.0 405 Method Not Allowed\r\nCSeq: %s\r\n\r\n" % cseq
                        client.sendall(resp.encode())
        except OSError:
            pass
        finally:
            try:
                client.close()
            except OSError:
                pass

    def _rtp_packet(self, seq, timestamp, ssrc=0x5849524F):
        header = struct.pack("!BBHII", 0x80, 96, seq & 0xFFFF, timestamp & 0xFFFFFFFF, ssrc)
        return header + b"\x65XIRO-VIRTUAL-RTP"

    def _send_udp_rtp_burst(self, host, port, count=12):
        sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        try:
            for i in range(count):
                sock.sendto(self._rtp_packet(i, i * 3000), (host, port))
        except OSError:
            pass
        finally:
            sock.close()

    def _stop_tcp_rtp(self):
        self._tcp_rtp_stop.set()
        self._tcp_session = False

    def _start_tcp_rtp(self, client):
        self._tcp_rtp_stop = threading.Event()
        stop = self._tcp_rtp_stop

        def _loop():
            seq = 0
            ts = 0
            while not stop.is_set() and not self.stop.is_set():
                mode = fault_snapshot().get("rtsp_rtp", "normal")
                if mode == "drop":
                    break
                if mode == "freeze":
                    time.sleep(0.04)
                    continue
                packet = self._rtp_packet(seq, ts)
                frame = b"$" + bytes([0]) + struct.pack("!H", len(packet)) + packet
                try:
                    client.sendall(frame)
                except OSError:
                    break
                seq += 1
                ts += 3000
                time.sleep(0.04)

        threading.Thread(target=_loop, daemon=True).start()

    def _start_ffmpeg(self, host, port):
        if self.ffmpeg is not None and self.ffmpeg.poll() is None:
            return
        try:
            self.ffmpeg = subprocess.Popen(
                [
                    "ffmpeg", "-re", "-f", "lavfi", "-i", "testsrc=size=640x360:rate=15",
                    "-c:v", "libx264", "-tune", "zerolatency", "-pix_fmt", "yuv420p",
                    "-f", "rtp", "rtp://%s:%d" % (host, port),
                ],
                stdout=subprocess.DEVNULL,
                stderr=subprocess.DEVNULL,
            )
        except Exception as exc:
            print("[rtsp] ffmpeg RTP start failed: %s" % exc, flush=True)


def write_ready(path, payload):
    if not path:
        return
    Path(path).write_text(json.dumps(payload, indent=2) + "\n", encoding="utf-8")


def main():
    parser = argparse.ArgumentParser(description="Loopback mock XIRO Xplorer V")
    parser.add_argument("--camera-host", default="127.0.0.1")
    parser.add_argument("--repeater-host", default="127.0.0.2")
    parser.add_argument("--flight-host", default="127.0.0.1")
    parser.add_argument("--http-port", type=int, default=80)
    parser.add_argument("--repeater-http-port", type=int, default=80)
    parser.add_argument("--flight-http-port", type=int, default=80)
    parser.add_argument("--rtsp-port", type=int, default=554)
    parser.add_argument("--ready-file", default="")
    parser.add_argument("--seconds", type=float, default=0, help="0 = run until Ctrl+C")
    args = parser.parse_args()

    ensure_fixtures()
    stop = threading.Event()
    servers = []
    try:
        servers.append(serve_http(CameraHandler, args.camera_host, args.http_port))
        servers.append(serve_http(RepeaterHandler, args.repeater_host, args.repeater_http_port))
        if not (args.flight_host == args.camera_host and args.flight_http_port == args.http_port):
            servers.append(serve_http(FlightHandler, args.flight_host, args.flight_http_port))
        else:
            print("Flight HTTP skipped: same host/port as camera. Pass --flight-http-port.", flush=True)
    except OSError as exc:
        print("HTTP bind failed: %s" % exc, file=sys.stderr)
        print("Hint: ports 80/554 need root, or pass --http-port/--rtsp-port.", file=sys.stderr)
        return 1

    rtsp = RtspServer(args.camera_host, args.rtsp_port)
    try:
        rtsp.start()
    except OSError as exc:
        print("RTSP bind failed: %s" % exc, file=sys.stderr)
        return 1

    tcp_ports = [
        (6666, 98),
        (6662, 98),
        (6660, 99),
    ]
    threads = []
    for port, length in tcp_ports:
        t = threading.Thread(
            target=tcp_telemetry_server,
            args=(args.flight_host, port, length, stop),
            daemon=True,
        )
        t.start()
        threads.append(t)
    t = threading.Thread(
        target=tcp_telemetry_server,
        args=(args.repeater_host, 16662, 5, stop),
        daemon=True,
    )
    t.start()
    threads.append(t)

    udp_ports = [(6800, 98), (7088, 99), (8666, 25)]
    for port, length in udp_ports:
        t = threading.Thread(
            target=udp_telemetry_server,
            args=(args.flight_host if port != 8666 else args.repeater_host, port, length, stop),
            daemon=True,
        )
        t.start()
        threads.append(t)

    ready = {
        "camera_http": "http://%s:%d/" % (args.camera_host, args.http_port),
        "flight_http": "http://%s:%d/" % (args.flight_host, args.flight_http_port),
        "repeater_http": "http://%s:%d/" % (args.repeater_host, args.repeater_http_port),
        "firmware": FIRMWARE,
        "tcp_7088": "closed",
        "rtsp": "rtsp://%s:%d/xxx.mov" % (args.camera_host, args.rtsp_port),
        "flight_host": args.flight_host,
        "repeater_host": args.repeater_host,
        "hj": str(FIXTURES / "synthetic_flight.hj"),
        "note": "Synthetic frames only. Not a real drone.",
    }
    write_ready(args.ready_file, ready)
    print(json.dumps(ready, indent=2), flush=True)

    try:
        if args.seconds > 0:
            time.sleep(args.seconds)
        else:
            while True:
                time.sleep(1)
    except KeyboardInterrupt:
        pass
    finally:
        stop.set()
        rtsp.close()
        for httpd in servers:
            httpd.shutdown()
        print("stats:", json.dumps(STATS.snapshot()), flush=True)
    return 0


if __name__ == "__main__":
    sys.exit(main())
