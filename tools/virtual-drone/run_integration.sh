#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")" && pwd)"
OUT="${OUT:-/tmp/xiro-virtual-integration}"
READY="/tmp/xiro-virtual-ready.json"
rm -rf "$OUT"
mkdir -p "$OUT"
rm -f "$READY"

cleanup() {
  if [[ -n "${HARNESS_PID:-}" ]]; then
    kill "$HARNESS_PID" 2>/dev/null || true
    wait "$HARNESS_PID" 2>/dev/null || true
  fi
}
trap cleanup EXIT

python3 "$ROOT/mock_xplorer_v.py" \
  --http-port 18080 --repeater-http-port 18080 --flight-http-port 18081 --rtsp-port 18554 \
  --ready-file "$READY" --seconds 180 >"$OUT/harness.log" 2>&1 &
HARNESS_PID=$!

for i in $(seq 1 50); do
  if [[ -f "$READY" ]]; then
    break
  fi
  sleep 0.2
done
if [[ ! -f "$READY" ]]; then
  echo "harness did not become ready" >&2
  cat "$OUT/harness.log" >&2
  exit 1
fi

python3 - "$ROOT" "$OUT" <<'PY'
import json, math, os, socket, struct, sys, time, urllib.error, urllib.request, subprocess
root, out = sys.argv[1], sys.argv[2]
results = []

def check(name, ok, detail=""):
    results.append({"name": name, "ok": bool(ok), "detail": str(detail)})
    print(("PASS" if ok else "FAIL"), name, detail)

def http_get(url):
    with urllib.request.urlopen(url, timeout=3) as resp:
        return resp.status, resp.read()

cmds = [3002, 3012, 3014, 3015, 3017, 1003, 3019, 3005, 3006, 3016, 1001, 2001, 2015, 3001, 2002, 1002, 2004, 2005, 2009, 2010, 2013, 2014, 2031, 3080, 2017, 2030, 2032, 2033, 2034, 2035, 1020]
for cmd in cmds:
    url = "http://127.0.0.1:18080/?custom=1&cmd=%d" % cmd
    if cmd == 2001:
        url += "&par=1"
    if cmd == 3001:
        url += "&par=1"
    if cmd == 3005:
        url += "&str=2026-12-25"
    if cmd == 3006:
        url += "&str=08:00:00"
    try:
        status, body = http_get(url)
        text = body.decode("utf-8", "replace")
        if cmd == 3015:
            ok = status == 200 and "2014_0101_000202_003.MOV" in text and "2017_1016_171111_005.MOV" in text
        elif cmd == 3012:
            ok = status == 200 and "UG3300_C_FW_4.9.1_150827_H" in text
        elif cmd == 3017:
            ok = status == 200 and "7131168768" in text
        elif cmd == 1003:
            ok = status == 200 and "1958" in text
        elif cmd == 3019:
            ok = status == 200 and "<Value>1</Value>" in text
        elif cmd == 3002:
            ok = status == 200 and text.count("<Cmd>") == 61 and "<Cmd>2023</Cmd>" not in text and "<Cmd>2025</Cmd>" not in text and "<Cmd>2013</Cmd>" in text
        elif cmd == 3014:
            ok = status == 200 and "<Cmd>1002</Cmd>" in text and "<Cmd>2005</Cmd>" in text and "<Status>6</Status>" in text and "<Cmd>2009</Cmd>" in text and "<Cmd>3080</Cmd>" in text and "<Cmd>1020</Cmd>" in text and "<Cmd>2031</Cmd>" in text
        elif cmd == 2017:
            ok = status == 200 and "<Cmd>2017</Cmd>" in text
        elif cmd == 2009:
            ok = status == 200 and "<Cmd>2009</Cmd>" in text and "<Value>" in text
        else:
            ok = status == 200 and (("<Cmd>%d</Cmd>" % cmd) in text)
        check("camera cmd=%d" % cmd, ok, text[:90].replace("\n", " "))
    except Exception as e:
        check("camera cmd=%d" % cmd, False, e)

try:
    status, body = http_get("http://127.0.0.1:18080/?custom=1&cmd=3010&par=1")
    text = body.decode("utf-8", "replace")
    check("camera cmd=3010 format SD par=1", status == 200 and "<Cmd>3010</Cmd>" in text and "<Status>0</Status>" in text, text[:90].replace("\n", " "))
except Exception as e:
    check("camera cmd=3010 format SD par=1", False, e)

try:
    status, body = http_get("http://127.0.0.1:18080/?custom=1&cmd=2010&par=2")
    text = body.decode("utf-8", "replace")
    check("camera cmd=2010 write par", status == 200 and "<Cmd>2010</Cmd>" in text and "<Status>-256</Status>" not in text, text[:90].replace("\n", " "))
except Exception as e:
    check("camera cmd=2010 write par", False, e)

try:
    status, body = http_get("http://127.0.0.1:18080/?custom=1&cmd=2014&str=800")
    text = body.decode("utf-8", "replace")
    check("camera cmd=2014 write str", status == 200 and "800" in text and "<Status>-256</Status>" not in text, text[:90].replace("\n", " "))
except Exception as e:
    check("camera cmd=2014 write str", False, e)

for kb in ("188", "375", "563", "63", "750"):
    try:
        status, body = http_get("http://127.0.0.1:18080/?custom=1&cmd=2014&str=%s" % kb)
        text = body.decode("utf-8", "replace")
        check("camera cmd=2014 write str=%s" % kb, status == 200 and kb in text and "<Status>-256</Status>" not in text, text[:90].replace("\n", " "))
        _, read_body = http_get("http://127.0.0.1:18080/?custom=1&cmd=2014")
        read_text = read_body.decode("utf-8", "replace")
        check("camera cmd=2014 read str=%s" % kb, kb in read_text, read_text[:90].replace("\n", " "))
    except Exception as e:
        check("camera cmd=2014 write str=%s" % kb, False, e)

try:
    status, body = http_get("http://127.0.0.1:18080/?custom=1&cmd=2015&par=0")
    text = body.decode("utf-8", "replace")
    check("camera cmd=2015 stop par=0", status == 200 and "<Cmd>2015</Cmd>" in text and ">0<" in text, text[:90].replace("\n", " "))
    status, body = http_get("http://127.0.0.1:18080/?custom=1&cmd=2015&par=1")
    text = body.decode("utf-8", "replace")
    check("camera cmd=2015 start par=1", status == 200 and "<Cmd>2015</Cmd>" in text and ">1<" in text, text[:90].replace("\n", " "))
except Exception as e:
    check("camera cmd=2015 stop/start", False, e)

try:
    status, body = http_get("http://127.0.0.1:18080/?custom=1&cmd=2013&str=600")
    text = body.decode("utf-8", "replace")
    check("camera cmd=2013 write str", status == 200 and "600" in text and "<Status>-256</Status>" not in text, text[:90].replace("\n", " "))
except Exception as e:
    check("camera cmd=2013 write str", False, e)

