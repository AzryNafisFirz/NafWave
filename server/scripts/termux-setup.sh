#!/data/data/com.termux/files/usr/bin/bash
# Pasang semua yang dibutuhkan di Termux (sekali saja).
set -e
pkg update -y
pkg install -y nodejs git cloudflared termux-api
node -v
echo "Selesai. Jalankan: bash scripts/start.sh"
