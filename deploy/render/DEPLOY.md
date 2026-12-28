# Deploy FinPilot AI on Render (100% Free, No Payment Card)

This deploys **both the React frontend and Spring Boot API inside one Render Free Docker service** using [Dockerfile.render](../../Dockerfile.render) and [render.yaml](../../render.yaml), connected to your existing **Neon PostgreSQL** database.

**Why a single service on Render?**
- **No credit/debit card required** on Render Free or Neon Free.
- **Same-origin URL** (`https://<your-app>.onrender.com/` serves the UI and `/api/v1/*` serves the API), so **`HttpOnly; Secure; SameSite=Lax` login cookies work in every browser** without buying a custom domain or configuring a separate proxy.
- Uses **only 1 free service** from your 750 monthly free instance hours.
- **Note:** Render's free Postgres expires after 30 days, so keep using **Neon PostgreSQL**.

---

## Step 1 — Gather Your Credentials (Never Commit These to GitHub)

You need **6 private values** to paste into Render:

| Env Var Name | Where to Get It / Exact Format |
| :--- | :--- |
| `DB_URL` | From your **Neon Console → Connection Details** (or your local `.env` `DB_URL`). **Must be JDBC format** (not `postgresql://`):<br>`jdbc:postgresql://<your-neon-host>:5432/neondb?sslmode=require`<br>*(Tip: use Neon's **unpooled / direct** host — without `-pooler` — so Flyway migrations run cleanly.)* |
| `DB_USERNAME` | Your Neon DB username (same as `DB_USERNAME` in your local `.env`, e.g. `neondb_owner`). |
| `DB_PASSWORD` | Your Neon DB password (same as `DB_PASSWORD` in your local `.env`). |
| `JWT_SECRET` | A fresh **Base64-encoded 32-byte secret** (do **not** use plain text). Generate one on your PC using PowerShell or bash (commands below). |
| `WEB_ORIGIN` | Your exact Render HTTPS URL **with no trailing slash**, e.g.:<br>`https://finpilot-ai.onrender.com`<br>*(If Render assigns a random suffix like `finpilot-ai-xxxx.onrender.com`, update this right after the service URL appears.)* |
| `GEMINI_API_KEY` | Your Google AI Studio API key from [aistudio.google.com/apikey](https://aistudio.google.com/apikey) (same key as `GEMINI_API_KEY` in your local `.env`).<br>*(If you want to launch with AI turned off first, set `ASSISTANT_ENABLED=false` and `GEMINI_API_KEY=disabled`.)* |

### Generate a fresh `JWT_SECRET`
**Windows PowerShell:**
```powershell
[Convert]::ToBase64String((1..32 | ForEach-Object { Get-Random -Maximum 256 }))
```
*(Or cryptographically stronger via .NET:)*
```powershell
$b = New-Object byte[] 32; [System.Security.Cryptography.RandomNumberGenerator]::Fill($b); [Convert]::ToBase64String($b)
```
**Git Bash / macOS / Linux:**
```bash
openssl rand -base64 32
```

### Optional values (already pre-filled in `render.yaml`)
| Env Var Name | Default in `render.yaml` | Meaning |
| :--- | :--- | :--- |
| `ASSISTANT_ENABLED` | `true` | Set `false` to disable Assistant & Finn |
| `GEMINI_MODEL` | `gemini-3.1-flash-lite` | Change only if you switch Gemini models |
| `COOKIE_SECURE` | `true` | Required over HTTPS |
| `SERVER_FORWARD_HEADERS_STRATEGY` | `framework` | Honors Render's HTTPS proxy headers |
| `SERVER_TOMCAT_THREADS_MAX` | `20` | Reduces RAM usage on 512 MB container |
| `RATE_LIMIT_ENABLED` | `true` | Enables auth/assistant rate limits |
| `RATE_LIMIT_AUTH_PER_MIN` | `20` | Max login/register attempts per IP/min |
| `RATE_LIMIT_ASSISTANT_PER_MIN` | `12` | Max Assistant calls per user/min |
| `RATE_LIMIT_COPILOT_PER_MIN` | `20` | Max Finn calls per user/min |
| `RATE_LIMIT_TRUST_PROXY` | `true` | Uses real visitor IP behind Render proxy |
| `ASSISTANT_STORE` | `jdbc` | Stores short-lived chat context in Neon (`expires_at` 30 min) so sessions survive restarts |
| `RESEARCH_CACHE_STORE` | `jdbc` | Shares 15-min mutual-fund cache in Neon across restarts |
| `JAVA_TOOL_OPTIONS` | `-Xms128m -Xmx256m -XX:MaxMetaspaceSize=128m -XX:ReservedCodeCacheSize=48m -XX:+UseSerialGC` | Fits Spring Boot inside Render's 512 MB free RAM limit |

---

## Step 2 — Deploy Using Render Blueprint (Fastest)

1. Go to [dashboard.render.com](https://dashboard.render.com/) and sign in with **GitHub**.
2. Click **New → Blueprint**.
3. Select your repository: **`jatin7676/FinPilot_AI`** (branch **`main`**).
4. Render automatically detects **`render.yaml`**, showing one free Docker web service named **`finpilot-ai`** in **Singapore**.
5. Fill in the 6 prompted environment variables:
   - `DB_URL`
   - `DB_USERNAME`
   - `DB_PASSWORD`
   - `JWT_SECRET`
   - `WEB_ORIGIN` *(put `https://finpilot-ai.onrender.com` for now — verify exact URL after creation!)*
   - `GEMINI_API_KEY`
6. Click **Apply** to start the first Docker build (takes ~3–6 minutes the first time).

*(Alternative manual option: **New → Web Service → Build and deploy from a Git repo → Docker**, Dockerfile path `./Dockerfile.render`, Docker context `.`, Instance Type **Free**, Region **Singapore**, Health Check Path `/api/v1/health`, then add all env vars from the tables above.)*

---

## Step 3 — Confirm `WEB_ORIGIN` Matches Your Assigned URL

1. Once created, copy the exact `https://....onrender.com` URL shown at the top of your Render service page (no trailing `/`).
2. Go to **Environment → `WEB_ORIGIN`**.
3. If it doesn't match the assigned URL **character-for-character**, update it and click **Save, rebuild, and deploy** (or redeploy).
   *(Why this matters: our CSRF guard rejects state-changing cookie requests like `POST /api/v1/goals` if the browser `Origin` doesn't match `WEB_ORIGIN`.)*

---

## Step 4 — Verify Live Deployment

1. Open `https://<your-app>.onrender.com/api/v1/health` — should return:
   ```json
   {"status":"UP","database":"UP"}
   ```
2. Open `https://<your-app>.onrender.com/` — FinPilot AI login screen should load.
3. Create an account, save a profile/goal (confirms `HttpOnly` cookie + CSRF `WEB_ORIGIN` + Neon write all work), test **FD/SIP/Goal calculators**, **Product research**, **Assistant**, and **Finn**.

---

## Free-Tier Limitations & Troubleshooting

- **Sleep / cold start:** Free Render services sleep after **15 minutes with zero traffic**. The first request after sleep takes **~45–90 seconds** while Spring Boot wakes up.
- **If you hit `Out of memory` (512 MB limit):** Open **Environment → `JAVA_TOOL_OPTIONS`**, lower `-Xmx256m` to `-Xmx224m` and add `-Xss256k`, then redeploy.
- **If login works but saving a goal returns `403 Forbidden`:** Your `WEB_ORIGIN` env var doesn't match the exact browser URL (check `https://`, no trailing `/`, exact subdomain).
- **If Flyway migration fails on startup:** Verify `DB_URL` starts with `jdbc:postgresql://`, ends with `?sslmode=require`, and uses Neon's **unpooled** host (no `-pooler`).
- **If Assistant/Finn returns `503`:** Confirm `ASSISTANT_ENABLED=true` and `GEMINI_API_KEY` is valid (no quotes or extra spaces).
- **Automatic updates:** `autoDeploy: true` is enabled — every future `git push origin main` automatically rebuilds and redeploys your live site.
- **Keep Neon clean:** Delete any temporary test accounts you create after verifying.
