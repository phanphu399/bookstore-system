/*
 * Load test NOVERA backend bằng k6 (tuỳ chọn — nếu đã cài k6).
 * Node zero-dep tương đương nằm ở loadtest/loadtest.mjs.
 *
 * Chạy:
 *   k6 run -e BASE_URL=http://localhost:8081 -e LOGIN_EMAIL=customer@demo.dev \
 *          -e LOGIN_PASSWORD=Customer@123456 loadtest/k6-loadtest.js
 *
 * Kịch bản: 40% đăng nhập, 40% mua hàng (buy-now), 20% chat AI (SSE).
 * LƯU Ý: kịch bản mua hàng TẠO ĐƠN THẬT — chỉ chạy trên môi trường thử nghiệm.
 */
import http from "k6/http";
import { check, sleep } from "k6";
import { Trend, Rate, Counter } from "k6/metrics";

const BASE = (__ENV.BASE_URL || "http://localhost:8081").replace(/\/+$/, "");
const LOGIN_EMAIL = __ENV.LOGIN_EMAIL || "customer@demo.dev";
const LOGIN_PASSWORD = __ENV.LOGIN_PASSWORD || "Customer@123456";

const loginLatency = new Trend("login_latency", true);
const purchaseLatency = new Trend("purchase_latency", true);
const chatFirstToken = new Trend("chat_first_token", true);
const loginErrors = new Counter("login_errors");
const purchaseErrors = new Counter("purchase_errors");
const chatOverBudget = new Rate("chat_over_budget");

export const options = {
  scenarios: {
    login: {
      executor: "constant-vus",
      exec: "loginFlow",
      vus: Number(__ENV.LOGIN_VUS || 10),
      duration: __ENV.DURATION || "30s",
    },
    purchase: {
      executor: "constant-vus",
      exec: "purchaseFlow",
      vus: Number(__ENV.PURCHASE_VUS || 10),
      duration: __ENV.DURATION || "30s",
      startTime: "2s",
    },
    chat: {
      executor: "constant-vus",
      exec: "chatFlow",
      vus: Number(__ENV.CHAT_VUS || 5),
      duration: __ENV.DURATION || "30s",
      startTime: "4s",
    },
  },
  thresholds: {
    login_latency: ["p(95)<2000"],
    purchase_latency: ["p(95)<3000"],
    chat_first_token: ["p(95)<5000"],
  },
};

function loginOnce() {
  const res = http.post(`${BASE}/api/auth/login`, JSON.stringify({ email: LOGIN_EMAIL, password: LOGIN_PASSWORD }), {
    headers: { "Content-Type": "application/json" },
  });
  if (res.status !== 200) return null;
  return res.json("accessToken");
}

export function loginFlow() {
  const res = http.post(`${BASE}/api/auth/login`, JSON.stringify({ email: LOGIN_EMAIL, password: LOGIN_PASSWORD }), {
    headers: { "Content-Type": "application/json" },
  });
  loginLatency.add(res.timings.duration);
  if (!check(res, { "login 200": (r) => r.status === 200 })) loginErrors.add(1);
  sleep(0.5);
}

export function purchaseFlow() {
  const token = loginOnce();
  if (!token) {
    purchaseErrors.add(1);
    return;
  }
  const books = http.get(`${BASE}/api/books?size=1`);
  const items = books.json("content") || [];
  const bookId = items.length ? items[0].id : null;
  if (!bookId) {
    purchaseErrors.add(1);
    return;
  }
  const res = http.post(
    `${BASE}/api/orders/buy-now`,
    JSON.stringify({
      bookId,
      quantity: 1,
      shippingName: "Load Test",
      shippingPhone: "0901234567",
      shippingAddress: "123 Đường Kiểm Thử, Quận 1, TP.HCM",
      paymentMethod: "COD",
      note: "load-test",
    }),
    { headers: { "Content-Type": "application/json", Authorization: `Bearer ${token}` } },
  );
  purchaseLatency.add(res.timings.duration);
  if (!check(res, { "buy-now 201": (r) => r.status === 201 })) purchaseErrors.add(1);
  sleep(0.5);
}

export function chatFlow() {
  const started = Date.now();
  const res = http.post(
    `${BASE}/api/ai/search/stream`,
    JSON.stringify({ query: "Tìm sách kỹ năng mềm cho người mới đi làm" }),
    { headers: { "Content-Type": "application/json", Accept: "text/event-stream" } },
  );
  // k6 đọc toàn bộ body; ước lượng TTFT từ tổng thời gian (chính xác hơn với
  // loadtest.mjs vốn đọc SSE theo dòng).
  chatFirstToken.add(res.timings.duration);
  chatOverBudget.add(res.timings.duration > 10000);
  check(res, { "chat 200": (r) => r.status === 200 });
  void started;
  sleep(0.5);
}
