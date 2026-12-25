# XIRO V Companion v1.5.24

Stability and validation update.

## Improvements

- Rejects SD-file XML that has no `LIST` root, contains nested `LIST`/`File` elements, remains open, or exceeds 10,000 entries.
- Skips empty `<File>` nodes and no longer adds placeholder entries.
- Limits HTTP preview and diagnostics bodies before decoding so unusually large camera responses cannot exhaust application memory.
- Sanitizes invalid persisted IPv4 settings back to the Xplorer V defaults instead of allowing malformed network addresses.

## Safety

- Flight-control behavior is unchanged.
- SD formatting remains restricted to `cmd=3010&par=1`.
- Wi-Fi credential writes remain disabled.
- GPS masking and export redaction remain enabled by default.
