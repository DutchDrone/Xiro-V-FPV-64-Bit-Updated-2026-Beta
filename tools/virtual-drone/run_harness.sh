#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")" && pwd)"
cd "$ROOT"
HTTP_PORT="${HTTP_PORT:-80}"
RTSP_PORT="${RTSP_PORT:-554}"
READY_FILE="${READY_FILE:-/tmp/xiro-virtual-ready.json}"
ARGS=(--http-port "$HTTP_PORT" --repeater-http-port "$HTTP_PORT" --rtsp-port "$RTSP_PORT" --ready-file "$READY_FILE")
if [[ "${HTTP_PORT}" == "80" || "${RTSP_PORT}" == "554" ]]; then
  exec sudo -n python3 "$ROOT/mock_xplorer_v.py" "${ARGS[@]}" "$@"
fi
exec python3 "$ROOT/mock_xplorer_v.py" "${ARGS[@]}" "$@"
