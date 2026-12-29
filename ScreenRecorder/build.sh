#!/bin/sh
# Builds ScreenRecorder.exe on Linux. Needs: g++-mingw-w64-x86-64-posix
set -e
cd "$(dirname "$0")"
T=x86_64-w64-mingw32
res=$(mktemp --suffix=.o); trap 'rm -f "$res"' EXIT
$T-windres app.rc -o "$res"
$T-g++-posix -std=c++17 -O3 -Wall -municode -mwindows -static -s main.cpp "$res" -o ScreenRecorder.exe \
  -lmfuuid -lole32 -luuid -lgdi32 -lcomctl32 -lshell32 -lwinmm -ld3d11 -ldxgi
