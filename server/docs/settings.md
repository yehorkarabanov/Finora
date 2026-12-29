# Settings

All settings are environment variables, usually lines in `.env`. Any of them can also be a file with the setting's name in lower case,
such as `finora_server_key`, in the folder `/run/secrets` of the container. A setting that doesn't fit stops the start and is named, but its
value is never shown. An empty one, `FINORA_X=`, is the same as none.

`sudo docker compose exec server finora-server check` tries them out.

## Secrets

| Setting | What it is |
|---|---|
| `FINORA_SERVER_KEY` | Required. Encrypts names among the server's records, and the key for pushes comes from it. 32 random bytes as base64url text; [install.sh](../deploy/install.sh) makes it. |
| `FINORA_SERVER_KEY_PREVIOUS` | The key being replaced: see [operations](operations.md#replacing-the-server-key). |
| `FINORA_ADMIN_PASSWORD` | At least 12 characters. Without it there is no admin page. |
| `FINORA_TELEGRAM_TOKEN` | From @BotFather. Without it there is no bot, and nobody without the app can join an event. |

## Where it is reached

| Setting | Default | What it is |
|---|---|---|
| `FINORA_PUBLIC_URL` | `http://localhost:8080` | The address phones use. Has to be `https://` for anything but this machine. |
| `FINORA_HOST` | `127.0.0.1`, in the container `0.0.0.0` | Where it listens. |
| `FINORA_PORT`, `FINORA_ADMIN_PORT` | `8080`, `8081` | Inside the container. For ports of the machine see `FINORA_LOCAL_PORT` and `FINORA_LOCAL_ADMIN_PORT` in `compose.yaml`. |
| `FINORA_ADMIN_PUBLIC` | `false` | Puts the admin page on the public address as well, under `/admin`. |
| `FINORA_TRUSTED_PROXIES` | none, `compose.yaml` sets its own network | Networks of the proxy in front, separated by commas. Only from there the caller's real address is believed. |

## Where things are kept

| Setting | Default | What it is |
|---|---|---|
| `FINORA_DATA_DIR` | `/data` | The folder with the server's records, the file `finora.db`. |
| `FINORA_STATUS_DIR` | `/status` | Where `update.sh` says how the last update went. |

## What is switched on

| Setting | Default | What it is |
|---|---|---|
| `FINORA_REGISTRATION` | `true` | Whether new people can ask to join. You approve each one either way. |
| `FINORA_MCP` | `true` | AI assistants. |
| `FINORA_TELEGRAM_API` | `https://api.telegram.org` | For a Bot API server of your own. |
| `FINORA_PUSH_HOSTS` | Google, Mozilla and ntfy.sh | The push services the server may ask to wake a phone, separated by commas. The address comes from the phone, so without a list anybody could make the server call whatever they like. For a push service of your own write the whole list anew: `fcm.googleapis.com, push.example.com`. |
| `FINORA_LOG_LEVEL` | `INFO` | `DEBUG`, `INFO`, `WARNING` or `ERROR`. No level writes down what anybody sent. |

## Limits

| Setting | Default | What it is |
|---|---|---|
| `FINORA_MAX_WAITING` | `20` | People waiting for approval at once. |
| `FINORA_WAITING_DAYS` | `14` | Then somebody who wasn't approved is forgotten. |
| `FINORA_REGISTRATIONS_PER_DAY` | `10` | New people from one address. Friends at one table share the address of the Wi-Fi. |
| `FINORA_EVENT_DAYS` | `180` | How long the server keeps a shared event after the last thing that was added. Phones keep theirs. |
| `FINORA_APP_PER_MINUTE` | `120` | Requests of one phone. |
| `FINORA_AI_PER_MINUTE` | `120` | Requests with one key. A question takes 5 to 15: every conversation connects anew. |
| `FINORA_AI_SUGGESTIONS_PER_DAY` | `200` | Claude's suggestions to one person. |
