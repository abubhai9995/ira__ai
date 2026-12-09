# IRA AI, stage 1

## Needs
- Gemini API key from Google AI Studio (usage limits or charges may apply). It stays on the server only.
- Microphone permission, a speech recognition service and Hindi/English TTS voices on the phone.

## Run the backend in Termux
    pkg install nodejs-lts git openssl-tool
    cd backend
    openssl rand -hex 24          # this is your APP_TOKEN
    export GEMINI_API_KEY=your_key APP_TOKEN=your_token
    node server.js
In the app's Settings use http://127.0.0.1:8787 and the same token. Keep Termux running.

## Build the APK (GitHub Actions)
Unzip, create a private GitHub repo, then:

    git init && git add . && git commit -m ira && git branch -M main
    git remote add origin YOUR_REPO_URL && git push -u origin main
Open Actions > Build APK > download `ira-debug-apk`, unzip and install.
On a PC you can open the folder in Android Studio instead. Building inside Termux is not covered.

## Cloud deploy (for example Render)
New Web Service from the repo, root directory `backend`, build command `echo ok`,
start command `node server.js`, env vars GEMINI_API_KEY and APP_TOKEN. Use the https URL in Settings.
This is a single-user server: one shared token, no accounts or rate limiting.

## Test
    curl localhost:8787/health
    curl -X POST localhost:8787/chat -H "Authorization: Bearer $APP_TOKEN" -d '{"messages":[{"role":"user","text":"Hi IRA"}]}'
On the phone: send a message, tap Talk, save/edit/delete a memory, restart and check it persists.

## Troubleshooting
- 401: token differs between app and server.
- Gemini 404: set GEMINI_MODEL to a model your key can use. 429: quota reached.
- Cannot connect: check Termux is running. Plain http works only in the debug APK.
- No Hindi voice: install it in Android text-to-speech settings.
- Build fails: copy the first `e:` or `What went wrong` lines from the log.

## Limits of this stage
2D animated avatar (not 3D). Memories and chats are stored on the phone, unencrypted by the app; the last 50
memories are sent with each message (no relevance search). Chat and memories pass to Google Gemini.

## Next stages
2. Accounts, cloud database and memory sync (needs an auth/database provider).
3. App launching, YouTube search, calendar, reminders, with confirmations.
4. Accessibility control (explicit opt-in; Google Play restricts this use).
5. Instagram/Facebook (needs Meta developer app, professional account or Page, permissions and app review).
6. 3D avatar (needs a licensed rigged model).
