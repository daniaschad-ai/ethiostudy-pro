# EthioStudy Pro — Complete Architecture & Specification

This single file consolidates the **EthioStudy Pro** specification: Crayon Sketchbook visual tokens, role-based UI labels (zero model or vendor names), ChatGPT-style client screens, word-by-word streaming with rethink passes (500+ word floor), local Room/FTS5 storage, 95 ETB Pro unlock + 20 ETB referral backend, `AGENTS.md` rules for Antigravity, and GitHub Actions APK builds.

---

## 1. Repository Layout (Antigravity + GitHub)

```text
ethiostudy-pro/
├── AGENTS.md                        # Hard rules for Antigravity agents
├── .github/
│   └── workflows/
│       └── build-apk.yml              # Cloud APK compiler (no local SDK bloat)
├── android/                         # Kotlin + Jetpack Compose client
│   ├── app/src/main/
│   │   ├── java/com/ethiostudy/
│   │   │   ├── ui/theme/            # Crayon Sketchbook tokens
│   │   │   ├── ui/screens/          # Chat, Drawer, Settings, Scanner
│   │   │   ├── engine/              # Runtime wrapper + rethink orchestrator
│   │   │   ├── data/                # Room DB, FTS5 chunks, DataStore
│   │   │   └── unlock/              # Deep link + signed receipt verifier
│   │   └── res/values/strings.xml   # Role-only labels (zero model names)
│   └── build.gradle.kts
├── backend/                         # FastAPI + Postgres/Supabase service
│   ├── app/
│   │   ├── main.py                  # Checkout, webhook, verify, referrals
│   │   ├── crypto_license.py        # Ed25519 unlock token signer
│   │   └── schemas.py
│   └── migrations/001_init.sql
├── bot/                             # Optional Telegram receipt fallback
│   └── receipt_bot.py
└── web/                             # 95 ETB checkout + referral landing page
    └── index.html
```

---

## 2. Visual System (Crayon Sketchbook)

| Token | Value | Role |
| :--- | :--- | :--- |
| `--bg` | `#f7f0df` | Warm cream sketchbook canvas |
| `--panel` / `--card-bg` | `#fffdf7` | Elevated cards and sheets |
| `--surface` | `#f2e8cf` | Recessed headers and pills |
| `--ink` / `--border` | `#1e1c1a` | Crisp ink outlines (`2px` border) |
| `--shadow` | `3px 3px 0 #1e1c1a` | Hard offset card shadow |
| `--accent` | `#2563eb` | Primary action / links |
| `--accent2` | `#1f9d55` | Ready / verified / free-tier accent |
| `--accent3` | `#e89b12` | Study highlights / warnings |
| Top stripe | `#1f9d55` / `#e89b12` / `#d94136` | `4px` regional accent bar |

**Copy rules (enforced in `AGENTS.md`):** Never render vendor, lab, or checkpoint names in UI strings, comments, or docs. Use `Local Study Engine`, `Amharic Bridge`, `Fast (500+ words)`, `Balanced · Rethink 1x (500+ words)`, and `Thinking · Rethink 2x (500+ words)`.

---

## 3. Client Screens & User Flow

1. **Front Chat (ChatGPT Structure):** Centered message stream, top status pill (`Offline Ready` + remaining free chats), bottom pill composer (`+`, input, `Send`).
2. **`+` Composer Menu:** Opens **Thinking Level** (`Fast`, `Balanced`, `Thinking`), **Scan Book Page**, **Attach PDF/Notes**, and **Translator**.
3. **Left Navigation Drawer:** Recent chats, `New Chat`, `Engine Status`, and `Settings`.
4. **Settings Screen:**
   * **Add Memory:** User-editable study preferences stored locally.
   * **Sources:** Local PDF/text import chunked into SQLite FTS5 for offline retrieval.
   * **Upgrade to PRO (95 ETB):** Opens `https://pay.ethiostudy.example/checkout?device_id=<hash>&ref=<code>` in Custom Tabs / browser.
5. **Return & Unlock:** Deep link `ethiostudy://unlock?token=<ed25519_token>` returns to the app, verifies the signature, and flips `is_pro = true`.

---

## 4. Streaming & Rethink State Machine

* **Word-by-word output:** Stream tokens via `Flow<String>` (never buffer the full reply and pop it in at once); animate a blinking cursor until `DONE`.
* **Length floor:** Instruct the runtime to target **500+ words** with structured headings and examples.
* **Rethink passes (hidden from final prose, surfaced as a 1-line status pill):**
  * `FAST`: 1 generation pass -> stream answer.
  * `BALANCED`: Draft -> 1 self-critique/rethink pass -> stream revised answer.
  * `THINKING`: Draft -> 2 critique/refine passes -> stream final answer.
