// Plain JavaScript frontend for the Spring Boot API. No build step needed.
const $ = (id) => document.getElementById(id);

const state = {
  eventId: null,
  seats: [],
  myBookings: loadMyBookings(), // [{id, seatId, seatNumber, eventId, status}]
};

// ------------------------------------------------------------------ API helpers

async function api(path, options = {}) {
  const res = await fetch(path, {
    headers: { "Content-Type": "application/json" },
    ...options,
  });
  const body = res.status === 204 ? null : await res.json().catch(() => null);
  if (!res.ok) {
    const message = body?.detail || body?.title || `HTTP ${res.status}`;
    const err = new Error(message);
    err.status = res.status;
    throw err;
  }
  return body;
}

// ------------------------------------------------------------------ events

async function loadEvents(selectId) {
  const events = await api("/api/events");
  const select = $("eventSelect");
  select.replaceChildren();
  for (const e of events) {
    const opt = document.createElement("option");
    opt.value = e.id;
    opt.textContent = `${e.name} (${e.availableSeats}/${e.totalSeats} left)`;
    select.append(opt);
  }
  if (events.length === 0) return;
  state.eventId = selectId ?? state.eventId ?? events[0].id;
  select.value = state.eventId;
  await refresh();
}

async function refresh() {
  if (!state.eventId) return;
  const [event, seats] = await Promise.all([
    api(`/api/events/${state.eventId}`),
    api(`/api/events/${state.eventId}/seats`),
  ]);
  $("eventName").textContent = event.name;
  $("eventMeta").textContent = `${event.venue} · ${new Date(event.startsAt).toLocaleString()}`;
  $("statAvailable").textContent = event.availableSeats;
  $("statBooked").textContent = event.totalSeats - event.availableSeats;
  $("statTotal").textContent = event.totalSeats;
  renderSeats(seats);
}

// ------------------------------------------------------------------ seat map

function renderSeats(seats) {
  const previous = new Map(state.seats.map((s) => [s.id, s.status]));
  state.seats = seats;
  const mine = new Set(
    state.myBookings.filter((b) => b.status === "CONFIRMED").map((b) => b.seatId),
  );

  const grid = $("seatGrid");
  grid.replaceChildren();
  for (const seat of seats) {
    const btn = document.createElement("button");
    const isMine = mine.has(seat.id) && seat.status === "BOOKED";
    btn.className = "seat " + (isMine ? "mine" : seat.status.toLowerCase());
    if (previous.has(seat.id) && previous.get(seat.id) !== seat.status) btn.classList.add("flash");
    btn.textContent = seat.seatNumber.replace(/^S/, "");
    btn.title = `${seat.seatNumber} · $${Number(seat.price).toFixed(2)} · ${isMine ? "yours" : seat.status.toLowerCase()}`;
    if (seat.status === "AVAILABLE") {
      btn.addEventListener("click", () => bookSeat(seat));
    } else {
      btn.disabled = !isMine;
    }
    grid.append(btn);
  }
}

async function bookSeat(seat) {
  const email = $("email").value.trim();
  try {
    const booking = await api("/api/bookings", {
      method: "POST",
      body: JSON.stringify({ seatId: seat.id, customerEmail: email }),
    });
    state.myBookings.unshift(booking);
    saveMyBookings();
    toast(`🎉 Booked ${booking.seatNumber} for $${Number(booking.price).toFixed(2)}`);
  } catch (e) {
    toast(e.message, true);
  }
  renderMyBookings();
  await refresh();
}

// ------------------------------------------------------------------ my bookings

function renderMyBookings() {
  const list = $("myBookings");
  list.replaceChildren();
  const items = state.myBookings.filter((b) => b.eventId === Number(state.eventId));
  if (items.length === 0) {
    const li = document.createElement("li");
    li.className = "muted";
    li.textContent = "No bookings yet for this event.";
    list.append(li);
    return;
  }
  for (const b of items) {
    const li = document.createElement("li");
    const label = document.createElement("span");
    label.textContent = `#${b.id} · Seat ${b.seatNumber}`;
    if (b.status === "CANCELLED") label.className = "cancelled";
    li.append(label);
    if (b.status === "CONFIRMED") {
      const cancel = document.createElement("button");
      cancel.className = "btn small";
      cancel.textContent = "Cancel";
      cancel.addEventListener("click", () => cancelBooking(b));
      li.append(cancel);
    }
    list.append(li);
  }
}

