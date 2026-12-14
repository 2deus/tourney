// The R10 client. Every call goes through api(), so every refusal reaches the same message box (thing 5).

// Served by Spring itself (http://localhost:8080/), the API is on the same origin: no CORS at all.
// Opened from anywhere else (e.g. a dev server on port 5500), it calls localhost:8080, which must then
// list that origin in CORS_ORIGINS
const API = location.port === "8080" ? "" : "http://localhost:8080";

const $ = (id) => document.getElementById(id);

// ---------- the one place that talks to the server ----------

// returns the parsed JSON (or null for an empty body); throws an Error carrying the server's message
async function api(method, path, body) {
  const headers = {};
  const token = sessionStorage.getItem("token");
  if (token) headers["Authorization"] = "Bearer " + token;       // R5: requests send Authorization: Bearer
  if (body !== undefined) headers["Content-Type"] = "application/json";

  let res;
  try {
    res = await fetch(API + path, {
      method, headers, body: body === undefined ? undefined : JSON.stringify(body),
    });
  } catch {
    throw new Error("the server cannot be reached: is it running on http://localhost:8080?");
  }

  const text = await res.text();
  let data = null;
  try { data = text ? JSON.parse(text) : null; } catch { /* not JSON: the raw text is shown below */ }
  if (res.ok) return data;

  // every refusal is an ApiError: { status, error, message, path, fieldErrors: [{ field, message }] }
  // a stored token that the server refuses (expired, or signed with an older JWT_SECRET) is no use: drop it and send the
  // request once more without it, so public calls (P2 when the page opens) still work. The retry has no token, so it
  // cannot loop. Not on login, where 401 means a wrong password
  if (res.status === 401 && token && path !== "/api/auth/login") {
    logOut();
    return api(method, path, body);
  }
  const lines = [`${res.status} ${data?.error ?? ""}: ${data?.message ?? text}`];
  for (const f of data?.fieldErrors ?? []) lines.push(`- ${f.field}: ${f.message}`);
  throw new Error(lines.join("\n"));
}

function show(text, kind) {             // kind: "ok" or "error"
  $("message").textContent = text;      // textContent, never innerHTML: server text is shown, never run
  $("message").className = kind;
}

// runs a button's work and shows any refusal; keeps every handler free of try/catch
function handle(work) {
  return async (event) => {
    event.preventDefault();
    try {
      await work();
    } catch (e) {
      show(e.message, "error");
    }
  };
}

// fills a table body; every value goes in as text
function fillRows(tbody, rows) {
  tbody.replaceChildren(...rows.map((cells) => {
    const tr = document.createElement("tr");
    for (const c of cells) {
      const td = document.createElement("td");
      td.textContent = c ?? "";
      tr.append(td);
    }
    return tr;
  }));
}

const when = (t) => (t ?? "").replace("T", " ");

// ---------- 1. log in and keep the token ----------

function showWho() {
  const user = sessionStorage.getItem("username");
  $("who").textContent = user ? `Logged in as ${user}.` : "Not logged in.";
  $("logout").hidden = !user;
}

function logOut() {
  sessionStorage.removeItem("token");
  sessionStorage.removeItem("username");
  fillRows($("mine"), []);
  $("leave-select").replaceChildren();
  showWho();
}

$("login-form").addEventListener("submit", handle(async () => {
  const username = $("username").value.trim();
  const login = await api("POST", "/api/auth/login", { username, password: $("password").value });   // A2
  // sessionStorage: kept while this tab is open, gone when it closes (not shared with other tabs)
  sessionStorage.setItem("token", login.accessToken);
  sessionStorage.setItem("username", username);
  $("password").value = "";
  showWho();
  show(`Logged in as ${username}. The token is valid for ${login.expiresIn / 60} minutes.`, "ok");
  await loadMine();                                                 // fills My entries and the Leave list
}));

$("logout").addEventListener("click", () => {
  logOut();
  show("Logged out.", "ok");
});

// ---------- 2. the list of events (P2) ----------

async function loadEvents() {
  const game = $("game").value;
  const query = game ? "?game=" + encodeURIComponent(game) : "";
  const events = await api("GET", "/api/event" + query);
  fillRows($("events"), events.map((e) => [
    e.id, e.name, e.game, when(e.startTime), e.spotsLeft, e.teamA ? `${e.teamA} vs ${e.teamB}` : "-",
  ]));
  // the "enter" form offers the same events, keeping the one already picked
  const picked = $("event-select").value;
  $("event-select").replaceChildren(...events.map((e) => {
    const option = document.createElement("option");
    option.value = e.id;
    option.textContent = `${e.name} (${e.spotsLeft} ${e.spotsLeft === 1 ? "spot" : "spots"} left)`;
    return option;
  }));
  if (events.some((e) => String(e.id) === picked)) $("event-select").value = picked;
  return events;
}

$("load-events").addEventListener("click", handle(async () => {
  const events = await loadEvents();
  show(`${events.length} ${events.length === 1 ? "event" : "events"}.`, "ok");
}));

// ---------- 3. enter an event (C1) ----------

$("enter-form").addEventListener("submit", handle(async () => {
  const eventId = $("event-select").value;
  if (!eventId) throw new Error("load the events first");
  const association = $("association").value.trim() || null;       // empty: no team (events without teams)
  const entry = await api("POST", `/api/event/${eventId}/entry`, { association });
  show(`Entered ${entry.eventName} as entry ${entry.id}` + (entry.association ? ` for ${entry.association}.` : "."), "ok");
  await loadEvents();                                               // one spot fewer
  await loadMine();
}));

// ---------- 4. my entries (C3) ----------

async function loadMine() {
  const mine = await api("GET", "/api/entry/mine");
  fillRows($("mine"), mine.map((s) => [s.id, s.eventName, s.association ?? "-", when(s.createdAt)]));
  // the "leave" form offers the same entries
  $("leave-select").replaceChildren(...mine.map((s) => {
    const option = document.createElement("option");
    option.value = s.id;
    option.textContent = `${s.eventName}` + (s.association ? ` (${s.association})` : "") + `, entry ${s.id}`;
    return option;
  }));
  return mine;
}

$("load-mine").addEventListener("click", handle(async () => {
  const mine = await loadMine();
  show(`${mine.length} ${mine.length === 1 ? "entry" : "entries"}.`, "ok");
}));

// ---------- 5. leave an event (C6), an extra beyond R10 ----------

$("leave-form").addEventListener("submit", handle(async () => {
  const option = $("leave-select").selectedOptions[0];
  if (!option) throw new Error("no entry to leave: log in first, or enter an event");
  await api("DELETE", `/api/entry/${option.value}`);                // 204, no body
  show(`Left ${option.textContent}.`, "ok");
  await loadEvents();                                               // the spot is back
  await loadMine();
}));

// ---------- on open ----------

showWho();
loadEvents().catch((e) => show(e.message, "error"));
if (sessionStorage.getItem("token")) loadMine().catch((e) => show(e.message, "error"));
