#!/usr/bin/env python3
"""
probe_telemetry.py - read-only / passive helper for XIRO Xplorer V telemetry recovery.

Standard library only (Python 3.8+).

SAFETY
  * "listen" never calls send()/sendto()/write() on any socket. It only:
      - opens TCP connections to the drone / range extender and READS whatever
        the device sends on its own (a TCP handshake is unavoidable when
        connecting; no application bytes are written), and
      - binds local UDP ports and records datagrams that arrive unsolicited.
  * Nothing in this script builds or transmits flight-controller, motor,
    gimbal or camera commands.
  * "analyze" only reads capture files from disk.

Subcommands
  listen    passively record unsolicited traffic (JSONL + .bin per endpoint)
  analyze   inspect a JSONL / hex / .pcap / .pcapng capture

Examples
  python3 probe_telemetry.py listen --seconds 120 --out /tmp/xiro_listen
  python3 probe_telemetry.py listen --seconds 60 --tcp-mode both --udp-mode both
  python3 probe_telemetry.py analyze capture.pcap --hint lat=52.37 --hint lon=4.90 \
        --hint alt=10 --hint voltage=15.2 --hint percent=80 --report /tmp/report.txt
  python3 probe_telemetry.py analyze listen_dir/ --dump-frames 5
"""

import argparse
import datetime as _dt
import errno
import glob
import ipaddress
import json
import math
import os
import select
import socket
import struct
import sys
import time
from collections import Counter, defaultdict

VERSION = "1.0.0"

# Endpoints known from the original APK (com.zero.zdsdk.ZDFlight.network.FlightNetworkConstants).
# role is descriptive only.
DEFAULT_TCP_TARGETS = [
    ("192.168.2.254", 6666, "flight controller: drone params (TCP_DRONE_PARAMS_PORT)"),
    ("192.168.2.254", 6662, "drone params camera port (TCP_DRONE_PARAMS_CAMERA_PORT)"),
    ("192.168.2.254", 6660, "high frequency data (TCP_DRONE_PARAMS_HIGH_FREQUENCY)"),
    ("192.168.2.254", 7088, "TCP_PORT constant (7088)"),
    ("192.168.1.3", 16662, "range extender (TCP_XPLORER_UPDATED_RELAY_PORT)"),
]
DEFAULT_UDP_PORTS = [
    (6800, "UDP_RCV_DRONE_PARAMS_PORT"),
    (7088, "UDP_PORT / UDP_RCV_PORT"),
    (8666, "UDP_XPLORER_UPDATED_PORT (range extender)"),
]
KNOWN_HOSTS = {"192.168.2.254": "flight controller", "192.168.1.3": "range extender",
               "192.168.1.254": "camera"}


def now_iso():
    return _dt.datetime.now().astimezone().isoformat(timespec="milliseconds")


def hexdump(data, width=16, indent="    "):
    lines = []
    for off in range(0, len(data), width):
        chunk = data[off:off + width]
        hx = " ".join("%02x" % b for b in chunk)
        asc = "".join(chr(b) if 32 <= b < 127 else "." for b in chunk)
        lines.append("%s%04x  %-*s  %s" % (indent, off, width * 3 - 1, hx, asc))
    return "\n".join(lines)


# --------------------------------------------------------------------------------------
# listen
# --------------------------------------------------------------------------------------

class Recorder:
    def __init__(self, outdir):
        self.outdir = outdir
        os.makedirs(outdir, exist_ok=True)
        stamp = _dt.datetime.now().strftime("%Y%m%d_%H%M%S")
        self.jsonl_path = os.path.join(outdir, "listen_%s.jsonl" % stamp)
        self.jsonl = open(self.jsonl_path, "a", encoding="utf-8")
        self.bin_files = {}
        self.counts = Counter()
        self.bytes = Counter()
        self.t0 = time.time()

    def event(self, kind, endpoint, **kw):
        rec = {"ts": now_iso(), "t": round(time.time() - self.t0, 6), "event": kind,
               "endpoint": endpoint}
        rec.update(kw)
        self.jsonl.write(json.dumps(rec) + "\n")
        self.jsonl.flush()

    def packet(self, proto, endpoint, src, sport, dst, dport, data, direction):
        key = "%s_%s" % (proto, endpoint.replace(":", "_").replace(".", "-"))
        if key not in self.bin_files:
            self.bin_files[key] = open(os.path.join(self.outdir, key + ".bin"), "ab")
        self.bin_files[key].write(data)
        self.bin_files[key].flush()
        self.counts[endpoint] += 1
        self.bytes[endpoint] += len(data)
        rec = {"ts": now_iso(), "t": round(time.time() - self.t0, 6), "proto": proto,
               "endpoint": endpoint, "dir": direction, "src": src, "sport": sport,
               "dst": dst, "dport": dport, "len": len(data), "hex": data.hex()}
        self.jsonl.write(json.dumps(rec) + "\n")
        self.jsonl.flush()
        print("[%s] %s %s:%s -> %s:%s  %d bytes  %s" % (
            rec["ts"][11:23], proto.upper(), src, sport, dst, dport, len(data),
            data[:32].hex() + ("..." if len(data) > 32 else "")))

    def close(self):
        self.jsonl.close()
        for f in self.bin_files.values():
            f.close()


def parse_hostport(s, default_port=None):
    if ":" in s:
        h, p = s.rsplit(":", 1)
        return h, int(p)
    if default_port is None:
        raise ValueError("expected host:port, got %r" % s)
    return s, default_port


