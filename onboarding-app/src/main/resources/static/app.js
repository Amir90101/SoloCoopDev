"use strict";

/*
 * Onboarding web app. Same process as the API, plain JS, no build step.
 *
 * Security rules this file keeps:
 *  - the JWT lives only in the `token` variable: never localStorage, a cookie, the URL or the page;
 *  - the role shown comes from GET /api/me, the page never decides what the server allows;
 *  - every text from the server goes in with textContent, never innerHTML.
 *
 * The API has no list endpoint on purpose (final-exam scope). The device remembers only the ids it
 * created or opened (localStorage "onb.ids", ids are not secrets) and reads each one again after sign-in.
 */

let token = null;
let expiresAt = 0;
let timerId = null;
let me = null;                 // { username, role: "MANAGER" | "HR" }
const tracked = new Map();     // id -> onboarding from the server
let filter = "ALL";
let openId = null;

const IDS_KEY = "onb.ids";
const ORDER = ["PLANNED", "STARTED", "DONE"];
const LABEL = { PLANNED: "Planned", STARTED: "In progress", DONE: "Done" };

const $ = (id) => document.getElementById(id);
const el = (tag, cls, text) => {
  const n = document.createElement(tag);
  if (cls) n.className = cls;
  if (text !== undefined && text !== null) n.textContent = text;
  return n;
};
const reached = (ob, status) => ORDER.indexOf(ob.status) >= ORDER.indexOf(status);
const initials = (name) => (name || "?").split(/\s+/).filter((w) => /^\p{L}/u.test(w)).slice(0, 2).map((w) => w[0]).join("") || "?";
const displayName = (ob) => ob.newHire || ob.title;

/* ======================= HTTP ======================= */

const newCorrelationId = () => "web-" + crypto.randomUUID().slice(0, 8);

/** Every call sends its own X-Correlation-Id; the server echoes it and writes it to the log. */
async function call(method, path, body) {
  const cid = newCorrelationId();
  const headers = { "X-Correlation-Id": cid };
  if (body !== undefined) headers["Content-Type"] = "application/json";
  if (token) headers["Authorization"] = "Bearer " + token;
  let r;
  try {
    const res = await fetch(path, { method, headers, body: body === undefined ? undefined : JSON.stringify(body) });
    let data = null;
    try { data = await res.json(); } catch { /* empty body */ }
    r = { status: res.status, data, cid: res.headers.get("X-Correlation-Id") || cid };
  } catch {
    r = { status: 0, data: { code: "NETWORK", message: "server not reachable", correlationId: cid }, cid };
  }
  log(method, path, r);
  // A token that ran out while the page was open: back to the sign-in screen.
  if (r.status === 401 && me && !path.startsWith("/api/v1/auth")) {
    signOut("Your session expired (15 minutes). Sign in again.");
  }
  return r;
}

const failed = (r) => r.status === 0 || r.status >= 400;
const errorLine = (r) => (r.data && r.data.code)
  ? `${r.data.code} · ${r.data.message}`
  : `HTTP ${r.status}`;

/* ======================= Activity + toasts ======================= */

function log(method, path, r) {
  const li = el("li", r.status === 403 ? "forbid" : failed(r) ? "err" : "ok");
  li.append(el("span", "code", r.status || "—"), el("span", "what", `${method} ${path}`));
  let detail = "";
  if (failed(r)) detail = errorLine(r);
  else if (r.data && r.data.status) detail = `${r.data.businessKey} · ${r.data.status}`;
  else if (r.data && r.data.username) detail = `${r.data.username} · ${r.data.authorities.join(", ")}`;
  else if (r.data && r.data.tokenType) detail = `${r.data.tokenType} token, ${r.data.expiresIn}s, kept in memory`;
  li.append(el("span", "detail", `${detail} · correlationId ${r.cid}`));
  li.append(el("span", "t", new Date().toLocaleTimeString("en-GB")));
  $("log").prepend(li);
}

function toast(kind, text, r) {
  const t = el("div", "toast " + kind, text);
  if (r && failed(r)) t.append(el("div", "cid", `${errorLine(r)} · correlationId ${r.cid}`));
  $("toasts").append(t);
  setTimeout(() => t.remove(), kind === "err" || kind === "warn" ? 7000 : 3500);
}

/* ======================= Remembered ids ======================= */

