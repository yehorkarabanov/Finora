#!/bin/sh
# Installs the Finora server on this machine. Run again, it brings the newest compose.yaml and the like, and leaves .env alone.
#
#   curl -fsSLO https://raw.githubusercontent.com/yehorkarabanov/Finora/master/server/deploy/install.sh
#   sudo sh install.sh
#
# It asks for what it needs. Without questions:
#
#   sudo sh install.sh --url https://finora.example.com --reach caddy
#
# --reach caddy   this machine has a public address: a certificate comes by itself
#         tunnel  it is behind a router: Cloudflare Tunnel, whose token is asked for, or taken from the variable TUNNEL_TOKEN
#         own     something here already serves the address and passes it on to 127.0.0.1:8080
# --dir FOLDER    where to install, /opt/finora if not said
# --files FOLDER  take the files from there and not from GitHub
# --no-timer      don't update every hour
#
# The secrets it makes are written to .env in that folder and never shown.
set -eu

from=https://raw.githubusercontent.com/yehorkarabanov/Finora/master/server/deploy
dir=/opt/finora
url=
reach=
files=
timer=yes

fail() { echo "$*" >&2; exit 1; }

while [ $# -gt 0 ]; do
    case $1 in
        --url | --reach | --dir | --files)
            [ $# -gt 1 ] || fail "$1 needs a value"
            case $1 in --url) url=$2 ;; --reach) reach=$2 ;; --dir) dir=$2 ;; --files) files=$(cd "$2" && pwd) ;; esac
            shift 2
            ;;
        --no-timer) timer=; shift ;;
        -h | --help) sed -n '2,/^set -eu/{/^set -eu/d;s/^# \{0,1\}//;p;}' "$0"; exit ;;
        *) fail "What is $1? See: sh install.sh --help" ;;
    esac
done

# Questions go to the terminal, also when this script came through a pipe.
ask() {
    { printf '%s' "$1" >/dev/tty && read -r answer </dev/tty; } 2>/dev/null || fail "Nobody is here to answer. See: sh install.sh --help"
}

# What is typed or pasted isn't shown.
ask_secret() {
    trap 'stty echo </dev/tty' EXIT
    stty -echo </dev/tty 2>/dev/null || true
    ask "$1"
    stty echo </dev/tty
    trap - EXIT
    echo
}

secret() { head -c "$1" /dev/urandom | base64 | tr -d '=\n' | tr '+/' '-_'; }

docker compose version >/dev/null 2>&1 || fail "Docker with Compose is needed first: https://docs.docker.com/engine/install"
docker info >/dev/null 2>&1 || fail "Docker doesn't answer. Is it running, and may you use it? Try with sudo."

if [ -f "$dir/.env" ]; then
    [ -z "$url$reach" ] || fail "$dir/.env is already there. Change the address in it, and then: sudo docker compose up -d"
else
    if [ -z "$url" ]; then
        echo "The address your phone will use. A domain or subdomain of yours, or the name your provider gave the machine."
        ask "https://"
        url=https://${answer#https://}
    fi
    url=${url%/}
    case $url in
        # It is going to be a line in .env and in the Caddyfile.
        *[!a-zA-Z0-9.:/_-]* | *://*/*) fail "$url is not an address like https://finora.example.com" ;;
        https://?* | http://localhost | http://localhost:*) ;;
        *) fail "The address has to start with https://, or the keys would travel in the open" ;;
    esac
    if [ -z "$reach" ]; then
        echo "How does the world reach this machine?"
        echo "  1  It has a public IP address, like most rented servers. A certificate comes by itself."
        echo "  2  It is behind a router, like at home. Through Cloudflare Tunnel, no port has to be opened."
        echo "  3  A web server here already has this address, and I point it to 127.0.0.1:8080."
        ask "1, 2 or 3: "
        case $answer in 1) reach=caddy ;; 2) reach=tunnel ;; 3) reach=own ;; *) fail "It has to be 1, 2 or 3" ;; esac
    fi
    case $reach in
        caddy | own) token= ;;
        tunnel)
            token=${TUNNEL_TOKEN:-}
            if [ -z "$token" ]; then
                echo "At https://one.dash.cloudflare.com make a tunnel, point the public hostname ${url#https://} to http://server:8080,"
                ask_secret "and paste the tunnel's token here. It won't be shown: "
                token=$answer
            fi
            case $token in '' | *[!a-zA-Z0-9=_.+/-]*) fail "That is not a tunnel's token" ;; esac
            ;;
        *) fail "--reach has to be caddy, tunnel or own" ;;
    esac