class TcpPassive:
    """Connect to a TCP port and only read. Never writes application data."""

    def __init__(self, host, port, role, rec, timeout):
        self.host, self.port, self.role, self.rec = host, port, role, rec
        self.timeout = timeout
        self.sock = None
        self.state = "idle"
        self.next_try = 0.0
        self.endpoint = "%s:%d" % (host, port)
        self.local = None

    def start_connect(self):
        s = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
        s.setblocking(False)
        err = s.connect_ex((self.host, self.port))
        self.sock = s
        if err == 0:
            self._connected()
        elif err in (errno.EINPROGRESS, errno.EWOULDBLOCK, errno.EALREADY):
            self.state = "connecting"
        else:
            self._failed(os.strerror(err))

    def _connected(self):
        self.state = "connected"
        try:
            self.local = self.sock.getsockname()
        except OSError:
            self.local = ("?", 0)
        self.rec.event("tcp_connected", self.endpoint, role=self.role, local=list(self.local))
        print("[tcp] connected to %s (%s) - reading only" % (self.endpoint, self.role))

    def _failed(self, why):
        self.rec.event("tcp_connect_failed", self.endpoint, role=self.role, error=why)
        print("[tcp] %s connect failed: %s (retry later)" % (self.endpoint, why))
        self.close_sock()
        self.state = "waiting"
        self.next_try = time.time() + 5.0

    def close_sock(self):
        if self.sock is not None:
            try:
                self.sock.close()
            except OSError:
                pass
        self.sock = None

    def finish_connect(self):
        err = self.sock.getsockopt(socket.SOL_SOCKET, socket.SO_ERROR)
        if err == 0:
            self._connected()
        else:
            self._failed(os.strerror(err))

    def readable(self):
        try:
            data = self.sock.recv(65535)
        except (BlockingIOError, InterruptedError):
            return
        except OSError as e:
            self.rec.event("tcp_error", self.endpoint, error=str(e))
            print("[tcp] %s error: %s" % (self.endpoint, e))
            data = b""
        if data == b"":
            self.rec.event("tcp_closed_by_peer", self.endpoint)
            print("[tcp] %s closed by peer" % self.endpoint)
            self.close_sock()
            self.state = "waiting"
            self.next_try = time.time() + 5.0
            return
        lp = self.local[1] if self.local else 0
        self.rec.packet("tcp", self.endpoint, self.host, self.port,
                        self.local[0] if self.local else "?", lp, data, "device->host")


def cmd_listen(args):
    rec = Recorder(args.out)
    print("probe_telemetry %s listen - PASSIVE. No application bytes are sent." % VERSION)
    print("Log: %s" % rec.jsonl_path)

    tcp_targets = list(DEFAULT_TCP_TARGETS)
    for t in args.tcp or []:
        h, p = parse_hostport(t)
        tcp_targets.append((h, p, "user supplied"))
    udp_ports = list(DEFAULT_UDP_PORTS)
    for p in args.udp_port or []:
        udp_ports.append((int(p), "user supplied"))

    tcp_conns = []
    tcp_servers = []
    if args.tcp_mode in ("connect", "both") and not args.no_tcp:
        for h, p, role in tcp_targets:
            tcp_conns.append(TcpPassive(h, p, role, rec, args.connect_timeout))
    if args.tcp_mode in ("accept", "both") and not args.no_tcp:
        ports = sorted(set([p for _, p, _ in tcp_targets] + [6660, 6662, 6666, 7088, 16662]))
        for p in ports:
            s = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
            s.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
            try:
                s.bind(("0.0.0.0", p))
                s.listen(4)
                s.setblocking(False)
                tcp_servers.append((s, p))
                rec.event("tcp_listening", "0.0.0.0:%d" % p)
                print("[tcp] accepting connections on local port %d (read only)" % p)
            except OSError as e:
                rec.event("tcp_listen_failed", "0.0.0.0:%d" % p, error=str(e))
                print("[tcp] cannot listen on %d: %s" % (p, e))
                s.close()

    udp_socks = []
    if not args.no_udp:
        bind_ports = set()
        if args.udp_mode in ("bind", "both"):
            bind_ports.update(p for p, _ in udp_ports)
        for p in sorted(bind_ports):
            s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
            s.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
            try:
                s.setsockopt(socket.SOL_SOCKET, socket.SO_BROADCAST, 1)
            except OSError:
                pass
            try:
                s.bind(("0.0.0.0", p))
                s.setblocking(False)
                udp_socks.append((s, "udp-bind:%d" % p))
                rec.event("udp_bound", "0.0.0.0:%d" % p)
                print("[udp] bound local port %d (receive only)" % p)
            except OSError as e:
                rec.event("udp_bind_failed", "0.0.0.0:%d" % p, error=str(e))
                print("[udp] cannot bind %d: %s" % (p, e))
                s.close()
        if args.udp_mode in ("connect", "both"):
            # UDP connect() only sets the default peer in the kernel; it sends nothing.
            hosts = args.udp_host or ["192.168.2.254", "192.168.1.3"]
            for h in hosts:
                for p, role in udp_ports:
                    s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
                    try:
                        s.bind(("0.0.0.0", 0))
                        s.connect((h, p))
                        s.setblocking(False)
                        udp_socks.append((s, "udp-conn:%s:%d" % (h, p)))
                        rec.event("udp_connected_no_send", "%s:%d" % (h, p), role=role,
                                  local=list(s.getsockname()))
                        print("[udp] local port %d connected (no send) to %s:%d" % (
                            s.getsockname()[1], h, p))
                    except OSError as e:
                        rec.event("udp_connect_failed", "%s:%d" % (h, p), error=str(e))
                        print("[udp] connect %s:%d failed: %s" % (h, p, e))
                        s.close()

    clients = {}  # accepted tcp sockets -> (peer, localport)
    deadline = time.time() + args.seconds
    try:
        while time.time() < deadline:
            now = time.time()
            rlist = []
            wlist = []
            for c in tcp_conns:
                if c.state in ("idle",) or (c.state == "waiting" and now >= c.next_try):
                    c.start_connect()
                if c.state == "connecting":
                    wlist.append(c.sock)
                elif c.state == "connected":
                    rlist.append(c.sock)
            for s, _ in tcp_servers:
                rlist.append(s)
            for s in clients:
                rlist.append(s)
            for s, _ in udp_socks:
                rlist.append(s)
            if not rlist and not wlist:
                time.sleep(0.2)
                continue
            try:
                rl, wl, _ = select.select(rlist, wlist, [], 0.5)
            except InterruptedError:
                continue
            for c in tcp_conns:
                if c.sock is None:
                    continue
                if c.state == "connecting" and c.sock in wl:
                    c.finish_connect()
                if c.state == "connected" and c.sock in rl:
                    c.readable()
            for s, p in tcp_servers:
                if s in rl:
                    try:
                        cs, peer = s.accept()
                        cs.setblocking(False)
                        clients[cs] = (peer, p)
                        rec.event("tcp_accepted", "local:%d" % p, peer=list(peer))
                        print("[tcp] %s:%d connected to our local port %d" % (peer[0], peer[1], p))
                    except OSError:
                        pass
            for cs in list(clients):
                if cs in rl:
                    peer, p = clients[cs]
                    try:
                        data = cs.recv(65535)
                    except (BlockingIOError, InterruptedError):
                        continue
                    except OSError:
                        data = b""
                    if not data:
                        rec.event("tcp_client_closed", "local:%d" % p, peer=list(peer))
                        cs.close()
                        del clients[cs]
                        continue
                    rec.packet("tcp", "local:%d" % p, peer[0], peer[1], "local", p, data,
                               "device->host")
            for s, label in udp_socks:
                if s in rl:
                    for _ in range(200):
                        try:
                            data, peer = s.recvfrom(65535)
                        except (BlockingIOError, InterruptedError):
                            break
                        except OSError as e:
                            rec.event("udp_error", label, error=str(e))
                            break
                        lport = s.getsockname()[1]
                        rec.packet("udp", label, peer[0], peer[1], "local", lport, data,
                                   "device->host")
    except KeyboardInterrupt:
        print("\nStopped by user.")
    finally:
        for c in tcp_conns:
            c.close_sock()
        for s, _ in tcp_servers:
            s.close()
        for cs in clients:
            cs.close()
        for s, _ in udp_socks:
            s.close()
        print("\nSummary (packets / bytes per endpoint):")
        if not rec.counts:
            print("  no unsolicited data received.")
            print("  This is a valid result: many devices only answer after a request,")
            print("  and this tool deliberately sends none. Use a capture of the ORIGINAL")
            print("  app (e.g. PCAPdroid) to see request/response traffic.")
        for ep in sorted(rec.counts):
            print("  %-28s %6d packets %8d bytes" % (ep, rec.counts[ep], rec.bytes[ep]))
        print("JSONL: %s" % rec.jsonl_path)
        rec.close()
    return 0


