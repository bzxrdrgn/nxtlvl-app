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
   **Connect** it to this project with the connection name/prefix `NEON` (see step 3).
2. That adds `NEON_DATABASE_URL` (or `DATABASE_URL` without a prefix). The app spots it and switches to PostgreSQL by itself.

### 3. File storage for course materials

Neon also gives the project S3-compatible file storage (Neon Object Storage). Vercel reserves the plain `AWS_*`
variable names, so connect the database with the **prefix `NEON`** (Storage → the database → Projects → connect,
"Custom Prefix" / "Connection Name" = `NEON`). That gives `NEON_DATABASE_URL`, `NEON_AWS_ENDPOINT_URL_S3`,
`NEON_AWS_ACCESS_KEY_ID`, `NEON_AWS_SECRET_ACCESS_KEY` and `NEON_AWS_REGION`, which the app reads. It creates a
bucket called `nxtlvl-materials` on first start, and browsers upload and download straight from it.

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

## Online payments with Finik (QR)

Students buy access to a course at **Course catalog**, pay by scanning a Finik QR code in their banking app, and are
enrolled automatically once Finik confirms the payment. Each paid order is also recorded under CRM > Payments
(currency KGS, method "Finik QR", reference = Finik transaction id). Finik's guide: https://www.finik.kg/en/documentation/web-sdk/

1. **Make a key pair** (on your laptop, keep `finik_private.pem` secret):
   ```
   openssl genrsa -out finik_private.pem 2048
   openssl rsa -in finik_private.pem -pubout -out finik_public.pem
   ```
2. **Create the API key in Finik**: in your Finik business account go to API clients > Create
   (https://www.finik.kg/admin/api-clients/create-api-client/), client type **Web client**, upload `finik_public.pem`.
   Note the **API key** and your **account id** (the Finik account that receives the money).
3. **Get Finik's public key** from the docs, *Reference > Public keys* (use the Production one; Beta for testing).
4. **Add these in Vercel** (Project > Settings > Environment Variables), then redeploy:

   | Name | Value |
   | --- | --- |
   | `FINIK_API_KEY` | the API key from step 2 |
   | `FINIK_ACCOUNT_ID` | your Finik account id |
   | `FINIK_PRIVATE_KEY` | the whole contents of `finik_private.pem` |
   | `FINIK_PUBLIC_KEY` | Finik's public key from step 3 (whole PEM) |
   | `FINIK_ENV` | `prod` (or `beta` to test with Finik's test system) |
   | `FINIK_MERCHANT_NAME` | optional, name shown on the payment page (default NXTLVL APP) |
   | `APP_BASE_URL` | optional, e.g. `https://nxtlvl-app-ashy.vercel.app` |

5. **Put courses on sale**: Admin > Courses > course > Edit details > *Online price in som*. Courses without it are not
   sold online.

How it is kept safe: a course is unlocked only when Finik's webhook (`/finik/webhook`) arrives with a valid Finik
signature, a timestamp less than 5 minutes old and at least the course price. The page students return to after
paying never unlocks anything by itself. Until `FINIK_PUBLIC_KEY` is set, webhooks are answered with an error, so
Finik keeps retrying and no payment is lost.

## Good to know

- After about 5 minutes without visitors Vercel pauses the app; the next visit takes a few seconds while Java starts.
- `ADMIN_EMAIL` / `ADMIN_PASSWORD` only create the first admin, on an empty database. Change the password later under **Account**.
- Demo data is off in production (`SEED_DEMO=false`).
