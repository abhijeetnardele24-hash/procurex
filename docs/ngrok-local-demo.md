# ProcureX – ngrok Local Demo Guide

> **Scope**: Expose a locally-running ProcureX instance through a single ngrok HTTPS
> tunnel for a temporary live demonstration.  
> The frontend, backend and database all continue running on **your machine**.
> The machine must stay powered on and connected to the internet throughout the demo.

---

## Architecture

```
Internet
  → HTTPS  https://<your-domain>.ngrok-free.app
  → ngrok agent (local)
  → Vite preview server  localhost:5173
  → Vite proxy  /api/**  →  localhost:8080  (Spring Boot)
  → Vite proxy  /actuator/**  →  localhost:8080
  → PostgreSQL  localhost:5432  (never exposed)
```

**Single-origin design** — the browser always talks to one origin
(`https://<your-domain>.ngrok-free.app`).  
Vite proxies every `/api` and `/actuator` request to Spring Boot on the same machine,
so session cookies, CSRF tokens and tenant headers all travel on the same origin
with no cross-origin issues.

> [!IMPORTANT]
> PostgreSQL port 5432 is **never** tunnelled through ngrok.
> Never run a second ngrok tunnel pointing at port 5432.

---

## Prerequisites

| Tool | Minimum version | Install |
|------|----------------|---------|
| Node.js | 22.12.0 | https://nodejs.org |
| Java | 21 | https://adoptium.net |
| PostgreSQL | 14+ | local service |
| ngrok | latest | https://ngrok.com/download |
| ngrok account | Free plan | https://dashboard.ngrok.com |

---

## One-time Setup

### 1 — Authenticate ngrok

```bash
ngrok config add-authtoken YOUR_NGROK_AUTHTOKEN
```

> [!CAUTION]
> Never commit your authtoken. The command writes it to `~/.config/ngrok/ngrok.yml`
> which is outside the repository.

### 2 — Note your assigned ngrok domain

Free plan provides one permanent domain. Find it at:  
<https://dashboard.ngrok.com/cloud-edge/domains>

It looks like: `example-domain-name.ngrok-free.app`

### 3 — Prepare backend environment file

```bash
cp .env.ngrok.example .env.ngrok
```

Edit `.env.ngrok` and replace every placeholder:

| Placeholder | What to put |
|-------------|-------------|
| `your-assigned-domain.ngrok-free.app` | Your actual ngrok free domain |
| `your_local_postgres_password_here` | Your local PostgreSQL password |
| `your_32_byte_base64_key_here` | Output of `openssl rand -base64 32` |

### 4 — Prepare frontend environment file

```bash
cp apps/web/.env.ngrok.example apps/web/.env.ngrok
```

The frontend file sets `VITE_ENABLE_DEMO_LOGIN=false` — this hides the
one-click Administrator credential buttons on the login page.  
**Do not set it to `true` for a public demo.**

---

## Launch Sequence

Open **five separate terminals** and run one command per terminal in order.

---

### Terminal 1 — Verify PostgreSQL is running

**macOS:**
```bash
brew services list | grep postgresql
# Expected: postgresql@XX  started
```

**Linux:**
```bash
systemctl status postgresql
```

If it is not running:
```bash
# macOS
brew services start postgresql@16

# Linux
sudo systemctl start postgresql
```

---

### Terminal 2 — Start Spring Boot API

```bash
cd /Users/manas/Downloads/procurex-main

# Load the ngrok backend environment
set -a
source .env.ngrok
set +a

# Start the API
cd apps/api
./mvnw spring-boot:run
```

**Wait for:** `Started ProcureXApplication in X.XXX seconds`

Health check (from another terminal):
```bash
curl http://localhost:8080/actuator/health
# {"status":"UP"}
```

---

### Terminal 3 — Build and start Vite preview server

```bash
cd /Users/manas/Downloads/procurex-main/apps/web

# Install dependencies (first time only)
npm install

# Copy the ngrok env for Vite (if not already done)
cp .env.ngrok.example .env.ngrok

# Build the production bundle
npm run build

# Start the preview server with the ngrok hostname allowed
NGROK_HOST=your-assigned-domain.ngrok-free.app npm run preview
```

