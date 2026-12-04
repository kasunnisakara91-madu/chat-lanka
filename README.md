# CHAT LANKA — CONNECT • CHAT • SHARE

CHAT LANKA is a real-time Android messenger powered by a Node.js + Express + Socket.IO + MongoDB Atlas + Cloudinary backend, native Android Kotlin/Jetpack Compose client, WebRTC voice/video calling, and on-device ECDH P-256 + AES-256-GCM end-to-end encryption.

> **Important Architecture & Security Disclosures**
> - **Android Implementation**: Built natively in **Kotlin + Jetpack Compose** under `app/` (no Firebase Auth, Firestore, or Firebase Storage).
> - **No SMS OTP Verification**: Because registration uses phone number + password without SMS OTP, phone number ownership is **not** carrier-verified. Password recovery uses a **verified 16-character recovery code** issued once at registration and stored as a bcrypt hash on the server — never an insecure phone-number-only reset.
> - **End-to-End Encryption (E2EE)**: Private 1-to-1 text messages are encrypted on-device using **ECDH P-256 (`secp256r1`) + HKDF-SHA256 + AES-256-GCM**. Private identity keys are sealed inside Android Keystore and never leave the device.
>   - **Encrypted**: Private message text payloads.
>   - **Server-visible metadata**: Participant IDs, timestamps, message types, delivery/seen receipts, media sizes/URLs, and group messages.
>   - **Single-device limitation**: Switching devices or reinstalling without backup generates a new identity key pair.
> - **Registered Users Only**: Only registered CHAT LANKA accounts can message each other inside CHAT LANKA.
> - **WebRTC Calling**: Uses Socket.IO signaling + STUN/TURN configuration. Always verify WebRTC audio/video on physical Android devices over cellular/NAT networks with a configured TURN server.

---

## Project Structure

- `app/` — Native Android Jetpack Compose client (E2EE, Room offline queue, Socket.IO, Retrofit, WebRTC, Photo Picker, MediaRecorder)
- `backend/` — Node.js + Express + Mongoose (15 models) + Socket.IO + Cloudinary + Helmet + Rate Limiting + Zod validation
- `.github/workflows/android.yml` — GitHub Actions CI/CD (runs backend tests, builds Debug & Signed Release APKs)

---

## Environment Variables (`backend/.env.example`)

| Variable | Where to Obtain |
| --- | --- |
| `PORT` | Port for Express/Socket.IO (default `3000`) |
| `MONGODB_URI` | MongoDB Atlas → Database → Connect → Drivers (`mongodb+srv://...`) |
| `JWT_ACCESS_SECRET` | Generate 64-byte hex via `node -e "console.log(require('crypto').randomBytes(64).toString('hex'))"` |
| `JWT_REFRESH_SECRET` | Generate a separate 64-byte random hex string |
| `CLOUDINARY_CLOUD_NAME` | Cloudinary Console → Dashboard |
| `CLOUDINARY_API_KEY` | Cloudinary Console → Settings → Access Keys |
| `CLOUDINARY_API_SECRET` | Cloudinary Console → Settings → Access Keys |
| `CLIENT_URL` | Comma-separated allowed web origins (optional for native mobile) |
| `TURN_SERVER_URL` | Metered.ca / Coturn server URL (`turn:your-turn-host:3478`) |
| `TURN_USERNAME` | TURN server credential username |
| `TURN_PASSWORD` | TURN server credential password |

---

## Deployment Guide

1. **Create MongoDB Atlas Database**: Create a free M0 cluster on MongoDB Atlas, create a database user with read/write permissions, and allow your backend host IP (or `0.0.0.0/0` with strong credentials).
2. **Create Cloudinary Account**: Copy Cloud Name, API Key, and API Secret from Cloudinary Console. Private chat uploads use `type: "authenticated"` signed URLs.
3. **Deploy Backend (Railway / Render / Fly.io)**:
   - Point root directory to `backend/`.
   - Start command: `npm start`
   - Configure all variables from `backend/.env.example`.
   - Verify `/api/health` returns `{"success":true,"service":"CHAT LANKA API","status":"ok"}`.
4. **Configure Android API Base URL**:
   - Either set `CHAT_LANKA_API_URL=https://your-backend.up.railway.app` in `.env` (or GitHub Secret `CHAT_LANKA_API_URL`) before building, **or** tap the Server icon on the Login screen / Profile Settings inside the app to update & test the backend URL at runtime.
   - Never rely on `localhost` for a remotely installed APK (`10.0.2.2:3000` works only on the Android Emulator host bridge).
5. **Run GitHub Actions & Download APK**:
   - Push to `main` or trigger **Actions → CHAT LANKA Android & Backend CI → Run workflow**.
   - Download `chat-lanka-debug-apk` from the workflow run artifacts.
   - For signed release builds, add GitHub Secrets `ANDROID_KEYSTORE_BASE64`, `STORE_PASSWORD`, and `KEY_PASSWORD`.

---

## Testing

### Backend Automated Tests
```bash
cd backend
npm install
npm test
```

### Android Unit Tests & Build
```bash
gradle :app:testDebugUnitTest
gradle :app:assembleDebug
```