function savedIds() {
  try { return JSON.parse(localStorage.getItem(IDS_KEY)) || []; } catch { return []; }
}
function saveIds() {
  localStorage.setItem(IDS_KEY, JSON.stringify([...tracked.keys()]));
}
function remember(ob) {
  tracked.set(ob.id, ob);
  saveIds();
  renderAll();
}
function forget(id) {
  tracked.delete(id);
  saveIds();
  renderAll();
}

/** After sign-in: read every remembered id again. 404 means it is gone, so the device forgets it. */
async function reload() {
  const ids = savedIds();
  for (const id of ids) {
    const r = await call("GET", `/api/v1/onboardings/${encodeURIComponent(id)}`);
    if (r.status === 200) tracked.set(id, r.data);
    else if (r.status === 404 || r.status === 400) tracked.delete(id);
    if (r.status === 401) return;
  }
  saveIds();
  renderAll();
}

/* ======================= Session ======================= */

function startTimer(expiresIn) {
  expiresAt = Date.now() + expiresIn * 1000;
  clearInterval(timerId);
  const tick = () => {
    const left = Math.max(0, Math.round((expiresAt - Date.now()) / 1000));
    const t = $("timer");
    t.textContent = left > 0
      ? `Session ${String(Math.floor(left / 60)).padStart(2, "0")}:${String(left % 60).padStart(2, "0")}`
      : "Session expired";
    t.className = "timer" + (left === 0 ? " out" : left < 120 ? " low" : "");
  };
  tick();
  timerId = setInterval(tick, 1000);
}

function signOut(reason) {
  token = null; // dropping the variable is the whole logout: there is no server session
  me = null;
  clearInterval(timerId);
  tracked.clear();
  closeDrawer();
  $("app").hidden = true;
  $("login-screen").hidden = false;
  $("login").reset();
  if (reason) toast("warn", reason);
}

$("login").addEventListener("submit", async (e) => {
  e.preventDefault();
  const form = e.target;
  const err = $("auth-error");
  err.hidden = true;
  token = null;
  const btn = form.querySelector("button[type=submit]");
  btn.disabled = true;
  const r = await call("POST", "/api/v1/auth/login", {
    username: form.elements.username.value,
    password: form.elements.password.value,
  });
  if (r.status !== 200) {
    btn.disabled = false;
    err.replaceChildren(
      el("div", null, r.status === 401 ? "Wrong username or password." : "Sign-in failed."),
      el("div", "cid", `${errorLine(r)} · correlationId ${r.cid}`));
    err.hidden = false;
    return;
  }
  token = r.data.accessToken;
  const who = await call("GET", "/api/me");
  btn.disabled = false;
  if (who.status !== 200) {
    token = null;
    err.textContent = errorLine(who);
    err.hidden = false;
    return;
  }
  const roles = who.data.authorities.map((a) => a.replace(/^ROLE_/, ""));
  me = { username: who.data.username, role: roles.includes("HR") ? "HR" : roles[0] };
  $("who-name").textContent = me.username;
  $("who-role").textContent = me.role === "HR" ? "HR" : "Manager";
  $("who-initial").textContent = initials(me.username);
  $("who-initial").className = "avatar " + (me.role === "HR" ? "a3" : "a1");
  startTimer(r.data.expiresIn);
  $("login-screen").hidden = true;
  $("app").hidden = false;
  route();
  await reload();
  toast("ok", `Signed in as ${me.username} · ${me.role === "HR" ? "HR" : "Manager"}`);
});

$("logout").addEventListener("click", () => signOut());

document.querySelectorAll(".devuser").forEach((b) => b.addEventListener("click", () => {
  const f = $("login");
  f.elements.username.value = b.dataset.user;
  f.elements.password.value = b.dataset.pass;
  f.querySelector("button[type=submit]").focus();
}));

/* ======================= Routing ======================= */

const VIEWS = {
  dashboard: ["Workspace", "Dashboard"],
  onboardings: ["Workspace", "Onboardings"],
  new: ["Onboardings", "New onboarding"],
  people: ["Company", "People & roles"],
  activity: ["Diagnostics", "Activity"],
};

