#!/usr/bin/env node
/*
 * Load test NOVERA backend — 3 kịch bản: đăng nhập / mua hàng / chat AI (SSE).
 *
 * Không phụ thuộc thư viện ngoài (dùng fetch + Web Streams có sẵn từ Node 18+).
 *
 * Cách dùng:
 *   node loadtest/loadtest.mjs
 *   BASE_URL=http://localhost:8081 DURATION_S=30 SCENARIOS=login,purchase,chat node loadtest/loadtest.mjs
 *
 * Biến môi trường:
 *   BASE_URL               (mặc định http://localhost:8081)
 *   DURATION_S             thời lượng mỗi kịch bản, giây (mặc định 20)
 *   SCENARIOS              login,purchase,chat (mặc định cả 3)
 *   LOGIN_EMAIL/PASSWORD   tài khoản khách (mặc định customer@demo.dev / Customer@123456)
 *   LOGIN_CONCURRENCY      (10) PURCHASE_CONCURRENCY (10) CHAT_CONCURRENCY (5)
 *   BOOK_ID                chỉ định sách để mua (mặc định tự lấy sách còn hàng)
 *   CHAT_TOKEN             Bearer token cho kịch bản chat (mặc định: khách vãng lai)
 *   REQUEST_TIMEOUT_MS     (15000; chat dùng 60000)
 *
 * LƯU Ý: kịch bản mua hàng TẠO ĐƠN THẬT trong DB — chỉ chạy trên môi trường thử nghiệm.
 */

const BASE = (process.env.BASE_URL || "http://localhost:8081").replace(/\/+$/, "");
const DURATION_S = Number(process.env.DURATION_S || 20);
const SCENARIOS = (process.env.SCENARIOS || "login,purchase,chat")
  .split(",")
  .map((s) => s.trim())
  .filter(Boolean);
const LOGIN_EMAIL = process.env.LOGIN_EMAIL || "customer@demo.dev";
const LOGIN_PASSWORD = process.env.LOGIN_PASSWORD || "Customer@123456";
const CHAT_TOKEN = process.env.CHAT_TOKEN || null;
const REQUEST_TIMEOUT_MS = Number(process.env.REQUEST_TIMEOUT_MS || 15000);
const CONCURRENCY = {
  login: Number(process.env.LOGIN_CONCURRENCY || 10),
  purchase: Number(process.env.PURCHASE_CONCURRENCY || 10),
  chat: Number(process.env.CHAT_CONCURRENCY || 5),
};

const JSON_HEADERS = { "Content-Type": "application/json" };

function percentile(sorted, p) {
  if (sorted.length === 0) return 0;
  const idx = Math.min(sorted.length - 1, Math.max(0, Math.ceil((p / 100) * sorted.length) - 1));
  return sorted[idx];
}

function summarize(name, requests, latencies, statuses, ttfts, netErrors) {
  const sorted = [...latencies].sort((a, b) => a - b);
  const ok = (statuses.get(200) || 0) + (statuses.get(201) || 0);
  const rps = requests / DURATION_S;
  console.log(`\n=== ${name} ===`);
  console.log(`  concurrency   : ${CONCURRENCY[name] ?? "-"}`);
  console.log(`  requests      : ${requests}  (throughput ${rps.toFixed(1)} req/s)`);
  console.log(`  2xx           : ${ok}   lỗi mạng: ${netErrors}`);
  const breakdown = [...statuses.entries()]
    .filter(([s]) => s !== 200 && s !== 201)
    .sort((a, b) => a[0] - b[0])
    .map(([s, n]) => `${s === -1 ? "network-error" : s}:${n}`)
    .join("  ");
  if (breakdown) console.log(`  khác          : ${breakdown}`);
  if (sorted.length) {
    console.log(
      `  latency ms    : p50 ${percentile(sorted, 50).toFixed(0)}  p90 ${percentile(sorted, 90).toFixed(0)}` +
        `  p99 ${percentile(sorted, 99).toFixed(0)}  max ${sorted[sorted.length - 1].toFixed(0)}`,
    );
  }
  if (ttfts.length) {
    const t = [...ttfts].sort((a, b) => a - b);
    console.log(
      `  first token ms: p50 ${percentile(t, 50).toFixed(0)}  p90 ${percentile(t, 90).toFixed(0)}` +
        `  p99 ${percentile(t, 99).toFixed(0)}`,
    );
  }
}

/**
 * Chạy mô hình "closed-loop": mỗi worker gửi tuần tự, số worker = concurrency.
 * worker() trả về { status, ttft? }.
 */
async function runScenario(name, worker) {
  const concurrency = CONCURRENCY[name];
  const deadline = performance.now() + DURATION_S * 1000;
  const latencies = [];
  const ttfts = [];
  const statuses = new Map();
  let requests = 0;
  let netErrors = 0;
  let firstErrorLogged = false;

  async function loop() {
    while (performance.now() < deadline) {
      const t0 = performance.now();
      let status = -1;
      try {
        const result = await worker();
        status = typeof result === "number" ? result : result.status;
        if (result && result.ttft != null) ttfts.push(result.ttft);
      } catch (err) {
        netErrors += 1;
        if (!firstErrorLogged) {
          console.error(`  [${name}] lỗi mạng đầu tiên: ${err.message}`);
          firstErrorLogged = true;
        }
      }
      latencies.push(performance.now() - t0);
      statuses.set(status, (statuses.get(status) || 0) + 1);
      requests += 1;
    }
  }

  await Promise.all(Array.from({ length: concurrency }, loop));
  summarize(name, requests, latencies, statuses, ttfts, netErrors);
}

