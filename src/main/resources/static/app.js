// The token lives only in this variable: not in localStorage, not in the URL, not on the page.
let token = null;

const $ = (id) => document.getElementById(id);
const newCorrelationId = () => "ob-" + crypto.randomUUID().slice(0, 8);

async function call(method, path, body) {
  const headers = { "X-Correlation-Id": newCorrelationId() };
  if (body !== undefined) headers["Content-Type"] = "application/json";
  if (token) headers["Authorization"] = "Bearer " + token;
  const res = await fetch(path, {
    method,
    headers,
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  let data = null;
  try { data = await res.json(); } catch { /* empty body */ }
  return { status: res.status, data };
}

const isError = (r) => r.status >= 400;

/** One line per call: status, then either the row or code / message / correlationId. */
function log(label, r, note) {
  const li = document.createElement("li");
  li.className = r.status === 403 ? "forbid" : isError(r) ? "err" : "ok";
  const head = document.createElement("div");
  head.className = "line";
  const st = document.createElement("span");
  st.className = "status";
  st.textContent = r.status;
  const what = document.createElement("strong");
  what.textContent = label;
  head.append(st, what);
  li.append(head);

  const detail = document.createElement("div");
  if (isError(r) && r.data) {
    detail.textContent = `${r.data.code} · ${r.data.message} · correlationId ${r.data.correlationId}`;
  } else if (r.data && r.data.status) {
    detail.textContent = `${r.data.businessKey} · status ${r.data.status} · "${r.data.title}"`;
  }
  li.append(detail);
  if (note) {
    const n = document.createElement("div");
    n.className = "muted";
    n.textContent = note;
    li.append(n);
  }
  $("log").append(li);
}

function setSignedIn(me, expiresIn) {
  const role = me.authorities.map((a) => a.replace(/^ROLE_/, "")).join(", ");
  $("s-name").textContent = me.username;
  $("s-role").textContent = role;
  $("s-expires").textContent = `valid ${Math.round(expiresIn / 60)} minutes`;
  $("who-name").textContent = me.username;
  $("who-role").textContent = role;
  $("login").hidden = true;
  $("session").hidden = false;
  $("who").hidden = false;
}

function setSignedOut() {
  token = null;
  $("login").hidden = false;
  $("session").hidden = true;
  $("who").hidden = true;
  $("login").reset();
}

$("login").addEventListener("submit", async (e) => {
  e.preventDefault();
  const form = new FormData(e.target);
  token = null;
  const r = await call("POST", "/api/v1/auth/login", {
    username: form.get("username"),
    password: form.get("password"),
  });
  const msg = $("auth-msg");
  if (r.status !== 200) {
    msg.className = "msg err";
    msg.textContent = `${r.status} · ${r.data?.code} · ${r.data?.message} · correlationId ${r.data?.correlationId}`;
    return;
  }
  token = r.data.accessToken;
  const me = await call("GET", "/api/me");
  if (me.status !== 200) {
    setSignedOut();
    msg.className = "msg err";
    msg.textContent = `${me.status} · ${me.data?.code} · ${me.data?.message}`;
    return;
  }
  setSignedIn(me.data, r.data.expiresIn);
  msg.className = "msg ok";
  msg.textContent = `Signed in. Role from GET /api/me, not from anything typed here.`;
});

$("logout").addEventListener("click", () => {
  setSignedOut();
  const msg = $("auth-msg");
  msg.className = "msg";
  msg.textContent = "Signed out. The token is gone; the next API call is 401.";
});

const currentId = () => $("oid").value.trim();

$("create").addEventListener("submit", async (e) => {
  e.preventDefault();
  const form = new FormData(e.target);
  const r = await call("POST", "/api/v1/onboardings", {
    businessKey: form.get("businessKey"),
    title: form.get("title"),
  });
  if (r.status === 201) {
    $("oid").value = r.data.id;
    e.target.elements.businessKey.value = nextKey();
  }
  log("POST /api/v1/onboardings", r);
});

$("read").addEventListener("click", async () => {
  log(`GET /api/v1/onboardings/${currentId() || "…"}`, await call("GET", `/api/v1/onboardings/${currentId()}`));
});

$("start").addEventListener("click", async () => {
  log("POST …/start", await call("POST", `/api/v1/onboardings/${currentId()}/start`));
});

$("complete").addEventListener("click", async () => {
  const r = await call("POST", `/api/v1/onboardings/${currentId()}/complete`);
  let note;
  if (r.status === 403 && token) {
    const after = await call("GET", `/api/v1/onboardings/${currentId()}`);
    if (after.status === 200) note = `Row did not change: status is still ${after.data.status}.`;
  }
  log("POST …/complete", r, note);
});

function nextKey() {
  return "OB-" + Math.floor(100 + Math.random() * 900);
}
document.forms.create.elements.businessKey.value = nextKey();