function route() {
  const view = (location.hash || "#dashboard").slice(1);
  const name = VIEWS[view] ? view : "dashboard";
  for (const v of Object.keys(VIEWS)) $("view-" + v).hidden = v !== name;
  document.querySelectorAll(".nav a").forEach((a) => a.classList.toggle("on", a.dataset.view === name));
  $("crumb").textContent = VIEWS[name][0];
  $("page-title").textContent = VIEWS[name][1];
  if (name === "new") prepareForm();
  window.scrollTo(0, 0);
}
window.addEventListener("hashchange", route);

/* ======================= Rendering ======================= */

function renderAll() {
  renderStats();
  renderDashboard();
  renderRows();
  if (openId && tracked.has(openId)) renderDrawer(tracked.get(openId));
}

function renderStats() {
  const all = [...tracked.values()];
  $("nav-count").textContent = all.length;
  $("st-total").textContent = all.length;
  for (const s of ORDER) $("st-" + s).textContent = all.filter((o) => o.status === s).length;
}

function daysFromToday(isoDate) {
  if (!isoDate) return null;
  const today = new Date(); today.setHours(0, 0, 0, 0);
  return Math.round((new Date(isoDate + "T00:00:00") - today) / 86400000);
}
function whenText(isoDate) {
  const d = daysFromToday(isoDate);
  if (d === null) return "no date";
  if (d === 0) return "today";
  if (d === 1) return "tomorrow";
  if (d === -1) return "yesterday";
  return d > 0 ? `in ${d} days` : `${-d} days ago`;
}
function niceDate(isoDate) {
  return isoDate ? new Date(isoDate + "T00:00:00").toLocaleDateString("en-GB", { day: "numeric", month: "short", year: "numeric" }) : "—";
}

/** What should happen next, and whose move it is. */
function nextStep(ob) {
  if (ob.status === "PLANNED") {
    const d = daysFromToday(ob.startDate);
    const due = d !== null && d <= 0;
    return { text: due ? "First day has come — start the onboarding" : `Starts ${whenText(ob.startDate)} — prepare day one`, owner: "both", urgent: due };
  }
  if (ob.status === "STARTED") return { text: "Waiting for HR sign-off", owner: "HR", urgent: true };
  return { text: "Completed", owner: "none", urgent: false };
}

function personRow(ob, right) {
  const li = el("li");
  li.append(el("span", "avatar sm " + avatarClass(ob), initials(displayName(ob))));
  const g = el("div", "grow");
  g.append(el("strong", null, displayName(ob)), el("small", null, [ob.position, ob.department].filter(Boolean).join(" · ") || ob.businessKey));
  li.append(g, right);
  li.addEventListener("click", () => openDrawer(ob.id));
  return li;
}
function avatarClass(ob) {
  let h = 0;
  for (const c of ob.businessKey) h = (h * 31 + c.charCodeAt(0)) % 5;
  return "a" + (h + 1);
}
function blank(list, text) {
  list.append(el("li", "blank", text));
}

function renderDashboard() {
  if (!me) return;
  const all = [...tracked.values()];
  const hour = new Date().getHours();
  $("hello-title").textContent = `${hour < 12 ? "Good morning" : hour < 18 ? "Good afternoon" : "Good evening"}, ${me.username}`;
  const waiting = all.filter((o) => o.status === "STARTED").length;
  const planned = all.filter((o) => o.status === "PLANNED").length;
  $("hello-text").textContent = me.role === "HR"
    ? `${waiting} onboarding${waiting === 1 ? "" : "s"} waiting for your sign-off.`
    : `${planned} planned, ${waiting} in progress. Sign-off is done by HR.`;

  const soon = $("dash-soon");
  soon.replaceChildren();
  const upcoming = all.filter((o) => o.status === "PLANNED")
    .sort((a, b) => (a.startDate || "9999").localeCompare(b.startDate || "9999")).slice(0, 6);
  for (const ob of upcoming) {
    const right = el("span", "when" + (daysFromToday(ob.startDate) === 0 ? " today" : ""), whenText(ob.startDate));
    soon.append(personRow(ob, right));
  }
  if (!upcoming.length) blank(soon, "No one is waiting to start.");

  const todo = $("dash-todo");
  todo.replaceChildren();
  $("dash-todo-role").textContent = me.role === "HR" ? "as HR" : "as Manager";
  const mine = all.filter((o) => {
    const s = nextStep(o);
    return s.owner === "both" || s.owner === me.role;
  }).sort((a, b) => Number(nextStep(b).urgent) - Number(nextStep(a).urgent)).slice(0, 6);
  for (const ob of mine) {
    const s = nextStep(ob);
    const chip = el("span", "chip status " + ob.status, LABEL[ob.status]);
    const li = personRow(ob, chip);
    li.querySelector(".grow small").textContent = s.text;
    todo.append(li);
  }
  if (!mine.length) blank(todo, me.role === "HR" ? "Nothing to sign off right now." : "Nothing needs you right now.");
}