function timeoutSignal(ms) {
  return AbortSignal.timeout(ms);
}

async function login() {
  const res = await fetch(`${BASE}/api/auth/login`, {
    method: "POST",
    headers: JSON_HEADERS,
    body: JSON.stringify({ email: LOGIN_EMAIL, password: LOGIN_PASSWORD }),
    signal: timeoutSignal(REQUEST_TIMEOUT_MS),
  });
  const body = await res.json().catch(() => ({}));
  if (res.status !== 200 || !body.accessToken) {
    throw new Error(`đăng nhập thất bại (${res.status}): ${JSON.stringify(body)}`);
  }
  return body.accessToken;
}

async function pickBookId() {
  const res = await fetch(`${BASE}/api/books?size=1`, { signal: timeoutSignal(REQUEST_TIMEOUT_MS) });
  const body = await res.json().catch(() => ({}));
  const items = body.content || body.items || body.data || [];
  const book = items.find((b) => b.inStock === true || Number(b.quantity) > 0) || items[0];
  if (!book || !book.id) {
    throw new Error(`không tìm thấy sách còn hàng: ${JSON.stringify(body).slice(0, 200)}`);
  }
  return book.id;
}

async function loginWorker() {
  const res = await fetch(`${BASE}/api/auth/login`, {
    method: "POST",
    headers: JSON_HEADERS,
    body: JSON.stringify({ email: LOGIN_EMAIL, password: LOGIN_PASSWORD }),
    signal: timeoutSignal(REQUEST_TIMEOUT_MS),
  });
  await res.arrayBuffer();
  return res.status;
}

/** Đọc SSE, trả về { status, ttft } — ttft = ms tới event `token` đầu tiên. */
async function chatWorker(t0) {
  const headers = { ...JSON_HEADERS, Accept: "text/event-stream" };
  if (CHAT_TOKEN) headers.Authorization = `Bearer ${CHAT_TOKEN}`;
  const res = await fetch(`${BASE}/api/ai/search/stream`, {
    method: "POST",
    headers,
    body: JSON.stringify({ query: "Tìm sách kỹ năng mềm cho người mới đi làm" }),
    signal: timeoutSignal(60000),
  });
  if (res.status !== 200) {
    await res.arrayBuffer();
    return { status: res.status };
  }
  let ttft = null;
  const reader = res.body.getReader();
  const decoder = new TextDecoder();
  let buffer = "";
  for (;;) {
    const { value, done: streamDone } = await reader.read();
    if (streamDone) break;
    buffer += decoder.decode(value, { stream: true });
    let sep;
    while ((sep = buffer.indexOf("\n\n")) >= 0) {
      const block = buffer.slice(0, sep);
      buffer = buffer.slice(sep + 2);
      const lines = block.split("\n");
      const eventLine = lines.find((l) => l.startsWith("event:"));
      const event = eventLine ? eventLine.slice(6).trim() : "";
      if (event === "token" && ttft === null) ttft = performance.now() - t0;
      if (event === "done" || event === "error") {
        return { status: 200, ttft };
      }
    }
  }
  return { status: 200, ttft };
}

async function main() {
  console.log(`NOVERAT load test → ${BASE}  (mỗi kịch bản ${DURATION_S}s)`);
  console.log(`Kịch bản: ${SCENARIOS.join(", ")}`);

  for (const scenario of SCENARIOS) {
    if (scenario === "login") {
      await runScenario("login", loginWorker);
    } else if (scenario === "purchase") {
      const token = await login();
      const bookId = process.env.BOOK_ID || (await pickBookId());
      console.log(`\n[purchase] dùng tài khoản ${LOGIN_EMAIL}, sách ${bookId}`);
      const payload = JSON.stringify({
        bookId,
        quantity: 1,
        shippingName: "Load Test",
        shippingPhone: "0901234567",
        shippingAddress: "123 Đường Kiểm Thử, Quận 1, TP.HCM",
        paymentMethod: "COD",
        note: "load-test",
      });
      await runScenario("purchase", async () => {
        const res = await fetch(`${BASE}/api/orders/buy-now`, {
          method: "POST",
          headers: { ...JSON_HEADERS, Authorization: `Bearer ${token}` },
          body: payload,
          signal: timeoutSignal(REQUEST_TIMEOUT_MS),
        });
        await res.arrayBuffer();
        return res.status;
      });
    } else if (scenario === "chat") {
      if (!CHAT_TOKEN) {
        console.log("\n[chat] chạy với khách vãng lai — bucket AI 300 lượt/giờ dùng CHUNG.");
        console.log("       Đặt CHAT_TOKEN để dùng bucket riêng của một tài khoản.");
      }
      await runScenario("chat", () => chatWorker(performance.now()));
    } else {
      console.warn(`Bỏ qua kịch bản không nhận diện được: ${scenario}`);
    }
  }

  console.log("\nXong.");
}

main().catch((err) => {
  console.error("Load test thất bại:", err);
  process.exit(1);
});
