"use strict";

// The JWT lives only in this variable: not in localStorage, not in a cookie, not in the URL, not on the page.
let token = null;
let expiresAt = 0;
let countdown = null;

// Onboardings opened in this tab (memory only; the API has no list endpoint on purpose).
const tracked = new Map();

const $ = (id) => document.getElementById(id);
const newCorrelationId = () => "ob-" + crypto.randomUUID().slice(0, 8);

/** Every call sends X-Correlation-Id; the server echoes the same id back. */
async function call(method, path, body) {
  const headers = { "X-Correlation-Id": newCorrelationId() };
  if (body !== undefined) headers["Content-Type"] = "application/json";
  if (token) headers["Authorization"] = "Bearer " + token;
  let res;
  try {
    res = await fetch(path, { method, headers, body: body === undefined ? undefined : JSON.stringify(body) });
  } catch {
    return { status: 0, data: { code: "NETWORK", message: "server not reachable", correlationId: headers["X-Correlation-Id"] } };
  }
  let data = null;
  try { data = await res.json(); } catch { /* empty body */ }
  return { status: res.status, data };
}

const isError = (r) => r.status === 0 || r.status >= 400;
const errorText = (r) => r.data && r.data.code
  ? `${r.data.code} · ${r.data.message} · correlationId ${r.data.correlationId}`
  : `HTTP ${r.status}`;

/* ---------- Activity log ---------- */

function log(method, path, r, note) {
  const li = document.createElement("li");
  li.className = r.status === 403 ? "forbid" : isError(r) ? "err" : "ok";
  const code = document.createElement("span");
  code.className = "code";
  code.textContent = r.status || "—";
  const what = document.createElement("span");
  what.className = "what";
  what.textContent = `${method} ${path}`;
  const detail = document.createElement("span");
  detail.className = "detail";
  if (isError(r)) {
    detail.textContent = errorText(r);
  } else if (r.data && r.data.status) {
    detail.textContent = `status ${r.data.status} · ${r.data.businessKey}`;
  } else if (r.data && r.data.username) {
    detail.textContent = `${r.data.username} · ${r.data.authorities.join(", ")}`;
  } else if (r.data && r.data.tokenType) {
    detail.textContent = `${r.data.tokenType} token · expiresIn ${r.data.expiresIn}s (kept in memory)`;
  }
  if (note) detail.textContent += ` — ${note}`;
  li.append(code, what, detail);
  $("log").prepend(li);
}

function banner(kind, text, r) {
  const b = $("banner");
  b.className = "banner " + kind;
  b.textContent = text;
  if (r && isError(r)) {
    const cid = document.createElement("div");
    cid.className = "cid";
    cid.textContent = errorText(r);
    b.append(cid);
  }
  b.hidden = false;
}

/* ---------- Session ---------- */

function roleOf(me) {
  return me.authorities.map((a) => a.replace(/^ROLE_/, "")).join(", ");
}

function setSignedIn(me, expiresIn) {
  const role = roleOf(me);
  $("s-name").textContent = me.username;
  $("s-role").textContent = role;
  $("who-name").textContent = me.username;
  $("who-initial").textContent = me.username.charAt(0);
  $("who-role").textContent = role;
  $("who-role").classList.toggle("hr", role.includes("HR"));
  $("signin-card").hidden = true;
  $("session-card").hidden = false;
  $("who").hidden = false;
  expiresAt = Date.now() + expiresIn * 1000;
  tick();
  clearInterval(countdown);
  countdown = setInterval(tick, 1000);
}

function tick() {
  const left = Math.max(0, Math.round((expiresAt - Date.now()) / 1000));
  const mm = String(Math.floor(left / 60)).padStart(2, "0");
  const ss = String(left % 60).padStart(2, "0");
  $("s-expires").textContent = left > 0 ? `expires in ${mm}:${ss} (15 minutes)` : "expired — the next call is 401";
}

function setSignedOut() {
  token = null; // dropping the variable is the whole logout: there is no server session
  clearInterval(countdown);
  $("signin-card").hidden = false;
  $("session-card").hidden = true;
  $("who").hidden = true;
  $("login").reset();
}

$("login").addEventListener("submit", async (e) => {
  e.preventDefault();
  const form = new FormData(e.target);
  const err = $("auth-error");
  err.hidden = true;
  token = null;
  const r = await call("POST", "/api/v1/auth/login", {
    username: form.get("username"),
    password: form.get("password"),
  });
  log("POST", "/api/v1/auth/login", r);
  if (r.status !== 200) {
    err.textContent = errorText(r); // UNAUTHENTICATED · bad username or password · correlationId …
    err.hidden = false;             // the form stays, nothing is stored
    return;
  }
  token = r.data.accessToken;
  const me = await call("GET", "/api/me");
  log("GET", "/api/me", me);
  if (me.status !== 200) {
    setSignedOut();
    err.textContent = errorText(me);
    err.hidden = false;
    return;
  }
  setSignedIn(me.data, r.data.expiresIn);
  banner("ok", `Signed in as ${me.data.username} (${roleOf(me.data)}). The role came from GET /api/me.`);
});