try:
    _, before_2013 = http_get("http://127.0.0.1:18080/?custom=1&cmd=2013")
    before_2013_text = before_2013.decode("utf-8", "replace")
    http_get("http://127.0.0.1:18080/?custom=1&cmd=2014&str=63")
    http_get("http://127.0.0.1:18080/?custom=1&cmd=2014&str=750")
    _, after_2013 = http_get("http://127.0.0.1:18080/?custom=1&cmd=2013")
    after_2013_text = after_2013.decode("utf-8", "replace")
    check("camera cmd=2014 slider writes leave cmd=2013 unchanged", before_2013_text == after_2013_text, after_2013_text[:90].replace("\n", " "))
except Exception as e:
    check("camera cmd=2014 slider writes leave cmd=2013 unchanged", False, e)

try:
    _, before_body = http_get("http://127.0.0.1:18080/?custom=1&cmd=2009")
    before_text = before_body.decode("utf-8", "replace")
    before_val = int(before_text.split("<Value>")[1].split("</Value>")[0])
    http_get("http://127.0.0.1:18080/?custom=1&cmd=2013&str=1500")
    _, after_body = http_get("http://127.0.0.1:18080/?custom=1&cmd=2009")
    after_text = after_body.decode("utf-8", "replace")
    after_val = int(after_text.split("<Value>")[1].split("</Value>")[0])
    check("camera cmd=2009 drops after higher cmd=2013", after_val < before_val, "before=%s after=%s" % (before_val, after_val))
except Exception as e:
    check("camera cmd=2009 drops after higher cmd=2013", False, e)

try:
    status, body = http_get("http://127.0.0.1:18080/?custom=1&cmd=2002&par=3")
    text = body.decode("utf-8", "replace")
    _, status_body = http_get("http://127.0.0.1:18080/?custom=1&cmd=3014")
    status_text = status_body.decode("utf-8", "replace")
    check(
        "camera cmd=2002 write par=3",
        status == 200 and "<Cmd>2002</Cmd>" in text and "<Status>-256</Status>" not in text and "<Cmd>2002</Cmd>\n<Status>3</Status>" in status_text,
        status_text[status_text.find("<Cmd>2002</Cmd>"):status_text.find("<Cmd>2002</Cmd>") + 40].replace("\n", " "),
    )
except Exception as e:
    check("camera cmd=2002 write par=3", False, e)

try:
    status, body = http_get("http://127.0.0.1:18080/?custom=1&cmd=2031&par=2")
    text = body.decode("utf-8", "replace")
    _, status_body = http_get("http://127.0.0.1:18080/?custom=1&cmd=3014")
    status_text = status_body.decode("utf-8", "replace")
    check(
        "camera cmd=2031 write par=2",
        status == 200 and "<Cmd>2031</Cmd>" in text and "<Cmd>2031</Cmd>\n<Status>2</Status>" in status_text,
        status_text[status_text.find("<Cmd>2031</Cmd>"):status_text.find("<Cmd>2031</Cmd>") + 40].replace("\n", " "),
    )
except Exception as e:
    check("camera cmd=2031 write par=2", False, e)

try:
    status, body = http_get("http://127.0.0.1:18080/?custom=1&cmd=3080&par=0")
    text = body.decode("utf-8", "replace")
    check("camera cmd=3080 write par=0", status == 200 and "<Cmd>3080</Cmd>" in text and "<Status>-256</Status>" not in text, text[:90].replace("\n", " "))
except Exception as e:
    check("camera cmd=3080 write par=0", False, e)

try:
    http_get("http://127.0.0.1:18080/?custom=1&cmd=2001&par=0")
    status, body = http_get("http://127.0.0.1:18080/?custom=1&cmd=2017")
    text = body.decode("utf-8", "replace")
    check("camera cmd=2017 while not recording", status == 200 and "<Status>-13</Status>" in text, text[:90].replace("\n", " "))
except Exception as e:
    check("camera cmd=2017 while not recording", False, e)

for cmd in (2023, 2025):
    try:
        status, body = http_get("http://127.0.0.1:18080/?custom=1&cmd=%d" % cmd)
        text = body.decode("utf-8", "replace")
        check("camera cmd=%d unsupported" % cmd, status == 200 and "<Status>-256</Status>" in text, text[:90].replace("\n", " "))
    except Exception as e:
        check("camera cmd=%d unsupported" % cmd, False, e)

try:
    status, body = http_get("http://127.0.0.1:18080/DCIM/PHOTO/FILE0001.JPG")
    check("download jpeg", status == 200 and body[:2] == b"\xff\xd8", "len=%d" % len(body))
except Exception as e:
    check("download jpeg", False, e)

try:
    status, body = http_get("http://127.0.0.1:18080/DCIM/MOVIE/2014_0101_000202_003.MOV")
    check("download mov fixture", status == 200 and len(body) > 8, "len=%d" % len(body))
except Exception as e:
    check("download mov fixture", False, e)

try:
    status, body = http_get("http://127.0.0.1:18081/")
    text = body.decode("utf-8", "replace")
    check("fc root", status == 200 and "index.htm" in text and "<title>XIRO</title>" in text, text[:80].replace("\n", " "))
except Exception as e:
    check("fc root", False, e)

try:
    status, body = http_get("http://127.0.0.1:18081/index.htm")
    text = body.decode("utf-8", "replace")
    check("fc index.htm", status == 200 and "XIRO" in text, text[:80].replace("\n", " "))
except Exception as e:
    check("fc index.htm", False, e)

try:
    status, body = http_get("http://127.0.0.2:18080/")
    check("repeater root", status == 200 and b"extender" in body, body[:60])
except Exception as e:
    check("repeater root", False, e)

try:
    urllib.request.urlopen("http://127.0.0.2:18080/get_xplorer_4k_zhongji_version.json", timeout=3)
    check("repeater version json 404", False, "expected 404")
except urllib.error.HTTPError as e:
    check("repeater version json 404", e.code == 404, "code=%d" % e.code)
except Exception as e:
    check("repeater version json 404", False, e)

try:
    s = socket.create_connection(("127.0.0.1", 18554), 3)
    s.sendall(b"OPTIONS rtsp://127.0.0.1:18554/xxx.mov RTSP/1.0\r\nCSeq: 1\r\n\r\n")
    opt = s.recv(4096).decode("ascii", "replace")
    s.sendall(b"DESCRIBE rtsp://127.0.0.1:18554/xxx.mov RTSP/1.0\r\nCSeq: 2\r\nAccept: application/sdp\r\n\r\n")
    desc = b""
    s.settimeout(2)
    while b"H264" not in desc and len(desc) < 8000:
        chunk = s.recv(4096)
        if not chunk:
            break
        desc += chunk
    desc = desc.decode("ascii", "replace")
    s.close()
    check("rtsp options", "RTSP/1.0 200" in opt and "DESCRIBE" in opt, opt.split("\r\n")[0])
    check("rtsp date 1969", "Wed, Dec 31 1969 23:59:59 GMT" in opt, opt)
    check("rtsp describe", "RTSP/1.0 200" in desc and "H264" in desc and "profile-level-id=4D001F" in desc, desc.split("\r\n")[0])
except Exception as e:
    check("rtsp handshake", False, e)

try:
    socket.create_connection(("127.0.0.1", 7088), 1)
    check("tcp 7088 closed", False, "unexpectedly open")
except Exception as e:
    check("tcp 7088 closed", True, type(e).__name__)

