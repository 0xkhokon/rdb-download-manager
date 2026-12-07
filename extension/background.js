// Download Manager Helper - background service worker (Manifest V3).
// The content script cannot reliably fetch http://127.0.0.1:8765 from an
// https page (mixed content / CORS), so it sends a message here and this
// service worker - which has the host permission - talks to the app.
// Nothing is sent anywhere except localhost on this PC.

chrome.runtime.onMessage.addListener((msg, _sender, sendResponse) => {
  if (msg && msg.type === "DM_SEND_URL") {
    fetch("http://127.0.0.1:8765/add", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ url: msg.url || "", video_url: msg.videoUrl || "" })
    })
      .then((r) => r.json().catch(() => ({ ok: r.ok })))
      .then((data) => sendResponse({ ok: !!data.ok, error: data.error || "" }))
      .catch(() => sendResponse({
        ok: false,
        error: "Download Manager app is not running. Open the app first, then try again."
      }));
    return true; // keep the channel open for the async reply
  }
  return false;
});
