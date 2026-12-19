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


## Smart Libyan room conversation

The Android client sends only likely questions to the Worker in automatic mode. A conservative Groq decision returns either a short Libyan Arabic reply or `type: "silent"`, so the bot does not answer every message or interrupt member-to-member conversations. Explicit `بوت ...` calls still receive normal answers.

The app keeps a rolling context of the latest 8 room messages in memory only. This is temporary conversation context, not a permanent member profile, and is cleared when the app process restarts. Automatic replies are rate-limited per member and across the room. The Worker receives `auto: true`, the sender label, and this short context.


The smart room gate also allows short room-wide greetings (for example, السلام عليكم and صباح الخير); personal greetings between two members remain ignored by the AI judge.


## Web, music, and image search

Explicit web-search commands return up to five HTTPS results with short snippets:
- `بوت ابحث عن تاريخ مدينة ترهونة`

Music search looks up up to five matching tracks through Deezer, including artist/title, a legal 30-second preview link when supplied, and the official Deezer track page. It also includes a YouTube search link. It does not download full songs:
- `هات أغنية للفنان كذا`
- `ابحث عن أغاني ليبية`
- `دور على موسيقى هادئة`
- `بوت يوتيوب أغاني ليبية`

Image search returns an image in the room, credits its Pixabay contributor, and includes the source page:
- `ابحث عن صور غروب الشمس`
- `هات صور عن مدينة طرابلس`
- `بوت ابحث عن صور طبيعة`

These media commands work with or without the `بوت` prefix. Image search requires the existing Pixabay API secret and uses a 24-hour cache. Web search uses DuckDuckGo's public HTML endpoint and may need adjustment if its response format changes.
