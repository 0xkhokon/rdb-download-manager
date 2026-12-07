// Download Manager Helper - popup: send the current tab's URL to the app.
document.getElementById("send").addEventListener("click", function () {
  var status = document.getElementById("status");
  var btn = this;
  btn.disabled = true;
  status.textContent = "Sending...";
  status.className = "";
  chrome.tabs.query({ active: true, currentWindow: true }, function (tabs) {
    var url = tabs && tabs[0] ? tabs[0].url : "";
    if (!url) {
      status.textContent = "Could not read this tab's URL.";
      status.className = "error";
      btn.disabled = false;
      return;
    }
    chrome.runtime.sendMessage({ type: "DM_SEND_URL", url: url, videoUrl: "" }, function (res) {
      btn.disabled = false;
      if (res && res.ok) {
        status.textContent = "Sent! Check the Download Manager app.";
        status.className = "ok";
      } else {
        status.textContent = (res && res.error) || "App is not running. Open the app first.";
        status.className = "error";
      }
    });
  });
});