fi

mkdir -p "$dir"
cd "$dir"
dir=$(pwd)
for file in compose.yaml Caddyfile update.sh finora-update.service finora-update.timer; do
    # Beside first, so that a lost connection leaves the old file whole.
    if [ -n "$files" ]; then cp "$files/$file" "$file.new"; else curl -fsSL "$from/$file" -o "$file.new"; fi
    mv "$file.new" "$file"
done
chmod 755 update.sh

if [ ! -f .env ]; then
    profile=$reach
    [ "$reach" != own ] || profile=
    (
        umask 077
        cat >.env.new <<END
# Settings of the Finora server. Keep this file to yourself.
# Every setting is explained here: https://github.com/yehorkarabanov/Finora/blob/master/server/docs/settings.md
# After a change: sudo docker compose up -d

# The address your phone uses.
FINORA_PUBLIC_URL=$url

# How the world reaches it: caddy (this machine has a public address), tunnel (Cloudflare Tunnel, for a machine behind a router),
# or nothing (a web server that is already here passes requests on to 127.0.0.1:8080).
COMPOSE_PROFILES=$profile
TUNNEL_TOKEN=$token

# Encrypts the server's own records. Keep a copy in your password manager: without it nobody can open the records in the storage,
# and everybody would have to register again.
FINORA_SERVER_KEY=$(secret 32)

# For the admin page, http://localhost:8081 on this machine.
FINORA_ADMIN_PASSWORD=$(secret 18)

# Where the encrypted copies are kept. "folder" is a Docker volume on this machine: fine for trying it out, but it dies with the
# machine. Any S3-compatible service works, such as Backblaze B2, Cloudflare R2 or MinIO.
FINORA_STORAGE=folder
#FINORA_STORAGE=s3
#FINORA_S3_ENDPOINT=https://s3.eu-central-003.backblazeb2.com
#FINORA_S3_REGION=eu-central-003
#FINORA_S3_BUCKET=
#FINORA_S3_ACCESS_KEY=
#FINORA_S3_SECRET_KEY=

# The server keeps its own records in a file on this machine. A PostgreSQL that somebody provides works too. Keep the quotes.
#FINORA_DATABASE_URL='postgresql://user:password@host/database'

# A Telegram bot for friends without Finora: make one with @BotFather and put its token here.
#FINORA_TELEGRAM_TOKEN=
END
    )
    mv .env.new .env
    new=yes
fi

echo "Starting"
sh ./update.sh

if [ -n "$timer" ] && [ -d /run/systemd/system ]; then
    sed "s|/opt/finora|$dir|" finora-update.service >/etc/systemd/system/finora-update.service
    cp finora-update.timer /etc/systemd/system/
    systemctl daemon-reload
    systemctl enable --now --quiet finora-update.timer
    echo "It looks for an update every hour"
elif [ -n "$timer" ]; then
    echo "There is no systemd here. Run $dir/update.sh every hour in another way, or it won't get security fixes."
fi

url=$(sed -n 's/^FINORA_PUBLIC_URL=//p' .env)
case $url in
    https://*)
        tries=0
        until curl -fsS -m 5 -o /dev/null "$url/health" 2>/dev/null; do
            tries=$((tries + 1))
            if [ $tries -ge "${FINORA_INSTALL_TRIES:-15}" ]; then
                echo "$url doesn't answer yet. Does the name point to this machine, and are ports 80 and 443 open to it?"
                echo "What happened: cd $dir && sudo docker compose logs"
                unreached=yes
                break
            fi
            sleep 3
        done
        [ -n "${unreached:-}" ] || echo "$url answers"
        ;;
esac

[ -z "${new:-}" ] || cat <<END

What is left:
  1. Save FINORA_SERVER_KEY from $dir/.env in your password manager. Without it nobody can open the server's records.
  2. Choose in the same file where the copies are kept. Now it is a folder on this machine.
  3. Let people in at the admin page. Its password is in the same file.
How: https://github.com/yehorkarabanov/Finora/blob/master/server/README.md#install
END
