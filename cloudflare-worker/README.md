# BOT-LIBYA Cloudflare AI Worker

This Worker keeps Groq chat replies and adds image generation plus Pixabay image search. The Android app sends the same JSON body as before:

```json
{ "message": "ارسم حصاناً في الصحراء" }
```

The Worker returns either `{ "type": "text", "reply": "..." }` or an image payload containing `type: "image"`, `imageBase64`, `mimeType`, and `reply`. The Android client uploads that image to Talkinchat and posts it in the room.

## Cloudflare setup

1. Open the existing Worker `bot-libya-ai` in Cloudflare Dashboard.
2. In **Settings → Bindings**, add a **Workers AI** binding with variable name exactly `AI`.
3. In **Settings → Variables and Secrets`, add:
   - `GROQ_API_KEY` — your existing Groq key (Secret).
   - `PIXABAY_API_KEY` — the free Pixabay API key (Secret).
4. Replace the deployed Worker code with `worker.js`, then Save and Deploy.
5. Open the Worker URL in a browser. Its JSON status should show `imageGeneration: true` and `imageSearch: true`.

## Commands in a room

- `بوت ارسم حصاناً عربياً في الصحراء وقت الغروب`
- `بوت ابحث عن صور غروب الشمس`
- Ordinary questions continue to use Groq exactly as before.

## Free usage notes

Workers AI includes a free daily allocation on the Workers Free plan; usage beyond the free allocation is not available on Free. Pixabay API use is free, requires its API key, and its rules require 24-hour caching and attribution. The Worker caches search results and sends the Pixabay source and contributor credit with the image.

Never place either API key in the Android APK or in public source code. Keep both as Cloudflare secrets.
