# XIRO Xplorer V — telemetry recovery preparation

Prepared 25 Dec 2026. Scope: GPS, battery/power, attitude/altitude, gimbal (PTZ), waypoints and flight telemetry for the **XIRO Xplorer V**, ahead of live testing.

Evidence rules used here:
- **Verified** = read directly from the user's APK (`/workspace/xiro/unzipped/`, `/workspace/xiro/decompiled/sources/`) or from a cited public source.
- **Hypothesis** = plausible inference, not proven. Never treat as a protocol fact.
- **Hidden** = inside method bodies removed by the Ijiami packer, or only observable on the wire.

Nothing in this folder sends commands to the drone. The CloudAgent repo and the Companion APK were not modified.

---

## 1. Packer status (why the frame format is missing)

- Manifest application class is `s.h.e.l.l.S`; packer runtime is in `assets/ijm_lib/` (`armeabi/libexec.so` 544,080 B, `armeabi/libexecmain.so` 16,120 B, `x86/libexec.so` 405,148 B, `x86/libexecmain.so` 6,020 B) plus `assets/ijiami.ajm` (2,396,998 B). This APK uses `ijiami.ajm`, not the `ijiami.dat` container described for newer iJiami generations.
- Checked with androguard at bytecode level: every method of `DealZDFlightControl` (52 methods) and `DealZDFlightByte` (25 methods) is a stub (`const/4 v0, 0; return-object v0`) followed by `nop` padding that preserves the original method size. Same for `ByteUtil`, `FlightHJFileUtils`, `DroneParamsDealUtils` and the socket code in `XplorerNetworkService`.
- What **survives**: class/field/method names, signatures, `static final` constants, enum values, static initialisers, and string literals (including Chinese `toString()` labels). The original instructions are restored only at runtime by the 32-bit packer library.

---

## 2. Class inventory (`com/zero/zdsdk/`, 176 Java files)

Base path: `/workspace/xiro/decompiled/sources/com/zero/zdsdk/`

| Package | Files | Relevant content |
|---|---:|---|
| `api/` | 11 | `ZDFlight` (abstract API + enums), `ZDXplorer` (V implementation), `ZDXplorer4K`, `ZDFlightTinty` (Mini), `ZDQcomDroneControl`, `FlightConstants` (frame lengths), camera APIs |
| `manager/` | 1 | `ZDManager` (drone-type detection, `DroneType` enum, HJ save path setter) |
| `network/` | 3 | `NetworkConnection`, `NetworkConstants`, `NetworkUtil` |
| `ZDFlight/network/` | 6 | `FlightNetworkConstants` (IPs/ports), `XplorerNetworkService` (V sockets), `Xplorer4KNetworkService`, `TintyFlightNetworkService`, `MediumA9FlightNetworkService`, `FlightNetworkManager` |
| `ZDFlight/cmd/` | 2 | `DealZDFlightControl` (builds outgoing commands), `DealZDFlightByte` (parses incoming frames) |
| `ZDFlight/model/` | 15 | `ZDDroneState`, `ZDRouteModel`, `ZDSelfieModel`, `ZDDirectorModel`, `ZDControlModel`, `ZDControlSurface`, `ZDParamModel`, `InitParamsModel`, `ErrorState`, `RelayCMDModel`, `SendMessageModel`, `SeqModel`, ... |
| `ZDFlight/events/` | 1 | `OnCmdCallBack` (callback signatures) |
| `ZDFlight/utils/` | 5 | `ByteUtil`, `FlightHJFileUtils` (HJ writer), `GetGPS` (phone GPS via AMap), `MapFix`/`MapPoint` (China coordinate offset) |
| `ZDFlight/jsonentity/relay/` | 15 | JSON messages for the range extender |
| `ZDCamera/...` | ~100 | Camera (Novatek HTTP / mediumA9 JSON). Not flight telemetry. |
| `json/` | 12 | JSON parser used by relay/camera JSON |