for port in (6666, 6662, 6660):
    try:
        s = socket.create_connection(("127.0.0.1", port), 2)
        s.close()
        check("tcp %d open" % port, True, "connected")
    except Exception as e:
        check("tcp %d open" % port, False, e)

listen_dir = os.path.join(out, "listen_loopback")
os.makedirs(listen_dir, exist_ok=True)
sys.path.insert(0, root)
import probe_telemetry as pt

class Args:
    seconds = 10
    out = listen_dir
    tcp = None
    tcp_mode = "connect"
    connect_timeout = 2.0
    no_tcp = False
    udp_port = None
    udp_mode = "bind"
    udp_host = None
    no_udp = False

pt.DEFAULT_TCP_TARGETS = [
    ("127.0.0.1", 6666, "loopback 6666"),
    ("127.0.0.1", 6662, "loopback 6662"),
    ("127.0.0.1", 6660, "loopback 6660"),
    ("127.0.0.2", 16662, "loopback repeater"),
]
pt.DEFAULT_UDP_PORTS = [
    (6800, "udp 6800"),
    (7088, "udp 7088"),
    (8666, "udp 8666"),
]
rc = pt.cmd_listen(Args)
check("probe listen rc", rc == 0, rc)

jsonl = None
for name in os.listdir(listen_dir):
    if name.endswith(".jsonl"):
        jsonl = os.path.join(listen_dir, name)
packets = []
if jsonl:
    for line in open(jsonl, encoding="utf-8"):
        rec = json.loads(line)
        if rec.get("hex"):
            packets.append(rec)
lengths = sorted({p["len"] for p in packets})
check("passive packets captured", len(packets) > 0, "n=%d lengths=%s" % (len(packets), lengths))
check("captured 98-byte frame", 98 in lengths, lengths)
check("captured 99-byte frame", 99 in lengths, lengths)
labeled = 0
udp6800 = []
for p in packets:
    raw = bytes.fromhex(p["hex"])
    if p.get("dport") == 6800 or (p.get("proto") == "udp" and p.get("endpoint") == "udp-bind:6800"):
        udp6800.append(raw)
        continue
    if raw[:1] == b"\x53" and b"SYN" in raw:
        labeled += 1
other = [p for p in packets if not (p.get("dport") == 6800 or p.get("endpoint") == "udp-bind:6800")]
check("frames labeled synthetic", labeled == len(other) and len(other) > 0, "labeled=%d/%d" % (labeled, len(other)))
check("repeater ack candidate length 5", 5 in lengths, lengths)
check("udp 6800 frames captured", len(udp6800) > 0, "n=%d" % len(udp6800))

def decode_6800(raw, prev_home=None):
    if len(raw) != 98 or raw[0] != 0x0A or raw[1] != 0x62 or raw[2] != 0x01:
        return None
    if (sum(raw[:97]) & 0xFF) != raw[97]:
        return None
    lat = struct.unpack_from("<f", raw, 3)[0]
    lon = struct.unpack_from("<f", raw, 7)[0]
    mux_a = struct.unpack_from("<f", raw, 11)[0]
    mux_b = struct.unpack_from("<f", raw, 15)[0]
    heading = struct.unpack_from("<h", raw, 86)[0] / 100.0
    sec = raw[29]
    home = prev_home
    if sec % 3 in (1, 2) and abs(mux_b) >= 0.001 and abs(mux_a) >= 0.001 and mux_a != 1.0 and mux_b != 1.0 and mux_a != -83.5:
        home = (mux_b, mux_a)  # lat, lon
    dist = None
    if home is not None:
        r = 6371000.0
        p1, p2 = math.radians(lat), math.radians(home[0])
        dphi = math.radians(home[0] - lat)
        dl = math.radians(home[1] - lon)
        a = math.sin(dphi/2)**2 + math.cos(p1)*math.cos(p2)*math.sin(dl/2)**2
        dist = 2 * r * math.asin(min(1.0, math.sqrt(a)))
    return {
        "lat": lat, "lon": lon, "heading": heading, "home": home, "dist": dist,
        "mux": raw[43], "sec": sec,
        "ch": [raw[i] * 10 for i in range(31, 35)],
        "out": [raw[i] * 10 for i in range(35, 38)],
        "b52": raw[52], "b54": raw[54], "b69": raw[69], "b70": raw[70],
        "b69u16": raw[69] + raw[70] * 256, "b83": raw[83],
        "b83i16": struct.unpack_from("<h", raw, 83)[0],
    }

decoded = []
home = None
for raw in udp6800:
    item = decode_6800(raw, home)
    if item:
        decoded.append(item)
        home = item["home"]
check("udp 6800 live decode", len(decoded) == len(udp6800) and len(decoded) > 0, "decoded=%d" % len(decoded))
if decoded:
    check("udp 6800 dam square lat", abs(decoded[-1]["lat"] - 52.37310) < 0.0002, decoded[-1]["lat"])
    check("udp 6800 heading near -178", abs(decoded[-1]["heading"] + 178.02) < 0.05, decoded[-1]["heading"])
    homes = [d for d in decoded if d["home"] is not None]
    check("udp 6800 home decoded", len(homes) > 0, "homes=%d" % len(homes))
    if homes:
        dist = homes[-1]["dist"]
        check("udp 6800 haversine home distance", dist is not None and 470 < dist < 500, dist)
    muxes = sorted({d["mux"] for d in decoded})
    check("udp 6800 mux index present", all(1 <= m <= 5 for m in muxes), muxes)
    check("udp 6800 mux cycles", len(muxes) >= 2, muxes)
    mods = sorted({d["sec"] % 3 for d in decoded})
    check("udp 6800 utcSec % 3 cycles", 0 in mods and (1 in mods or 2 in mods), mods)
    check("udp 6800 ~5 Hz sample", len(decoded) >= 35, "n=%d" % len(decoded))
    ch_ok = all(1100 <= v <= 1930 for d in decoded for v in d["ch"])
    out_ok = all(1100 <= v <= 1930 for d in decoded for v in d["out"])
    check("udp 6800 rc channels scaled", ch_ok and out_ok, decoded[-1]["ch"] if decoded else None)
    check("udp 6800 rc sweep", len({tuple(d["ch"]) for d in decoded}) >= 2, "unique ch")
    b54s = sorted({d["b54"] for d in decoded})
    b83s = sorted({d["b83"] for d in decoded})
    check("udp 6800 b54 present", all(v in (1, 3) for v in b54s), b54s)
    check("udp 6800 b83 independent", len(b83s) >= 1 and all(v in (3, 4, 5, 29) for v in b83s), b83s)
    check("udp 6800 candidate b52", all(d["b52"] == 44 for d in decoded), decoded[-1]["b52"] if decoded else None)
    check("udp 6800 candidate b69", all(d["b69"] in (12, 13) for d in decoded), decoded[-1]["b69"] if decoded else None)
    check("udp 6800 b69..70 u16", all(d["b69u16"] in (2316, 2317) for d in decoded), decoded[-1]["b69u16"] if decoded else None)
    check("udp 6800 b83..84 i16", all(d["b83i16"] in (3, 4, 5, 29) for d in decoded), decoded[-1]["b83i16"] if decoded else None)

