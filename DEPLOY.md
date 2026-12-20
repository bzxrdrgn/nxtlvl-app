# Deploying NXTLVL APP on Vercel

Every push to the `main` branch on GitHub is built and published on Vercel automatically.
Pushes to any other branch get their own preview link, so you can check a change before it goes live.

Vercel builds the `Dockerfile` in this folder and runs it on its Container runtime (beta).
Because Vercel's disk is wiped whenever the app restarts, production keeps:

- **data** in PostgreSQL (Neon, added from the Vercel dashboard),
- **uploaded materials** in S3-compatible storage (Neon Object Storage, which comes with the database), uploaded straight from the browser,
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

### 3. File storage for course materials

Nothing to do: the Neon integration also adds `AWS_ENDPOINT_URL_S3`, `AWS_ACCESS_KEY_ID`, `AWS_SECRET_ACCESS_KEY` and
`AWS_REGION` (Neon Object Storage). The app picks them up, creates a bucket called `nxtlvl-materials` on first start,
and browsers upload and download straight from it.

To use another S3-compatible service instead (Cloudflare R2, AWS S3...), set `S3_BUCKET`, `S3_ENDPOINT`,
`S3_ACCESS_KEY_ID`, `S3_SECRET_ACCESS_KEY` (and `S3_REGION` for AWS). Those win over the Neon values.
The bucket needs a CORS rule allowing `PUT` and `GET` from your site.

### 4. Redeploy

**Deployments → ⋯ on the latest → Redeploy.** Open the URL and sign in with `ADMIN_EMAIL` / `ADMIN_PASSWORD`.

Without any storage variables the app still runs, but uploaded files are lost whenever Vercel restarts it.

---

## Everyday workflow on your laptop

One time:

```bash
git clone https://github.com/bzxrdrgn/nxtlvl-app.git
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
