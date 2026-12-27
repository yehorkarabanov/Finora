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

- The admin page: storage, updates, users, space.
- `sudo docker compose logs server`: one line per request with the kind of address, the result and the time. Never an address of a person, an id, or anything
  somebody sent.
- `sudo docker compose exec server finora-server check`: tries the storage, the database and Telegram.

## Behind a web server of your own

Leave `COMPOSE_PROFILES` empty and pass requests on to `127.0.0.1:8080`. For nginx, in the `server` block that has the certificate:

```nginx
client_max_body_size 32m;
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

## A database that somebody provides

The server keeps records of its own: accounts, wrapped keys, what waits for whom. By default they are an SQLite file on the machine, copied encrypted to the
storage a few seconds after every change. For a server among friends nothing more is needed.

If you already have a PostgreSQL, or want the records to be somebody else's job, such as [Neon](https://neon.com), [Supabase](https://supabase.com) or Amazon RDS, put
its address into `.env`. Version 15 or newer.

```bash
FINORA_DATABASE_URL='postgresql://user:password@db.example.com/finora'
```

- **Moving there and back is automatic.** On the next `sudo docker compose up -d` the records go into the empty database. Remove the line, and they come back into
  a file. The backups and copies of data stay in the storage either way.
- **The connection is encrypted.** The server insists on it for every host outside the machine. Add `?sslmode=verify-full` to have the database's certificate checked too. Take it
  whenever the provider has an ordinary certificate; with one of their own, only `require` works, which is the default.
- **What the provider sees:** ids, dates, sizes, hashes, and which ids are connected. Names, logins and devices are encrypted with `FINORA_SERVER_KEY`, and
  everything about money with keys that the server doesn't have.
- The server makes a schema `finora` for itself and touches nothing else, so the database can be shared. Its user has to be allowed to create it.
- An address of a pooler works as well as a direct one. Characters such as `@` or `/` in the password are written as `%40` and `%2F`.
- The storage gets a copy of the records four times a day, so losing the provider loses a few hours at most.

`sudo docker compose exec server finora-server check` says whether it works. It was tested with PostgreSQL 15 and 18, directly and through PgBouncer, in containers. None of these providers was tried yet.

## Moving to another machine

With S3 storage the machine keeps nothing that isn't in the storage too.

1. On the old one: `sudo docker compose down`. It saves the last changes.
2. On the new one: put the **old `.env`** into `/opt/finora`, and run `install.sh` from the [guide](../README.md#install). It takes the settings from there. If the way in
   is another one now, such as from a Raspberry Pi with a tunnel to a rented server, change `COMPOSE_PROFILES` in it first.
3. Point the domain to it.

If the old one is still running by mistake, it notices within a minute that another took over, and stops changing anything.

With folder storage, copy the volume `finora_data`, or switch to S3 first: copy the content of `storage/` in it into the bucket, under the prefix `finora/`.

## Going back a day

The server's records of the last seven days are in the bucket under `state/daily/`. To go back: `sudo docker compose down --volumes`, copy the chosen day over
`state/current` in the bucket, `sudo docker compose up -d`. Only with S3 storage, because `--volumes` deletes the folder storage. With a PostgreSQL also delete the
schema `finora` in it, or go back with the provider's own means instead. Backups and copies made since
then stay in the bucket, but the server forgets those it no longer has a record of, and deletes them the next day.

## Replacing the server key

1. In `.env` rename `FINORA_SERVER_KEY` to `FINORA_SERVER_KEY_PREVIOUS`.
2. Add a new one, as a whole line: `echo "FINORA_SERVER_KEY=$(openssl rand -base64 32 | tr '+/' '-_' | tr -d =)" | sudo tee -a .env >/dev/null`
3. `sudo docker compose up -d`. The server opens its records with the old key and encrypts them with the new one.
4. When the admin page says that the records are saved, remove `FINORA_SERVER_KEY_PREVIOUS` and run `sudo docker compose up -d` again.
5. Save the new key in your password manager.

Nobody has to do anything on their phone.

## If a secret leaked

None of these opens anybody's finances. Replace it anyway, in this order: make the new one, put it into `.env`, `sudo docker compose up -d`, and then switch
the old one off.

| What leaked | What a thief can do | What to do |
|---|---|---|
| `FINORA_S3_SECRET_KEY` | download encrypted copies, delete them | Make a new key for the bucket, then delete the old one. If something was deleted, bring back the earlier versions of the files. |
| `FINORA_SERVER_KEY` | nothing alone; with the storage or the database: logins, names, who knows whom | Replace it as above, and the storage key and the database's password too. Then delete `state/daily/` in the bucket, which the old key still opens. |
| `FINORA_DATABASE_URL` | see ids and dates, change or delete the server's records | Change the user's password at the provider. If something was changed, go back a day. |
| `FINORA_ADMIN_PASSWORD` | block and delete users | A new one. The restart signs everybody out of the admin page. |
| `FINORA_TELEGRAM_TOKEN` | write as the bot, and read what guests send it | `/revoke` at @BotFather gives a new one. |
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
- Close all ports but SSH, 80 and 443, best in your provider's firewall. With the tunnel, 80 and 443 stay closed too. Docker opens the ports it publishes past `ufw`, which is why the server and
  the admin page listen on `127.0.0.1`.
- Don't give others an account on the machine. Who may use Docker there can read `.env`.

## Removing it

```bash
sudo systemctl disable --now finora-update.timer
sudo rm /etc/systemd/system/finora-update.*
cd /opt/finora && sudo docker compose down --volumes   # with folder storage this deletes everybody's copies
```

What is on the phones stays there. The bucket, the database and `/opt/finora` are yours to delete.