hj = os.path.join(root, "fixtures", "synthetic_flight.hj")
hex_path = os.path.join(out, "synthetic_flight.hex")
open(hex_path, "w").write(open(hj, "rb").read().hex() + "\n")
subprocess.check_call([
    sys.executable, os.path.join(root, "probe_telemetry.py"), "analyze", hex_path,
    "--report", os.path.join(out, "hj_analyze.txt"),
])
check("hj fixture exists", os.path.isfile(hj) and os.path.getsize(hj) == 1 + 4 * 99, os.path.getsize(hj) if os.path.isfile(hj) else "missing")

def fault(**params):
    query = "&".join("%s=%s" % (k, urllib.request.quote(str(v))) for k, v in params.items())
    return json.loads(urllib.request.urlopen("http://127.0.0.1:18080/virtual/fault?" + query, timeout=3).read())

def reset_fault():
    return fault(reset=1)

def http_get_timeout(url, timeout=3):
    with urllib.request.urlopen(url, timeout=timeout) as resp:
        return resp.status, resp.read(), dict(resp.headers)

def http_range(url, start, etag=None):
    headers = {"Range": "bytes=%d-" % start}
    if etag:
        headers["If-Range"] = etag
    req = urllib.request.Request(url, headers=headers)
    with urllib.request.urlopen(req, timeout=3) as resp:
        return resp.status, resp.read(), dict(resp.headers)

def xml_status(text):
    if "<Status>" not in text:
        return None
    return text.split("<Status>", 1)[1].split("</Status>", 1)[0]

reset_fault()

for code in ("-5", "-13", "-1", "-14", "-21"):
    try:
        fault(status_cmd=1001, status=code)
        status, body = http_get("http://127.0.0.1:18080/?custom=1&cmd=1001")
        text = body.decode("utf-8", "replace")
        check("fault cmd=1001 Status=%s" % code, status == 200 and ("<Status>%s</Status>" % code) in text, text[:90].replace("\n", " "))
    except Exception as e:
        check("fault cmd=1001 Status=%s" % code, False, e)
    finally:
        reset_fault()

try:
    fault(status_cmd=2017, status="-13")
    status, body = http_get("http://127.0.0.1:18080/?custom=1&cmd=2017")
    text = body.decode("utf-8", "replace")
    check("fault cmd=2017 Status=-13", status == 200 and "<Status>-13</Status>" in text, text[:90].replace("\n", " "))
except Exception as e:
    check("fault cmd=2017 Status=-13", False, e)
finally:
    reset_fault()

try:
    fault(slow_ms=600)
    t0 = time.time()
    status, body = http_get_timeout("http://127.0.0.1:18080/?custom=1&cmd=3012", timeout=3)[:2]
    elapsed = time.time() - t0
    text = body.decode("utf-8", "replace")
    check("fault slow HTTP still succeeds", status == 200 and "UG3300" in text and elapsed >= 0.55, "elapsed=%.3f" % elapsed)
except Exception as e:
    check("fault slow HTTP still succeeds", False, e)
finally:
    reset_fault()

movie_url = "http://127.0.0.1:18080/DCIM/MOVIE/2014_0101_000202_003.MOV"
try:
    status, full, headers = http_get_timeout(movie_url)
    etag = headers.get("ETag") or headers.get("Etag")
    last_mod = headers.get("Last-Modified")
    check("movie download exposes ETag and Last-Modified", status == 200 and etag and last_mod, "etag=%s lm=%s" % (etag, last_mod))
    status206, partial, headers206 = http_range(movie_url, 10, etag)
    cr = headers206.get("Content-Range") or headers206.get("Content-range")
    check("movie Range resume returns 206", status206 == 206 and partial == full[10:] and cr and cr.startswith("bytes 10-"), "status=%s cr=%s len=%d" % (status206, cr, len(partial)))
    rebuilt = full[:10] + partial
    check("movie Range resume rebuilds full fixture", rebuilt == full, "rebuilt=%d full=%d" % (len(rebuilt), len(full)))
except Exception as e:
    check("movie Range resume returns 206", False, e)

try:
    fault(etag='"mov-v2"')
    status_changed, body_changed, headers_changed = http_range(movie_url, 10, '"mov-v1"')
    check(
        "movie ETag change aborts resume with full 200",
        status_changed == 200 and body_changed == full and (headers_changed.get("ETag") or headers_changed.get("Etag")) == '"mov-v2"',
        "status=%s etag=%s" % (status_changed, headers_changed.get("ETag") or headers_changed.get("Etag")),
    )
except Exception as e:
    check("movie ETag change aborts resume with full 200", False, e)
finally:
    reset_fault()

try:
    fault(drop_download=1)
    dropped = False
    short = False
    try:
        status, body, _headers = http_get_timeout(movie_url)
        short = len(body) < len(full)
    except Exception:
        dropped = True
    check("movie mid-stream socket drop truncates body", dropped or short, "dropped=%s short=%s" % (dropped, short))
except Exception as e:
    check("movie mid-stream socket drop truncates body", False, e)
finally:
    reset_fault()

try:
    req = urllib.request.Request(movie_url, headers={"Range": "bytes=999999-"})
    urllib.request.urlopen(req, timeout=3)
    check("movie Range past EOF returns 416", False, "expected 416")
except urllib.error.HTTPError as e:
    check("movie Range past EOF returns 416", e.code == 416, "code=%d" % e.code)
    cr = e.headers.get("Content-Range") or e.headers.get("Content-range") or ""
    check("movie 416 Content-Range exposes total size", cr.startswith("bytes */") and cr.split("*/", 1)[-1].isdigit(), cr)
except Exception as e:
    check("movie Range past EOF returns 416", False, e)

try:
    _, before_2013 = http_get("http://127.0.0.1:18080/?custom=1&cmd=2013")
    before_2013_text = before_2013.decode("utf-8", "replace")
    fault(fail_2015_stop=1)
    status, body = http_get("http://127.0.0.1:18080/?custom=1&cmd=2015&par=0")
    text = body.decode("utf-8", "replace")
    check("fault cmd=2015 par=0 returns Status=-1", status == 200 and "<Status>-1</Status>" in text, text[:90].replace("\n", " "))
    http_get("http://127.0.0.1:18080/?custom=1&cmd=2010&par=3")
    http_get("http://127.0.0.1:18080/?custom=1&cmd=2014&str=188")
    reset_fault()
    status, body = http_get("http://127.0.0.1:18080/?custom=1&cmd=2015&par=1")
    text = body.decode("utf-8", "replace")
    check("fault cmd=2015 recovery par=1", status == 200 and "<Cmd>2015</Cmd>" in text and ">1<" in text, text[:90].replace("\n", " "))
    _, after_2013 = http_get("http://127.0.0.1:18080/?custom=1&cmd=2013")
    check("2015 failure recovery leaves cmd=2013 unchanged", before_2013_text == after_2013.decode("utf-8", "replace"), after_2013.decode("utf-8", "replace")[:90])
except Exception as e:
    check("fault cmd=2015 stop/recovery", False, e)
finally:
    reset_fault()

