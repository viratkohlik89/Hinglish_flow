# Hinglish Flow — Android App 📱

Native **Kotlin + Jetpack Compose (Material 3)** Android version of **Hinglish Flow**—built specifically for phones with a sleek adaptive Dark/Light UI and seamless integration inside WhatsApp, Instagram, Discord, Telegram, Gmail, Chrome, and more.

> The original Windows desktop app in the parent folder is completely untouched. All Android code lives inside `HinglishFlow-Android/`.

---

## Phone-First Features

- **Modern Material 3 UI**: Clean midnight-slate dark mode & crisp light mode, smooth tone pill switcher (`Casual` · `Polite` · `Professional`), quick-try example chips, live provider/latency badge, auto-copy, and haptic feedback.
- **Text Selection Menu (`Translate (HF)`)** *(Zero permissions!)*: Highlight any Hinglish message in any app → tap **Translate (HF)** in Android's floating popup bar → get a smooth bottom-sheet translation (and tap **Replace** in editable message boxes!).
- **Android Share Sheet**: Share any text directly to **Hinglish Flow**.
- **Draggable Floating Translate Pill** *(Optional)*: Edge-snapping `HF` floating pill over chat apps. Tap once inside any message box to translate & replace Hinglish in place—never presses Send.
- **Opt-In Accessibility In-Place Replacement**: Strictly triggered only when you tap the floating pill. Never logs typing, ignores password fields, verifies app focus before replacing.
- **Quick Settings Shade Tile**: Pull down your notification bar → add **Hinglish Flow** tile for 1-tap clipboard translation popup.
- **Dual-AI Engine with Automatic Fallback**:
  - **Primary**: Google Gemini (`gemini-3.5-flash-lite`, `MINIMAL` thinking, enforces `>= 10s` server deadline).
  - **Fallback**: Groq (`openai/gpt-oss-120b`, `reasoning_effort="low"`, `include_reasoning=false`).
  - Automatic fallback on rate limits, quota errors, timeouts, network, or server errors; monotonic `600s` cooldown honoring `Retry-After` headers; automatic return to Gemini after cooldown.
  - Auto-migrates retired defaults (`gemini-2.5-flash-lite` → `gemini-3.5-flash-lite`, `llama-3.3-70b-versatile` → `openai/gpt-oss-120b`).
- **Secure On-Device Key Storage**: Uses **Jetpack Preferences DataStore** + hardware-backed **Android Keystore (AES-256-GCM)** (no deprecated `EncryptedSharedPreferences`, `allowBackup="false"`).
- **Live Model Discovery & Test Connection**: Check keys and load live supported models directly inside Settings.

---

## How to Build the APK (2 Options)

*(JDK / Android SDK / Android Studio are not currently installed on this PC, so the APK cannot be compiled directly here yet. Both options below are ready to go!)*

### Option 1: GitHub Actions Cloud Build *(No Android Studio Needed!)*
This project already includes [`.github/workflows/build-apk.yml`](.github/workflows/build-apk.yml).
1. Push the `HinglishFlow-Android/` folder to a GitHub repository.
2. Open the **Actions** tab on GitHub.
3. GitHub automatically runs unit tests and builds **`app-debug.apk`**.
4. Download the **`HinglishFlow-Android-debug`** artifact, transfer it to your phone, and install it!

### Option 2: Android Studio (Local)
1. Install **Android Studio** (includes JDK 17/21 & Android SDK API 35).
2. Open the `HinglishFlow-Android` folder in Android Studio.
3. Wait for Gradle Sync to finish.
4. Click **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
5. Output APK: `app/build/outputs/apk/debug/app-debug.apk`.

To run JVM unit tests locally (once JDK/Gradle is available):
```bash
gradle testDebugUnitTest
```

---

## Setup on Your Phone

1. Install and open **Hinglish Flow**.
2. Open the **Settings** tab.
3. Paste your **Gemini API key** (<https://aistudio.google.com/apikey>) and/or **Groq API key** (<https://console.groq.com/keys>).
4. Tap **Test** to verify both keys, then tap **Save Settings**.
5. *(Optional)* Open the **Integrate** tab to enable the **Floating Translate Pill** and **In-Place Replacement** for 1-tap translation inside WhatsApp/Instagram/Discord/Telegram.

---

## Privacy & Security

- Text is sent to Gemini or Groq **only** when you explicitly tap Translate, use the selection menu/share sheet, or tap the floating pill.
- No keylogging, no analytics, no chat history stored.
- Password fields (`isPassword`) are always skipped.
- API keys are encrypted with hardware-backed **Android Keystore (AES-256-GCM)** and excluded from Android cloud backups.
