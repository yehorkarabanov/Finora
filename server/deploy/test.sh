#!/bin/bash
# Installs the given image with install.sh, updates it, gives it an update that doesn't work, and puts Caddy in front of it.
# Everything it makes it removes.
#
#   docker build -t finora-server:dev server && server/deploy/test.sh finora-server:dev
set -euo pipefail
image=$1
here=$(cd "$(dirname "$0")" && pwd)
work=$(mktemp -d)
name=finora-test-$$
export COMPOSE_PROJECT_NAME=$name FINORA_LOCAL_PORT=18480 FINORA_LOCAL_ADMIN_PORT=18481 FINORA_UPDATE_WAIT=${FINORA_UPDATE_WAIT:-40}

cleanup() {
    (cd "$work" && docker compose down --volumes --timeout 5) >/dev/null 2>&1 || true
    docker rm -fv "$name-registry" >/dev/null 2>&1 || true
    # By name, so that the image given to the test stays.
    for made in "${FINORA_IMAGE:-}" "$name-bad" "$name-next"; do docker image rm "$made" >/dev/null 2>&1 || true; done
    rm -rf "$work"
}
trap cleanup EXIT

step() { printf '\n== %s\n' "$*"; }
expect() { # what, expected, found
    [ "$2" = "$3" ] || { echo "BAD: $1: expected '$2', found '$3'"; (cd "$work" && docker compose logs --tail 30 server) || true; exit 1; }
    echo "ok  $1"
}
result() { sed -E 's/.*"result": "([a-z_]+)".*/\1/' "$work/status/update.json"; }
answers() { curl -s -o /dev/null -m 5 -w '%{http_code}' "http://127.0.0.1:$1$2" || true; }
publish() { docker tag "$1" "$FINORA_IMAGE" && docker push --quiet "$FINORA_IMAGE" >/dev/null; }

step "A registry on this machine"
# On the network of Docker's own machine: with Docker Desktop that isn't this one, and only it has to reach the registry.
registry=127.0.0.1:18482
docker run -d --name "$name-registry" --network host -e REGISTRY_HTTP_ADDR=$registry registry:2 >/dev/null
until docker exec "$name-registry" wget -q -O /dev/null "http://$registry/v2/"; do sleep 0.5; done
first=$(docker image inspect --format '{{.Id}}' "$image")
export FINORA_IMAGE=$registry/finora-server:latest
publish "$image"

