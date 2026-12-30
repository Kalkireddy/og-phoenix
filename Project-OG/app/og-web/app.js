"use strict";

const API = window.OG_API_BASE || "";
const $ = (id) => document.getElementById(id);

async function call(method, path, body) {
  const res = await fetch(API + path, {
    method,
    headers: body ? { "content-type": "application/json" } : {},
    body: body ? JSON.stringify(body) : undefined,
  });
  const text = await res.text();
  let data = null;
  try { data = text ? JSON.parse(text) : null; } catch (_) { /* e.g. an HTML 502 from a proxy */ }
  if (!res.ok) {
    const err = new Error(`${res.status} ${(data && (data.detail || data.error)) || res.statusText}`);
    err.status = res.status;
    throw err;
  }
  return data;
}

// --- orders ---------------------------------------------------------------

$("order-form").addEventListener("submit", async (e) => {
  e.preventDefault();
  const form = new FormData(e.target);
  const status = $("order-status");
  try {
    const order = await call("POST", "/orders", { item: form.get("item"), qty: Number(form.get("qty")) });
    status.textContent = `Order ${order.id}: ${order.status}`;
    pollOrder(order.id);
  } catch (err) {
    status.textContent = `Failed: ${err.message}`;
  }
});

async function pollOrder(id) {
  const status = $("order-status");
  for (let i = 0; i < 120; i++) {
    await new Promise((r) => setTimeout(r, 1000));
    try {
      const order = await call("GET", `/orders/${id}`);
      status.textContent = `Order ${id}: ${order.status} (attempts: ${order.attempts})`;
      if (order.status !== "PENDING") return;
    } catch (err) {
      status.textContent = `Order ${id}: poll failed (${err.message}), retrying`;
    }
  }
}

async function refreshOrders() {
  try {
    const page = await call("GET", "/orders?size=10");
    $("orders").replaceChildren(...page.items.map((o) => {
      const tr = document.createElement("tr");
      [o.id.slice(0, 8), o.item, o.qty, o.status, o.attempts, new Date(o.createdAt).toLocaleTimeString()]
        .forEach((v, i) => {
          const td = document.createElement("td");
          td.textContent = v;
          if (i === 3) td.className = o.status;
          tr.appendChild(td);
        });
      return tr;
    }));
  } catch (_) { /* chaos errors are expected; keep the last table */ }
}

// --- chaos ----------------------------------------------------------------

const levers = {
  latency: () => call("POST", `/chaos/latency?ms=${$("latency-ms").value}`),
  errors: () => call("POST", `/chaos/errors?pct=${$("errors-pct").value}`),
  flood: () => call("POST", `/chaos/flood?n=${$("flood-n").value}`),
  leak: () => confirm("Leak memory on every API replica until it is killed?") && call("POST", "/chaos/leak"),
  reset: () => call("DELETE", "/chaos"),
};

document.querySelectorAll("[data-chaos]").forEach((btn) =>
  btn.addEventListener("click", async () => {
    const result = $("chaos-result");
    try {
      const data = await levers[btn.dataset.chaos]();
      if (data) result.textContent = `${btn.dataset.chaos}: ${JSON.stringify(data)}`;
      refreshChaos();
    } catch (err) {
      result.textContent = `${btn.dataset.chaos} failed: ${err.message}`;
    }
  }));

async function refreshChaos() {
  const card = $("chaos-state").closest("section");
  try {
    const s = await call("GET", "/chaos");
    card.hidden = false;
    $("chaos-state").textContent =
      `latency ${s.latencyMs}ms · errors ${s.errorPct}% · leak ${s.leaking ? "ON" : "off"}`;
  } catch (err) {
    // 404 = /chaos isn't exposed here. Any other error is a real problem, so keep showing it.
    card.hidden = err.status === 404;
    $("chaos-state").textContent = `chaos state unavailable (${err.message})`;
  }
}

refreshOrders();
refreshChaos();
setInterval(refreshOrders, 3000);
setInterval(refreshChaos, 5000);
