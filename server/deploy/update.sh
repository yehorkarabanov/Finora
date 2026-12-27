#!/bin/sh
# Gets the newest images and starts them. If the new server isn't healthy within a minute and a half, the one before comes back,
# and the bad image isn't tried again. Runs every hour from finora-update.timer; what happened is shown on the admin page.
set -eu
cd "$(dirname "$0")"
mkdir -p status

now() { date +%s; }

# For the admin page. Written beside and moved, so that nobody reads half of it.
note() {
    updated=$(cat status/updated_at 2>/dev/null || echo null)
    printf '{"result": "%s", "checked_at": %s, "updated_at": %s}\n' "$1" "$(now)" "$updated" >status/update.json.new
    chmod 644 status/update.json.new
    mv status/update.json.new status/update.json
}

running() { docker compose ps --all --quiet server 2>/dev/null | head -n 1; }

healthy() {
    end=$(($(now) + ${1}))
    while [ "$(now)" -lt "$end" ]; do
        case $(docker inspect --format '{{.State.Health.Status}}' "$(running)" 2>/dev/null || echo none) in
            healthy) return 0 ;;
        esac
        sleep 2
    done
    return 1
}

# Deletes an image that nothing on this machine uses any more.
forget() {
    [ "$(docker image inspect --format '{{len .RepoTags}}' "$1" 2>/dev/null)" = 0 ] && docker image rm "$1" >/dev/null 2>&1 || true
}

image=$(docker compose config --images server | head -n 1)
container=$(running)
before=
[ -n "$container" ] && before=$(docker inspect --format '{{.Image}}' "$container")

if ! docker compose pull --quiet; then
    echo "The newest images can't be fetched"
    note failed
    exit 1
fi

after=$(docker image inspect --format '{{.Id}}' "$image")
if [ -n "$before" ] && [ "$after" = "$(cat status/bad_image 2>/dev/null)" ]; then
    # Known not to work here: stay with what runs.
    docker tag "$before" "$image"
    docker compose up --detach --pull never --quiet-pull
    note rolled_back
    exit 0
fi

docker compose up --detach --pull never
if healthy "${FINORA_UPDATE_WAIT:-90}"; then
    if [ -f status/bad_image ] && [ "$(cat status/bad_image)" != "$after" ]; then
        forget "$(cat status/bad_image)"
    fi
    rm -f status/bad_image
    if [ "$before" != "$after" ]; then
        now >status/updated_at
        if [ -n "$before" ]; then echo "Updated to $after"; else echo "It runs"; fi
        [ -z "$before" ] || forget "$before"
    fi
    note ok
    exit 0
fi

if [ -z "$before" ] || [ "$before" = "$after" ]; then
    echo "The server isn't healthy, and there is no earlier image to go back to. See: docker compose logs server"
    note failed
    exit 1
fi

echo "The new server isn't healthy, the one before comes back. Its last words:"
docker compose logs --tail 20 server || true
echo "$after" >status/bad_image
docker tag "$before" "$image"
docker compose up --detach --pull never
note rolled_back
healthy 90 || echo "The one before isn't healthy either. See: docker compose logs server"
exit 1