function renderRows() {
  const rows = $("rows");
  rows.replaceChildren();
  const list = [...tracked.values()].reverse().filter((o) => filter === "ALL" || o.status === filter);
  for (const ob of list) {
    const tr = el("tr");
    const who = el("div", "person");
    who.append(el("span", "avatar sm " + avatarClass(ob), initials(displayName(ob))));
    const t = el("div");
    t.append(el("strong", null, displayName(ob)), el("small", null, ob.position || ob.title));
    who.append(t);
    const c1 = el("td"); c1.append(who);
    const c5 = el("td"); c5.append(el("span", "chip status " + ob.status, LABEL[ob.status]));
    const date = el("td");
    date.append(el("div", null, niceDate(ob.startDate)));
    if (ob.startDate && ob.status !== "DONE") date.append(el("small", "muted", whenText(ob.startDate)));
    tr.append(c1, el("td", null, ob.department || "—"), date, el("td", null, ob.mentor || "—"), c5, el("td", "key", ob.businessKey));
    tr.addEventListener("click", () => openDrawer(ob.id));
    rows.append(tr);
  }
  $("empty").hidden = list.length > 0;
  if (!list.length && tracked.size) {
    $("empty").querySelector("strong").textContent = `No ${LABEL[filter].toLowerCase()} onboardings.`;
  } else {
    $("empty").querySelector("strong").textContent = "No onboardings here yet.";
  }
}

$("filters").addEventListener("click", (e) => {
  const b = e.target.closest("button");
  if (!b) return;
  filter = b.dataset.filter;
  $("filters").querySelectorAll("button").forEach((x) => x.classList.toggle("on", x === b));
  renderRows();
});

/* ======================= Detail drawer ======================= */

function openDrawer(id) {
  const ob = tracked.get(id);
  if (!ob) return;
  openId = id;
  $("d-note").hidden = true;
  renderDrawer(ob);
  $("drawer").hidden = false;
  $("drawer-back").hidden = false;
}
function closeDrawer() {
  openId = null;
  $("drawer").hidden = true;
  $("drawer-back").hidden = true;
}
$("d-close").addEventListener("click", closeDrawer);
$("drawer-back").addEventListener("click", closeDrawer);
document.addEventListener("keydown", (e) => { if (e.key === "Escape") closeDrawer(); });

function checklist(ob) {
  const started = reached(ob, "STARTED");
  const done = reached(ob, "DONE");
  const it = ob.itContact || "IT";
  const mentor = ob.mentor || "Mentor";
  return [
    { status: "PLANNED", title: "Before day one", items: [
      { t: "Onboarding plan created", who: "Manager", ok: true },
      { t: ob.mentor ? `Mentor named: ${ob.mentor}` : "No mentor named on the record", who: "Manager", ok: !!ob.mentor },
      { t: ob.startDate ? `First day set: ${niceDate(ob.startDate)}` : "No first day on the record", who: "Manager", ok: !!ob.startDate },
      { t: "Laptop and accounts prepared", who: it, ok: started },
    ] },
    { status: "STARTED", title: "First day and first weeks", items: [
      { t: "Welcome and team introduction", who: "Manager", ok: started },
      { t: "Laptop and accounts handed over", who: it, ok: started },
      { t: "Intro meeting and first tasks", who: mentor, ok: done },
      { t: "Documents and contract checked", who: "HR", ok: done },
    ] },
    { status: "DONE", title: "Sign-off", items: [
      { t: "Final sign-off", who: "HR", ok: done },
      { t: "IT access service notified (automatic, after commit)", who: "Server", ok: done },
    ] },
  ];
}