* **Device guardrails:** Lazy-load/unload heavy components on `<= 4 GB` RAM devices; cap context window and chunk PDFs to top-K passages so low-end Android phones do not OOM.

---

## 5. Local Storage Schema (Android Room / SQLite)

```sql
CREATE TABLE chats (
  id TEXT PRIMARY KEY,
  title TEXT NOT NULL,
  updated_at INTEGER NOT NULL
);

CREATE TABLE messages (
  id TEXT PRIMARY KEY,
  chat_id TEXT NOT NULL,
  role TEXT NOT NULL,              -- 'user' | 'assistant'
  thinking_mode TEXT NOT NULL,     -- 'fast' | 'balanced' | 'thinking'
  content TEXT NOT NULL,
  created_at INTEGER NOT NULL
);

CREATE TABLE memories (
  id TEXT PRIMARY KEY,
  fact TEXT NOT NULL,
  enabled INTEGER NOT NULL DEFAULT 1
);

CREATE VIRTUAL TABLE source_chunks USING fts5(
  doc_name, page_num, chunk_text
);

CREATE TABLE entitlement (
  id INTEGER PRIMARY KEY CHECK (id = 1),
  is_pro INTEGER NOT NULL DEFAULT 0,
  free_chats_used INTEGER NOT NULL DEFAULT 0,
  free_chat_date TEXT NOT NULL,
  license_token TEXT,
  verified_at INTEGER
);
```

---

## 6. Backend, Payments & 20 ETB Referral Engine

Because minors cannot independently complete merchant KYC in Ethiopia, onboard the gateway and payout wallet under a parent/guardian's approved business entity, and keep all secret keys server-side.

### Database Tables (Postgres / Supabase)

* `affiliates`: `code` (PK), `payout_phone`, `balance_etb` (default `0`), `total_sales` (default `0`).
* `orders`: `tx_ref` (PK), `device_hash`, `referral_code`, `amount_etb` (`95`), `status` (`pending` | `paid` | `failed`), `provider_ref`, `created_at`.
* `licenses`: `device_hash` (PK), `tx_ref` (UNIQUE), `token` (Ed25519-signed), `issued_at`.

### API Endpoints & Security Rules

* `POST /api/checkout/init`: Creates a `pending` order with a unique `tx_ref`, attaches `referral_code`, initializes payment via your merchant gateway, and returns `checkout_url`.
* `POST /api/webhooks/payment`: Verifies the webhook HMAC-SHA256 signature and **always re-queries** the gateway's verify endpoint before marking `paid`.
* **Idempotency & Referrals:** Inside one DB transaction keyed on `tx_ref`, only transition `pending -> paid` once; issue the signed `license_token` and credit `affiliates.balance_etb += 20` (with a 3–7 day hold before Telebirr payout to block fraud).
* `GET /api/license/poll?tx_ref=...`: Lets the return web page poll until `paid`, then redirect to `ethiostudy://unlock?token=...`.
* **Fallback bot (`bot/receipt_bot.py`):** For manual/pilot sales before API approval, require `tx_ref` + `device_hash`, verify against your merchant statement (never trust screenshots alone), and run the same signed-token issuer.

---

## 7. Antigravity `AGENTS.md` (Drop in Repo Root)

```markdown
# EthioStudy Pro Agent Rules
- Visuals: Keep Crayon Sketchbook tokens (#f7f0df, #fffdf7, #1e1c1a, 3px 3px 0 offset shadow, 4px top stripe).
- Naming: Never write model names, lab names, or checkpoints in UI text, comments, or docs.
- Streaming: Always stream assistant output token-by-token; enforce 500+ word target length.
- Offline-first: Keep Room + FTS5 + WorkManager sync working with zero network.
- Payments: Never trust return_url or screenshots; verify server-side and enforce idempotency by tx_ref.
- Referrals: Credit 20 ETB only after verified paid transition.
```

---

## 8. GitHub Actions APK Workflow (`.github/workflows/build-apk.yml`)

```yaml
name: Build Android APK
on:
  push:
    branches: [ main ]
  workflow_dispatch:
jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: '17'
      - uses: android-actions/setup-android@v3
      - name: Assemble Release APK
        working-directory: android
        run: ./gradlew assembleRelease --stacktrace
      - uses: actions/upload-artifact@v4
        with:
          name: EthioStudy-Pro-APK
          path: android/app/build/outputs/apk/release/*.apk
```