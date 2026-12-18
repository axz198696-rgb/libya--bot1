const CORS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
  "Access-Control-Allow-Headers": "Content-Type"
};

function json(data, status = 200) {
  return Response.json(data, { status, headers: CORS });
}

function cleanQuery(value) {
  return String(value || "").trim().slice(0, 100);
}

function imageIntent(message) {
  const text = String(message || "").trim().replace(/^يا\s*/u, "").replace(/^بوت\s*/u, "").trim();
  const generate = text.match(/^(?:ارسم(?:\s+لي)?|ارسملي|أنشئ\s+صورة|انشئ\s+صورة|ولد\s+صورة|صمم\s+صورة|اصنع\s+صورة)\s+(.+)$/u);
  if (generate) return { type: "generate", prompt: generate[1].trim() };
  const search = text.match(/^(?:ابحث(?:\s+لي)?\s+عن\s+(?:صور|صورة)|هات(?:\s+لي)?\s+(?:صور|صورة)\s+عن|صور\s+عن|صورة\s+عن)\s+(.+)$/u);
  if (search) return { type: "search", query: search[1].trim() };
  return null;
}

async function groq(env, messages, maxTokens = 120) {
  if (!env.GROQ_API_KEY) throw new Error("GROQ_API_KEY is missing");
  const response = await fetch("https://api.groq.com/openai/v1/chat/completions", {
    method: "POST",
    headers: {
      "Authorization": `Bearer ${env.GROQ_API_KEY}`,
      "Content-Type": "application/json"
    },
    body: JSON.stringify({
      model: "openai/gpt-oss-20b",
      messages,
      max_completion_tokens: maxTokens,
      temperature: 0.2
    }),
    signal: AbortSignal.timeout(25000)
  });
  const data = await response.json();
  if (!response.ok) throw new Error(data.error?.message || "Groq API error");
  return data.choices?.[0]?.message?.content?.trim() || "";
}

function toBase64(buffer) {
  const bytes = new Uint8Array(buffer);
  let binary = "";
  const chunk = 0x8000;
  for (let i = 0; i < bytes.length; i += chunk) {
    binary += String.fromCharCode(...bytes.subarray(i, i + chunk));
  }
  return btoa(binary);
}

async function generateImage(env, prompt) {
  if (!env.AI) throw new Error("Workers AI binding AI is not configured");
  // FLUX follows English visual descriptions more consistently; keep the member's intent intact.
  const visualPrompt = await groq(env, [
    { role: "system", content: "Convert the user's Arabic image request into a detailed but concise English visual prompt. Preserve the subject, setting, mood, colors, and style. Return only the prompt." },
    { role: "user", content: prompt }
  ], 180);
  const result = await env.AI.run("@cf/black-forest-labs/flux-1-schnell", {
    prompt: (visualPrompt || prompt).slice(0, 1800),
    steps: 4
  });
  if (!result?.image) throw new Error("Image model returned no image");
  return {
    type: "image",
    mimeType: "image/jpeg",
    imageBase64: result.image,
    reply: "🎨 تم إنشاء الصورة المطلوبة."
  };
}

