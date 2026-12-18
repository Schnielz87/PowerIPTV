#!/usr/bin/env bash
# Only a public key is registered. Generate the private key in the WireGuard app.
set -euo pipefail
umask 077
fail(){ echo "$*" >&2; exit 1; }
test "$EUID" = 0 || fail 'Als root ausführen.'
file=/etc/wireguard/sdwg0.conf
test -f "$file" || fail 'sdwg0 fehlt.'
exec 9>/run/streamdock-peer.lock
flock -n 9 || fail 'Eine Änderung läuft.'
if test "${1-}" = info; then
  wg show sdwg0 public-key
  wg show sdwg0 allowed-ips
  exit 0
fi
test "$#" -eq 2 || fail 'Verwendung: peer.sh add|remove 2..254'
n=$2
[[ "$n" =~ ^[1-9][0-9]{0,2}$ ]] && ((n>=2 && n<=254)) || fail 'Ungültige Gerätezahl.'
ip=10.78.0.$n/32
tmp=$(mktemp -d /etc/wireguard/.sd-XXXXXXXX)
trap 'rm -f "$tmp/sdwg0.conf" "$tmp/sync"; rmdir "$tmp"' EXIT
next="$tmp/sdwg0.conf"
case "$1" in
 add)
   if grep -Fqx "AllowedIPs = $ip" "$file"; then fail 'Adresse bereits vergeben.'; fi
   read -rp 'Öffentlicher Schlüssel des Endgeräts: ' key
   [[ "$key" =~ ^[A-Za-z0-9+/]{43}=$ ]] || fail 'Ungültiger öffentlicher Schlüssel.'
   if grep -Fqx "PublicKey = $key" "$file"; then fail 'Schlüssel bereits eingetragen.'; fi
   cat "$file" > "$next"
   printf '\n# streamdock-device %s\n[Peer]\nPublicKey = %s\nAllowedIPs = %s\n# end-device %s\n' "$n" "$key" "$ip" "$n" >> "$next"
   ;;
 remove)
   grep -Fqx "# streamdock-device $n" "$file" && grep -Fqx "# end-device $n" "$file" || fail 'Zuordnung fehlt.'
   sed "/^# streamdock-device $n$/,/^# end-device $n$/d" "$file" > "$next"
   ;;
 *) fail 'Unbekannte Aktion.' ;;
esac
wg-quick strip "$next" > "$tmp/sync"
wg syncconf sdwg0 "$tmp/sync"
mv -f "$next" "$file"
echo "Zuordnung aktualisiert: $ip. App-Berechtigung separat prüfen."