App-level: `/workspace/xiro/decompiled/sources/com/zivoo/apps/pno/util/DroneParamsDealUtils.java` (HJ reader), `.../util/ZdSdkUtil.java`, `com/zivoo/apps/pno/http/jsonentity/GetHjFileData_outputModule.java` (flight-record summary fields).

---

## 3. Verified constants, fields and signatures

### 3.1 Network endpoints — `ZDFlight/network/FlightNetworkConstants.java`

| Constant | Value | Note |
|---|---|---|
| `XPLORER_V_SERVER_IP` | `192.168.2.254` | flight controller |
| `TCP_DRONE_PARAMS_PORT` | 6666 | also redeclared in `api/ZDXplorer.java` |
| `TCP_DRONE_PARAMS_CAMERA_PORT` | 6662 | also in `ZDXplorer` |
| `TCP_DRONE_PARAMS_HIGH_FREQUENCY` | 6660 | also in `ZDXplorer` |
| `UDP_RCV_DRONE_PARAMS_PORT` | 6800 | name says "receive" |
| `UDP_OTA_PORT` | 9000 | firmware |
| `UDP_PORT`, `UDP_RCV_PORT`, `TCP_PORT` | 7088 | non-final, set in static initialiser |
| `XPLORER_UPDATED_SERVER_IP` | `192.168.1.3` | range extender |
| `UDP_XPLORER_UPDATED_PORT` | 8666 | range extender |
| `TCP_XPLORER_UPDATED_RELAY_PORT` | 16662 | range extender |
| `TINTY_Q_SERVER_IP` | `192.168.1.1` | **Mini**, not V |
| `TCP_TINTY_Q_RELAY_PORT` | 16663 | **Mini** |
| `MEDIUM_A9SE_SERVER_IP` / `MEDIUM_A9SE_RELAY_PORT` | `192.168.1.21` / 8662 | other model |
| `A9_CAM_TCP_PORT` | 8777 | other model |

`network/NetworkConstants.java`: `BUFFER_LEN = 1024`, `SOCKET_DATA_LEN = 1040`.

`XplorerNetworkService` fields (verified names): `tcpClient`, `tcpClientCamera`, `tcpClientHighFrequency`, `udpClient`, `rxBuf`, `rxBufFlightState`, `dataTCP`, `dataR`, `relayCMDWaitingModels`, `MulticastLock`. So the V service keeps separate TCP sockets for params, camera-params and high-frequency data, plus a UDP client, and has a distinct "flight state" receive buffer. Which port carries which message type is **hidden**.

Video (not telemetry): `com/zdsdk/videostream/manager/PriConstant.java` has `RTP_UDP_PORT = 7078`, `USB_SEVER_TCP_PORT = 8888`, `USB_SEVER_TCP_PORT2 = 6666`; `VideoStreamConstant.PACKET_HEADER` = `00 00 00 01` with `PACKET_HEADER_LEN = 4` (video packet framing, not flight protocol). Camera RTSP constant: `rtsp://192.168.1.254:554/xxx.mov` (`ZDCamera/utils/CameraConstants.java`).

### 3.2 Frame length constants — `api/FlightConstants.java` (verified, static initialiser)

| Constant | Value |
|---|---:|
| `FLIGHT_STATE_DATA_LEN` | 98 |
| `FLIGHT_INFO_DATA_LEN` | 21 |
| `SEARIAL_NUMBER_DATA_LEN` | 25 |
| `NAVI_ACK_DATA_LEN` | 5 |
| `REMOUTE_CONTROL_ACK_DATA_LEN` | 5 |
| `PTZ_FPV_ACK_DATA_LEN` | 5 |

Whether these lengths include a header or checksum is **hidden**. They are useful as candidate sizes when scanning a capture.

### 3.3 Telemetry model — `ZDFlight/model/ZDDroneState.java` (verified field names and types)

