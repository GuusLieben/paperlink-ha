// Dashboard polling and tag card reconciliation.
import { getStatus, getTags } from "./api.js";
import { createCard, updateCard } from "./tag-card.js";

const root = document.querySelector("#tags");
const status = document.querySelector("#status");
const connection = document.querySelector("#radio-connection");
const cards = new Map();

async function refresh() {
  try {
    const radio = await getStatus();
    const port = radio.radio_info?.port;
    status.textContent = `${radio.profile ?? ""} · Channel ${radio.channel}${port ? ` · ${port}` : ""}`;
    const phase = radio.radio_state ?? "connecting";
    connection.dataset.state = phase;
    connection.textContent = ({ connected: "Connected", connecting: "Connecting…", disabled: "Disabled", error: "Connection failed" })[phase] ?? phase;
    connection.title = radio.radio;
    if (phase === "error") status.textContent += ` · ${radio.radio}`;
    const tags = await getTags();
    const seen = new Set(tags.map((tag) => tag.mac));
    for (const [mac, card] of cards) {
      if (!seen.has(mac)) {
        card.remove();
        cards.delete(mac);
      }
    }
    for (const [index, tag] of tags.entries()) {
      if (!cards.has(tag.mac)) cards.set(tag.mac, createCard(tag));
      const card = cards.get(tag.mac);
      updateCard(card, tag);
      // Avoid moving existing cards during polling (including focused inputs).
      const current = root.children[index] ?? null;
      if (current !== card) root.insertBefore(card, current);
    }
  } catch (error) {
    status.textContent = error.message;
    connection.dataset.state = "error";
    connection.textContent = "Server unavailable";
  } finally {
    setTimeout(refresh, 3000);
  }
}

refresh();