# --------------------------------------------------------------------------------------
# capture readers
# --------------------------------------------------------------------------------------

class Frame:
    __slots__ = ("ts", "proto", "src", "sport", "dst", "dport", "data", "tcp_seq", "source")

    def __init__(self, ts, proto, src, sport, dst, dport, data, tcp_seq=None, source=""):
        self.ts = ts
        self.proto = proto
        self.src = src
        self.sport = sport
        self.dst = dst
        self.dport = dport
        self.data = data
        self.tcp_seq = tcp_seq
        self.source = source


def _ip4(b):
    return ".".join(str(x) for x in b)


def _ip6(b):
    try:
        return str(ipaddress.IPv6Address(b))
    except Exception:
        return b.hex()


def parse_l3(linktype, pkt):
    """Return (ethertype_kind, payload) where kind is 'ip4', 'ip6' or None."""
    if linktype == 1:  # Ethernet
        if len(pkt) < 14:
            return None, b""
        et = struct.unpack("!H", pkt[12:14])[0]
        off = 14
        while et in (0x8100, 0x88A8, 0x9100) and len(pkt) >= off + 4:
            et = struct.unpack("!H", pkt[off + 2:off + 4])[0]
            off += 4
        if et == 0x0800:
            return "ip4", pkt[off:]
        if et == 0x86DD:
            return "ip6", pkt[off:]
        return None, b""
    if linktype in (101, 12, 14):  # RAW IP
        if not pkt:
            return None, b""
        v = pkt[0] >> 4
        return ("ip4" if v == 4 else "ip6" if v == 6 else None), pkt
    if linktype == 113:  # Linux cooked v1
        if len(pkt) < 16:
            return None, b""
        et = struct.unpack("!H", pkt[14:16])[0]
        if et == 0x0800:
            return "ip4", pkt[16:]
        if et == 0x86DD:
            return "ip6", pkt[16:]
        if et in (0, 3) and len(pkt) > 16:  # some captures store proto 0
            v = pkt[16] >> 4
            return ("ip4" if v == 4 else "ip6" if v == 6 else None), pkt[16:]
        return None, b""
    if linktype == 276:  # Linux cooked v2
        if len(pkt) < 20:
            return None, b""
        et = struct.unpack("!H", pkt[0:2])[0]
        if et == 0x0800:
            return "ip4", pkt[20:]
        if et == 0x86DD:
            return "ip6", pkt[20:]
        return None, b""
    if linktype == 0:  # BSD loopback
        if len(pkt) < 4:
            return None, b""
        fam_le = struct.unpack("<I", pkt[:4])[0]
        fam_be = struct.unpack(">I", pkt[:4])[0]
        fam = fam_le if fam_le in (2, 24, 28, 30) else fam_be
        if fam == 2:
            return "ip4", pkt[4:]
        if fam in (24, 28, 30):
            return "ip6", pkt[4:]
        return None, b""
    # Unknown link type: try to guess
    if len(pkt) >= 14:
        et = struct.unpack("!H", pkt[12:14])[0]
        if et == 0x0800:
            return "ip4", pkt[14:]
        if et == 0x86DD:
            return "ip6", pkt[14:]
    if pkt:
        v = pkt[0] >> 4
        if v in (4, 6):
            return ("ip4" if v == 4 else "ip6"), pkt
    return None, b""


