# Deploying NXTLVL APP on Vercel

Every push to the `main` branch on GitHub is built and published on Vercel automatically.
Pushes to any other branch get their own preview link, so you can check a change before it goes live.

Vercel builds the `Dockerfile` in this folder and runs it on its Container runtime (beta).
Because Vercel's disk is wiped whenever the app restarts, production keeps:

- **data** in PostgreSQL (Neon, added from the Vercel dashboard),
- **uploaded materials** in S3-compatible storage (Cloudflare R2 recommended), uploaded straight from the browser,
- **sign-ins** in the database, so nobody is logged out when Vercel restarts the app.

On your laptop nothing changes: `./mvnw spring-boot:run` still uses the local H2 database and `data/uploads`.

---

## One-time setup

### 1. Import the GitHub repo into Vercel

1. Sign in at <https://vercel.com> with your GitHub account.
2. **Add New… → Project**, pick the `nxtlvl-app` repository, click **Import**.
3. Framework Preset shows **Container** (set by `vercel.json`). Leave the build settings empty.
4. Under **Environment Variables** add:

   | Name | Value |
   |---|---|
   | `ADMIN_EMAIL` | the email you will sign in with |
   | `ADMIN_PASSWORD` | a strong password |

5. Click **Deploy**. This first build fails at startup because there is no database yet. That's expected.

### 2. Add the database

1. In the project, open **Storage → Create Database → Neon (Serverless Postgres)**, accept the free plan, and
   **Connect** it to this project for all environments.
2. That adds `DATABASE_URL`. The app spots it and switches to PostgreSQL by itself.

### 3. Add file storage for course materials (Cloudflare R2)

1. In the Cloudflare dashboard open **R2 Object Storage**, create a bucket (e.g. `nxtlvl-materials`).
2. Bucket **Settings → CORS policy → Edit**, paste this, replacing the domain with your Vercel domain:

   ```json
   [
     {
       "AllowedOrigins": ["https://YOUR-PROJECT.vercel.app"],
       "AllowedMethods": ["PUT", "GET"],
       "AllowedHeaders": ["Content-Type"],
       "MaxAgeSeconds": 3600
     }
   ]
   ```

3. **R2 → Manage API tokens → Create API token**, permission **Object Read & Write**, limited to that bucket.
   Copy the Access Key ID, the Secret Access Key, and the S3 endpoint (`https://<account-id>.r2.cloudflarestorage.com`).
4. In Vercel: **Settings → Environment Variables**, add:

   | Name | Value |
   |---|---|
   | `S3_BUCKET` | `nxtlvl-materials` |
   | `S3_ENDPOINT` | `https://<account-id>.r2.cloudflarestorage.com` |
   | `S3_ACCESS_KEY_ID` | from step 3 |
   | `S3_SECRET_ACCESS_KEY` | from step 3 |

   (AWS S3 works too: set `S3_REGION`, e.g. `eu-west-1`, and leave `S3_ENDPOINT` empty.)

### 4. Redeploy

**Deployments → ⋯ on the latest → Redeploy.** Open the URL and sign in with `ADMIN_EMAIL` / `ADMIN_PASSWORD`.

Without the S3 variables the app still runs, but uploaded files are lost whenever Vercel restarts it.

---

## Everyday workflow on your laptop

One time:

```bash
git clone https://github.com/<your-user>/nxtlvl-app.git
cd nxtlvl-app
```

Each change:

```bash
./mvnw spring-boot:run          # try it at http://localhost:8080 (Windows: mvnw.cmd spring-boot:run)
./mvnw test                     # optional: run the tests

git add .
git commit -m "Describe your change"
git push                        # Vercel builds and publishes it in a few minutes
```

Watch the build under **Deployments** in Vercel (or the check mark next to the commit on GitHub).
If a build fails, the live site keeps running the previous version.

To try something without touching the live site:

```bash
git switch -c my-idea
# edit, commit
git push -u origin my-idea      # Vercel posts a preview link; merge into main when happy
```

## Good to know

- After about 5 minutes without visitors Vercel pauses the app; the next visit takes a few seconds while Java starts.
- `ADMIN_EMAIL` / `ADMIN_PASSWORD` only create the first admin, on an empty database. Change the password later under **Account**.
- Demo data is off in production (`SEED_DEMO=false`).
