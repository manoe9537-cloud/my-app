# ES Security & Privacy Architecture

## 1. End-to-End Encryption (E2EE) Scope
- **What IS End-to-End Encrypted**:
  - **1:1 Direct Message Payloads**: Encrypted using `ECDH (secp256r1 / P-256)` key agreement + domain-separated `HMAC-SHA256` key derivation + `AES-256-GCM` (`12-byte random IV`, `128-bit GCM auth tag`, conversation ID bound as AAD).
  - **Secret Bloom Vault Messages**: Encrypted with `AES-256-GCM` and isolated from normal inbox queries and normal search queries.
- **What is NOT End-to-End Encrypted**:
  - Account registration metadata (`username`, `email`, `publicKeyBase64`, `role`, `accountStatus`).
  - Conversation routing metadata (`participantIds`, timestamps), call logs, and moderation abuse reports.
  - Ephemeral 24h Mood Stories (designed for social visibility).

## 2. Passwordless Gmail OTP & Rate Limiting
- **Zero Passwords / Zero Hardcoded Secrets**: User accounts and admin access do not use passwords; no admin secret or private key is compiled into the APK.
- **Single-Use Salted OTP Challenges**: 6-digit verification codes expire after 10 minutes, are stored as salted `PBKDF2WithHmacSHA256` / `bcrypt` hashes (never plaintext), and are deleted immediately upon successful verification.
- **Brute-Force Protection**: OTP verification locks out for `60s` after 5 consecutive invalid attempts; Secret Bloom and Admin 2FA lock out for `120s` after 5 failures and record every failure in `audit_logs`.

## 3. Secret Bloom Privacy Controls
- Hidden conversations are excluded from normal inbox queries (`isHiddenInBloom = 0`) and normal search queries.
- Unlock requires a separate PBKDF2-hashed passcode (and supports 6 SHA-256 hashed one-time recovery codes).
- Privacy-preserving notifications render `"ES: New protected activity"` without leaking sender names or message previews.

## 4. Admin Command RBAC & Zero-Surveillance Boundary
- Admin authorization requires a server/database `ADMIN` role claim + 6-digit Gmail OTP verification + RFC 6238 6-digit TOTP MFA.
- Ordinary `MEMBER` accounts cannot self-elevate via client preferences or API tampering (`backend/src/server.ts` & `backend/firebase/firestore.rules` enforce server-side role checks and log denied elevation attempts).
- **No Surveillance**: Administrators have zero access to private E2EE message bodies or Secret Bloom conversations.

## 5. Honest Security Limitations
- No mobile app can guarantee prevention of screen capture, physical camera photos, or memory extraction on rooted/compromised Android devices.
- When running strictly offline without a remote server configured, data resides locally in the app's private Room database.