step "Installing"
cd "$work"
install() { sh "$here/install.sh" --files "$here" --dir "$work" --no-timer "$@"; }
said=$(install --url http://localhost:18480 --reach own 2>&1) || { echo "$said"; exit 1; }
expect "the update script" ok "$(result)"
for secret in FINORA_SERVER_KEY FINORA_ADMIN_PASSWORD; do
    value=$(sed -n "s/^$secret=//p" .env)
    expect "$secret is made" long "$([ ${#value} -ge 24 ] && echo long || echo "'${#value} characters'")"
    expect "and not shown" hidden "$(case $said in *"$value"*) echo shown ;; *) echo hidden ;; esac)"
done
[ "$(uname -s)" != Linux ] || expect "only its owner reads .env" 600 "$(stat -c %a .env)"
expect "the server" 200 "$(answers 18480 /health)"
expect "the admin page" 200 "$(answers 18481 /sign-in)"
expect "the translations are in it" uk "$(curl -s -m 5 -H 'Accept-Language: uk' http://127.0.0.1:18481/sign-in | sed -n 's/.*<html lang="\([a-z]*\)".*/\1/p')"
expect "and are used" found "$(curl -s -m 5 -H 'Accept-Language: uk' http://127.0.0.1:18481/sign-in | grep -q 'Пароль' && echo found)"
expect "no admin page on the public address" 404 "$(answers 18480 /admin/)"
docker compose exec -T server finora-server check
expect "the user inside" 10001 "$(docker compose exec -T server id -u | tr -d '\r')"
expect "nothing can be written" refused "$(docker compose exec -T server sh -c 'touch /app/x 2>/dev/null && echo written || echo refused' | tr -d '\r')"
expect "certificates to check others by" found "$(docker compose exec -T server python -c 'import httpx; httpx.create_ssl_context(); print("found")' | tr -d '\r')"
docker stats --no-stream --format 'memory: {{.MemUsage}}' "$(docker compose ps -q server)"

step "Somebody connects"
anna=$(cd "$here/.." && PYTHONPATH=demo uv run python - <<'PY'
import asyncio, httpx2
from phone import Phone
async def main():
    async with httpx2.AsyncClient(base_url="http://127.0.0.1:18480") as http:
        phone = Phone(http)
        await phone.connect("Anna")
        print(phone.code, end="")
asyncio.run(main())
PY
)
docker compose exec -T server finora-server approve "$anna"

step "An update that doesn't start"
printf 'FROM %s\nCMD ["no-such-command"]\n' "$image" | docker build -q -t "$name-bad" - >/dev/null
publish "$name-bad"
bad=$(docker image inspect --format '{{.Id}}' "$name-bad")
docker image rm "$name-bad" >/dev/null
FINORA_UPDATE_WAIT=12 sh ./update.sh && code=0 || code=$?
expect "the script says so" 1 "$code"
expect "it is taken back" rolled_back "$(result)"
expect "the server" 200 "$(answers 18480 /health)"
container=$(docker compose ps -q server)
sh ./update.sh
expect "an hour later it isn't tried again" "$container" "$(docker compose ps -q server)"
expect "and the admin still sees it" rolled_back "$(result)"

step "The next update is fine"
printf 'FROM %s\nLABEL test=next\n' "$image" | docker build -q -t "$name-next" - >/dev/null
publish "$name-next"
sh ./update.sh
expect "the update script" ok "$(result)"
expect "the server" 200 "$(answers 18480 /health)"
expect "the new one runs" next "$(docker inspect --format '{{index .Config.Labels "test"}}' "$(docker compose ps -q server)")"
people() { docker compose exec -T server finora-server users | tr -d '\r'; }
expect "Anna is still there" "active   $anna  Anna" "$(people)"
expect "the image given to the test" "$first" "$(docker image inspect --format '{{.Id}}' "$image")"
kept=$(cksum <.env)
install >/dev/null
expect "installing again leaves .env alone" "$kept" "$(cksum <.env)"
expect "the image that didn't work" gone "$(docker image inspect "$bad" >/dev/null 2>&1 && echo kept || echo gone)"

step "Moving to another machine, as docs/operations.md says"
docker compose stop server 2>/dev/null
docker compose cp server:/data/finora.db finora-copy.db 2>/dev/null
docker compose down --volumes 2>/dev/null
sh ./update.sh >/dev/null 2>&1
expect "nobody is there yet" "" "$(people)"
docker compose stop server 2>/dev/null
docker compose run --rm --no-deps -T --entrypoint sh server \
    -c 'rm -f /data/finora.db* && cat >/data/finora.db' <finora-copy.db 2>/dev/null
sh ./update.sh >/dev/null 2>&1
expect "Anna is there again" "active   $anna  Anna" "$(people)"

step "On a machine with a public address"
# "localhost" gets its certificate from Caddy itself. The ports 80 and 443 may be taken here.
printf 'services:\n  caddy:\n    ports: !override [127.0.0.1:18443:443]\n' >compose.override.yaml
sed -i.old -e 's|^FINORA_PUBLIC_URL=.*|FINORA_PUBLIC_URL=https://localhost|' -e 's|^COMPOSE_PROFILES=.*|COMPOSE_PROFILES=caddy|' .env
sh ./update.sh
through() { curl -sk -o /dev/null -m 5 -w '%{http_code}' "https://localhost:18443$1" || true; }
for _ in $(seq 20); do [ "$(through /health)" != 200 ] || break; sleep 0.5; done
expect "the server through Caddy" 200 "$(through /health)"
expect "no admin page there" 404 "$(through /admin/)"
expect "callers from IPv6 keep their own address" true "$(docker network inspect "${name}_finora" --format '{{.EnableIPv6}}')"

step "Everything works"
