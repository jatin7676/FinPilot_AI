#!/usr/bin/env bash
set -euo pipefail

# Idempotent setup script for an Oracle Cloud Ubuntu 22.04/24.04 ARM64 (Ampere A1) VM.
# Run from the repository root: bash deploy/oracle-cloud/setup-vm.sh

if [[ ! -f "compose.prod.yaml" || ! -f "Caddyfile" ]]; then
  echo "ERROR: Run this script from the FinPilot_AI repository root." >&2
  exit 1
fi

if [[ ! -f ".env.prod" ]]; then
  echo "ERROR: Missing .env.prod. Copy .env.prod.example to .env.prod and fill in your values first." >&2
  exit 1
fi

if grep -qE 'REPLACE_WITH_|YOUR-NEON-HOST|your-domain\.duckdns\.org' .env.prod; then
  echo "ERROR: .env.prod still contains placeholder values. Update them before deploying." >&2
  exit 1
fi

if ! command -v docker >/dev/null 2>&1; then
  echo "Installing Docker Engine and Compose plugin..."
  sudo apt-get update -y
  sudo apt-get install -y ca-certificates curl
  sudo install -m 0755 -d /etc/apt/keyrings
  sudo curl -fsSL https://download.docker.com/linux/ubuntu/gpg -o /etc/apt/keyrings/docker.asc
  sudo chmod a+r /etc/apt/keyrings/docker.asc
  echo "deb [arch=$(dpkg --print-architecture) signed-by=/etc/apt/keyrings/docker.asc] https://download.docker.com/linux/ubuntu $(. /etc/os-release && echo "$VERSION_CODENAME") stable" \
    | sudo tee /etc/apt/sources.list.d/docker.list >/dev/null
  sudo apt-get update -y
  sudo apt-get install -y docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin
  sudo usermod -aG docker "$USER" || true
fi

# Oracle Ubuntu images use iptables/netfilter rules that block 80/443 by default.
if command -v ufw >/dev/null 2>&1 && sudo ufw status | grep -q "Status: active"; then
  sudo ufw allow 80/tcp
  sudo ufw allow 443/tcp
  sudo ufw allow 443/udp
fi

if command -v iptables >/dev/null 2>&1; then
  sudo iptables -C INPUT -p tcp --dport 80 -j ACCEPT 2>/dev/null || sudo iptables -I INPUT 6 -m state --state NEW -p tcp --dport 80 -j ACCEPT
  sudo iptables -C INPUT -p tcp --dport 443 -j ACCEPT 2>/dev/null || sudo iptables -I INPUT 6 -m state --state NEW -p tcp --dport 443 -j ACCEPT
  if command -v netfilter-persistent >/dev/null 2>&1; then
    sudo netfilter-persistent save
  fi
fi

echo "Building and starting FinPilot AI stack (API + Web + Caddy HTTPS)..."
sudo docker compose --env-file .env.prod -f compose.prod.yaml up -d --build

DOMAIN=$(grep -E '^DOMAIN=' .env.prod | head -n1 | cut -d= -f2- | tr -d ' "\r')
echo ""
echo "Deployment started! Check status with:"
echo "  sudo docker compose --env-file .env.prod -f compose.prod.yaml ps"
echo "  sudo docker compose --env-file .env.prod -f compose.prod.yaml logs -f api caddy"
echo ""
echo "Once DNS points to this VM and VCN ports 80/443 are open, verify:"
echo "  https://${DOMAIN}/api/v1/health"
echo "  https://${DOMAIN}/"
