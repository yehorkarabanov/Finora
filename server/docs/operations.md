# Running it

All commands are for the folder with `compose.yaml` and `.env`, which is `/opt/finora` unless you told `install.sh` another one.

## Updates

`finora-update.timer` runs `update.sh` every hour. It fetches the newest image and starts it. If the new server isn't healthy within a minute and a half,
the one before comes back, and the bad image isn't tried again. The admin page shows how the last update went.

The image is built anew every night from the newest Debian and Python, tested, and only then published. Python packages are updated by Dependabot: security fixes
at once, others a week after their release. So a fix that exists reaches your machine within about a day.

- By hand: `sudo ./update.sh`
- `compose.yaml` and the scripts themselves aren't updated by it. For the newest ones run `install.sh` again: it leaves `.env` alone.
- What happened: `journalctl -u finora-update`
- Stop updating: `sudo systemctl disable --now finora-update.timer`
- The machine's own system: `sudo apt install unattended-upgrades`

Whoever can publish an image can run a program on your machine. That is the price of updates without you, so the GitHub account that publishes needs two-factor
sign-in. If you prefer to read every change first, switch the timer off and run your own build: `docker build -t finora-server:mine server`, and
`FINORA_IMAGE=finora-server:mine` in `.env`.

## Watching

- The admin page: who uses it, how much, what waits, errors, updates.
- `sudo docker compose logs server`: one line per request with the kind of address, the result and the time. Never an address of a person, an id, or anything
  somebody sent.
- `sudo docker compose exec server finora-server check`: tries the settings, the folder with the records and Telegram.

## Behind a web server of your own

Leave `COMPOSE_PROFILES` empty and pass requests on to `127.0.0.1:8080`. For nginx, in the `server` block that has the certificate:

```nginx
client_max_body_size 4m;
location / {
    proxy_pass http://127.0.0.1:8080;
    proxy_set_header Host $host;
    proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
}
```

Without the last line everybody seems to come from one address and shares its limits.

To change the way in later, change `COMPOSE_PROFILES` (and `TUNNEL_TOKEN`) in `.env`, then `sudo docker compose up -d --remove-orphans`.

If Docker says that it can't make an IPv6 network, it is older than version 27. Update it, or put `FINORA_IPV6=false` into `.env`. With that, all callers from IPv6
look like one and share its limits.

## What it keeps, and copies of it

Everything is one SQLite file, `finora.db` in the Docker volume `finora_data`: who is connected, who is friends with whom, what waits for a phone, shared events, and what
Claude may read, all but dates and ids encrypted. Everybody's money is on their own phone, and Android backs it up.

**If the machine dies**, these are lost: messages that nobody has picked up yet, friends' links, and events for Telegram guests. People connect once more, and no phone loses
anything. So the server makes no copies. If you want one, for the time it takes the file stands still:

```bash
sudo docker compose stop server
sudo docker compose cp server:/data/finora.db finora-copy.db
sudo docker compose start server
```

Keep it together with `FINORA_SERVER_KEY`, which the names in it are encrypted with.

## Moving to another machine

1. On the old one stop it and take a copy, as above. Don't start it again, or phones go on talking to it.
2. On the new one put the **old `.env`** into `/opt/finora`, and run `install.sh` from the [guide](../README.md#install). It takes the settings from there. If the way in
   is another one now, such as from a Raspberry Pi with a tunnel to a rented server, change `COMPOSE_PROFILES` in it first.
3. Put the copy in place of the new, empty file:

   ```bash
   cd /opt/finora
   sudo docker compose stop server
   sudo docker compose run --rm --no-deps -T --entrypoint sh server \
     -c 'rm -f /data/finora.db* && cat >/data/finora.db' <finora-copy.db
   sudo docker compose up -d
   ```

4. Point the domain to it. Phones notice nothing.

## Replacing the server key

1. In `.env` rename `FINORA_SERVER_KEY` to `FINORA_SERVER_KEY_PREVIOUS`.
2. Add a new one, as a whole line: `echo "FINORA_SERVER_KEY=$(openssl rand -base64 32 | tr '+/' '-_' | tr -d =)" | sudo tee -a .env >/dev/null`
3. `sudo docker compose up -d`. The server opens the names with the old key and encrypts them with the new one.
4. Remove `FINORA_SERVER_KEY_PREVIOUS` and run `sudo docker compose up -d` again.

Pushes are signed with this key too. Until a phone is opened the next time and tells its push service about the new key, nobody wakes it; it still looks by itself a few times a day.

## If a secret leaked

None of these opens anybody's finances. Replace it anyway, in this order: make the new one, put it into `.env`, `sudo docker compose up -d`, and then switch
the old one off.

| What leaked | What a thief can do | What to do |
|---|---|---|
| `FINORA_SERVER_KEY` | nothing alone; with the file: names, and who knows whom | Replace it as above. |
| `FINORA_ADMIN_PASSWORD` | block and delete people | A new one. The restart signs everybody out of the admin page. |
| `FINORA_TELEGRAM_TOKEN` | write as the bot, and read what guests send it | `/revoke` at @BotFather gives a new one. |
| `TUNNEL_TOKEN` | receive requests in place of your machine | Refresh the tunnel's token in Cloudflare. |
| **The whole machine** | everything above, and what Claude asks from then on | A new machine with new secrets. Tell those who use Claude to make a new key. |
| **Claude's key** | read what Claude can read, and suggest changes that still need a yes | A new key in the app. The old one stops at once. |
| **Somebody's phone** | what is on it, and write to friends in their name | Block them on the admin page. On a new phone the person takes over from a backup, or connects again. |

## Secrets from a manager instead of `.env`

`compose.yaml` takes the secrets from the environment that starts it. With [Infisical](https://infisical.com) (free for up to five identities), keep the
secrets there, leave them out of `.env`, and start with:

```bash
infisical run --env=prod -- docker compose up -d
```

In `finora-update.service` that would be `ExecStart=/usr/bin/infisical run --env=prod -- /opt/finora/update.sh`. This combination has not been tried out yet. Be clear
about what it gives you: replacing secrets in one place, and no file with them on the machine. It doesn't stop somebody who has taken over the machine,
because the running server has to know them.

## A safer machine

- Sign in with SSH keys only: `PasswordAuthentication no` in `/etc/ssh/sshd_config`.
- Close all ports but SSH, 80 and 443, best in your provider's firewall. With the tunnel, 80 and 443 stay closed too. Docker opens the ports it publishes past `ufw`, which is why the server and
  the admin page listen on `127.0.0.1`.
- Don't give others an account on the machine. Who may use Docker there can read `.env`.

## Removing it

```bash
sudo systemctl disable --now finora-update.timer
sudo rm /etc/systemd/system/finora-update.*
cd /opt/finora && sudo docker compose down --volumes
```

What is on the phones stays there. `/opt/finora` is yours to delete.