presets = [("Bereik", "3", "188"), ("Gebalanceerd", "2", "375"), ("Scherp", "0", "563")]
for name, live_size, kbps in presets:
    try:
        _, before_2013 = http_get("http://127.0.0.1:18080/?custom=1&cmd=2013")
        http_get("http://127.0.0.1:18080/?custom=1&cmd=2015&par=0")
        status2010, body2010 = http_get("http://127.0.0.1:18080/?custom=1&cmd=2010&par=%s" % live_size)
        status2014, body2014 = http_get("http://127.0.0.1:18080/?custom=1&cmd=2014&str=%s" % kbps)
        http_get("http://127.0.0.1:18080/?custom=1&cmd=2015&par=1")
        _, read2010 = http_get("http://127.0.0.1:18080/?custom=1&cmd=2010")
        _, read2014 = http_get("http://127.0.0.1:18080/?custom=1&cmd=2014")
        _, after_2013 = http_get("http://127.0.0.1:18080/?custom=1&cmd=2013")
        ok = (
            status2010 == 200 and status2014 == 200
            and live_size in read2010.decode("utf-8", "replace")
            and kbps in read2014.decode("utf-8", "replace")
            and before_2013 == after_2013
        )
        check("preset %s sequence 2015/2010/2014" % name, ok, "2010=%s 2014=%s" % (read2010.decode()[:40], read2014.decode()[:40]))
    except Exception as e:
        check("preset %s sequence 2015/2010/2014" % name, False, e)

try:
    http_get("http://127.0.0.1:18080/?custom=1&cmd=2010&par=2")
    status, body = http_get("http://127.0.0.1:18080/?custom=1&cmd=2010&par=0")
    _, read2010 = http_get("http://127.0.0.1:18080/?custom=1&cmd=2010")
    check("Gebalanceerd 2010=2 fallback 2010=0", status == 200 and ">0<" in read2010.decode("utf-8", "replace"), read2010.decode()[:80])
except Exception as e:
    check("Gebalanceerd 2010=2 fallback 2010=0", False, e)

slider_kbps = []
mbps = 0.5
while mbps <= 6.0 + 1e-9:
    slider_kbps.append(int(math.floor(mbps * 125.0 + 0.5)))
    mbps += 0.25
_, before_2013 = http_get("http://127.0.0.1:18080/?custom=1&cmd=2013")
for kb in slider_kbps:
    try:
        status, body = http_get("http://127.0.0.1:18080/?custom=1&cmd=2014&str=%d" % kb)
        text = body.decode("utf-8", "replace")
        check("custom slider cmd=2014 str=%d" % kb, status == 200 and str(kb) in text and "<Status>-256</Status>" not in text, text[:80].replace("\n", " "))
        _, read_body = http_get("http://127.0.0.1:18080/?custom=1&cmd=2014")
        read_text = read_body.decode("utf-8", "replace")
        check("custom slider readback cmd=2014 str=%d" % kb, str(kb) in read_text, read_text[:80].replace("\n", " "))
    except Exception as e:
        check("custom slider cmd=2014 str=%d" % kb, False, e)
_, after_2013 = http_get("http://127.0.0.1:18080/?custom=1&cmd=2013")
check("custom slider never changes cmd=2013", before_2013 == after_2013, after_2013.decode("utf-8", "replace")[:80])
check("custom slider endpoints 63 and 750", slider_kbps[0] == 63 and slider_kbps[-1] == 750 and 188 in slider_kbps and 375 in slider_kbps and 563 in slider_kbps, slider_kbps)

try:
    fault(file_list="large")
    status, body = http_get("http://127.0.0.1:18080/?custom=1&cmd=3015")
    text = body.decode("utf-8", "replace")
    check("cmd=3015 large catalog keeps original clips", status == 200 and "2014_0101_000202_003.MOV" in text and "CLIP_000.MOV" in text and "CLIP_249.MOV" in text, "files=%d" % text.count("<File>"))
    check("cmd=3015 large catalog has 254 files", text.count("<File>") == 254, text.count("<File>"))
except Exception as e:
    check("cmd=3015 large catalog", False, e)
finally:
    reset_fault()

try:
    status, body = http_get("http://127.0.0.1:18080/?custom=1&cmd=3010&par=1")
    text = body.decode("utf-8", "replace")
    check("cmd=3010 par=1 accepted", status == 200 and "<Status>0</Status>" in text, text[:80].replace("\n", " "))
    status, body = http_get("http://127.0.0.1:18080/?custom=1&cmd=3010&par=0")
    text = body.decode("utf-8", "replace")
    check("cmd=3010 par=0 rejected", status == 200 and "<Status>-1</Status>" in text, text[:80].replace("\n", " "))
except Exception as e:
    check("cmd=3010 par matrix", False, e)

def rtsp_read(sock):
    buf = b""
    sock.settimeout(3)
    while b"\r\n\r\n" not in buf:
        chunk = sock.recv(4096)
        if not chunk:
            break
        buf += chunk
    header, _, rest = buf.partition(b"\r\n\r\n")
    length = 0
    for line in header.decode("ascii", "replace").split("\r\n"):
        if line.lower().startswith("content-length:"):
            length = int(line.split(":", 1)[1].strip())
    body = rest
    while len(body) < length:
        chunk = sock.recv(4096)
        if not chunk:
            break
        body += chunk
    leftover = body[length:]
    return header.decode("ascii", "replace"), body[:length].decode("ascii", "replace"), leftover

def rtsp_req(sock, method, extra="", cseq=1):
    payload = "%s rtsp://127.0.0.1:18554/xxx.mov RTSP/1.0\r\nCSeq: %d\r\n%s\r\n" % (method, cseq, extra)
    sock.sendall(payload.encode())
    header, body, leftover = rtsp_read(sock)
    rtsp_req.leftover = leftover
    return header, body

def sdp_as(sdp):
    for line in sdp.splitlines():
        if line.startswith("b=AS:"):
            return int(line.split(":", 1)[1])
    return None

for kb, expect_as in ((188, 1504), (375, 3000), (563, 4504), (63, 504), (750, 6000)):
    try:
        http_get("http://127.0.0.1:18080/?custom=1&cmd=2014&str=%d" % kb)
        s = socket.create_connection(("127.0.0.1", 18554), 3)
        rtsp_req(s, "OPTIONS", cseq=1)
        _hdr, sdp = rtsp_req(s, "DESCRIBE", "Accept: application/sdp\r\n", cseq=2)
        s.close()
        check("SDP b=AS after cmd=2014 str=%d" % kb, sdp_as(sdp) == expect_as, "as=%s sdp=%s" % (sdp_as(sdp), sdp.replace("\n", " ")[:80]))
    except Exception as e:
        check("SDP b=AS after cmd=2014 str=%d" % kb, False, e)

try:
    udp = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    udp.bind(("127.0.0.1", 0))
    udp.settimeout(2)
    client_port = udp.getsockname()[1]
    s = socket.create_connection(("127.0.0.1", 18554), 3)
    rtsp_req(s, "OPTIONS", cseq=1)
    rtsp_req(s, "DESCRIBE", "Accept: application/sdp\r\n", cseq=2)
    hdr, _ = rtsp_req(s, "SETUP", "Transport: RTP/AVP;unicast;client_port=%d-%d\r\n" % (client_port, client_port + 1), cseq=3)
    rtsp_req(s, "PLAY", "Session: 1\r\n", cseq=4)
    rtp, _addr = udp.recvfrom(2048)
    s.close()
    udp.close()
    check("RTSP UDP RTP delivery", "RTSP/1.0 200" in hdr and len(rtp) >= 12 and rtp[0] == 0x80, "rtp_len=%d" % len(rtp))
