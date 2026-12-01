const API = "http://127.0.0.1:8765";
const statusEl = document.getElementById("status");
const dot = document.getElementById("dot");
const sendButton = document.getElementById("send");
const messageInput = document.getElementById("message");
const messagesEl = document.getElementById("messages");
let online = false;
let seen = new Set();

async function checkHealth() {
  try {
    const r = await fetch(API + "/health");
    if (!r.ok) throw new Error("bridge offline");
    const data = await r.json();
    online = true;
    dot.classList.add("online");
    statusEl.textContent = data.serial_connected ? "המחשב מחובר לטלפון" : "הגישור פעיל – Bluetooth עדיין לא מחובר";
  } catch (_) {
    online = false;
    dot.classList.remove("online");
    statusEl.textContent = "אין חיבור למחשב. הפעל את הגישור.";
  }
  sendButton.disabled = !online;
}

async function sendMessage() {
  const text = messageInput.value.trim();
  if (!text) return;
  sendButton.disabled = true;
  sendButton.textContent = "שולח...";
  try {
    const r = await fetch(API + "/send", {
      method: "POST",
      headers: {"Content-Type":"application/json"},
      body: JSON.stringify({text})
    });
    const data = await r.json();
    if (!r.ok || !data.ok) throw new Error(data.error || "send failed");
    messageInput.value = "";
    statusEl.textContent = "ההודעה נשלחה לגישור";
  } catch (e) {
    statusEl.textContent = "שגיאה בשליחה: " + e.message;
  } finally {
    sendButton.textContent = "שלח לטלפון";
    await checkHealth();
  }
}

async function pollMessages() {
  try {
    const r = await fetch(API + "/messages");
    if (!r.ok) return;
    const data = await r.json();
    for (const item of (data.messages || [])) {
      const key = item.id || JSON.stringify(item);
      if (seen.has(key)) continue;
      seen.add(key);
      const line = document.createElement("div");
      line.textContent = item.text || JSON.stringify(item);
      line.style.padding = "5px 0";
      messagesEl.prepend(line);
    }
  } catch (_) {}
}

sendButton.addEventListener("click", sendMessage);
messageInput.addEventListener("keydown", e => {
  if (e.key === "Enter" && !e.shiftKey) { e.preventDefault(); sendMessage(); }
});
checkHealth();
pollMessages();
setInterval(checkHealth, 4000);
setInterval(pollMessages, 1500);