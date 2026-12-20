# Security Specification — CalcNote E2EE Messaging

> Updated to accurately match the live Firestore architecture (`/phones`, `/conversations`, `/messages`, `/calls`, `/candidates`, `/sessions`).

## 1. Encryption Model (True End-to-End Encryption)
- **Key Exchange**: ECDH P-256 identity key pair generated exclusively on the client via Web Crypto API.
- **Conversation Keys**: Derived locally via HKDF-SHA256 (`calc_e2ee_v1:${conversationId}`) from the ECDH shared secret.
- **Private Key Storage**: Never sent in plaintext to Firestore. Exported as PKCS#8 and wrapped locally with AES-GCM-256 using a PBKDF2-SHA256 key (`210,000` rounds) derived from the user's calculator secret code.
- **Payloads**: Text, replies, edits, images, multi-image albums, short videos, PDF/documents, voice notes, waveforms, emoji reactions, and WebRTC SDP/ICE signaling envelopes are encrypted client-side with AES-GCM-256 (random 96-bit IV per payload).
- **Phone Indexing**: Raw phone numbers are never written to Firestore; accounts are keyed solely by SHA-256 hex digest (`phoneHash`).

## 2. Metadata & Known Honest Boundaries
1. **Unencrypted Metadata Required for Sync**: Timestamps, message sizes, member hashes, typing timestamps, online/lastActive timestamps, read/delivered/listened timestamps, pinned message IDs, block lists, display names, optional bio/avatar, and call status/durations are stored as Firestore metadata (not E2EE).
2. **Last Message Previews**: Never written in plaintext to Firestore; cached strictly locally on each device after decryption.
3. **Server-Side Auth Gate Limitation**: Because this app intentionally uses calculator-code + phone-hash accounts without Google Sign-In / Firebase Auth, `firestore.rules` cannot verify `request.auth.uid` on reads/writes. Rules enforce strict schemas, field allowlists, `hasOnly`, SHA-256 formats, 1-hour edit/delete-for-everyone windows, state-machine call transitions, block enforcement on new messages/calls, and parent-conversation membership checks — while E2EE keeps message/media content unreadable even to database administrators.
4. **Media Size Boundary**: Firestore enforces a 1 MB document limit (`maxCiphertextLength: 750,000`). Encrypted images, voice notes, PDFs, documents, albums, and short video clips are compressed/capped inside `~480 KB` raw binary per message so zero paid external storage is required.
