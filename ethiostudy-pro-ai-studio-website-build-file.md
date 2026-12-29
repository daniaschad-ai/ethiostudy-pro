# Google AI Studio Build File — EthioStudy Pro Website

Copy the **Prompt for AI Studio** section below into Google AI Studio (Build / App mode). It matches your `ethiostudy_pro_spec.md` rules: Crayon Sketchbook styling, zero model/vendor names, 95 ETB Pro unlock flow, optional 20 ETB affiliate code, payment polling, and `ethiostudy://unlock` return handoff.

---

## Prompt for AI Studio (Copy & Paste)

Build a responsive, single-page web application for **EthioStudy Pro** in Ethiopia using the **Crayon Sketchbook** visual theme. Do NOT mention any AI model names, labs, or checkpoints anywhere in the UI, copy, or code comments.

git status
git add ethiostudy_pro_spec.md ethiostudy_ai_studio_website.md
git commit -m "chore: add EthioStudy Pro spec and website contract"
git push -u origin main
### Visual & Layout Requirements

* Background (`--bg`): `#f7f0df` with a `4px` top stripe (`#1f9d55`, `#e89b12`, `#d94136`).
* Cards/panels (`--panel`): `#fffdf7`, recessed pills/headers (`--surface`): `#f2e8cf`, ink borders (`--border`): `2px solid #1e1c1a`, hard offset shadow: `3px 3px 0 #1e1c1a`.
* Accents: `--accent` `#2563eb`, `--accent2` `#1f9d55`, `--accent3` `#e89b12`.
* Top bar: `EthioStudy Pro`, `Offline Ready` badge, and quick jump links (`How It Works`, `Checkout`, `Affiliates`).
* Hero section: Explain offline study Q&A, local PDF/memory notes, word-by-word streaming with `Fast (500+ words)`, `Balanced · Rethink 1x (500+ words)`, and `Thinking · Rethink 2x (500+ words)`, plus a tight free trial before upgrading.

### Checkout, Deep-Link & Affiliate Features

1. **Query Params on Load:** Read `device_id` (or `device_hash`) and `ref` (referral code) from the URL so links from the Android app prefill them.
2. **Checkout Card (95 ETB One-Time PRO Unlock):**
   * Inputs: Device ID (required, with a "Demo ID" helper button for testing), Affiliate Code (optional), and Payment Rail selector (`Telebirr / Local Gateway`, `Manual Receipt Fallback`).
   * Action: `POST /api/checkout/init` -> opens/shows checkout instructions and `tx_ref`.
   * Status Poller: Polls `GET /api/license/poll?tx_ref=...` every 3 seconds (with a simulated "Mark Paid (Preview)" toggle only when backend is unreachable in AI Studio preview).
   * Unlock Handoff: When `paid`, render a signed token preview and a prominent button linking to `ethiostudy://unlock?token=<token>`, plus a copy button.
3. **Affiliate Commission Calculator (20 ETB / Verified Unlock):**
   * Interactive slider for verified referrals (1 to 500) showing affiliate payout (`referrals * 20 ETB`), gross sales (`referrals * 95 ETB`), and estimated net after affiliate payout, plus a referral link generator (`?ref=YOURCODE`).
4. **FAQ Accordion:** Cover airplane-mode usage, free trial limits, 3–7 day referral payout hold, and guardian-managed merchant accounts.

### Technical & Safety Constraints

* Include clean TypeScript/React state management, form validation, and graceful fallback UI when API endpoints return 404/network errors during preview.
* Never unlock PRO on the client from a URL parameter alone; require server verification response (`status === "paid"` and `token`).

---

## Optional Backend Contract Reference (For Wiring After Export)

* `POST /api/checkout/init`
  * Request: `{ "device_hash": "string", "referral_code": "string|null", "amount_etb": 95 }`
  * Response: `{ "tx_ref": "string", "checkout_url": "string" }`
* `GET /api/license/poll?tx_ref=<tx_ref>`
  * Response: `{ "status": "pending|paid|failed", "token": "ed25519_token_or_null" }`