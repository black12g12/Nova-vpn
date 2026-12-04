#!/usr/bin/env bash
set -Eeuo pipefail

# Nova VPN single-client WireGuard server bootstrap.
# Supported: Ubuntu/Debian with a public IPv4 address and root access.
# Usage: sudo bash nova-wireguard-server.sh YOUR_PUBLIC_IPV4 [UDP_PORT]
# Output: /root/nova-client.conf (keep secret)

if [[ ${EUID} -ne 0 ]]; then
  echo "Run as root: sudo bash $0 YOUR_PUBLIC_IPV4 [UDP_PORT]" >&2
  exit 1
fi

ENDPOINT="${1:-}"
PORT="${2:-51820}"
if [[ -z "$ENDPOINT" ]]; then
  echo "Usage: sudo bash $0 YOUR_PUBLIC_IPV4 [UDP_PORT]" >&2
  exit 1
fi
if ! [[ "$ENDPOINT" =~ ^([0-9]{1,3}\.){3}[0-9]{1,3}$ ]]; then
  echo "Endpoint must be the server's public IPv4 address." >&2
  exit 1
fi
if ! [[ "$PORT" =~ ^[0-9]+$ ]] || (( PORT < 1 || PORT > 65535 )); then
  echo "UDP port must be between 1 and 65535." >&2
  exit 1
fi
if [[ -e /etc/wireguard/wg0.conf || -e /root/nova-client.conf ]]; then
  echo "An existing Nova/WireGuard config was found. Refusing to overwrite it." >&2
  exit 1
fi

export DEBIAN_FRONTEND=noninteractive
apt-get update
apt-get install -y wireguard wireguard-tools iptables

WAN_IF="$(ip -4 route list default | awk 'NR==1 {print $5}')"
if [[ -z "$WAN_IF" ]]; then
  echo "Could not detect the default network interface." >&2
  exit 1
fi

install -d -m 700 /etc/wireguard
umask 077
SERVER_PRIVATE="$(wg genkey)"
SERVER_PUBLIC="$(printf '%s' "$SERVER_PRIVATE" | wg pubkey)"
CLIENT_PRIVATE="$(wg genkey)"
CLIENT_PUBLIC="$(printf '%s' "$CLIENT_PRIVATE" | wg pubkey)"

cat > /etc/wireguard/wg0.conf <<EOF
[Interface]
Address = 10.66.66.1/24
ListenPort = $PORT
PrivateKey = $SERVER_PRIVATE
SaveConfig = false
PostUp = iptables -A FORWARD -i wg0 -j ACCEPT; iptables -A FORWARD -o wg0 -j ACCEPT; iptables -t nat -A POSTROUTING -o $WAN_IF -j MASQUERADE
PostDown = iptables -D FORWARD -i wg0 -j ACCEPT; iptables -D FORWARD -o wg0 -j ACCEPT; iptables -t nat -D POSTROUTING -o $WAN_IF -j MASQUERADE

[Peer]
PublicKey = $CLIENT_PUBLIC
AllowedIPs = 10.66.66.2/32
EOF
chmod 600 /etc/wireguard/wg0.conf

cat > /etc/sysctl.d/99-nova-wireguard.conf <<'EOF'
net.ipv4.ip_forward=1
EOF
sysctl --system >/dev/null

cat > /root/nova-client.conf <<EOF
[Interface]
PrivateKey = $CLIENT_PRIVATE
Address = 10.66.66.2/32
DNS = 1.1.1.1

[Peer]
PublicKey = $SERVER_PUBLIC
Endpoint = $ENDPOINT:$PORT
AllowedIPs = 0.0.0.0/0
PersistentKeepalive = 25
EOF
chmod 600 /root/nova-client.conf

systemctl enable --now wg-quick@wg0
if command -v ufw >/dev/null 2>&1 && ufw status | grep -q "Status: active"; then
  ufw allow "$PORT/udp"
fi

echo
echo "Nova WireGuard server is configured."
echo "Server public key: $SERVER_PUBLIC"
echo "UDP port: $PORT"
echo "Detected internet interface: $WAN_IF"
echo "Client config saved to: /root/nova-client.conf"
echo "Copy that file securely to your phone and import it into Nova VPN."
echo "Do not share the client config; it contains the client's private key."
echo
echo "Check server: wg show"
