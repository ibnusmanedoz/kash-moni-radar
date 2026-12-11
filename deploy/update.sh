#!/usr/bin/env bash
# Pull the newest server jar (built by CI on every main build) and restart. Run as root.
set -euo pipefail
cd /opt/radar/dist
GIT_SSH_COMMAND="ssh -i /root/.ssh/radar_deploy -o StrictHostKeyChecking=accept-new" git fetch -q origin server-dist
git reset -q --hard origin/server-dist
cp radar-server.jar /opt/radar/radar-server.jar
systemctl restart radar
echo "Radar server updated to $(cat VERSION | cut -c1-7)"