def parse_ip(kind, p, ts, out, source):
    if kind == "ip4":
        if len(p) < 20:
            return
        ihl = (p[0] & 0x0F) * 4
        if ihl < 20 or len(p) < ihl:
            return
        total = struct.unpack("!H", p[2:4])[0]
        flags_frag = struct.unpack("!H", p[6:8])[0]
        if flags_frag & 0x1FFF:
            return  # non-first fragment: skip
        proto = p[9]
        src = _ip4(p[12:16])
        dst = _ip4(p[16:20])
        body = p[ihl:total] if 0 < total <= len(p) else p[ihl:]
    elif kind == "ip6":
        if len(p) < 40:
            return
        plen = struct.unpack("!H", p[4:6])[0]
        proto = p[6]
        src = _ip6(p[8:24])
        dst = _ip6(p[24:40])
        body = p[40:40 + plen] if plen else p[40:]
        hops = 0
        while proto in (0, 43, 60) and len(body) >= 2 and hops < 8:
            nxt = body[0]
            hlen = (body[1] + 1) * 8
            body = body[hlen:]
            proto = nxt
            hops += 1
        if proto == 44:
            return
    else:
        return
    if proto == 17 and len(body) >= 8:
        sport, dport, ulen = struct.unpack("!HHH", body[:6])
        data = body[8:ulen] if 8 <= ulen <= len(body) else body[8:]
        out.append(Frame(ts, "udp", src, sport, dst, dport, data, source=source))
    elif proto == 6 and len(body) >= 20:
        sport, dport, seq = struct.unpack("!HHI", body[:8])
        doff = (body[12] >> 4) * 4
        if doff < 20 or len(body) < doff:
            return
        data = body[doff:]
        if data:
            out.append(Frame(ts, "tcp", src, sport, dst, dport, data, tcp_seq=seq, source=source))


def read_pcap(path, blob):
    out = []
    magic = blob[:4]
    if magic in (b"\xd4\xc3\xb2\xa1", b"\x4d\x3c\xb2\xa1"):
        endian, nano = "<", magic == b"\x4d\x3c\xb2\xa1"
    elif magic in (b"\xa1\xb2\xc3\xd4", b"\xa1\xb2\x3c\x4d"):
        endian, nano = ">", magic == b"\xa1\xb2\x3c\x4d"
    else:
        raise ValueError("not a classic pcap")
    if len(blob) < 24:
        raise ValueError("truncated pcap header")
    linktype = struct.unpack(endian + "I", blob[20:24])[0] & 0xFFFF
    off = 24
    n = 0
    while off + 16 <= len(blob):
        ts_sec, ts_frac, incl, orig = struct.unpack(endian + "IIII", blob[off:off + 16])
        off += 16
        if incl > len(blob) - off:
            break
        pkt = blob[off:off + incl]
        off += incl
        n += 1
        ts = ts_sec + ts_frac / (1e9 if nano else 1e6)
        kind, p = parse_l3(linktype, pkt)
        if kind:
            parse_ip(kind, p, ts, out, os.path.basename(path))
    return out, n, linktype


def read_pcapng(path, blob):
    out = []
    off = 0
    endian = "<"
    interfaces = []  # (linktype, ts_divisor)
    n = 0
    while off + 12 <= len(blob):
        btype_raw = blob[off:off + 4]
        if btype_raw == b"\x0a\x0d\x0d\x0a":
            bom = blob[off + 8:off + 12]
            endian = "<" if bom == b"\x4d\x3c\x2b\x1a" else ">"
            interfaces = []
        btype, blen = struct.unpack(endian + "II", blob[off:off + 8])
        if blen < 12 or off + blen > len(blob):
            break
        body = blob[off + 8:off + blen - 4]
        if btype == 1 and len(body) >= 8:  # IDB
            lt = struct.unpack(endian + "H", body[0:2])[0]
            div = 1e6
            o = 8
            while o + 4 <= len(body):
                code, olen = struct.unpack(endian + "HH", body[o:o + 4])
                val = body[o + 4:o + 4 + olen]
                if code == 0:
                    break
                if code == 9 and olen >= 1:
                    v = val[0]
                    div = float(2 ** (v & 0x7F)) if v & 0x80 else float(10 ** v)
                o += 4 + ((olen + 3) & ~3)
            interfaces.append((lt, div))
        elif btype == 6 and len(body) >= 20:  # EPB
            iface, th, tl, caplen, origlen = struct.unpack(endian + "IIIII", body[:20])
            pkt = body[20:20 + caplen]
            lt, div = interfaces[iface] if iface < len(interfaces) else (1, 1e6)
            ts = ((th << 32) | tl) / div
            n += 1
            kind, p = parse_l3(lt, pkt)
            if kind:
                parse_ip(kind, p, ts, out, os.path.basename(path))
        elif btype == 3 and len(body) >= 4:  # SPB
            lt = interfaces[0][0] if interfaces else 1
            pkt = body[4:]
            n += 1
            kind, p = parse_l3(lt, pkt)
            if kind:
                parse_ip(kind, p, float(n), out, os.path.basename(path))
        elif btype == 2 and len(body) >= 20:  # obsolete packet block
            iface, _drops, th, tl, caplen, origlen = struct.unpack(endian + "HHIIII", body[:20])
            pkt = body[20:20 + caplen]
            lt, div = interfaces[iface] if iface < len(interfaces) else (1, 1e6)
            ts = ((th << 32) | tl) / div
            n += 1
            kind, p = parse_l3(lt, pkt)
            if kind:
                parse_ip(kind, p, ts, out, os.path.basename(path))
        off += blen
    return out, n


