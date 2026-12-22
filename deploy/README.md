# HTTPS deployment

1. Copy .env.example to .env.
2. Set JWT_SECRET to a unique random value. Use: openssl rand -hex 32
3. Set API_DOMAIN to a domain whose DNS A/AAAA records point to this server.
4. Open TCP ports 80 and 443 on the host firewall.
5. Install Docker Engine with the NVIDIA Container Toolkit.
6. Run: docker compose -f backend/docker-compose.yml --env-file .env up --build -d

Caddy obtains and renews the TLS certificate. The reconstruction API is not published directly to the host; Caddy is the public entry point. The COLMAP container requires a compatible NVIDIA driver and GPU. Persistent job data and generated models are stored in backend/data.

Do not commit .env or production database files. Back up backend/data. Change the API domain in the Android app to https://<your-domain>.
