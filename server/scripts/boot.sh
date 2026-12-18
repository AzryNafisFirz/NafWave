#!/data/data/com.termux/files/usr/bin/bash
# Salin file ini ke ~/.termux/boot/nafwave.sh (butuh aplikasi Termux:Boot)
# supaya server nyala sendiri saat HP dihidupkan. Ubah folder bila perlu.
termux-wake-lock
cd ~/NafWave/server && bash scripts/start.sh tunnel > ~/nafwave.log 2>&1