$("logout").addEventListener("click", () => {
  setSignedOut();
  banner("info", "Signed out. The token variable is gone — any call from this page is now 401.");
});

document.querySelectorAll(".devuser").forEach((btn) => {
  btn.addEventListener("click", () => {
    const form = $("login");
    form.elements.username.value = btn.dataset.user;
    form.elements.password.value = btn.dataset.pass;
    form.elements.password.focus();
  });
});

/* ---------- Onboardings ---------- */

function remember(onboarding) {
  tracked.set(onboarding.id, onboarding);
  render();
}

function render() {
  const board = $("board");
  board.replaceChildren();
  const tpl = $("card-tpl");
  for (const ob of [...tracked.values()].reverse()) {
    const card = tpl.content.firstElementChild.cloneNode(true);
    card.dataset.id = ob.id;
    card.querySelector(".ob-key").textContent = ob.businessKey;
    card.querySelector(".ob-title").textContent = ob.title;
    const chip = card.querySelector(".status");
    chip.textContent = ob.status;
    chip.classList.add(ob.status);
    const order = ["PLANNED", "STARTED", "DONE"];
    card.querySelectorAll(".steps li").forEach((li) => {
      const reached = order.indexOf(li.dataset.step) <= order.indexOf(ob.status);
      li.classList.toggle("reached", reached);
      li.classList.toggle("final", reached && ob.status === "DONE");
    });
    card.querySelector(".id").textContent = ob.id;
    if (ob.note) {
      const n = card.querySelector(".ob-note");
      n.textContent = ob.note.text;
      n.className = "ob-note " + ob.note.kind;
      n.hidden = false;
    }
    board.append(card);
  }
  $("empty").hidden = tracked.size > 0;
}

function flash(id, kind) {
  const card = document.querySelector(`.ob[data-id="${CSS.escape(id)}"]`);
  if (!card) return;
  card.classList.add("flash-" + kind);
  setTimeout(() => card.classList.remove("flash-" + kind), 1200);
}

function note(id, kind, text) {
  const ob = tracked.get(id);
  if (ob) ob.note = { kind, text };
}

$("create").addEventListener("submit", async (e) => {
  e.preventDefault();
  const form = new FormData(e.target);
  const r = await call("POST", "/api/v1/onboardings", {
    businessKey: form.get("businessKey"),
    title: form.get("title"),
  });
  log("POST", "/api/v1/onboardings", r);
  if (r.status === 201) {
    remember(r.data);
    flash(r.data.id, "ok");
    e.target.elements.businessKey.value = nextKey();
    banner("ok", `201 Created · ${r.data.businessKey} is ${r.data.status}.`);
  } else {
    banner("err", `${r.status} — create failed.`, r);
  }
});

$("open").addEventListener("submit", async (e) => {
  e.preventDefault();
  const id = e.target.elements.id.value.trim();
  const r = await call("GET", `/api/v1/onboardings/${encodeURIComponent(id)}`);
  log("GET", `/api/v1/onboardings/${id}`, r);
  if (r.status === 200) {
    remember(r.data);
    e.target.reset();
    banner("ok", `200 OK · ${r.data.businessKey} is ${r.data.status}.`);
  } else {
    banner("err", `${r.status} — could not open.`, r);
  }
});

$("board").addEventListener("click", async (e) => {
  const card = e.target.closest(".ob");
  if (!card) return;
  const id = card.dataset.id;

  if (e.target.classList.contains("copy")) {
    await navigator.clipboard?.writeText(id);
    e.target.textContent = "Copied";
    setTimeout(() => (e.target.textContent = "Copy id"), 1000);
    return;
  }
  const act = e.target.dataset.act;
  if (!act) return;
  e.target.disabled = true;

  const base = `/api/v1/onboardings/${id}`;
  const path = act === "read" ? base : `${base}/${act}`;
  const method = act === "read" ? "GET" : "POST";
  const r = await call(method, path);

  if (r.status === 200) {
    remember({ ...r.data, note: null });
    log(method, path, r);
    if (act !== "read") note(id, "ok", `${r.status} · status is now ${r.data.status}`);
    render();
    flash(id, "ok");
    banner("ok", `${r.status} · ${r.data.businessKey} → ${r.data.status}`);
    return;
  }

  // 403 on the locked action: prove the row did not change by reading it again.
  let after = "";
  if (r.status === 403 && token) {
    const again = await call("GET", base);
    if (again.status === 200) {
      tracked.set(id, { ...again.data });
      after = `row unchanged: still ${again.data.status}`;
    }
  }
  log(method, path, r, after);
  note(id, "err", `${r.status} · ${errorText(r)}${after ? " · " + after : ""}`);
  render();
  flash(id, "err");
  banner("err", `${r.status} on ${act}.${after ? " The " + after + "." : ""}`, r);
});

$("clear-log").addEventListener("click", () => $("log").replaceChildren());

function nextKey() {
  return "OB-" + Math.floor(100 + Math.random() * 900);
}
document.forms.create.elements.businessKey.value = nextKey();
render();
