# Settings

All settings are environment variables, usually lines in `.env`. Any of them can also be a file with the setting's name in lower case,
such as `finora_server_key`, in the folder `/run/secrets` of the container. A setting that doesn't fit stops the start and is named, but its
value is never shown. An empty one, `FINORA_X=`, is the same as none.

`sudo docker compose exec server finora-server check` tries them out.

## Secrets

| Setting | What it is |
|---|---|
| `FINORA_SERVER_KEY` | Required. Encrypts the server's own records. 32 random bytes as base64url text; [install.sh](../deploy/install.sh) makes it. |
| `FINORA_SERVER_KEY_PREVIOUS` | The key being replaced: see [operations](operations.md#replacing-the-server-key). |
| `FINORA_ADMIN_PASSWORD` | At least 12 characters. Without it there is no admin page. |
| `FINORA_DATABASE_URL` | A PostgreSQL database for the server's own records: see [operations](operations.md#a-database-that-somebody-provides). Without it they are in a file on this machine. |
| `FINORA_S3_ACCESS_KEY`, `FINORA_S3_SECRET_KEY` | The storage's key, limited to one bucket. |
| `FINORA_TELEGRAM_TOKEN` | From @BotFather. Without it there is no bot. |

## Where it is reached

| Setting | Default | What it is |
|---|---|---|
| `FINORA_PUBLIC_URL` | `http://localhost:8080` | The address phones use. Has to be `https://` for anything but this machine. |
| `FINORA_HOST` | `127.0.0.1`, in the container `0.0.0.0` | Where it listens. |
| `FINORA_PORT`, `FINORA_ADMIN_PORT` | `8080`, `8081` | Inside the container. For ports of the machine see `FINORA_LOCAL_PORT` and `FINORA_LOCAL_ADMIN_PORT` in `compose.yaml`. |
| `FINORA_ADMIN_PUBLIC` | `false` | Puts the admin page on the public address as well, under `/admin`. |
| `FINORA_TRUSTED_PROXIES` | none, `compose.yaml` sets its own network | Networks of the proxy in front, separated by commas. Only from there the caller's real address is believed. |
| `FINORA_CLIENT_IP_HEADER` | `X-Forwarded-For` | The header with that address. |

## Where things are kept

| Setting | Default | What it is |
|---|---|---|
| `FINORA_STORAGE` | `folder` | `folder` or `s3` |
| `FINORA_S3_ENDPOINT` | Amazon's | Such as `https://s3.eu-central-003.backblazeb2.com` |
| `FINORA_S3_REGION` | `auto` | Such as `eu-central-003` |
| `FINORA_S3_BUCKET` | | |
| `FINORA_S3_PREFIX` | `finora` | A folder in the bucket. Two servers must not share one. |
| `FINORA_DATA_DIR` | `/data` | The server's records without a `FINORA_DATABASE_URL`, and the folder storage. |
| `FINORA_STATUS_DIR` | `/status` | Where `update.sh` says how the last update went. |

## What is switched on

| Setting | Default | What it is |
|---|---|---|
| `FINORA_REGISTRATION` | `true` | Whether new people can ask to join. You approve each one either way. |
| `FINORA_MCP` | `true` | AI assistants. |
| `FINORA_TELEGRAM_API` | `https://api.telegram.org` | For a Bot API server of your own. |
| `FINORA_LOG_LEVEL` | `INFO` | `DEBUG`, `INFO`, `WARNING` or `ERROR`. No level writes down what anybody sent. |

## Limits

| Setting | Default | What it is |
|---|---|---|
| `FINORA_MAX_USER_MB` | `100` | All copies of one person together. |
| `FINORA_MAX_COPY_MB` | `25` | One copy. |
| `FINORA_MAX_WAITING` | `20` | People waiting for approval at once. |
| `FINORA_WAITING_DAYS` | `14` | Then somebody who wasn't approved is forgotten. |
| `FINORA_SESSION_DAYS` | `90` | Then a phone that didn't call signs in again. |
| `FINORA_SIGN_IN_PER_HOUR` | `20` | Tries from one address. |
| `FINORA_REGISTRATIONS_PER_DAY` | `3` | From one address. |
| `FINORA_APP_PER_MINUTE` | `120` | Requests of one phone. |
| `FINORA_AI_PER_MINUTE` | `60` | Requests with one key. |
| `FINORA_AI_SUGGESTIONS_PER_DAY` | `200` | Claude's suggestions to one person. |