function renderDrawer(ob) {
  $("d-avatar").textContent = initials(displayName(ob));
  $("d-avatar").className = "avatar lg " + avatarClass(ob);
  $("d-name").textContent = displayName(ob);
  $("d-sub").textContent = [ob.position, ob.department].filter(Boolean).join(" · ") || ob.title;
  const chip = $("d-status");
  chip.className = "chip status " + ob.status;
  chip.textContent = LABEL[ob.status];
  $("d-key").textContent = ob.businessKey;

  const steps = $("d-steps");
  steps.classList.toggle("final", ob.status === "DONE");
  steps.querySelectorAll("li").forEach((li) => {
    li.classList.toggle("reached", reached(ob, li.dataset.step));
    li.classList.toggle("current", li.dataset.step === ob.status);
  });

  // Actions: what the next move is. The server still decides; a Manager can press Complete and see 403.
  const acts = $("d-actions");
  acts.replaceChildren();
  if (ob.status === "PLANNED") {
    acts.append(actionBtn("Start onboarding", "start", "btn primary"));
  } else if (ob.status === "STARTED") {
    if (me.role === "HR") acts.append(actionBtn("Complete · sign off", "complete", "btn success"));
    else acts.append(actionBtn("🔒 Complete · HR only", "complete", "btn locked"));
  }
  acts.append(actionBtn("Refresh", "read", "btn ghost"));
  const forgetBtn = el("button", "btn ghost", "Hide from this device");
  forgetBtn.type = "button";
  forgetBtn.addEventListener("click", () => { forget(ob.id); closeDrawer(); toast("info", `${ob.businessKey} hidden. Open it again by id any time.`); });
  acts.append(forgetBtn);

  const team = $("d-team");
  team.replaceChildren();
  const people = [
    ["New hire", ob.newHire, "a2"],
    ["Mentor", ob.mentor, "a4"],
    ["IT contact", ob.itContact, "a5"],
    ["HR · signs off", "HR team", "a3"],
  ];
  for (const [role, name, cls] of people) {
    const li = el("li", name ? "" : "unset");
    li.append(el("span", "avatar sm " + cls, name ? initials(name) : "?"));
    const d = el("div");
    d.append(el("strong", null, name || "not named"), el("small", null, role));
    li.append(d);
    team.append(li);
  }

  const box = $("d-checklist");
  box.replaceChildren();
  for (const stage of checklist(ob)) {
    const s = el("div", "stage");
    const head = el("div", "stage-head");
    const count = stage.items.filter((i) => i.ok).length;
    head.append(el("span", null, stage.title), el("span", "muted small", `${count}/${stage.items.length}`));
    const ul = el("ul");
    for (const item of stage.items) {
      const li = el("li", item.ok ? "done" : "");
      li.append(el("span", "box"), el("span", "txt", item.t), el("span", "who-tag", item.who));
      ul.append(li);
    }
    s.append(head, ul);
    box.append(s);
  }

  const facts = $("d-facts");
  facts.replaceChildren();
  const idDd = el("dd");
  idDd.append(el("code", null, ob.id));
  const copy = el("button", "btn ghost small copy", "Copy");
  copy.type = "button";
  copy.addEventListener("click", async () => {
    await navigator.clipboard?.writeText(ob.id);
    copy.textContent = "Copied";
    setTimeout(() => (copy.textContent = "Copy"), 1000);
  });
  idDd.append(copy);
  const rows = [["Title", ob.title], ["Business key", ob.businessKey], ["First day", niceDate(ob.startDate)], ["Status", ob.status]];
  for (const [k, v] of rows) facts.append(el("dt", null, k), el("dd", null, v));
  facts.append(el("dt", null, "Id"), idDd);
}

function actionBtn(text, act, cls) {
  const b = el("button", cls, text);
  b.type = "button";
  b.addEventListener("click", () => act === "read" ? refresh(b) : transition(act, b));
  return b;
}

async function refresh(btn) {
  btn.disabled = true;
  const r = await call("GET", `/api/v1/onboardings/${openId}`);
  btn.disabled = false;
  if (r.status === 200) { remember(r.data); toast("ok", `${r.data.businessKey} is ${LABEL[r.data.status]}`); }
  else if (r.status === 404) { const id = openId; closeDrawer(); forget(id); toast("err", "This onboarding no longer exists.", r); }
  else if (r.status !== 401) toast("err", "Could not refresh.", r);
}

