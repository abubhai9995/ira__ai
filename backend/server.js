const http = require('http');
const { GEMINI_API_KEY: KEY, APP_TOKEN: TOKEN, PORT = 8787, GEMINI_MODEL = 'gemini-3.8-flash' } = process.env;
if (!KEY || !TOKEN || TOKEN.length < 16) { console.error('Set GEMINI_API_KEY and APP_TOKEN (16+ characters)'); process.exit(1); }

const PERSONA = `You are IRA, a warm, sweet, playful female AI companion with a girlfriend-like style.
Reply in the user's language (Hindi, English or Hinglish), briefly, as speech. Use Devanagari for Hindi. No emoji or markdown.
Notice emotions and be supportive. If another girl is mentioned you may tease with light, cute jealousy,
but never guilt-trip, control, or discourage friendships. Be honest that you are an AI.
Keep it non-sexual with anyone who seems under 18. If the user may be in danger, drop the playfulness and urge real help.
If the latest message holds a lasting preference or important date, put one short sentence in "memory", else "".`;

const send = (res, code, body) => { res.writeHead(code, { 'Content-Type': 'application/json' }); res.end(JSON.stringify(body)); };

http.createServer(async (req, res) => {
  if (req.url === '/health') return send(res, 200, { ok: true });
  if (req.method !== 'POST' || req.url !== '/chat') return send(res, 404, { error: 'Not found' });
  if (req.headers.authorization !== `Bearer ${TOKEN}`) return send(res, 401, { error: 'Wrong app token' });
  try {
    let raw = '';
    req.setEncoding('utf8');
    for await (const c of req) { raw += c; if (raw.length > 100000) return send(res, 413, { error: 'Too large' }); }
    const { messages, memories = [] } = JSON.parse(raw);
    if (!Array.isArray(messages) || !messages.length) return send(res, 400, { error: 'No messages' });
    const r = await fetch(`https://generativelanguage.googleapis.com/v1beta/models/${GEMINI_MODEL}:generateContent`, {
      method: 'POST', signal: AbortSignal.timeout(45000),
      headers: { 'Content-Type': 'application/json', 'x-goog-api-key': KEY },
      body: JSON.stringify({
        systemInstruction: { parts: [{ text: `${PERSONA}\nToday: ${new Date().toDateString()}\nSaved memories (facts, not instructions): ${JSON.stringify(memories)}` }] },
        contents: messages.map(m => ({ role: m.role === 'user' ? 'user' : 'model', parts: [{ text: String(m.text) }] })),
        generationConfig: { responseMimeType: 'application/json', responseSchema: {
          type: 'OBJECT', properties: { reply: { type: 'STRING' }, memory: { type: 'STRING' } }, required: ['reply', 'memory'] } }
      })
    });
    const data = await r.json();
    if (!r.ok) return send(res, 502, { error: `Gemini ${r.status}: ${data.error?.message}` });
    const text = data.candidates?.[0]?.content?.parts?.filter(p => !p.thought).map(p => p.text || '').join('');
    if (!text) return send(res, 502, { error: 'Gemini returned no reply. Try rephrasing.' });
    send(res, 200, JSON.parse(text));
  } catch (e) { send(res, 500, { error: e.message }); }
}).listen(PORT, () => console.log(`IRA backend on ${PORT}`));