| Field | Type | Meaning (from `toString()` label in dex, translated) |
|---|---|---|
| `currentLocation` | `Location` | 飞机当前GPS坐标 — current aircraft GPS coordinate |
| `startingPosition` | `Location` | 飞机起飞GPS坐标 — take-off GPS coordinate |
| `targetLocation` | `Location` | 目标GPS坐标 — target GPS coordinate |
| `GPSQuality` (static) | int | gps质量 — GPS quality |
| `searchStarNum` | int | 当前搜星数范围 — current satellite count ("range" wording as in the label) |
| `GPSvelx`, `GPSvely` | int | GPS velocity x / y |
| `barometricAltitude` | int | 当前离地气压高度 — current barometric height above ground |
| `targetHeight` | int | 设定的目标高度 — set target height |
| `distance` | int | 距离飞行点距离 — distance from flight point |
| `headingAngle` | float | 航向角 — heading |
| `pitchAngle`, `rollAngle` | int | 俯仰角度 / 横滚角度 — pitch / roll |
| `xSpeed`, `ySpeed`, `dSpeed` | int | 滤波后_X/Y/D向速度 — filtered X / Y / D velocity |
| `nextAcceleration`, `backAcceleration`, `rightAcceleration`, `downAcceleration` | int | forward? / backward / right / downward acceleration (a label 左向加速度 "leftward acceleration" also exists; exact mapping hidden) |
| `power` | int | 电量 — battery charge |
| `voltage` | double | 飞控电压值 — flight-controller voltage value |
| `temperature` | int | 温度 — temperature |
| `ptzState` | int | 云台状态 — gimbal state |
| `ptzRadius` | int | 云台绕点半径 — gimbal orbit radius |
| `flightGear` | int | 飞控档位 — flight-controller gear/level |
| `currentControlState` | int | 当前控制状态 — current control state |
| `handState`, `realState` | `ZDControlSurface` | 手控的各舵面状态 / 实际的各舵面状态 — commanded / actual control surfaces |
| `remoteControlAlarm` | int | 遥控器报警标志 — remote-control alarm flag |
| `shake`, `shock` | int | 震动系数 — vibration coefficient |
| `startTime`, `takeoffTime`, `totalFlightTime` | int | 开机时间 / 起飞时间 / 飞行总时间 |
| `taskNum` | int | 当前任务编号 — current task number |
| `uploadRouteNum` | int | 已上传总航点数量 — total uploaded waypoints |
| `version` | int | 版本 — version |

Units and scale factors are **hidden** (e.g. whether altitude is cm or dm, voltage mV). The UI strings show display units `m`, `m/s`, `%` (`mm_unit_meter`, `mm_unit_speed`, `mm_unit_percetage`) and unit choice Feet/Meters (`setting_set_unit_en`, `setting_set_unit_public`).

Other debug strings in dex: ` FlightMotorIfLock=`, `电机锁定=` (motor locked), `flightState= `, `getFlightState(turnBackMode=`.

### 3.4 Parsers — `ZDFlight/cmd/DealZDFlightByte.java` (signatures verified, bodies hidden)

`getDroneParams(byte[]) -> ZDDroneState` (largest parser, 468 code units incl. padding), `getFlightInfo(byte[]) -> ZDRouteModel`, `getFlightState(byte[]) -> ZDFlyStatus`, `getZDPositioningMode(byte[])`, `getZDTurnBackState(byte[])`, `getZDTurnBackLocation(byte[]) -> Location`, `getFlightMotorIfLock(byte[]) -> boolean`, `getFlightLostState(byte[]) -> int`, `getRemoteElectricity(byte[]) -> int` (remote controller battery), `getDroneID(byte[]) -> String`, `getCompassCalibrationResult(byte[]) -> int`, `getRockerCalibrationResult`, `getNavigationConfirm`, `getPtzConfirmResult`, `getInitializeDroneResult`, `getMessageonfirmResult`.