def _hex_to_bytes(s):
    s = s.strip().replace(" ", "").replace(":", "").replace("-", "")
    if s.lower().startswith("0x"):
        s = s[2:]
    if not s or len(s) % 2 or any(c not in "0123456789abcdefABCDEF" for c in s):
        return None
    return bytes.fromhex(s)


def read_text(path):
    """JSONL (listen output or generic) or plain hex lines."""
    out = []
    idx = 0
    with open(path, "r", encoding="utf-8", errors="replace") as f:
        for line in f:
            line = line.strip()
            if not line or line.startswith("#"):
                continue
            idx += 1
            if line.startswith("{"):
                try:
                    o = json.loads(line)
                except ValueError:
                    continue
                hx = o.get("hex") or o.get("data") or o.get("payload")
                if not isinstance(hx, str):
                    continue
                data = _hex_to_bytes(hx)
                if data is None:
                    continue
                ts = o.get("t", o.get("ts", idx))
                if isinstance(ts, str):
                    try:
                        ts = _dt.datetime.fromisoformat(ts).timestamp()
                    except ValueError:
                        ts = float(idx)
                proto = str(o.get("proto", "raw")).lower()
                src = str(o.get("src", "?"))
                dst = str(o.get("dst", "?"))
                sport = int(o.get("sport", 0) or 0)
                dport = int(o.get("dport", 0) or 0)
                out.append(Frame(float(ts), proto, src, sport, dst, dport, data,
                                 source=os.path.basename(path)))
            else:
                # allow "timestamp hex..." ; otherwise whole line hex
                parts = line.split(None, 1)
                ts = float(idx)
                hexpart = line
                if len(parts) == 2:
                    try:
                        ts = float(parts[0])
                        hexpart = parts[1]
                    except ValueError:
                        pass
                data = _hex_to_bytes(hexpart)
                if data is None:
                    continue
                out.append(Frame(ts, "raw", "?", 0, "?", 0, data, source=os.path.basename(path)))
    return out


def load_capture(path):
    frames = []
    notes = []
    paths = []
    if os.path.isdir(path):
        for ext in ("*.jsonl", "*.pcap", "*.pcapng", "*.hex", "*.txt"):
            paths.extend(sorted(glob.glob(os.path.join(path, ext))))
    else:
        paths = [path]
    for p in paths:
        with open(p, "rb") as f:
            blob = f.read()
        try:
            if blob[:4] in (b"\xd4\xc3\xb2\xa1", b"\xa1\xb2\xc3\xd4", b"\x4d\x3c\xb2\xa1",
                            b"\xa1\xb2\x3c\x4d"):
                fr, n, lt = read_pcap(p, blob)
                notes.append("%s: classic pcap, linktype %d, %d packets, %d TCP/UDP payloads"
                             % (p, lt, n, len(fr)))
                frames.extend(fr)
            elif blob[:4] == b"\x0a\x0d\x0d\x0a":
                fr, n = read_pcapng(p, blob)
                notes.append("%s: pcapng, %d packets, %d TCP/UDP payloads" % (p, n, len(fr)))
                frames.extend(fr)
            else:
                fr = read_text(p)
                notes.append("%s: text/JSONL, %d records" % (p, len(fr)))
                frames.extend(fr)
        except Exception as e:
            notes.append("%s: could not read (%s)" % (p, e))
    frames.sort(key=lambda x: x.ts)
    return frames, notes


# --------------------------------------------------------------------------------------
# analysis
# --------------------------------------------------------------------------------------

def dedup_tcp(frames):
    """Drop TCP retransmissions (same 4-tuple, seq and payload)."""
    seen = set()
    out = []
    dropped = 0
    for f in frames:
        if f.proto == "tcp" and f.tcp_seq is not None:
            k = (f.src, f.sport, f.dst, f.dport, f.tcp_seq, f.data)
            if k in seen:
                dropped += 1
                continue
            seen.add(k)
        out.append(f)
    return out, dropped


def direction_key(f):
    return (f.proto, f.src, f.sport, f.dst, f.dport)


def split_by_sync(data, sync):
    """Split a concatenated byte stream at occurrences of sync bytes."""
    if not sync:
        return [data]
    idx = []
    start = 0
    while True:
        i = data.find(sync, start)
        if i < 0:
            break
        idx.append(i)
        start = i + 1
    if not idx:
        return [data]
    parts = []
    if idx[0] > 0:
        parts.append(data[:idx[0]])
    for a, b in zip(idx, idx[1:] + [len(data)]):
        parts.append(data[a:b])
    return parts


def prefix_stats(payloads, plen):
    c = Counter(p[:plen] for p in payloads if len(p) >= plen)
    return c