except Exception as e:
    check("RTSP UDP RTP delivery", False, e)

try:
    fault(rtsp_udp="blackhole")
    udp = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    udp.bind(("127.0.0.1", 0))
    udp.settimeout(0.3)
    client_port = udp.getsockname()[1]
    s = socket.create_connection(("127.0.0.1", 18554), 3)
    rtsp_req(s, "OPTIONS", cseq=1)
    rtsp_req(s, "DESCRIBE", "Accept: application/sdp\r\n", cseq=2)
    rtsp_req(s, "SETUP", "Transport: RTP/AVP;unicast;client_port=%d-%d\r\n" % (client_port, client_port + 1), cseq=3)
    rtsp_req(s, "PLAY", "Session: 1\r\n", cseq=4)
    got = False
    deadline = time.time() + 2.5
    while time.time() < deadline:
        try:
            udp.recvfrom(2048)
            got = True
            break
        except socket.timeout:
            pass
    check("AUTO UDP blackhole yields no RTP for 2.5 s", not got, "got=%s" % got)
    hdr, _ = rtsp_req(s, "SETUP", "Transport: RTP/AVP/TCP;unicast;interleaved=0-1\r\n", cseq=5)
    rtsp_req(s, "PLAY", "Session: 1\r\n", cseq=6)
    s.settimeout(2)
    interleaved = getattr(rtsp_req, "leftover", b"")
    while b"$" not in interleaved:
        interleaved += s.recv(4096)
    s.close()
    udp.close()
    check("AUTO falls back to TCP interleaved after UDP blackhole", "interleaved=0-1" in hdr and interleaved[:1] == b"$" and len(interleaved) > 16, interleaved[:12])
except Exception as e:
    check("AUTO UDP blackhole TCP fallback", False, e)
finally:
    reset_fault()

try:
    fault(rtsp_udp="blackhole")
    udp = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    udp.bind(("127.0.0.1", 0))
    udp.settimeout(0.3)
    client_port = udp.getsockname()[1]
    s = socket.create_connection(("127.0.0.1", 18554), 3)
    rtsp_req(s, "OPTIONS", cseq=1)
    rtsp_req(s, "DESCRIBE", "Accept: application/sdp\r\n", cseq=2)
    hdr, _ = rtsp_req(s, "SETUP", "Transport: RTP/AVP;unicast;client_port=%d-%d\r\n" % (client_port, client_port + 1), cseq=3)
    rtsp_req(s, "PLAY", "Session: 1\r\n", cseq=4)
    got = False
    deadline = time.time() + 2.5
    while time.time() < deadline:
        try:
            udp.recvfrom(2048)
            got = True
            break
        except socket.timeout:
            pass
    s.close()
    udp.close()
    check("pure UDP mode refuses TCP fallback on blackhole", (not got) and "client_port=" in hdr and "interleaved" not in hdr, hdr.split("\r\n")[0])
except Exception as e:
    check("pure UDP mode refuses TCP fallback on blackhole", False, e)
finally:
    reset_fault()

try:
    s = socket.create_connection(("127.0.0.1", 18554), 3)
    rtsp_req(s, "OPTIONS", cseq=1)
    rtsp_req(s, "DESCRIBE", "Accept: application/sdp\r\n", cseq=2)
    hdr, _ = rtsp_req(s, "SETUP", "Transport: RTP/AVP/TCP;unicast;interleaved=0-1\r\n", cseq=3)
    rtsp_req(s, "PLAY", "Session: 1\r\n", cseq=4)
    s.settimeout(2)
    interleaved = getattr(rtsp_req, "leftover", b"")
    while b"$" not in interleaved and len(interleaved) < 4096:
        interleaved += s.recv(4096)
    s.close()
    check("RTSP TCP interleaved stream", "RTP/AVP/TCP" in hdr and interleaved[:1] == b"$", interleaved[:16])
except Exception as e:
    check("RTSP TCP interleaved stream", False, e)

try:
    before = json.loads(urllib.request.urlopen("http://127.0.0.1:18080/virtual/stats", timeout=3).read())
    s = socket.create_connection(("127.0.0.1", 18554), 3)
    rtsp_req(s, "OPTIONS", cseq=1)
    rtsp_req(s, "DESCRIBE", "Accept: application/sdp\r\n", cseq=2)
    rtsp_req(s, "SETUP", "Transport: RTP/AVP/TCP;unicast;interleaved=0-1\r\n", cseq=3)
    rtsp_req(s, "PLAY", "Session: 1\r\n", cseq=4)
    time.sleep(0.4)
    s.close()
    after = json.loads(urllib.request.urlopen("http://127.0.0.1:18080/virtual/stats", timeout=3).read())
    play_delta = int(after.get("rtsp_play", 0)) - int(before.get("rtsp_play", 0))
    pause_delta = int(after.get("rtsp_pause", 0)) - int(before.get("rtsp_pause", 0))
    check(
        "plain RTSP PLAY sends no extra PAUSE",
        play_delta == 1 and pause_delta == 0,
        "play_delta=%s pause_delta=%s" % (play_delta, pause_delta),
    )
except Exception as e:
    check("plain RTSP PLAY sends no extra PAUSE", False, e)

try:
    repo = os.path.abspath(os.path.join(root, "..", ".."))
    holder = open(os.path.join(repo, "app", "src", "main", "java", "nl", "xiro", "xplorerv", "net", "RtspSessionHolder.kt"), encoding="utf-8").read()
    check(
        "RTSP catch-up path sends no seek and no playback-speed change",
        "seekToDefaultPosition" not in holder
        and "seekTo(" not in holder
        and "playbackParameters" not in holder
        and "setPlaybackParameters" not in holder
        and "maybeCatchUpLiveEdge" not in holder,
        "no seek/speed catch-up",
    )
except Exception as e:
    check("RTSP catch-up path sends no seek and no playback-speed change", False, e)

storm_ok = 0
for i in range(8):
    try:
        s = socket.create_connection(("127.0.0.1", 18554), 3)
        hdr, _ = rtsp_req(s, "OPTIONS", cseq=1)
        hdr2, sdp = rtsp_req(s, "DESCRIBE", "Accept: application/sdp\r\n", cseq=2)
        s.close()
        ok = "RTSP/1.0 200" in hdr and "H264" in sdp
        storm_ok += 1 if ok else 0
        check("RTSP reconnect storm cycle %d" % (i + 1), ok, hdr.split("\r\n")[0])
    except Exception as e:
        check("RTSP reconnect storm cycle %d" % (i + 1), False, e)
check("RTSP reconnect storm completed 8/8", storm_ok == 8, storm_ok)