Byte helpers present (endianness handling exists, direction hidden): `get2ByteToInt`, `get2ByteToInt256`, `get2UnsignedByteToInt`, `get2UnsignedByteToIntLowHight`, `get4ByteToInt`, `byteToInt`, `byteToBitString`. In `ByteUtil`: `byte2float`, `float2byte`, `getLHByteToInt`, `toLH`, `toHL`, `bytesToLong`, `getCalibration`, `getCalibrationAll`. Names `LH`/`HL` and `LowHight` show both little- and big-endian conversions exist; which one each field uses is hidden.

### 3.5 Enums (verified values)

- `ZDFlight.ZDFlyStatus`: TakingOff=1, Hover=2, Ground=3, Flying=4, Landing=5, OpticFlowForceLand=6. (`ZDManager` also has `ZDFlyStatusTakingOffOver = 2`.)
- `ZDFlight.ZDPositioningMode`: GPS=1, OpticalFlow=2, Attitude=3.
- `ZDFlight.ZDTurnBackState`: defaultState=1, turnBackFailed=2, turnningBack=3, lowPowerTurnningBackFailed=4.
- `ZDManager.DroneType`: NONE=0, PTZ_NTK=1, PTZ_G=2, **XPLORER_V=3**, XPLORER_G=4, TINTY_Q=5, MEDIUM_A9SE=6, XPLORER_4K=7, PTZ_AMBA4K=8, REPEATER_TINTY_Q=9.
- `ZDControlModel.ZDControlModelLevel`: Low=1000, Middle=1500, Hight=2000.
- `InitParamsModel.ZDErrorHandle`: Default=0, TurnBack=1, Hovering=2, Landing=3.
- `ErrorState` bit flags: `PTZ_ERROR=1`, `MAGNETIC_ERROR=2`, `VOLTAGE_LEVEL_ONE=4`, `VOLTAGE_LEVEL_TWO=8`, `GPS_ERROR=16`, `NO_FLY_ZONE_ERROR=32`, `TIME_OUT=Integer.MIN_VALUE`. UI strings: `voltageerrLev1` "Low power level, please return", `voltageerrLev2` "...the drone is returning", `voltageerrLev2_landing` "...lands due to low voltage", `alert_battery_error` "Smart flight battery error".

### 3.6 Waypoints / missions — models and command builders (names only)

- `ZDRouteModel`: `location` (Location), `high`, `speed`, `number`, `circlingTime`. UI: max **16** waypoints per route (`map_hint_route`).
- `ZDSelfieModel`: `location`, `follow`, `circleX`, `farX`, `nearX`, `leftX`, `rightX`.
- `ZDDirectorModel`: `directorModelId`, `Type`, `X`, `Y`, `Z`, `Speed`, `RotateAngle`, `PitchAngle`, `RadiusChange`, `LensType`, `LensRotateAngle`.
- `DealZDFlightControl` builders: `getUploadRouteCmd(ZDRouteModel)`, `getUploadRoutePointsNumberCmd(int)`, `getExitRouteCmd()`, `getStartNavigationCmd()`, `getNavigationCmd(Location)`, `getFllowMeCmd(Location)`, `getSelfieCmd(ZDSelfieModel)`, `getDirectorModel(...)`, `getStartDirectorModel`, `getStopDirectorModel`, `getSetTurnBackLocationCmd(int, Location)`.
- Callback: `OnFlightInfo.onSuccess(ZDRouteModel)`.

### 3.7 Gimbal (PTZ)

- API: `sendPtzPitching(float)`, `setPtzPitchingValue(float)`, `setPitchAngleWithCallBack(float, ...)`, `getPtzFPVCmd(boolean)`, `setMaxMinPtzBiasPitchWithCallBack(int, int, ...)`, `setEISSwitchWithCallBack`.
- `ZDControlModel` has field `ptzPitching`; `ZDDroneState` has `ptzState`, `ptzRadius`.
- Ack length `PTZ_FPV_ACK_DATA_LEN = 5`.
- Gimbal firmware name seen in dex: `XPLORER V UG3300`.
- Gimbal angle encoding and command bytes: **hidden**.

### 3.8 Control model — `ZDControlModel`

