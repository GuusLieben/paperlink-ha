// The form owns its draft; dashboard polling never overwrites unsaved changes.
import { getStatus, getRadioSettings, getRadioProfiles, getSerialDevices, saveRadioSettings, reconnectRadio } from "./api.js";

const form = document.querySelector("#radio-form");
const fields = form.elements;
const message = document.querySelector("#radio-message");
const deviceHint = document.querySelector("#device-hint");
const profileHint = document.querySelector("#profile-hint");
const fieldset = document.querySelector("#radio-fields");
const refreshButton = document.querySelector("#refresh-devices");
const reconnectButton = document.querySelector("#reconnect-radio");
const saveButton = document.querySelector("#save-radio");

let profiles = [];
let devices = [];
let saved = null;
let managed = false;
let busy = false;
let enumerating = false;

function feedback(text, error = false) {
  message.textContent = text;
  message.classList.toggle("error", error);
}

function errorMessage(error) {
  try {
    return JSON.parse(error.message).detail ?? error.message;
  } catch {
    return error.message;
  }
}

function selectedProfile() {
  return profiles.find((profile) => profile.name === fields.profile.value);
}

function option(value, text) {
  return new Option(text, value);
}

function renderDevices(selected) {
  const profile = selectedProfile();
  const automatic = Boolean(profile?.autoDetect);
  fields.port.replaceChildren(option("", automatic ? "Auto-detect ConBee II" : "Select a serial device"));
  for (const device of devices) {
    const description = device.description && device.description !== device.path
      ? ` — ${device.description}` : "";
    const suffix = device.stableAlias ? " (stable USB path)" : "";
    fields.port.add(option(device.path, `${device.path}${description}${suffix}`));
  }
  if (selected && !devices.some((device) => device.path === selected)) {
    fields.port.add(option(selected, `${selected} (not currently detected)`));
  }
  fields.port.value = selected ?? "";
  deviceHint.textContent = devices.length
    ? `${devices.length} device paths available. Stable USB paths are preferred.`
    : "No serial devices detected. Connect or pass through your dongle, then refresh.";
  updateControls();
}

function updateControls() {
  const selected = selectedProfile();
  fields.port.required = fields.enabled.checked && !selected?.autoDetect;
  profileHint.textContent = selected?.experimental
    ? "Experimental profile. The dongle must run compatible OpenThread RCP firmware."
    : "The ConBee II must run Phoscon RCP firmware. Auto-detection is available.";
  const changed = saved && JSON.stringify(readDraft()) !== JSON.stringify(saved);
  // Reconnect only the saved configuration, not an unsaved draft.
  reconnectButton.disabled = busy || !saved?.enabled || Boolean(changed);
  refreshButton.disabled = busy || enumerating;
  saveButton.disabled = busy || managed;
  for (const name of ["profile", "port", "channel", "baudrate", "rtscts", "xonxoff", "enabled"]) {
    fields[name].disabled = managed;
  }
}

function readDraft() {
  return {
    profile: fields.profile.value,
    port: fields.port.value || null,
    channel: Number(fields.channel.value),
    baudrate: Number(fields.baudrate.value),
    rtscts: fields.rtscts.checked,
    xonxoff: fields.xonxoff.checked,
    enabled: fields.enabled.checked,
  };
}

function populate(settings) {
  fields.profile.value = settings.profile;
  fields.channel.value = settings.channel;
  fields.baudrate.value = settings.baudrate;
  fields.rtscts.checked = settings.rtscts;
  fields.xonxoff.checked = settings.xonxoff;
  fields.enabled.checked = settings.enabled;
  saved = {
    profile: settings.profile,
    port: settings.port ?? null,
    channel: settings.channel,
    baudrate: settings.baudrate,
    rtscts: settings.rtscts,
    xonxoff: settings.xonxoff,
    enabled: settings.enabled,
  };
  renderDevices(saved.port);
}

async function refreshDevices() {
  if (enumerating) return;
  enumerating = true;
  updateControls();
  try {
    devices = await getSerialDevices();
    renderDevices(fields.port.value);
  } catch (error) {
    deviceHint.textContent = `Device enumeration failed: ${errorMessage(error)}`;
  } finally {
    enumerating = false;
    updateControls();
  }
}

fields.profile.addEventListener("change", () => {
  const profile = selectedProfile();
  if (profile) {
    // Change the transport defaults with the profile. Keep the chosen USB path.
    fields.baudrate.value = profile.baudrate;
    fields.rtscts.checked = false;
    fields.xonxoff.checked = false;
  }
  renderDevices(fields.port.value);
});
form.addEventListener("input", updateControls);
form.addEventListener("change", updateControls);
refreshButton.addEventListener("click", refreshDevices);

form.addEventListener("submit", async (event) => {
  event.preventDefault();
  if (managed) return;
  busy = true;
  updateControls();
  const draft = readDraft();
  fieldset.disabled = true;
  feedback("Applying radio settings…");
  try {
    const settings = await saveRadioSettings(draft);
    populate(settings);
    feedback(settings.enabled
      ? "Settings saved. Waiting for the radio to connect."
      : "Settings saved. Radio disabled.");
  } catch (error) {
    feedback(errorMessage(error), true);
  } finally {
    busy = false;
    fieldset.disabled = false;
    updateControls();
  }
});

reconnectButton.addEventListener("click", async () => {
  busy = true;
  updateControls();
  try {
    await reconnectRadio();
    feedback(managed ? "Reconnect requested. Radio settings are managed externally."
      : "Reconnect requested. See the connection status above.");
  } catch (error) {
    feedback(errorMessage(error), true);
  } finally {
    busy = false;
    updateControls();
  }
});

async function initialize() {
  try {
    const [profileList, settings, status] = await Promise.all([getRadioProfiles(), getRadioSettings(), getStatus()]);
    managed = status.radio_settings_managed === true;
    profiles = profileList;
    fields.profile.replaceChildren(...profiles.map((profile) => option(profile.name, profile.label)));
    populate(settings);
    fieldset.disabled = false;
    await refreshDevices();
    if (managed) feedback("Radio settings are managed externally. Use the Home Assistant app configuration to make changes.");
  } catch (error) {
    feedback(`Unable to load radio settings: ${errorMessage(error)}. Reload this page to retry.`, true);
  }
}
initialize();
