#!/usr/bin/env bash
# Explicit install only. Changes affect StreamDock, its system user, and sdwg0.
set -euo pipefail
umask 077
cd "$(dirname "$0")/.."
action=${1:---check}
die(){ printf '%s\n' "$*" >&2; exit 1; }
home=/opt/streamdock
data=/var/lib/streamdock
unit=/etc/systemd/system
conf=/etc/wireguard/sdwg0.conf
case "$action" in
  --check|--install|--update|--rollback) ;;
  *) die "Erlaubt sind --check, --install, --update oder --rollback." ;;
esac
for cmd in systemctl systemd-analyze wg wg-quick ip nft curl getent install runuser ss flock useradd; do
  command -v "$cmd" >/dev/null || die "Fehlt: $cmd"
done
test -x /usr/bin/node || die 'Node.js ab 22 unter /usr/bin/node erforderlich.'
/usr/bin/node -e 'if(Number(process.versions.node.split(".")[0])<22)process.exit(1)' || die 'Node.js zu alt.'
test -d /run/systemd/system || die 'Ein System mit laufendem systemd ist erforderlich.'
test "$(systemctl --version | awk 'NR==1 {print $2}')" -ge 247 || die 'Für die getrennte Schlüsselablage ist systemd ab 247 erforderlich.'
test -f server/index.cjs && test -f assets/1-0.ts || die 'Unvollständige Installation.'
if test "$action" = --check; then
  printf '%s\n' 'Voraussetzungen vorhanden. Es wurde nichts installiert.'
  ip route show 10.78.0.0/24
  ss -lnut | grep -E ':(8787|8788|51827)\b' || true
  exit 0
fi
test "$EUID" = 0 || die 'Als root ausführen.'
if test "$action" = --install; then
  for f in "$home" "$data" "$conf" /etc/streamdock "$unit/streamdock.service" "$unit/streamdock-media.socket"; do
    if test -e "$f" || test -L "$f"; then die "Vorhanden: $f. Keine Überschreibung."; fi
  done
  if getent passwd streamdock >/dev/null || getent group streamdock >/dev/null; then die 'Benutzer oder Gruppe streamdock existiert bereits.'; fi
  if ip link show sdwg0 >/dev/null 2>&1 || nft list table inet streamdock >/dev/null 2>&1; then die 'Schnittstelle oder Filtertabelle bereits belegt.'; fi
  if ss -lnut | grep -Eq ':(8787|8788|51827)\b'; then die 'Port bereits belegt.'; fi
  test -z "$(ip route show 10.78.0.0/24)" || die 'Privates Netz bereits belegt.'
  nft --check -f deploy/streamdock.nft
  useradd --system --user-group --home-dir "$data" --shell /usr/sbin/nologin streamdock
  install -d -m 755 "$home" "$home/versions"
  install -d -m 700 -o streamdock -g streamdock "$data"
  install -d -m 700 /etc/streamdock
  /usr/bin/node -e 'require("node:fs").writeFileSync("/etc/streamdock/server.key",require("node:crypto").randomBytes(32),{mode:0o600,flag:"wx",flush:true})'
  if ! test -d /etc/wireguard; then install -d -m 700 /etc/wireguard; fi
  install -m 600 deploy/streamdock.nft "$home/streamdock.nft"
  # Use a private, dedicated table. Fail closed if policy installation fails.
  (
    set -o noclobber
    {
      echo '[Interface]'
      echo 'Address = 10.78.0.1/24'
      echo 'ListenPort = 51827'
      printf 'PrivateKey = '; wg genkey
      echo 'PreUp = nft -f /opt/streamdock/streamdock.nft'
      echo 'PostDown = nft delete table inet streamdock'
    } > "$conf"
  )
  install -m 644 deploy/streamdock.service deploy/streamdock-media.socket "$unit/"
  systemctl daemon-reload
else
  test -L "$home/current" && test -f "$conf" && test -d "$data" || die 'Installation fehlt.'
  cmp -s deploy/streamdock.service "$unit/streamdock.service" && cmp -s deploy/streamdock-media.socket "$unit/streamdock-media.socket" && cmp -s deploy/streamdock.nft "$home/streamdock.nft" || die 'Dienstdateien oder Netzregeln weichen ab. Vorher manuell prüfen.'
fi
previous=$(readlink "$home/current" || true)
if test "$action" = --rollback; then
  test -L "$home/previous" || die 'Keine vorherige Version.'
  next=$(readlink "$home/previous")
  test -f "$next/server/index.cjs" || die 'Vorherige Version unvollständig.'
else
  next=$(mktemp -d "$home/versions/build.XXXXXXXX")
  chmod 755 "$next"
  for dir in public server assets licenses; do
    test -z "$(find "$dir" -type l -print -quit)" || die 'Symbolische Links in der Quelle.'
    cp -R "$dir" "$next/"
  done
  cp package.json "$next/"
  chown -R root:root "$next"
  find "$next" -type d -exec chmod 755 {} +
  find "$next" -type f -exec chmod 644 {} +
  runuser -u streamdock -- /usr/bin/node --check "$next/server/index.cjs"
fi
swap(){
  ln -s "$1" "$home/staged.$$"
  mv -Tf "$home/staged.$$" "$home/$2"
}
if test -n "$previous"; then
  test -f "$data/streamdock.dat" || die 'Zuerst die Administration einrichten.'
  install -d -m 700 "$home/rollback-data"
  snap=$(mktemp -d "$home/rollback-data/snapshot.XXXXXXXX")
  cp "$data/streamdock.dat" "$snap/"
  echo "Verschlüsselte Datenkopie in $snap. Schlüssel separat sichern."
fi
swap "$next" current
if test "$action" = --install; then
  systemd-analyze verify "$unit/streamdock.service" "$unit/streamdock-media.socket"
  systemctl enable --now streamdock-media.socket streamdock.service
else
  systemctl restart streamdock.service || echo 'Dienst konnte nicht starten. Starte die Zustandsprüfung.'
fi
for i in {1..15}; do
  if systemctl is-active --quiet streamdock.service && systemctl is-active --quiet streamdock-media.socket &&
     wg show sdwg0 public-key >/dev/null &&
     curl --silent --fail --max-time 2 http://127.0.0.1:8787/api/state | grep -q '"setup"'; then
    if test -n "$previous"; then swap "$previous" previous; fi
    echo 'StreamDock bereit. Verwaltung über SSH-Tunnel, Medien nur über sdwg0.'
    exit 0
  fi
  sleep 1
done
if test -n "$previous"; then swap "$previous" current; systemctl restart streamdock.service; fi
die 'Startprüfung fehlgeschlagen. Dienststatus und Journal prüfen.'