Fields `accelerator`, `aileron`, `direction`, `lifting`, `ptzPitching`, `headless`, `takeOff`, `turnBack`, `lev`. Getters return `byte[]`. This is the outgoing stick/control packet model. Its byte layout is hidden and **must not be guessed**.

### 3.9 Range extender (repeater) JSON — `ZDFlight/jsonentity/relay/`

Request names (verified strings): `get_repeater_status`, `get_repeater_version`, `get_air_signal`, `get_current_air_wifi_info`, `get_wifi_list`, `connect_air_wifi`, `change_signal_channel`, `set_repeater_ssid_password`, `fw_update_start`.
Response fields: `repeater_status` in {`enum_disconnect`=0, `enum_connecting`=1, `enum_connected`=2}; `last_error` in {`enum_unpaired`=0, `enum_pwd_err`=1, `enum_unknown`=2}; `version`; `signal`.
`RelayCameraWifiModel` scan fields: `SSID`, `BSSID`, `Encrypt`, `Mode`, `Channel`, `Signal`, `ChannelBond`, `SideBand`, `mac`.
Transport for these JSON messages (TCP 16662 vs UDP 8666 vs HTTP) is **hidden**. These are status messages about the extender, not flight telemetry.

### 3.10 Callbacks — `OnCmdCallBack`

`OnFlightState.onSuccess(boolean, ZDFlyStatus, ZDPositioningMode, ZDTurnBackState, Location, int, int, int, long, int, boolean)`. Parameter meanings are hidden.
`OnDroneParamsUpdate.onSuccess(ZDDroneState)`, `OnErrorStatusChanged.onSuccess(long)`, `OnGetRemoteElectricityCallBack.onSuccess(int)`.

---

## 4. HJ flight logs (offline source)

Verified:
- Storage folder: `/XIRO/hj` (`DroneParamsDealUtils.HJSaveFilePath`, `FlightHJFileUtils.HJSaveFilePath`); `MyApplication.HJPathFolderName = "/hj"`. Extensions `.hj` / `.HJ` exist as string literals.
- `FlightHJFileUtils.storageZDFlightHJFile(Context, DroneType, byte[], String)` and `getHJByte(byte[], DroneType)` — the app writes **raw byte arrays** for a drone type, i.e. HJ files are binary recordings, most likely of flight data frames. Exact content hidden.
- `DroneParamsDealUtils.HJType`: `Xplorer_V_G_old`, `Xplorer_V_G`, `Xplorer_Mini`, `Xplorer_4k`.
- `DroneParamsDealUtils` constants: `V_AND_4K_DataOffset = 1`, `V_AND_4K_SkipNum = 99`, `bufMaxLen = 200`.
- Reader state fields: `flightTotalTime`, `flightTotalDistance`, `flightSingleBiggestDistance`, `flightSingleBiggestTime`, `maxSearchStarNum`, `Latitude`, `Longitude`, `lastTakeOffTime`, `takeOffTimeJumpNum`, ...
- Server summary model `GetHjFileData_outputModule.Data`: `fileHJType`, `fileName`, `fileLength`, `fileTimeStamp`, `latitude`, `longitude`, `city`, `flightTotalTime`, `flightTotalDistance`, `flightSingleBiggestDistance`, `flightSingleBiggestTime`, `singleRouteModel[] {distance, takeOffTime}`. UI strings `fly_record` (飞行记录), `synchronization_record` (同步飞行记录).

Hypothesis (unverified): `V_AND_4K_SkipNum = 99` is one more than `FLIGHT_STATE_DATA_LEN = 98`, and `V_AND_4K_DataOffset = 1` suggests records of 99 bytes with a 1-byte prefix/type before a 98-byte flight-state payload. Treat only as a lead when inspecting a real `.hj` file.

Value: if the user ever flew with the original app on an older phone, `/XIRO/hj/*.hj` on that phone (internal storage root or SD card) may contain recorded flight data that can be decoded offline without any live drone session. Copying the files is read-only.

---

## 5. Native libraries (`/workspace/xiro/unzipped/lib/`)

