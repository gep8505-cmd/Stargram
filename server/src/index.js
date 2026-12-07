const json = (data, status = 200) => new Response(JSON.stringify(data), {
  status,
  headers: {
    "Content-Type": "application/json",
    "Access-Control-Allow-Origin": "*",
    "Access-Control-Allow-Headers": "Content-Type, Authorization",
    "Access-Control-Allow-Methods": "GET, POST, OPTIONS"
  }
});

const randomHex = (length = 32) => {
  const bytes = crypto.getRandomValues(new Uint8Array(length));
  return [...bytes].map(b => b.toString(16).padStart(2, "0")).join("");
};

async function hash(value) {
  const data = new TextEncoder().encode(value);
  const digest = await crypto.subtle.digest("SHA-256", data);
  return [...new Uint8Array(digest)]
    .map(b => b.toString(16).padStart(2, "0")).join("");
}

async function telegram(env, method, data) {
  const response = await fetch(
    `https://api.telegram.org/bot${env.BOT_TOKEN}/${method}`,
    {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(data)
    }
  );

  if (!response.ok) {
    throw new Error("Telegram HTTP error");
  }

  const result = await response.json();
  if (!result.ok) {
    throw new Error("Telegram API rejected request");
  }

  return result;
}

async function getOrCreateUser(env, telegramId) {
  const existing = await env.DB.prepare(
    "SELECT * FROM users WHERE telegram_id = ?"
  ).bind(telegramId).first();

  if (existing) return existing;

  for (let i = 0; i < 10; i++) {
    const number = "+7" +
      String(crypto.getRandomValues(new Uint32Array(1))[0] % 10000000000)
        .padStart(10, "0");

    const id = crypto.randomUUID();

    try {
      await env.DB.prepare(
        "INSERT INTO users (id, telegram_id, virtual_number, created_at) VALUES (?, ?, ?, ?)"
      ).bind(id, telegramId, number, Date.now()).run();

      return {
        id,
        telegram_id: telegramId,
        virtual_number: number
      };
    } catch (e) {
      const duplicate = await env.DB.prepare(
        "SELECT * FROM users WHERE telegram_id = ?"
      ).bind(telegramId).first();

      if (duplicate) return duplicate;
    }
  }

  throw new Error("Could not allocate account");
}

async function issueCode(env, user) {
  const now = Date.now();

  const previous = await env.DB.prepare(
    "SELECT sent_at FROM login_codes WHERE virtual_number = ?"
  ).bind(user.virtual_number).first();

  if (previous && now - previous.sent_at < 60000) {
    throw new Error("Please wait before requesting another code");
  }

  const random = crypto.getRandomValues(new Uint32Array(1))[0];
  const code = String(Math.floor(random / 4295)).padStart(6, "0");

  const codeHash = await hash(
    `${user.virtual_number}:${code}:${env.CODE_PEPPER}`
  );

  await env.DB.prepare(
    `INSERT INTO login_codes
      (virtual_number, code_hash, expires_at, attempts, sent_at)
     VALUES (?, ?, ?, 0, ?)
     ON CONFLICT(virtual_number) DO UPDATE SET
       code_hash = excluded.code_hash,
       expires_at = excluded.expires_at,
       attempts = 0,
       sent_at = excluded.sent_at`
  ).bind(user.virtual_number, codeHash, now + 300000, now).run();

  return code;
}

async function handleTelegram(request, env, ctx) {
  const secret = request.headers.get("X-Telegram-Bot-Api-Secret-Token");

  if (!secret || secret !== env.BOT_WEBHOOK_SECRET) {
    return json({ error: "Unauthorized" }, 401);
  }

  const update = await request.json();
  const message = update.message;

  if (
    !message ||
    !message.from ||
    !message.from.id ||
    !message.chat ||
    message.chat.type !== "private"
  ) {
    return json({ ok: true });
  }

  const text = message.text || "";
  const command = text.split(" ")[0].split("@")[0];

  if (command !== "/start" && command !== "/login") {
    return json({ ok: true });
  }

  try {
    const user = await getOrCreateUser(env, String(message.from.id));
    const code = await issueCode(env, user);

    ctx.waitUntil((async () => {
      await telegram(env, "sendMessage", {
        chat_id: message.chat.id,
        text: "⭐ Добро пожаловать в StarGram!\n\n" +
          "Твой постоянный номер: " + user.virtual_number
      });

      await new Promise(resolve => setTimeout(resolve, 3000));

      await telegram(env, "sendMessage", {
        chat_id: message.chat.id,
        text: "🔐 Код входа: " + code + "\n\n" +
          "Код действует 5 минут. Никому его не сообщай."
      });
    })().catch(() => {}));
  } catch (e) {
    return json({ error: "Could not process login" }, 500);
  }

  return json({ ok: true });
}