def candidate_sync(payloads):
    """Rank candidate sync prefixes: frequent first bytes, and a length byte that matches."""
    res = []
    n = len(payloads)
    if n == 0:
        return res
    for plen in (1, 2):
        for pref, cnt in prefix_stats(payloads, plen).most_common(4):
            if cnt < max(2, n * 0.05):
                continue
            info = {"prefix": pref.hex(), "count": cnt, "share": cnt / n}
            # length-byte hypothesis: byte k equals total length or length-minus-x
            best = None
            for k in range(1, 4):
                for adj in (0, 1, 2, 3, -1):
                    ok = sum(1 for p in payloads if len(p) > k and p[:plen] == pref
                             and p[k] + adj == len(p))
                    if ok and (best is None or ok > best[2]):
                        best = (k, adj, ok)
            if best and best[2] >= cnt * 0.8:
                info["length_byte"] = {"offset": best[0], "adjust": best[1], "matches": best[2]}
            # checksum hypothesis: last byte == sum(all previous) mod 256, or xor
            s_ok = sum(1 for p in payloads if len(p) >= 2 and p[:plen] == pref
                       and (sum(p[:-1]) & 0xFF) == p[-1])
            x_ok = 0
            for p in payloads:
                if len(p) >= 2 and p[:plen] == pref:
                    x = 0
                    for b in p[:-1]:
                        x ^= b
                    if x == p[-1]:
                        x_ok += 1
            if s_ok >= cnt * 0.8:
                info["last_byte_is_sum8"] = s_ok
            if x_ok >= cnt * 0.8:
                info["last_byte_is_xor8"] = x_ok
            res.append(info)
    return res


SCALES = [
    ("raw", 1.0),
    ("x10", 10.0),
    ("x100", 100.0),
    ("x1000", 1000.0),
    ("x1e5", 1e5),
    ("x1e6", 1e6),
    ("x1e7", 1e7),
]


def decode_candidates(buf, off, kinds):
    vals = []
    L = len(buf)
    if "u8" in kinds and off + 1 <= L:
        vals.append(("u8", buf[off]))
    if "i8" in kinds and off + 1 <= L:
        vals.append(("i8", struct.unpack_from("b", buf, off)[0]))
    if off + 2 <= L:
        if "u16le" in kinds:
            vals.append(("u16le", struct.unpack_from("<H", buf, off)[0]))
        if "u16be" in kinds:
            vals.append(("u16be", struct.unpack_from(">H", buf, off)[0]))
        if "i16le" in kinds:
            vals.append(("i16le", struct.unpack_from("<h", buf, off)[0]))
        if "i16be" in kinds:
            vals.append(("i16be", struct.unpack_from(">h", buf, off)[0]))
    if off + 4 <= L:
        if "i32le" in kinds:
            vals.append(("i32le", struct.unpack_from("<i", buf, off)[0]))
        if "i32be" in kinds:
            vals.append(("i32be", struct.unpack_from(">i", buf, off)[0]))
        if "f32le" in kinds:
            v = struct.unpack_from("<f", buf, off)[0]
            if math.isfinite(v):
                vals.append(("f32le", v))
        if "f32be" in kinds:
            v = struct.unpack_from(">f", buf, off)[0]
            if math.isfinite(v):
                vals.append(("f32be", v))
    if off + 8 <= L:
        if "f64le" in kinds:
            v = struct.unpack_from("<d", buf, off)[0]
            if math.isfinite(v):
                vals.append(("f64le", v))
        if "f64be" in kinds:
            v = struct.unpack_from(">d", buf, off)[0]
            if math.isfinite(v):
                vals.append(("f64be", v))
        if "i64le" in kinds:
            vals.append(("i64le", struct.unpack_from("<q", buf, off)[0]))
    return vals


DEFAULT_TOL = {
    "lat": 0.01, "lon": 0.01, "latitude": 0.01, "longitude": 0.01,
    "alt": 5.0, "altitude": 5.0, "height": 5.0,
    "voltage": 1.0, "volt": 1.0, "percent": 5.0, "battery": 5.0,
    "sats": 3.0, "satellites": 3.0, "heading": 15.0, "speed": 3.0,
}


def parse_hint(s):
    # name=value[:tol]
    if "=" not in s:
        raise argparse.ArgumentTypeError("hint must be name=value or name=value:tolerance")
    name, val = s.split("=", 1)
    tol = None
    if ":" in val:
        val, t = val.split(":", 1)
        tol = float(t)
    name = name.strip().lower()
    v = float(val)
    if tol is None:
        tol = DEFAULT_TOL.get(name, max(abs(v) * 0.05, 0.5))
    return name, v, tol


def hint_scan(units, hints, max_per_hint=16):
    """units: list of (label, bytes). Returns per hint list of matches aggregated by offset/type."""
    results = {}
    for name, target, tol in hints:
        agg = defaultdict(lambda: {"count": 0, "values": []})
        geo = name in ("lat", "lon", "latitude", "longitude")
        for label, buf in units:
            for off in range(0, len(buf)):
                for typ, raw in decode_candidates(buf, off, ("u8", "i8", "u16le", "u16be", "i16le",
                                                             "i16be", "i32le", "i32be", "f32le",
                                                             "f32be", "f64le", "f64be")):
                    for sname, sc in SCALES:
                        if typ.startswith("f") and sname != "raw":
                            continue
                        if not geo and sname in ("x1e5", "x1e6", "x1e7"):
                            continue
                        v = raw / sc
                        if abs(v - target) <= tol:
                            k = (label, off, typ, sname)
                            a = agg[k]
                            a["count"] += 1
                            if len(a["values"]) < 6:
                                a["values"].append(round(v, 7))
        ranked = sorted(agg.items(), key=lambda kv: (-kv[1]["count"], kv[0][1]))
        results[name] = (target, tol, ranked[:max_per_hint], len(ranked))
    return results