async function cancelBooking(b) {
  try {
    const updated = await api(`/api/bookings/${b.id}/cancel`, { method: "POST" });
    b.status = updated.status;
    saveMyBookings();
    toast(`Cancelled seat ${b.seatNumber} — it's back on sale`);
  } catch (e) {
    toast(e.message, true);
  }
  renderMyBookings();
  await refresh();
}

function loadMyBookings() {
  try {
    return JSON.parse(localStorage.getItem("myBookings") || "[]");
  } catch {
    return [];
  }
}

function saveMyBookings() {
  try {
    localStorage.setItem("myBookings", JSON.stringify(state.myBookings.slice(0, 50)));
  } catch {
    /* storage unavailable: bookings just won't survive a reload */
  }
}

// ------------------------------------------------------------------ flash-sale simulator

async function runSimulation() {
  const buyers = Math.max(1, Math.min(2000, Number($("simBuyers").value) || 1));
  const target = $("simTarget").value;
  const available = state.seats.filter((s) => s.status === "AVAILABLE");
  if (available.length === 0) {
    toast("No seats left — create a new event first", true);
    return;
  }

  const oneSeat = available[Math.floor(Math.random() * available.length)];
  const pickSeat = () =>
    target === "one" ? oneSeat : available[Math.floor(Math.random() * available.length)];

  const button = $("simRun");
  button.disabled = true;
  button.textContent = `Sending ${buyers} requests…`;

  const requested = [];
  const started = performance.now();
  const results = await Promise.all(
    Array.from({ length: buyers }, (_, i) => {
      const seat = pickSeat();
      requested.push(seat.id);
      return fetch("/api/bookings", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ seatId: seat.id, customerEmail: `bot${i}@rush.test` }),
      })
        .then((r) => r.status)
        .catch(() => 0);
    }),
  );
  const elapsed = Math.round(performance.now() - started);

  const ok = results.filter((s) => s === 201).length;
  const conflict = results.filter((s) => s === 409).length;
  const other = results.length - ok - conflict;
  const distinctSeats = new Set(requested).size;
  const oversold = ok > distinctSeats;

  const box = $("simResult");
  box.hidden = false;
  box.innerHTML = `
    <table>
      <tr><td>Requests sent</td><td>${buyers}</td></tr>
      <tr><td>Different seats targeted</td><td>${distinctSeats}</td></tr>
      <tr><td>✅ Booked (201)</td><td>${ok}</td></tr>
      <tr><td>⛔ Already taken (409)</td><td>${conflict}</td></tr>
      <tr><td>⚠️ Other errors</td><td>${other}</td></tr>
      <tr><td>Time</td><td>${elapsed} ms</td></tr>
    </table>
    <div class="verdict ${oversold ? "bad" : "good"}">
      ${oversold
        ? `💥 OVERSOLD: ${ok} bookings for ${distinctSeats} seat(s)!`
        : `✔ No overselling: ${ok} booking(s) for ${distinctSeats} seat(s)`}
    </div>`;

  button.disabled = false;
  button.textContent = "Start the rush 🚀";
  await loadEvents(state.eventId);
}

// ------------------------------------------------------------------ create event

async function createEvent() {
  const startsAt = new Date(Date.now() + 30 * 24 * 3600 * 1000).toISOString().slice(0, 19);
  try {
    const event = await api("/api/events", {
      method: "POST",
      body: JSON.stringify({
        name: $("newName").value.trim(),
        venue: "City Arena",
        startsAt,
        seatCount: Number($("newSeats").value),
        seatPrice: Number($("newPrice").value),
      }),
    });
    toast(`Created "${event.name}" with ${event.totalSeats} seats`);
    await loadEvents(event.id);
    renderMyBookings();
  } catch (e) {
    toast(e.message, true);
  }
}

// ------------------------------------------------------------------ toast

let toastTimer;
function toast(message, isError = false) {
  const el = $("toast");
  el.textContent = message;
  el.className = "toast show" + (isError ? " error" : "");
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => (el.className = "toast"), 3000);
}

// ------------------------------------------------------------------ wire up

$("eventSelect").addEventListener("change", async (e) => {
  state.eventId = Number(e.target.value);
  state.seats = [];
  renderMyBookings();
  await refresh();
});
$("simRun").addEventListener("click", runSimulation);
$("newEvent").addEventListener("click", createEvent);

loadEvents()
  .then(renderMyBookings)
  .catch((e) => toast("Cannot reach the API: " + e.message, true));

// Poll for changes made by other users (Step 4 replaces this with WebSocket push).
setInterval(() => refresh().catch(() => {}), 2000);
