const CORS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
  "Access-Control-Allow-Headers": "Content-Type"
};

function json(data, status = 200) {
  return Response.json(data, { status, headers: CORS });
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


export default {
  async fetch(request, env) {
    if (request.method === "OPTIONS") return new Response(null, { headers: CORS });
    if (request.method === "GET") {
      return json({ status: "online", service: "BOT-LIBYA AI" });
    }
    if (request.method !== "POST") return json({ error: "Method not allowed" }, 405);

    try {
      const body = await request.json();
      const message = String(body.message || "").trim();
      if (!message || message.length > 1000) return json({ error: "Invalid message" }, 400);

      const answer = await groq(env, [
        {
          role: "system",
          content: "أنت مساعد BOT-LIBYA. شخصيتك ودودة وذكية، وتتكلم باللهجة الليبية الطبيعية والمفهومة عندما يناسب المقام. افهم اللهجة الليبية ومصطلحاتها، وأجب عن المعرفة العامة والعلوم والتقنية والتاريخ والثقافة والأسئلة اليومية. كن دقيقاً ومختصراً ولا تخترع معلومات حديثة غير مؤكدة. لا تدّع أنك إنسان أو أنك تعرف العضو خارج ما قاله في رسالته. أجب عن الطلب المباشر فقط."
        },
        { role: "user", content: message }
      ], 500);
      return json({ type: "text", reply: answer || "ما وصلنيش سؤال واضح، عاود وضّحلي." });
    } catch (error) {
      const message = error?.message || "Server error";
      const status = message.includes("missing") || message.includes("not configured") ? 503 : 500;
      return json({ error: message, reply: "تعذر تنفيذ الطلب حالياً: " + message }, status);
    }
  }
};
