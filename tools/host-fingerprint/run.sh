#!/usr/bin/env bash
# Runs the TuneURL SDK's x86_64 native library on a Linux desktop (glibc) to check
# trigger detection and the server match for an audio file, without a device.
#   tools/host-fingerprint/run.sh episode.mp3 [match-start-seconds]
# Needs: gcc, ffmpeg, python3, curl, a JDK (for jni.h).
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"; ROOT="$HERE/../.."
WORK="${WORK:-/tmp/cyon-host-fp}"; mkdir -p "$WORK/libs"
AUDIO="$1"; START="${2:-}"
JDK_INC="$(dirname "$(dirname "$(readlink -f "$(command -v javac)")")")/include"

# 1. the library, with Android's symbol versioning removed so glibc's loader accepts it
unzip -p "$ROOT/app/libs/tuneurl-sdk.aar" jni/x86_64/libnative-lib.so > "$WORK/libtu.so"
python3 - "$WORK/libtu.so" <<'PY'
import struct, sys
p = sys.argv[1]; d = bytearray(open(p, 'rb').read())
shoff = struct.unpack_from('<Q', d, 0x28)[0]; shentsize, shnum = struct.unpack_from('<HH', d, 0x3a)
for i in range(shnum):
    o = shoff + i * shentsize
    typ = struct.unpack_from('<I', d, o + 4)[0]
    off = struct.unpack_from('<Q', d, o + 0x18)[0]; size = struct.unpack_from('<Q', d, o + 0x20)[0]
    if typ == 6:  # .dynamic: neutralise VERSYM / VERNEED / VERNEEDNUM
        for j in range(0, size, 16):
            if struct.unpack_from('<q', d, off + j)[0] in (0x6ffffff0, 0x6ffffffe, 0x6fffffff):
                struct.pack_into('<q', d, off + j, 0x6ffffdf5)
open(p, 'wb').write(d)
PY
gcc -shared -fPIC -o "$WORK/libbionic_stubs.so" "$HERE/bionic_stubs.c"
ln -sf /lib/x86_64-linux-gnu/libc.so.6 "$WORK/libs/libc.so"
ln -sf /lib/x86_64-linux-gnu/libm.so.6 "$WORK/libs/libm.so"
ln -sf /lib/x86_64-linux-gnu/libc.so.6 "$WORK/libs/libdl.so"
ln -sf "$WORK/libbionic_stubs.so" "$WORK/libs/liblog.so"
gcc -I"$JDK_INC" -I"$JDK_INC/linux" -o "$WORK/harness" "$HERE/harness.c" -ldl

# 2. audio at the fingerprint rate (10 240 Hz mono, 16-bit)
ffmpeg -v error -y -i "$AUDIO" -ac 1 -ar 10240 -f s16le "$WORK/audio.raw"
ffmpeg -v error -y -i "$ROOT/app/src/main/assets/trigger_sound.wav" -ac 1 -ar 10240 -f s16le "$WORK/trigger.raw"
run() { (cd "$WORK" && LD_LIBRARY_PATH="$WORK/libs" LD_PRELOAD="$WORK/libbionic_stubs.so" ./harness "$@"); }

# 3. local v2 similarity every 0.25 s (4 s window), best positions first
echo "best trigger positions (seconds, similarity):"
run audio.raw trigger.raw 0 4 0.25 2 | sort -k2 -nr | head -5
[ -z "$START" ] && START="$(run audio.raw trigger.raw 0 4 0.25 2 | sort -k2 -nr | head -1 | cut -d' ' -f1)"

# 4. v1 fingerprint of 7 s from the trigger, sent to search-fingerprint
FP="$(run audio.raw trigger.raw 1 "$START" 7 1)"
python3 -c 'import json,sys; print(json.dumps({"fingerprint":{"type":"Buffer","data":[int(x)&255 for x in sys.argv[1].split(",")]},"fingerprint_version":"1"}))' "$FP" > "$WORK/body.json"
echo "search-fingerprint at ${START}s:"
curl -sS -X POST -H 'Content-Type: application/json' --data @"$WORK/body.json" \
  https://pnz3vadc52.execute-api.us-east-2.amazonaws.com/dev/search-fingerprint | python3 -c 'import json,sys; [print(m["id"], m["type"], m["name"], str(m["matchPercentage"])+"%") for m in json.load(sys.stdin)[:3]]'
