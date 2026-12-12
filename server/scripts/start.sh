#!/data/data/com.termux/files/usr/bin/bash
# Menjalankan server NafWave (dan terowongan Cloudflare bila ada argumen "tunnel").
cd "$(dirname "$0")/.."
termux-wake-lock 2>/dev/null || true   # cegah Android menidurkan Termux
export PORT="${PORT:-8080}"
if [ "$1" = "tunnel" ]; then
  node --no-warnings server.js &
  sleep 2
  # Terowongan cepat: alamat https acak, berubah tiap dijalankan.
  exec cloudflared tunnel --url "http://localhost:$PORT"
else
  exec node --no-warnings server.js
fi
