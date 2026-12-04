# Production deployment

The single VPS runs the production Angular frontend, API gateway, application
services, MySQL, Kafka, MinIO, and Caddy. Each application and infrastructure
component runs as its own container; only Caddy publishes ports 80 and 443.
UAT remains local and must use its own local environment file and sandbox credentials.
The hostnames `DOMAIN` and `storage.DOMAIN` must both resolve to the VPS.

## Requirements

- A Linux VPS with Docker Engine and the Docker Compose plugin installed.
- A domain with DNS A/AAAA records for the root hostname and `storage` subdomain.
- Firewall rules allowing inbound TCP 80/443 (and UDP 443 for HTTP/3).
- Production credentials for Google OAuth and VNPay. Gemini and LiveKit are optional.

## Configure

On the VPS, create the production env file from the root template:

```sh
cp .env.example .env
```

Set `DOMAIN` to the production hostname. Change the DNS A/AAAA records for `DOMAIN`
and `storage.DOMAIN` to the VPS public IP; no IP address is hard-coded in the compose
file. Replace every example secret with a unique random value. Do not commit the
resulting env file. For example, generate secrets with `openssl rand -hex 32`.

Set the Google OAuth authorized redirect URI to
`https://YOUR_DOMAIN/login/oauth2/code/google`. Configure the VNPay return URL as
`https://YOUR_DOMAIN/api/v1/payments/vnpay/return` and use live merchant credentials.

## Start production

```sh
docker compose --env-file .env -f compose.prod.yaml up -d --build
```

Check startup and service logs:

```sh
docker compose --env-file .env -f compose.prod.yaml ps
docker compose --env-file .env -f compose.prod.yaml logs -f
```

Caddy automatically obtains and renews HTTPS certificates for both hostnames.
The frontend uses same-origin API requests, so it does not need a separate API URL.
Uploaded object URLs use `https://storage.YOUR_DOMAIN`.

## Local development

UAT/local configuration stays separate in `backend/.env` (create it from
`backend/.env.example`). It uses localhost URLs and VNPay sandbox settings; do not
copy production credentials into it. Start local infrastructure with:

```sh
docker compose --env-file backend/.env -f backend/docker-compose.yml up -d
```

## Updating and backups

Pull the desired application revision, then rebuild and recreate production:

```sh
docker compose --env-file .env -f compose.prod.yaml up -d --build
```

Back up the MySQL and MinIO data volumes regularly and store copies off the VPS.
Do not use `docker compose down -v` on production; it removes persistent data.
The initial MySQL database/user setup only runs when the MySQL data directory is empty.

The included Kafka deployment is a single broker for a single VPS; it is not highly
available. For a production rollout, use a domain you control, verify backups and
restore procedures, and monitor disk usage for MySQL, Kafka, and uploaded media.
