# Deep audit report — Naghl Now 4.2.2

Date: static analysis of modules, imports, calls, characters.

## Results

| Check | Result |
|-------|--------|
| package order (all .kt) | PASS |
| brace balance | PASS (QrPayload string `{` false positive only) |
| BOM / smart quotes | PASS |
| 35 Activities in Manifest | PASS |
| R.string references | PASS (0 missing of 339 used) |
| ViewBinding layout IDs | PASS |
| AppLog / Prefs imports | PASS |
| Tools Compose icons | PASS |
| MainActivity Compose | PASS |
| FileManager path shadowing | PASS |
| Send substringBefore / isActive | PASS |
| UdpSend onProgress named | PASS |
| PdfMaker pickPdf + R | PASS |
| Receive fetchFileList fileName | PASS |
| UdpTransfer.Receiver API | PASS |
| printStackTrace remaining | PASS (0) |
| strings.xml FA/EN/AR well-formed | PASS |
| speed_latency positional | PASS |
| Gradle compose + JitPack | PASS |
| gradlew JVM opts | PASS |

## Modules

- `ui/` — Activities + Compose home
- `network/` — HTTP transfer, UDP, Wi-Fi Direct, discovery
- `utils/` — AppLog, Prefs, Crypto, Locale, Network
- `metadata/` — strip + FFmpeg
- `planner/` — reminders

## Notes

- Prefer `./gradlew assembleDebug` on CI after replacing entire `Android/` tree.
- Enable **Logs & debug** in Tools to verify AppLog at runtime.
