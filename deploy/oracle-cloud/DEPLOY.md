# Deploy FinPilot AI on Oracle Cloud Always Free (Ampere A1)

This setup runs the full stack on a single **Always Free ARM64 VM** (`VM.Standard.A1.Flex`, 2 OCPUs, 12 GB RAM) with:
- **Caddy** (`:80` / `:443`) for automatic Let's Encrypt HTTPS and same-origin routing (`/api/*` -> `api:8080`, everything else -> `web:80`)
- **Spring Boot API** (`api:8080`, private Docker network only; `/actuator/*` never exposed publicly)
- **React/Vite Web SPA** (`web:80`, private Docker network only, built with `VITE_API_BASE_URL=""` so `HttpOnly; Secure; SameSite=Lax` cookies work natively)
- **Neon PostgreSQL** (your existing cloud DB — no 30-day expiry)

---

## 1. Create the Oracle Cloud Always Free VM
1. Sign up for [Oracle Cloud Free Tier](https://www.oracle.com/cloud/free/) (requires a card for identity verification; Always Free stays free).
2. Choose a home region near your users (for India: **Mumbai `ap-mumbai-1`** or **Hyderabad `ap-hyderabad-1`**).
3. Go to **Compute → Instances → Create instance**:
   - **Image:** Ubuntu 24.04 (or 22.04) **Minimal aarch64**
   - **Shape:** `VM.Standard.A1.Flex` — **2 OCPUs, 12 GB RAM** (Always Free max)
   - **SSH Keys:** Download the private key (`ssh-key.key`)
4. Copy the VM's **Public IPv4 address**.

> Tip: If Oracle shows "Out of host capacity", retry later or try another Availability Domain in your home region.

---

## 2. Open Ports 80 and 443 in Oracle VCN
1. In the Instance details page, click your **Subnet** → click the **Default Security List**.
2. Under **Ingress Rules → Add Ingress Rules**, add:
   - Source CIDR: `0.0.0.0/0`, IP Protocol: `TCP`, Destination Port Range: `80`
   - Source CIDR: `0.0.0.0/0`, IP Protocol: `TCP`, Destination Port Range: `443`
   - Source CIDR: `0.0.0.0/0`, IP Protocol: `UDP`, Destination Port Range: `443`

---

## 3. Point a Domain (or Free Subdomain) to the VM
Caddy needs a hostname pointing to your VM's IP to issue a free HTTPS certificate:
- Free option: create a subdomain on [DuckDNS](https://www.duckdns.org/) (e.g. `finpilot-yourname.duckdns.org`) and point it to your VM's Public IPv4 address.
- Custom domain option: add an `A` record pointing to your VM's Public IPv4 address.

---

## 4. Deploy on the VM
SSH into the VM:
```bash
ssh -i /path/to/ssh-key.key ubuntu@<VM_PUBLIC_IP>
```

Clone this repository and configure `.env.prod`:
```bash
git clone https://github.com/jatin7676/FinPilot_AI.git
cd FinPilot_AI
cp .env.prod.example .env.prod
nano .env.prod
```
Generate a fresh production `JWT_SECRET` inside the VM:
```bash
openssl rand -base64 32
```
Fill in `DOMAIN`, `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET`, and `GEMINI_API_KEY`, save `.env.prod`, then run:
```bash
chmod +x deploy/oracle-cloud/setup-vm.sh
bash deploy/oracle-cloud/setup-vm.sh
```

---

## 5. Verify & Update Later
- Health check: `https://<YOUR_DOMAIN>/api/v1/health` -> `{"status":"UP","database":"UP"}`
- Web app: `https://<YOUR_DOMAIN>/`
- Container logs: `sudo docker compose --env-file .env.prod -f compose.prod.yaml logs -f api caddy`

To deploy future commits from `main`:
```bash
cd ~/FinPilot_AI
git pull
sudo docker compose --env-file .env.prod -f compose.prod.yaml up -d --build
```

> **Note:** Oracle may reclaim Always Free instances that stay completely idle for extended periods. Using your app regularly (or setting up a gentle external health check to `/api/v1/health` every 10–15 minutes) keeps it active.