Replace `your-assigned-domain.ngrok-free.app` with your actual domain.

**Wait for:**
```
  ➜  Local:   http://localhost:5173/
  ➜  Network: use --host to expose
```

Verify locally:
```bash
curl http://localhost:5173/
# Should return the HTML index page
```

---

### Terminal 4 — Start ngrok tunnel

```bash
ngrok http --domain=your-assigned-domain.ngrok-free.app 5173
```

Replace `your-assigned-domain.ngrok-free.app` with your actual domain.

**Wait for:**
```
Forwarding  https://your-assigned-domain.ngrok-free.app -> http://localhost:5173
```

> [!NOTE]
> The ngrok free plan shows a browser interstitial page the first time a visitor
> opens the URL in a new session. Visitors click "Visit Site" once to proceed.
> This is a free-plan limitation and cannot be removed without upgrading.

---

### Terminal 5 — Smoke test the public URL

```bash
# Frontend loads
curl -s -o /dev/null -w "%{http_code}" https://your-assigned-domain.ngrok-free.app/
# Expected: 200

# API health via Vite proxy
curl -s https://your-assigned-domain.ngrok-free.app/actuator/health
# Expected: {"status":"UP"}
```

---

## Sharing the Demo URL

Give attendees:

```
https://your-assigned-domain.ngrok-free.app
```

> [!WARNING]
> Anyone with the URL can reach the application.  
> Do not share pre-filled credentials. Attendees should use accounts you have
> provisioned for them in advance.

---

## Stopping the Demo

Stop in reverse order:

1. **Terminal 4** — `Ctrl+C` in the ngrok terminal (tunnel closes immediately)
2. **Terminal 3** — `Ctrl+C` in the Vite preview terminal
3. **Terminal 2** — `Ctrl+C` in the Spring Boot terminal
4. PostgreSQL can stay running

After stopping ngrok, the public URL becomes unreachable instantly.

---

## Troubleshooting

### "Invalid host" / 403 from Vite

You forgot to pass `NGROK_HOST` when starting the preview server.  
Stop it and restart with:
```bash
NGROK_HOST=your-assigned-domain.ngrok-free.app npm run preview
```

### CSRF errors / 403 on mutations

Confirm `SESSION_COOKIE_SECURE=true` is set in `.env.ngrok` and that the backend
was started with the env file sourced.  
The XSRF-TOKEN cookie must be set with `Secure` over HTTPS.

### Session cookie not sent

Ensure the frontend calls go through the Vite proxy (`/api/v1/...` relative paths),
not to `http://localhost:8080` directly. Check `VITE_API_BASE_URL=/api/v1` in the
frontend env.

### ngrok "tunnel not found"

You may be using a domain assigned to a different account or a paid-plan domain.
Check your domain at <https://dashboard.ngrok.com/cloud-edge/domains>.

### PostgreSQL connection refused

```bash
# Check port is listening
lsof -i :5432
# Start if needed
brew services start postgresql@16
```

### Free-plan limits

| Resource | Limit |
|----------|-------|
| Online endpoints | 3 |
| HTTP requests / month | 20,000 |
| Outgoing transfer / month | 1 GB |

Monitor usage at <https://dashboard.ngrok.com/usage>.

---

## Security Notes

- `VITE_ENABLE_DEMO_LOGIN=false` — demo credential auto-fill is hidden
- `SESSION_COOKIE_SECURE=true` — cookies only travel over HTTPS
- PostgreSQL is **not** tunnelled; port 5432 is local only
- Authtoken, database password and encryption key are in `.env.ngrok` which is
  gitignored and must never be committed
- Stop ngrok when the demo ends — the tunnel closes and the URL stops working

---

## Files Changed for ngrok Support

| File | Change |
|------|--------|
| `apps/web/vite.config.ts` | Added `NGROK_HOST`-driven `allowedHosts` to `server` and `preview` |
| `apps/web/.env.ngrok.example` | Safe frontend env template (no secrets) |
| `.env.ngrok.example` | Backend env template (placeholders only, never committed with real values) |
| `.gitignore` | Whitelisted both `*.example` files; all real `.env.ngrok` files remain ignored |
| `docs/ngrok-local-demo.md` | This guide |