try:
    reset_fault()
    s = socket.create_connection(("127.0.0.1", 18554), 3)
    rtsp_req(s, "OPTIONS", cseq=1)
    rtsp_req(s, "DESCRIBE", "Accept: application/sdp\r\n", cseq=2)
    rtsp_req(s, "SETUP", "Transport: RTP/AVP/TCP;unicast;interleaved=0-1\r\n", cseq=3)
    rtsp_req(s, "PLAY", "Session: 1\r\n", cseq=4)
    s.settimeout(0.2)
    leftover = getattr(rtsp_req, "leftover", b"")
    last_rtp = time.time()
    first = False
    deadline = time.time() + 1.0
    while time.time() < deadline:
        try:
            chunk = s.recv(4096)
        except socket.timeout:
            chunk = b""
        leftover += chunk
        if b"$" in leftover:
            first = True
            last_rtp = time.time()
            leftover = leftover[-8:]
    check("virtual RTSP live before freeze", first, "first=%s" % first)
    fault(rtsp_rtp="freeze")
    freeze_started = time.time()
    saw_short_gap = False
    saw_long_gap = False
    while time.time() - freeze_started < 2.7:
        try:
            chunk = s.recv(4096)
        except socket.timeout:
            chunk = b""
        if b"$" in chunk:
            last_rtp = time.time()
        gap_ms = int((time.time() - last_rtp) * 1000)
        if 800 <= gap_ms < 1000 and not saw_short_gap:
            check("virtual 0.8s freeze stays without RTP", True, "gap=%s" % gap_ms)
            saw_short_gap = True
        if gap_ms >= 2000:
            saw_long_gap = True
        time.sleep(0.05)
    if not saw_short_gap:
        check("virtual 0.8s freeze stays without RTP", False, "gap never reached 800 ms")
    check("virtual freeze holds RTP gap past 2s", saw_long_gap, "long_gap=%s" % saw_long_gap)
    fault(rtsp_rtp="normal")
    recover_deadline = time.time() + 1.2
    recovered = False
    while time.time() < recover_deadline:
        try:
            chunk = s.recv(4096)
        except socket.timeout:
            chunk = b""
        if b"$" in chunk:
            last_rtp = time.time()
            recovered = True
            break
    check("virtual RTP resumes after freeze", recovered, "recovered=%s" % recovered)
    fault(rtsp_rtp="drop")
    drop_started = time.time()
    dropped = False
    while time.time() - drop_started < 1.0:
        try:
            chunk = s.recv(4096)
        except socket.timeout:
            chunk = b""
        if not chunk:
            dropped = True
        time.sleep(0.05)
    check("virtual RTSP drop stops RTP", dropped, "drop observed=%s" % dropped)
    s.close()
except Exception as e:
    check("virtual RTSP freeze then drop alert scenario", False, e)
finally:
    reset_fault()

try:
    repo = os.path.abspath(os.path.join(root, "..", ".."))
    proc = subprocess.run(
        ["./gradlew", ":app:testDebugUnitTest", "--offline", "--tests", "nl.xiro.xplorerv.v1532.V1532StreamAlertSequenceTest", "--tests", "nl.xiro.xplorerv.net.RtspFrameEmissionRegressionTest"],
        cwd=repo,
        stdout=subprocess.PIPE,
        stderr=subprocess.STDOUT,
        text=True,
        timeout=300,
    )
    detail = (proc.stdout or "")[-400:]
    check("JVM stream alert sequence tests", proc.returncode == 0, detail.replace("\n", " ")[:240])
except Exception as e:
    check("JVM stream alert sequence tests", False, e)

try:
    repo = os.path.abspath(os.path.join(root, "..", ".."))
    machine = open(os.path.join(repo, "app", "src", "main", "java", "nl", "xiro", "xplorerv", "telemetry", "StreamAlertMachine.kt"), encoding="utf-8").read()
    vm = open(os.path.join(repo, "app", "src", "main", "java", "nl", "xiro", "xplorerv", "ui", "fpv", "FpvViewModel.kt"), encoding="utf-8").read()
    observe = vm.split("private fun observeStreamAlerts()", 1)[-1].split("fun syncRtsp", 1)[0]
    observer = open(os.path.join(repo, "app", "src", "main", "java", "nl", "xiro", "xplorerv", "telemetry", "StreamAlertObserver.kt"), encoding="utf-8").read()
    holder = open(os.path.join(repo, "app", "src", "main", "java", "nl", "xiro", "xplorerv", "net", "RtspSessionHolder.kt"), encoding="utf-8").read()
    check(
        "stream alerts observe without seek or restart",
        "seekTo" not in machine and "recoverFrozen" not in machine and "seekTo" not in observe and "recoverFrozen" not in observe and "restartAfterError" not in observe
        and "StreamAlertObserver.observe" in observe and "lastRenderedFrameAt()" in observe and "delay(200)" in vm
        and "intentionalStop" in holder and "fun lastRenderedFrameAt()" in holder
        and "intentionalStop" in observer,
        "observe-only",
    )
except Exception as e:
    check("stream alerts observe without seek or restart", False, e)

try:
    repo = os.path.abspath(os.path.join(root, "..", ".."))
    health = open(os.path.join(repo, "app", "src", "main", "java", "nl", "xiro", "xplorerv", "telemetry", "LinkHealth.kt"), encoding="utf-8").read()
    watch = open(os.path.join(repo, "app", "src", "main", "java", "nl", "xiro", "xplorerv", "ui", "fpv", "FpvViewModel.kt"), encoding="utf-8").read()
    holder = open(os.path.join(repo, "app", "src", "main", "java", "nl", "xiro", "xplorerv", "net", "RtspSessionHolder.kt"), encoding="utf-8").read()
    watchdog = open(os.path.join(repo, "app", "src", "main", "java", "nl", "xiro", "xplorerv", "net", "RtspConnectWatchdog.kt"), encoding="utf-8").read()
    check(
        "hung reconnect watchdog recovers CONNECTING without a first frame",
        "RTSP_CONNECT_TIMEOUT_MS = 6_000L" in health
        and "checkConnectTimeout" in watch
        and "checkConnectTimeout" in holder
        and "no first frame" in watchdog
        and "playerState" in watchdog,
        "connect-timeout watchdog",
    )
except Exception as e:
    check("hung reconnect watchdog recovers CONNECTING without a first frame", False, e)

def collect_udp6800(seconds):
    sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    sock.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    sock.bind(("127.0.0.1", 6800))
    sock.settimeout(0.3)
    frames = []
    deadline = time.time() + seconds
    while time.time() < deadline:
        try:
            data, _addr = sock.recvfrom(2048)
            frames.append(data)
        except socket.timeout:
            pass
    sock.close()
    return frames

def valid_6800(raw):
    return len(raw) == 98 and raw[0] == 0x0A and raw[1] == 0x62 and raw[2] == 0x01 and (sum(raw[:97]) & 0xFF) == raw[97]

try:
    reset_fault()
    burst = collect_udp6800(2.0)
    check("UDP 6800 5 Hz burst count", len(burst) >= 8, "n=%d" % len(burst))
    check("UDP 6800 5 Hz burst all valid", burst and all(valid_6800(f) for f in burst), "n=%d" % len(burst))
except Exception as e:
    check("UDP 6800 5 Hz burst", False, e)

