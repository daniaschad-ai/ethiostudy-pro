# EthioStudy Pro Agent Rules

- Visuals: preserve the Crayon Sketchbook tokens and 4px regional top stripe.
- Naming: never write model names, laboratory names, checkpoints, or third-party
  assistant names in UI text, comments, or docs.
- Streaming: stream assistant output token-by-token and target 500+ words.
- Offline: keep Room, FTS5, and local-first behavior functional without network.
- Payments: never trust a return URL or screenshot; verify server-side and
  enforce idempotent transitions keyed by `tx_ref`.
- Referrals: credit 20 ETB only after a verified `pending -> paid` transition.
- Heavy assets: keep model weights and other large runtime artifacts out of Git.

