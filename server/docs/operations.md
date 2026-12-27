# Running it

All commands are for the folder with `compose.yaml`, `/opt/finora` in the guide.

## Updates

`finora-update.timer` runs `update.sh` every hour. It fetches the newest image and starts it. If the new server isn't healthy within a minute and a half,
the one before comes back, and the bad image isn't tried again. The admin page shows how the last update went.

The image is built anew every night from the newest Debian and Python, tested, and only then published. Python packages are updated by Dependabot: security fixes
at once, others a week after their release. So a fix that exists reaches your machine within about a day.

- By hand: `sudo ./update.sh`
- What happened: `journalctl -u finora-update`
- Stop updating: `sudo systemctl disable --now finora-update.timer`
- The machine's own system: `sudo apt install unattended-upgrades`

Whoever can publish an image can run a program on your machine. That is the price of updates without you, so the GitHub account that publishes needs two-factor
sign-in. If you prefer to read every change first, switch the timer off and run your own build: `docker build -t finora-server:mine server`, and
`FINORA_IMAGE=finora-server:mine` in `.env`.

## Watching

- The admin page: storage, updates, users, space.
- `docker compose logs server`: one line per request with the kind of address, the result and the time. Never an address of a person, an id, or anything
  somebody sent.
- `docker compose exec server finora-server check`: tries the storage and Telegram.

## Moving to another machine

With S3 storage the machine keeps nothing that isn't in the storage too.

1. On the old one: `docker compose down`. It saves the last changes.
2. On the new one: install as in the [guide](../README.md#install), but with the **old `.env`**.
3. Point the domain to it.

If the old one is still running by mistake, it notices within a minute that another took over, and stops changing anything.

With folder storage, copy the volume `finora_data`, or switch to S3 first: copy the content of `storage/` in it into the bucket, under the prefix `finora/`.

## Going back a day

The server's records of the last seven days are in the bucket under `state/daily/`. To go back: `docker compose down --volumes`, copy the chosen day over
`state/current` in the bucket, `docker compose up -d`. Only with S3 storage, because `--volumes` deletes the folder storage. Backups and copies made since
then stay in the bucket, but the server forgets those it no longer has a record of, and deletes them the next day.

## Replacing the server key

1. In `.env` rename `FINORA_SERVER_KEY` to `FINORA_SERVER_KEY_PREVIOUS`.
2. Add a new `FINORA_SERVER_KEY`: take one from `docker compose run --rm --no-deps server init`.
3. `docker compose up -d`. The server opens its records with the old key and saves them with the new one.
4. When the admin page says "Records saved", remove `FINORA_SERVER_KEY_PREVIOUS` and run `docker compose up -d` again.

Nobody has to do anything on their phone.

## If a secret leaked

None of these opens anybody's finances. Replace it anyway, in this order: make the new one, put it into `.env`, `docker compose up -d`, and then switch
the old one off.

| What leaked | What a thief can do | What to do |
|---|---|---|
| `FINORA_S3_SECRET_KEY` | download encrypted copies, delete them | Make a new key for the bucket, then delete the old one. If something was deleted, bring back the earlier versions of the files. |
| `FINORA_SERVER_KEY` | nothing alone; with the storage: logins, names, who knows whom, events with Telegram guests | Replace it as above, and the storage key too. Then delete `state/daily/` in the bucket, which the old key still opens. |
| `FINORA_ADMIN_PASSWORD` | block and delete users | A new one. The restart signs everybody out of the admin page. |
| `FINORA_TELEGRAM_TOKEN` | read and write as the bot | `/revoke` at @BotFather gives a new one. |
| `TUNNEL_TOKEN` | receive requests in place of your machine | Refresh the tunnel's token in Cloudflare. |
| **The whole machine** | everything above, and what Claude asks from then on | A new machine with new secrets. Tell those who use Claude to make new keys. |
| **Somebody's password or phone** | read that person's data | They change the password in the app, which signs out all other phones, and remove Claude's keys. |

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
- Close all ports but SSH, 80 and 443. With the tunnel, 80 and 443 stay closed too. Docker opens the ports it publishes past `ufw`, which is why the server and
  the admin page listen on `127.0.0.1`.
- Don't give others an account on the machine. Who may use Docker there can read `.env`.