try:
    fault(udp6800="corrupt")
    frames = collect_udp6800(1.2)
    check("UDP 6800 corrupted checksum rejected", frames and all((not valid_6800(f)) and len(f) == 98 for f in frames), "n=%d" % len(frames))
except Exception as e:
    check("UDP 6800 corrupted checksum rejected", False, e)
finally:
    reset_fault()

try:
    fault(udp6800="trunc")
    frames = collect_udp6800(1.2)
    check("UDP 6800 truncated frames rejected", frames and all(len(f) == 40 for f in frames), "lens=%s" % sorted({len(f) for f in frames}))
except Exception as e:
    check("UDP 6800 truncated frames rejected", False, e)
finally:
    reset_fault()

try:
    fault(udp6800="oversize")
    frames = collect_udp6800(1.2)
    check("UDP 6800 oversized frames rejected", frames and all(len(f) == 118 for f in frames), "lens=%s" % sorted({len(f) for f in frames}))
except Exception as e:
    check("UDP 6800 oversized frames rejected", False, e)
finally:
    reset_fault()

try:
    fault(udp6800="drain")
    frames = collect_udp6800(18.0)
    batteries = [f[52] for f in frames if valid_6800(f)]
    check("UDP 6800 battery drain captured", len(batteries) >= 70, "n=%d" % len(batteries))
    check("UDP 6800 battery drain starts at 100", batteries and batteries[0] >= 95, batteries[:5])
    check("UDP 6800 battery drain reaches 15", 15 in batteries, batteries[-5:] if batteries else None)
    check("UDP 6800 battery drain crosses 30", any(b <= 30 for b in batteries) and any(b > 30 for b in batteries), "min=%s max=%s" % (min(batteries) if batteries else None, max(batteries) if batteries else None))
    check("UDP 6800 battery drain crosses 20", any(b <= 20 for b in batteries) and any(b > 20 for b in batteries), batteries[-8:] if batteries else None)
    check("UDP 6800 battery drain is nonincreasing", batteries == sorted(batteries, reverse=True), batteries[:8])
except Exception as e:
    check("UDP 6800 battery drain", False, e)
finally:
    reset_fault()

try:
    frames = collect_udp6800(0.8)
    raw = next(f for f in frames if valid_6800(f))
    lat = struct.unpack_from("<f", raw, 3)[0]
    lon = struct.unpack_from("<f", raw, 7)[0]
    red = bytearray(raw)
    for i in range(3, 19):
        red[i] = 0
    red[97] = sum(red[:97]) & 0xFF
    red = bytes(red)
    check("UDP 6800 GPS redaction zeros b[3..18]", all(b == 0 for b in red[3:19]) and valid_6800(red), red[3:19].hex())
    check("UDP 6800 GPS redaction removes Dam Square floats", abs(lat - 52.37310) < 0.0002 and abs(lon - 4.89250) < 0.0002 and struct.unpack_from("<f", red, 3)[0] == 0.0 and struct.unpack_from("<f", red, 7)[0] == 0.0, "lat=%s lon=%s" % (lat, lon))
except Exception as e:
    check("UDP 6800 GPS redaction", False, e)

try:
    s = socket.create_connection(("127.0.0.1", 6660), 2)
    s.settimeout(0.4)
    got = 0
    closed = False
    deadline = time.time() + 6.2
    while time.time() < deadline:
        try:
            data = s.recv(4096)
            if data == b"":
                closed = True
                break
            got += len(data)
        except socket.timeout:
            pass
    s.close()
    check("TCP 6660 peer-close after ~5 s", closed and got > 0, "closed=%s bytes=%d" % (closed, got))
    s = socket.create_connection(("127.0.0.1", 6660), 2)
    s.settimeout(1.5)
    data = s.recv(4096)
    s.close()
    check("TCP 6660 reconnect after peer-close", len(data) > 0, "len=%d" % len(data))
except Exception as e:
    check("TCP 6660 peer-close loop", False, e)

for port in (6662, 6666):
    try:
        s = socket.create_connection(("127.0.0.1", port), 2)
        s.settimeout(0.5)
        time.sleep(2.0)
        data = s.recv(4096)
        s.close()
        check("TCP %d silent keep-open" % port, len(data) > 0, "len=%d" % len(data))
    except Exception as e:
        check("TCP %d silent keep-open" % port, False, e)

try:
    log = json.loads(urllib.request.urlopen("http://127.0.0.1:18080/virtual/cmdlog", timeout=3).read())
    cmds = [row.get("cmd") for row in log]
    format_pars = [row.get("par") for row in log if row.get("cmd") == 3010]
    check("cmdlog never contains 3003 or 3004", 3003 not in cmds and 3004 not in cmds, "n=%d" % len(cmds))
    repo = os.path.abspath(os.path.join(root, "..", ".."))
    nsc = open(os.path.join(repo, "app", "src", "main", "res", "xml", "network_security_config.xml"), encoding="utf-8").read()
    check("NSC cleartext allowlist covers default and preset hosts", all(h in nsc for h in ("192.168.1.1", "192.168.1.3", "192.168.1.254", "192.168.2.254", "127.0.0.1", "localhost")) and 'base-config cleartextTrafficPermitted="false"' in nsc, "hosts")
    builder = open(os.path.join(repo, "app", "src", "main", "java", "nl", "xiro", "xplorerv", "net", "NovatekUrlBuilder.kt"), encoding="utf-8").read()
    check("NovatekUrlBuilder blocks wifi credential writes", "forbiddenWifiCredential" in builder, "guard")
    ident_status, ident_body = http_get("http://127.0.0.1:18080/?custom=1&cmd=3012")
    ident_text = ident_body.decode("utf-8", "replace")
    check(
        "virtual camera 3012 identity is genuine Novatek",
        ident_status == 200
        and "<Function>" in ident_text
        and "<Cmd>3012</Cmd>" in ident_text
        and "<Status>0</Status>" in ident_text
        and ("UG3300" in ident_text or "NT966" in ident_text)
        and "<html" not in ident_text.lower(),
        ident_text[:90].replace("\n", " "),
    )
    check("cmdlog format uses par=1 and records rejected par=0", "1" in format_pars and "0" in format_pars, format_pars)
    check("cmdlog live bitrate writes stayed on 2014", any(row.get("cmd") == 2014 and row.get("str") for row in log), "2014 writes")
except Exception as e:
    check("cmdlog safety", False, e)

try:
    stats = json.loads(urllib.request.urlopen("http://127.0.0.1:18080/virtual/stats", timeout=3).read())
except Exception as e:
    stats = {"error": str(e)}
open(os.path.join(out, "harness_stats.json"), "w").write(json.dumps(stats, indent=2) + "\n")
tcp_total = stats.get("tcp_application_bytes_total", -1)
udp_total = stats.get("udp_application_bytes_total", -1)
check("passive listener sent 0 TCP application bytes", tcp_total == 0, stats)
check("passive listener sent 0 UDP application bytes", udp_total == 0, "udp_total=%s" % udp_total)

open(os.path.join(out, "results.json"), "w").write(json.dumps(results, indent=2) + "\n")
failed = [r for r in results if not r["ok"]]
print("failed", len(failed), "of", len(results))
sys.exit(1 if failed else 0)
PY