async function verifyLogin(request, env) {
  let body;

  try {
    body = await request.json();
  } catch {
    return json({ error: "Invalid JSON" }, 400);
  }

  const number = String(body.number || "");
  const code = String(body.code || "");

  if (!/^\+7\d{10}$/.test(number) || !/^\d{6}$/.test(code)) {
    return json({ error: "Invalid number or code" }, 400);
  }

  const record = await env.DB.prepare(
    "SELECT * FROM login_codes WHERE virtual_number = ?"
  ).bind(number).first();

  if (!record || record.expires_at < Date.now()) {
    return json({ error: "Code expired or not found" }, 401);
  }

  if (record.attempts >= 5) {
    return json({ error: "Too many attempts" }, 429);
  }

  const candidate = await hash(
    `${number}:${code}:${env.CODE_PEPPER}`
  );

  if (candidate !== record.code_hash) {
    await env.DB.prepare(
      "UPDATE login_codes SET attempts = attempts + 1 WHERE virtual_number = ?"
    ).bind(number).run();

    return json({ error: "Wrong code" }, 401);
  }

  const user = await env.DB.prepare(
    "SELECT * FROM users WHERE virtual_number = ?"
  ).bind(number).first();

  if (!user) {
    return json({ error: "User not found" }, 404);
  }

  const token = randomHex(32);
  const tokenHash = await hash(token);
  const now = Date.now();

  await env.DB.prepare(
    "INSERT INTO sessions (token_hash, user_id, expires_at, created_at) VALUES (?, ?, ?, ?)"
  ).bind(tokenHash, user.id, now + 2592000000, now).run();

  await env.DB.prepare(
    "DELETE FROM login_codes WHERE virtual_number = ?"
  ).bind(number).run();

  return json({
    ok: true,
    token,
    expires_at: now + 2592000000,
    user: {
      id: user.id,
      number: user.virtual_number
    }
  });
}

async function getMe(request, env) {
  const authorization = request.headers.get("Authorization") || "";
  const token = authorization.replace(/^Bearer /, "");

  if (!token || token.length !== 64) {
    return json({ error: "Unauthorized" }, 401);
  }

  const tokenHash = await hash(token);

  const user = await env.DB.prepare(
    `SELECT users.id, users.virtual_number
     FROM sessions
     JOIN users ON users.id = sessions.user_id
     WHERE sessions.token_hash = ? AND sessions.expires_at > ?`
  ).bind(tokenHash, Date.now()).first();

  if (!user) return json({ error: "Invalid session" }, 401);

  return json({ ok: true, user });
}

export default {
  async fetch(request, env, ctx) {
    const url = new URL(request.url);

    if (request.method === "OPTIONS") {
      return new Response(null, { headers: {
        "Access-Control-Allow-Origin": "*",
        "Access-Control-Allow-Headers": "Content-Type, Authorization",
        "Access-Control-Allow-Methods": "GET, POST, OPTIONS"
      }});
    }

    if (url.pathname === "/health") {
      return json({ ok: true, service: "StarGram Auth" });
    }

    if (url.pathname === "/telegram/webhook" && request.method === "POST") {
      return handleTelegram(request, env, ctx);
    }

    if (url.pathname === "/auth/verify" && request.method === "POST") {
      return verifyLogin(request, env);
    }

    if (url.pathname === "/auth/me" && request.method === "GET") {
      return getMe(request, env);
    }

    return json({ error: "Not found" }, 404);
  }
};