All are 32-bit ARM. Inspected with `file`, `nm -D`, `readelf -d`, `strings`.

| Library | Size (B) | Role | Protocol relevance |
|---|---:|---|---|
| `armeabi-v7a/libVideoStream.so` | 11,483,828 | FFmpeg-based RTSP/RTP video (JNI `com.zdsdk.videostream.zdcodec.VideoStreamJni`) | Video only. GPS* strings are FFmpeg metadata tag names. |
| `armeabi-v7a/libCameraShooting.so` | 1,337,060 | MP4 muxing (MP4v2), dependency of libVideoStream | None |
| `armeabi-v7a/libzivoohc.so` | 464,800 | FFmpeg/GPUImage movie editor (`register_com_zivoo_media_movieeditor_FfmpegController`) | **None** — no socket imports, no flight strings |
| `armeabi/libzivoohc.so` | 485,272 | same, armeabi build | None |
| `armeabi-v7a/libfreetype.so` | 2,471,028 | fonts | None |
| `armeabi-v7a/libLetvAdSDK.so` | 1,043,532 | ads | None |
| `armeabi-v7a/libamapv304.so` / `libamapv304ex.so` | 959,984 / 29,820 | AMap map rendering | None |
| `armeabi-v7a/libjpush215.so` | 99,756 | push notifications | None |
| `armeabi-v7a/libmresearch.so` / `libmvvtracker.so` | 14,200 / 13,544 | analytics | None |
| `armeabi-v7a/libMMANDKSignature.so` | 13,524 | ad SDK signature | None |
| `assets/ijm_lib/armeabi/libexec.so` | 544,080 | Ijiami loader | Restores hidden Java methods at runtime |
| `assets/ijm_lib/armeabi/libexecmain.so` | 16,120 | Ijiami helper | same |
| `assets/ijm_lib/x86/libexec.so` | 405,148 | Ijiami loader (x86) | same; means an x86 emulator path exists |
| `assets/ijm_lib/x86/libexecmain.so` | 6,020 | Ijiami helper (x86) | same |

Conclusion: the flight protocol is implemented in **Java**, not in a native library. No native export exposes frame layout, magic bytes or checksums.

Assets/res: `assets/LYCmd.plist` is a Novatek **camera** parameter list (keys 1002, 1020, 2002, 2003, 2005, 2010, 2030, 2032–2036, 3080). No flight/gimbal command tables, error tables or protocol configs were found in `assets/` or `res/raw` (`beep.ogg`, `camera_click.mp3`, `video_record.mp3`, `cacerts`, `realm_properties`). `assets/af.bin`, `signed.bin`, `ijiami.ajm` are opaque binary blobs.

---

## 6. Public protocol findings

| Source | Model | What it says | Applicability to Xplorer V |
|---|---|---|---|
| RomanLut/hx_espnow_rc `doc/xiromini/xiromini_internals.md` (community reverse engineering) | **Xplorer Mini** (says Mini is built on Qualcomm Flight SDK + ZeroTech SDK, similar to Zerotech Dobby) | App sends control packets to drone **UDP 7078**; format `0xA0 [Len] [ID] ... [Sum]`, Len = full packet length, Sum = sum of all bytes except itself. Drone replies to phone port **7088** with `0x0A [Len] ... [Sum]`. Video to phone port 7078. Channel packet `0xA0 0x18 0x01 [ch1..ch10 as hi,lo] [Sum]`, sticks 1100–1900. Notes Mini remote is model 5810, **V remote is 5800 and does not fit the Mini**. | **Do not assume for V.** Different IP (Mini 192.168.1.1), different ports. The V APK does contain port 7088 and a 1000/1500/2000 level enum, so related framing is *possible*, but unverified. Use only as a hypothesis to test against a real V capture (the analyser can check prefix, length byte and sum8). |
| Same repo `mode_xiromini.md` | Mini | Sport telemetry: RSSI, battery percentage, satellite count | Mini only |
| RCGroups Xplorer V owners thread | V | Search results point to firmware/owner discussion; page fetch failed (HTTP 402) and no archived copy was found | No protocol data obtained |
| GitHub repository search "xiro" / "zerotech" | — | No repository with XIRO/ZeroTech drone protocol code found | — |
| iJiami overview (awakewiki.org/packers/ijiami) | packer | Newer iJiami uses `ijiami.dat` and a VM cipher; legacy generations used simpler whole-DEX encryption that runtime dumpers defeat | This APK is an older layout (`ijiami.ajm`, `s.h.e.l.l.S`), likely legacy, but not proven |

