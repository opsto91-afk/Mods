# Orchestra DeepSeek — standalone chat app

Ek alag APK. Sirf DeepSeek. Screen par hamara apna chat UI — DeepSeek ki site kabhi
dikhti nahi (sirf pehli baar login ke liye). Messages hamare app me aate hain.

## Kya hai

- `app/src/main/assets/bridge.js` — hidden WebView ke andar chalta hai. Page me message
  daalta hai, send dabata hai, reply pakadta hai (streaming bhi), stop karta hai.
- `app/src/main/java/com/orch/deepseek/ui.kt` — apna Compose chat UI (bubbles, send,
  stop, copy, new chat).
- `app/src/main/java/com/orch/deepseek/MainActivity.kt` — WebView + bridge + state.
- `tests/web_bridge_fixture.cjs` — jsdom test: send → reply → done, stop, login detect,
  late composer, chain-of-thought ignore. **13 checks, sab pass.**

## Kaise chalta hai

1. App khulta hai → hidden WebView `chat.deepseek.com` kholta hai.
2. Login na ho to WebView fullscreen dikhta hai (sirf login ke liye). Login karo —
   email/phone (Google WebView me block hai). Cookie save ho jayegi.
3. Login ke baad WebView 0dp. Screen par hamara UI.
4. Tum likho → bridge page me insert + send → reply DOM se padha jata hai →
   tumhare bubble me streaming hoti hai.

## Build

GitHub Actions: `.github/workflows/build.yml` → push par `DeepSeek-1.0.apk` artifact.
Local: `gradle :app:assembleRelease` (JDK 21 + Android SDK 35).

## Sach (limits)

- Reply speed = DeepSeek server jaisi. Extra ~0.4–1 s shell ka.
- Site HTML badle to selectors update karne padenge (`bridge.js` me `SEL`).
- Cold start 2–4 s (site load hoti hai).
- File attachment abhi nahi — pehle text chat. (TSRK me file chooser ka pattern hai,
  baad me add hoga.)
