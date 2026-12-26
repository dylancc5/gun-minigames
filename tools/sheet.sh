#!/bin/zsh
# Join client screenshots into one picture: sheet.sh <out.jpg> <name> ...
out=$1; shift; cd "$(dirname $0)/../run/clientAlpha/screenshots"
magick montage -label '' ${@/%/.png} -tile 2x -geometry 960x540+4+4 $out 2>/dev/null
