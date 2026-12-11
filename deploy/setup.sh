#!/usr/bin/env bash
# Kash Moni Radar server — one-time setup on Ubuntu 24.04 (run as root, from this folder).
#   - Java 17 (headless), Caddy (automatic HTTPS), fail2ban (blocks repeated SSH login attempts)
#   - user "radar", data in /var/lib/radar, systemd service capped at 350 MB RAM
#   - HTTPS on https://<your-ip-with-dashes>.sslip.io (free name that points at this server)
# Safe to run again. Does NOT change how you log in over SSH.
set -euo pipefail
cd "$(dirname "$0")"

if [ ! -f /etc/radar/radar.env ]; then
  echo "First create /etc/radar/radar.env (see radar.env.example) with your bot token."
  exit 1
fi

echo "== packages"
apt-get update -qq
DEBIAN_FRONTEND=noninteractive apt-get install -y -qq openjdk-17-jre-headless fail2ban debian-keyring debian-archive-keyring apt-transport-https curl gpg >/dev/null
if ! command -v caddy >/dev/null; then
  curl -1sLf 'https://dl.cloudsmith.io/public/caddy/stable/gpg.key' | gpg --dearmor -o /usr/share/keyrings/caddy-stable-archive-keyring.gpg
  curl -1sLf 'https://dl.cloudsmith.io/public/caddy/stable/debian.deb.txt' > /etc/apt/sources.list.d/caddy-stable.list
  apt-get update -qq
  DEBIAN_FRONTEND=noninteractive apt-get install -y -qq caddy >/dev/null
fi
systemctl enable --now fail2ban >/dev/null

echo "== radar user and folders"
id radar >/dev/null 2>&1 || useradd --system --home /var/lib/radar --shell /usr/sbin/nologin radar
mkdir -p /opt/radar /var/lib/radar
chown -R radar:radar /var/lib/radar
chmod 600 /etc/radar/radar.env
cp radar-server.jar /opt/radar/radar-server.jar

echo "== service"
cp radar.service /etc/systemd/system/radar.service
systemctl daemon-reload
systemctl enable radar >/dev/null
systemctl restart radar

echo "== HTTPS"
IP=$(curl -4 -s https://api.ipify.org)
HOST="${IP//./-}.sslip.io"
sed "s/__HOST__/$HOST/" Caddyfile > /etc/caddy/Caddyfile
systemctl reload caddy || systemctl restart caddy
if command -v ufw >/dev/null && ufw status | grep -q "Status: active"; then
  ufw allow 80/tcp >/dev/null; ufw allow 443/tcp >/dev/null
fi

sleep 4
echo
systemctl --no-pager -l status radar | head -5 || true
echo
echo "Server address for the app:  https://$HOST"
echo "Privacy policy (for Google Play):  https://$HOST/privacy"
