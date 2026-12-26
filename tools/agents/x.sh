#!/bin/bash
# usage: x.sh <display> shot <file.png> | x.sh <display> cmd "/command" | x.sh <display> <xdotool args...>
. "$(dirname "${BASH_SOURCE[0]}")/env.sh"
D=$1; shift
[ -n "$D" ] && [ "$D" -ge 70 ] || { echo "give a virtual display number (70 or more)"; exit 1; }
use_x; export DISPLAY=:$D
case $1 in
 shot) xwd -root -silent > "$PLAY/shot-$D.xwd" || exit 1; unset LD_LIBRARY_PATH; python3 - "$PLAY/shot-$D.xwd" "$2" <<'PY'
import sys,struct
from PIL import Image
b=open(sys.argv[1],'rb').read()
h=struct.unpack('>25I',b[:100]); hs=h[0]; w,hh,bpp,bpl,nc=h[4],h[5],h[11],h[12],h[19]
# h[11] is bits per pixel: a dump has 3 or 4 bytes per pixel
Image.frombuffer('RGB',(w,hh),b[hs+nc*12:],'raw','BGRX' if bpp==32 else 'BGR',bpl,1).save(sys.argv[2])
PY
 ;;
 cmd) xdotool key t; sleep 0.5; xdotool type --delay 15 "$2"; sleep 0.2; xdotool key Return;;
 *) xdotool "$@";;
esac