def variability(units_by_group, top=40):
    """For groups of same-length payloads, report offsets that are constant vs changing."""
    lines = []
    for g, payloads in units_by_group.items():
        by_len = defaultdict(list)
        for p in payloads:
            by_len[len(p)].append(p)
        for L, ps in sorted(by_len.items(), key=lambda kv: -len(kv[1])):
            if len(ps) < 3 or L == 0 or L > 512:
                continue
            const = []
            changing = []
            for off in range(L):
                vals = set(p[off] for p in ps)
                if len(vals) == 1:
                    const.append("%02x" % ps[0][off])
                else:
                    changing.append(str(off))
                    const.append("..")
            lines.append("  %s len=%d n=%d" % (g, L, len(ps)))
            lines.append("    bytes (hex = constant, .. = varies): %s" % " ".join(const))
            lines.append("    varying offsets: %s" % (", ".join(changing) if changing else "none"))
            if len(lines) > top * 3:
                return lines
    return lines


def cmd_analyze(args):
    frames, notes = load_capture(args.capture)
    out = []
    P = out.append
    P("probe_telemetry %s analyze - offline, read-only" % VERSION)
    for n in notes:
        P("  " + n)
    if args.proto:
        frames = [f for f in frames if f.proto == args.proto]
    if args.port:
        ports = set(int(x) for x in args.port.split(","))
        frames = [f for f in frames if f.sport in ports or f.dport in ports]
    if args.host:
        frames = [f for f in frames if f.src == args.host or f.dst == args.host]
    frames, dropped = dedup_tcp(frames)
    if dropped:
        P("  dropped %d TCP retransmission duplicates" % dropped)
    P("  payload records analysed: %d" % len(frames))
    if not frames:
        P("No TCP/UDP payloads found.")
        _emit(out, args.report)
        return 1

    t_first = min(f.ts for f in frames)
    t_last = max(f.ts for f in frames)
    span = max(t_last - t_first, 1e-9)
    P("  time span: %.3f s" % (t_last - t_first))

    # conversations (both directions)
    conv = defaultdict(list)
    for f in frames:
        a = (f.src, f.sport)
        b = (f.dst, f.dport)
        key = (f.proto,) + (a + b if a <= b else b + a)
        conv[key].append(f)
    P("")
    P("== Conversations (proto, endpoint A, endpoint B) ==")
    for key, fs in sorted(conv.items(), key=lambda kv: -len(kv[1])):
        proto = key[0]
        A = "%s:%s" % (key[1], key[2])
        B = "%s:%s" % (key[3], key[4])
        dirs = Counter("%s:%d>%s:%d" % (f.src, f.sport, f.dst, f.dport) for f in fs)
        total = sum(len(f.data) for f in fs)
        P("  %-4s %-22s <-> %-22s  packets=%d bytes=%d rate=%.2f pkt/s" % (
            proto, A, B, len(fs), total, len(fs) / span if span > 0 else 0))
        for d, c in dirs.most_common():
            P("        %s : %d" % (d, c))

    # directional streams
    streams = defaultdict(list)
    for f in frames:
        streams[direction_key(f)].append(f)

    units_all = []
    units_by_group = defaultdict(list)
    sync = _hex_to_bytes(args.sync) if args.sync else None
    P("")
    P("== Directional streams: sizes, prefixes, candidate framing ==")
    for key, fs in sorted(streams.items(), key=lambda kv: -len(kv[1])):
        proto, src, sport, dst, dport = key
        label = "%s %s:%d -> %s:%d" % (proto, src, sport, dst, dport)
        payloads = [f.data for f in fs]
        ts = [f.ts for f in fs]
        rate = (len(fs) - 1) / (ts[-1] - ts[0]) if len(fs) > 1 and ts[-1] > ts[0] else 0.0
        gaps = [b - a for a, b in zip(ts, ts[1:])]
        med_gap = sorted(gaps)[len(gaps) // 2] if gaps else 0.0
        P("")
        P("  %s" % label)
        roles = []
        if src in KNOWN_HOSTS:
            roles.append("%s=%s" % (src, KNOWN_HOSTS[src]))
        if dst in KNOWN_HOSTS:
            roles.append("%s=%s" % (dst, KNOWN_HOSTS[dst]))
        if roles:
            P("    known hosts: %s" % ", ".join(roles))
        P("    payloads=%d bytes=%d avg rate=%.2f pkt/s median gap=%.4f s" % (
            len(fs), sum(len(p) for p in payloads), rate, med_gap))
        lc = Counter(len(p) for p in payloads)
        P("    payload lengths: %s" % ", ".join("%d x%d" % (L, c) for L, c in lc.most_common(8)))
        for plen in (1, 2, 4):
            pc = prefix_stats(payloads, plen)
            if pc:
                P("    first %d byte(s): %s" % (plen, ", ".join(
                    "%s x%d" % (k.hex(), c) for k, c in pc.most_common(5))))
        for ci in candidate_sync(payloads):
            extra = []
            if "length_byte" in ci:
                lb = ci["length_byte"]
                extra.append("byte[%d]%+d == length in %d" % (lb["offset"], lb["adjust"], lb["matches"]))
            if "last_byte_is_sum8" in ci:
                extra.append("last byte == sum8 of preceding bytes in %d" % ci["last_byte_is_sum8"])
            if "last_byte_is_xor8" in ci:
                extra.append("last byte == xor8 of preceding bytes in %d" % ci["last_byte_is_xor8"])
            P("    candidate prefix %s: %d (%.0f%%)%s" % (
                ci["prefix"], ci["count"], ci["share"] * 100,
                ("; " + "; ".join(extra)) if extra else ""))
        # printable JSON?
        js = sum(1 for p in payloads if p[:1] in (b"{", b"["))
        if js:
            P("    %d payload(s) start with '{' or '[' (possible JSON, e.g. repeater messages)" % js)
        http = sum(1 for p in payloads if p[:4] in (b"GET ", b"POST", b"HTTP"))
        if http:
            P("    %d payload(s) look like HTTP" % http)

        # units for hint scanning
        if proto == "tcp":
            # reassemble per direction in capture order, then split by sync if given
            joined = b"".join(payloads)
            parts = split_by_sync(joined, sync) if sync else payloads
            if sync:
                P("    TCP stream reassembly: %d bytes, split by sync %s into %d parts" % (
                    len(joined), sync.hex(), len(parts)))
        else:
            parts = []
            for p in payloads:
                parts.extend(split_by_sync(p, sync) if sync else [p])
        for p in parts:
            units_all.append((label, p))
            units_by_group[label].append(p)

        if args.dump_frames:
            P("    first %d payload(s):" % min(args.dump_frames, len(fs)))
            for f in fs[:args.dump_frames]:
                P("      t=%.6f len=%d" % (f.ts, len(f.data)))
                P(hexdump(f.data[:args.dump_bytes], indent="        "))

    P("")
    P("== Byte variability for repeated same-length payloads ==")
    vl = variability(units_by_group)
    if vl:
        out.extend(vl)
    else:
        P("  (no group with >= 3 payloads of the same length)")

    if args.hint:
        hints = [parse_hint(h) for h in args.hint]
        P("")
        P("== Hint scan (candidate numeric encodings; verify manually!) ==")
        P("  Units scanned: %d. Offsets are relative to each UDP payload / TCP segment%s." % (
            len(units_all), " (or sync-split part)" if sync else ""))
        res = hint_scan(units_all, hints)
        for name, (target, tol, ranked, total) in res.items():
            P("")
            P("  hint %s = %s (tolerance +/- %s): %d candidate (stream, offset, type, scale) groups" % (
                name, target, tol, total))
            if not ranked:
                P("    none")
            for (label, off, typ, sname), info in ranked:
                P("    %-44s off=%3d %-6s scale=%-5s hits=%d values=%s" % (
                    label[:44], off, typ, sname, info["count"], info["values"]))
        P("")
        P("  Note: coincidental matches are common in short captures. A real field should")
        P("  match repeatedly at the SAME offset and change plausibly between captures")
        P("  (e.g. battery dropping, position changing when the drone is moved).")

    _emit(out, args.report)
    return 0


def _emit(lines, report):
    text = "\n".join(lines)
    print(text)
    if report:
        with open(report, "w", encoding="utf-8") as f:
            f.write(text + "\n")
        print("\nReport written to %s" % report)


def build_parser():
    ap = argparse.ArgumentParser(
        description="Passive XIRO Xplorer V telemetry listener and offline capture analyser.",
        formatter_class=argparse.RawDescriptionHelpFormatter,
        epilog=__doc__)
    ap.add_argument("--version", action="version", version=VERSION)
    sub = ap.add_subparsers(dest="cmd", required=True)

    lp = sub.add_parser("listen", help="passively record unsolicited traffic (never sends payload)")
    lp.add_argument("--seconds", type=float, default=60.0, help="capture duration (default 60)")
    lp.add_argument("--out", default="xiro_listen", help="output directory")
    lp.add_argument("--tcp", action="append", metavar="HOST:PORT",
                    help="extra TCP target (repeatable)")
    lp.add_argument("--tcp-mode", choices=["connect", "accept", "both"], default="connect",
                    help="connect: connect to device ports and read; accept: listen on local "
                         "ports for device-initiated connections; both (default connect)")
    lp.add_argument("--connect-timeout", type=float, default=3.0)
    lp.add_argument("--no-tcp", action="store_true")
    lp.add_argument("--udp-port", action="append", metavar="PORT", help="extra UDP port")
    lp.add_argument("--udp-mode", choices=["bind", "connect", "both"], default="bind",
                    help="bind local ports (default), or also connect() local ephemeral ports to "
                         "device UDP ports without sending anything")
    lp.add_argument("--udp-host", action="append", help="device host for --udp-mode connect")
    lp.add_argument("--no-udp", action="store_true")
    lp.set_defaults(func=cmd_listen)

    an = sub.add_parser("analyze", help="analyse JSONL / hex / pcap / pcapng capture offline")
    an.add_argument("capture", help="capture file or directory containing listen output")
    an.add_argument("--hint", action="append", metavar="NAME=VALUE[:TOL]",
                    help="rough expected value, e.g. lat=52.37, lon=4.9, alt=12, voltage=15.2, "
                         "percent=80, sats=12 (repeatable)")
    an.add_argument("--sync", metavar="HEX", help="split streams at this sync prefix, e.g. a0")
    an.add_argument("--proto", choices=["tcp", "udp", "raw"])
    an.add_argument("--port", help="comma separated ports to keep")
    an.add_argument("--host", help="only frames to/from this IP")
    an.add_argument("--dump-frames", type=int, default=0, help="hexdump first N payloads per stream")
    an.add_argument("--dump-bytes", type=int, default=128)
    an.add_argument("--report", help="also write the report to this file")
    an.set_defaults(func=cmd_analyze)
    return ap


def main(argv=None):
    args = build_parser().parse_args(argv)
    return args.func(args)


if __name__ == "__main__":
    sys.exit(main())