No public specification of the Xplorer V flight protocol (ports 6666/6662/6660/6800) was found.

---

## 7. Gap matrix

| Area | Ready (verified) | Needs live packets, HJ file or unpacked dex |
|---|---|---|
| Transport | IPs and ports (3.1); separate TCP sockets for params/camera/high-frequency + UDP | Which port carries telemetry; whether the drone pushes unsolicited data or only answers requests; TCP vs UDP direction for 6800 |
| Framing | Candidate lengths 98 / 21 / 25 / 5 (3.2); HJ 99 / offset 1 | Sync bytes, length field, message ID position, checksum type and position, endianness per field |
| GPS | Field names: current/start/target location, GPS quality, satellite count, GPSvelx/y | Offsets, encoding (int32 1e7? float? double?), coordinate system |
| Battery/power | `power` (电量), `voltage` (double), `temperature`, error bits 4/8, remote battery parser | Offsets, units (mV?), percent vs voltage |
| Attitude/altitude | heading (float), pitch, roll, barometric altitude, target height, x/y/d speeds, accelerations | Offsets, scales, sign conventions |
| Flight state | Enums for fly status, positioning mode, turn-back state, motor lock, error bits | Byte positions and value mapping |
| Gimbal | API methods, `ptzState`, `ptzRadius`, ack length 5 | Angle encoding, command bytes. **Control sending stays out of scope until verified and safety-reviewed.** |
| Waypoints | `ZDRouteModel` fields, max 16 points, command builder names | Upload packet format, coordinate encoding |
| Range extender | JSON command/field names, status enums | Transport port, whether it relays flight telemetry |

---

## 8. Recovery paths, lowest effort for the user first

1. **Copy old HJ flight logs (no drone needed, read-only).** On the phone that previously ran the original XIRO app, look for folder `XIRO/hj` in internal storage or on the SD card, and copy any `.hj` files. Then analyse them offline (see section 10) or share them for analysis.
2. **Send the XIRO V Companion diagnostic log** (camera/repeater reachability). It does not contain flight frames, but tells us which hosts answer.
3. **Passive listen with `probe_telemetry.py listen`** from a laptop or phone (Termux) joined to the range-extender Wi-Fi, propellers off, drone on the ground. Records only unsolicited data. If nothing arrives, that is still a valid result: it means the drone answers only after requests.
4. **Capture the original app's traffic with PCAPdroid (no root)** on a phone where the original 32-bit XIRO app still runs (Android 9 or older is the realistic target; the Mini community notes the Xiro app fails on Android 10+). PCAPdroid uses the Android VPN service and can save a PCAP file or serve it over HTTP. Filter to the XIRO app. Flying is not required: powering on, connecting, and watching telemetry on the ground is enough to see GPS/battery frames. Export the `.pcap`/`.pcapng` and analyse it.
5. **Laptop capture on the same Wi-Fi.** A laptop joined to the extender Wi-Fi normally sees only its own unicast traffic unless the AP forwards client-to-client traffic or monitor mode is available. Possible but less reliable than phone-side capture.
6. **Runtime dex dump of the original app** on a 32-bit ARM or x86 Android device/emulator (the packer ships armeabi and x86 loaders, no arm64). This can recover the hidden parser code directly. Higher technical effort, and needs a compatible 32-bit environment.