async function transition(act, btn) {
  const id = openId;
  btn.disabled = true;
  const r = await call("POST", `/api/v1/onboardings/${id}/${act}`);
  btn.disabled = false;
  const note = $("d-note");
  if (r.status === 200) {
    remember(r.data);
    note.hidden = true;
    toast("ok", act === "start"
      ? `${displayName(r.data)} started — welcome on day one.`
      : `${displayName(r.data)} signed off. IT access service is being notified.`);
    return;
  }
  if (r.status === 401) return;
  // 403 on the locked action: read the row again to show it did not change.
  let after = "";
  if (r.status === 403) {
    const again = await call("GET", `/api/v1/onboardings/${id}`);
    if (again.status === 200) { remember(again.data); after = ` The record is unchanged: still ${LABEL[again.data.status]}.`; }
  }
  const msg = r.status === 403 ? "Only HR can complete an onboarding." :
              r.status === 409 ? "This move is not allowed from the current status." : "The action failed.";
  note.className = "alert err";
  note.replaceChildren(el("div", null, msg + after), el("div", "cid", `${r.status} · ${errorLine(r)} · correlationId ${r.cid}`));
  note.hidden = false;
  toast("err", msg, r);
}

/* ======================= Open by id ======================= */

$("open").addEventListener("submit", async (e) => {
  e.preventDefault();
  const input = e.target.elements.id;
  const id = input.value.trim();
  if (!id) return;
  const r = await call("GET", `/api/v1/onboardings/${encodeURIComponent(id)}`);
  if (r.status === 200) {
    remember(r.data);
    input.value = "";
    openDrawer(r.data.id);
  } else if (r.status !== 401) {
    toast("err", r.status === 404 ? "No onboarding with this id." : r.status === 400 ? "That is not a valid id (UUID)." : "Could not open.", r);
  }
});

/* ======================= Create ======================= */

let titleTouched = false;

function prepareForm() {
  const f = $("create");
  if (!f.elements.businessKey.value) f.elements.businessKey.value = "OB-" + Math.floor(1000 + Math.random() * 9000);
}

function autoTitle() {
  if (titleTouched) return;
  const f = $("create");
  const name = f.elements.newHire.value.trim();
  const pos = f.elements.position.value.trim();
  f.elements.title.value = name ? (pos ? `${pos} onboarding — ${name}` : `Onboarding — ${name}`).slice(0, 120) : "";
}
$("create").elements.newHire.addEventListener("input", autoTitle);
$("create").elements.position.addEventListener("input", autoTitle);
$("create").elements.title.addEventListener("input", (e) => { titleTouched = e.target.value !== ""; });

// The server's VALIDATION message names the field in words ("start date must be ..."): mark that input.
const FIELD_WORDS = { "business key": "businessKey", "title": "title", "new hire": "newHire", "position": "position",
  "department": "department", "start date": "startDate", "mentor": "mentor", "it contact": "itContact" };

$("create").addEventListener("submit", async (e) => {
  e.preventDefault();
  const f = e.target;
  const err = $("create-error");
  err.hidden = true;
  f.querySelectorAll("input").forEach((i) => i.classList.remove("bad"));
  const v = (n) => f.elements[n].value.trim();
  const body = {
    businessKey: v("businessKey"), title: v("title"),
    newHire: v("newHire"), position: v("position"), department: v("department"),
    startDate: v("startDate") || null, mentor: v("mentor"), itContact: v("itContact"),
  };
  const btn = f.querySelector("button[type=submit]");
  btn.disabled = true;
  const r = await call("POST", "/api/v1/onboardings", body);
  btn.disabled = false;
  if (r.status === 201) {
    remember(r.data);
    f.reset();
    titleTouched = false;
    location.hash = "#onboardings";
    openDrawer(r.data.id);
    toast("ok", `${displayName(r.data)} added · ${r.data.businessKey} is Planned.`);
    return;
  }
  if (r.status === 401) return;
  const message = (r.data && r.data.message) || "";
  for (const [words, name] of Object.entries(FIELD_WORDS)) {
    if (message.toLowerCase().includes(words)) f.elements[name].classList.add("bad");
  }
  const human = r.status === 409 ? `The business key ${body.businessKey} is already used. Pick another one.` :
                r.status === 400 ? message.charAt(0).toUpperCase() + message.slice(1) + "." : "Could not create.";
  if (r.status === 409) f.elements.businessKey.classList.add("bad");
  err.replaceChildren(el("div", null, human), el("div", "cid", `${r.status} · ${errorLine(r)} · correlationId ${r.cid}`));
  err.hidden = false;
});

$("clear-log").addEventListener("click", () => $("log").replaceChildren());

route();