async function searchImage(env, query) {
  if (!env.PIXABAY_API_KEY) throw new Error("PIXABAY_API_KEY is missing");
  // Pixabay's supported language list does not include Arabic, so translate search terms first.
  const englishQuery = await groq(env, [
    { role: "system", content: "Translate the user's image-search phrase into 2 to 6 concise English search keywords. Return only the keywords, with no explanation." },
    { role: "user", content: query }
  ], 60);
  const q = cleanQuery(englishQuery || query);
  const cacheUrl = new URL("https://bot-libya-cache.invalid/pixabay");
  cacheUrl.searchParams.set("q", q.toLowerCase());
  const cacheKey = new Request(cacheUrl.toString(), { method: "GET" });
  let searchResponse = await caches.default.match(cacheKey);
  let data;
  if (searchResponse) {
    data = await searchResponse.json();
  } else {
    const url = new URL("https://pixabay.com/api/");
    url.searchParams.set("key", env.PIXABAY_API_KEY);
    url.searchParams.set("q", q);
    url.searchParams.set("image_type", "photo");
    url.searchParams.set("safesearch", "true");
    url.searchParams.set("per_page", "5");
    url.searchParams.set("order", "popular");
    const fetched = await fetch(url.toString(), { signal: AbortSignal.timeout(15000) });
    if (!fetched.ok) throw new Error("Pixabay search failed: HTTP " + fetched.status);
    data = await fetched.json();
    const cached = new Response(JSON.stringify(data), {
      headers: { "Content-Type": "application/json", "Cache-Control": "public, max-age=86400" }
    });
    await caches.default.put(cacheKey, cached);
  }
  const hit = data.hits?.[0];
  if (!hit?.webformatURL || !hit?.pageURL) {
    return { type: "text", reply: "لم أعثر على صورة مناسبة. جرّب كلمات بحث أخرى." };
  }

  const imageUrl = new URL(hit.webformatURL);
  if (!["pixabay.com", "www.pixabay.com", "cdn.pixabay.com"].includes(imageUrl.hostname)) {
    throw new Error("Unexpected image host");
  }
  const imageResponse = await fetch(imageUrl.toString(), {
    headers: { "Accept": "image/*" },
    signal: AbortSignal.timeout(20000)
  });
  if (!imageResponse.ok) throw new Error("تعذر تنزيل الصورة من Pixabay");
  const mimeType = (imageResponse.headers.get("Content-Type") || "").split(";")[0].toLowerCase();
  if (!["image/jpeg", "image/png", "image/webp"].includes(mimeType)) {
    throw new Error("Pixabay returned an unsupported image format");
  }
  const buffer = await imageResponse.arrayBuffer();
  if (!buffer.byteLength || buffer.byteLength > 6 * 1024 * 1024) {
    throw new Error("حجم الصورة أكبر من الحد المسموح");
  }
  const author = String(hit.user || "Pixabay contributor").slice(0, 80);
  return {
    type: "image",
    mimeType,
    imageBase64: toBase64(buffer),
    sourceUrl: hit.pageURL,
    reply: "🖼️ صورة من Pixabay — المصوّر: " + author + " — المصدر: " + hit.pageURL
  };
}

export default {
  async fetch(request, env) {
    if (request.method === "OPTIONS") return new Response(null, { headers: CORS });
    if (request.method === "GET") {
      return json({ status: "online", service: "BOT-LIBYA AI", imageGeneration: !!env.AI, imageSearch: !!env.PIXABAY_API_KEY });
    }
    if (request.method !== "POST") return json({ error: "Method not allowed" }, 405);

    try {
      const body = await request.json();
      const message = String(body.message || "").trim();
      if (!message || message.length > 2000) return json({ error: "Invalid message" }, 400);

      const intent = imageIntent(message);
      if (intent?.type === "generate") {
        if (!intent.prompt || intent.prompt.length > 1800) return json({ error: "وصف الصورة غير صالح" }, 400);
        return json(await generateImage(env, intent.prompt));
      }
      if (intent?.type === "search") {
        if (!intent.query || intent.query.length > 1000) return json({ error: "عبارة البحث غير صالحة" }, 400);
        return json(await searchImage(env, intent.query));
      }

      const answer = await groq(env, [
        {
          role: "system",
          content: "أنت مساعد ذكي داخل بوت BOT-LIBYA. تحدث باللغة العربية واللهجة الليبية عندما يناسب السياق. كن مهذباً ومختصراً ومفيداً. إذا طلب المستخدم صورة، وجّهه لاستخدام: ارسم [الوصف] أو ابحث عن صور [الموضوع]."
        },
        { role: "user", content: message }
      ], 500);
      return json({ type: "text", reply: answer || "لم أتمكن من إنشاء رد." });
    } catch (error) {
      const message = error?.message || "Server error";
      const status = message.includes("missing") || message.includes("not configured") ? 503 : 500;
      return json({ error: message, reply: "تعذر تنفيذ الطلب حالياً: " + message }, status);
    }
  }
};