Safety cautions:
- Do not send hand-built packets to ports 6660/6662/6666/6800/7088 or the extender ports. Unknown bytes could arm motors, change modes or trigger return-to-home.
- Keep propellers removed for any ground test that involves the original app, because the original app can send control/heartbeat traffic.
- Do not flash firmware to obtain logs; failed flashes are hard to recover because XIRO support is gone.
- Treat the Mini framing (0xA0 ... sum) only as a hypothesis for the V.

---

## 9. Checklist after the first XIRO V Companion diagnostic log

1. Which addresses answered: camera `192.168.1.254`, flight controller `192.168.2.254`, extender `192.168.1.3`? Which ports were open (6666, 6662, 6660, 7088, 16662)?
2. Phone IP and gateway on the extender Wi-Fi (subnet 192.168.1.x vs 192.168.2.x).
3. Did the FPV tab show video, and via RTSP or not?
4. Camera `cmd=3014` / `cmd=3002` responses (firmware family).
5. Does the user still have the old phone or SD card with the original app? If yes: are there files in `XIRO/hj`?
6. Which Android version is the test phone (decides whether the original app + PCAPdroid route is possible)?
7. Is a laptop available that can join the extender Wi-Fi (for `listen`)?
8. Were flight records ever synced in the XIRO account? (Server sync existed: `synchronization_record`.) The XIRO servers may no longer be online; local files are the realistic source.

---

## 10. probe_telemetry.py

Path: `/workspace/xiro/telemetry-prep/probe_telemetry.py` (Python 3.8+, standard library only).

Passive guarantees: the script contains no socket `send`, `sendto` or `sendall` calls. TCP "connect" mode performs the TCP handshake and then only reads. UDP "connect" mode only sets the default peer in the kernel and sends nothing. Bind modes only receive.

Listen:

    python3 probe_telemetry.py listen --seconds 120 --out xiro_listen
    python3 probe_telemetry.py listen --seconds 120 --tcp-mode both --udp-mode both

Defaults: TCP connect+read to 192.168.2.254:6666/6662/6660/7088 and 192.168.1.3:16662; UDP bind on local 6800, 7088, 8666. Output: timestamped JSONL plus one `.bin` per endpoint.

Analyze (JSONL, hex lines, classic pcap with Ethernet / raw IP / Linux cooked SLL/SLL2 / BSD loopback, and basic pcapng):

    python3 probe_telemetry.py analyze capture.pcap --hint lat=52.37 --hint lon=4.90 --hint alt=0 --hint voltage=15.8 --hint percent=90 --dump-frames 3
    python3 probe_telemetry.py analyze xiro_listen/
    xxd -p -c 100000 flight.hj > flight.hex && python3 probe_telemetry.py analyze flight.hex

It groups conversations and directional streams, reports payload-length and prefix distributions, packet rates, candidate length-byte / sum8 / xor8 checks, JSON/HTTP detection, byte variability for repeated same-length payloads, and scans for hint values as u8/i8/u16/i16/i32 (LE and BE) and f32/f64 (LE and BE) with scales 1, 10, 100, 1000 (plus 1e5/1e6/1e7 for lat/lon). `--sync HEX` splits TCP streams or datagrams at a sync prefix.

Verification (synthetic data only, in `/tmp/xiro_probe_test/`, not real drone traffic):
- `python3 -m py_compile probe_telemetry.py`: OK.
- Synthetic Ethernet pcap: parsed 52 packets, dropped 1 TCP retransmission, grouped 3 conversations, detected prefix `a0`, length byte and sum8 on the synthetic frames, split the TCP stream by sync into 19-byte frames, flagged the JSON repeater message, and located synthetic lat/lon (i32le x1e7), altitude (i16le x100), voltage (u16le x1000) and percent (u8) at the offsets where they were placed.
- Same parsing for synthetic pcapng and Linux-cooked (SLL, big-endian) pcap; JSONL and hex inputs parsed.
- `listen` tested on loopback against a local fake device: recorded the unsolicited TCP greeting and unsolicited UDP datagrams; the fake TCP device received **0 application bytes**. TCP accept mode recorded a device-initiated connection.
