#!/data/data/com.termux/files/usr/bin/bash
# Ambil versi terbaru dari GitHub (data akun di folder data/ tidak tersentuh).
cd "$(dirname "$0")/.."
git pull --ff-only
