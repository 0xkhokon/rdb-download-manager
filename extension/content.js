// Download Manager Helper - content script for YouTube + Facebook.
// Shows a small floating "Download" button near each video on the page.
// Clicking it sends the page URL (and a direct video link when the page
// already exposes one) to the app on http://127.0.0.1:8765 via the
// background service worker. No data is sent to any remote server.

(function () {
  "use strict";

  var BUTTON_CLASS = "dm-helper-btn";
  var TOAST_ID = "dm-helper-toast";

  function showToast(text, isError) {
    var old = document.getElementById(TOAST_ID);
    if (old) old.remove();
    var toast = document.createElement("div");
    toast.id = TOAST_ID;
    toast.textContent = text;
    if (isError) toast.classList.add("dm-error");
    document.body.appendChild(toast);
    setTimeout(function () { toast.remove(); }, 3500);
  }

  function sendToApp(pageUrl, videoUrl, button) {
    if (button) { button.disabled = true; button.textContent = "..."; }
    chrome.runtime.sendMessage(
      { type: "DM_SEND_URL", url: pageUrl, videoUrl: videoUrl || "" },
      function (res) {
        if (button) { button.disabled = false; button.textContent = "⬇ Download"; }
        if (res && res.ok) {
          showToast("Sent to Download Manager / ডাউনলোড ম্যানেজারে পাঠানো হয়েছে", false);
        } else {
          showToast((res && res.error) || "App is not running / অ্যাপ চালু নেই", true);
        }
      }
    );
  }

  function makeButton(pageUrl, getVideoUrl) {
    var btn = document.createElement("button");
    btn.type = "button";
    btn.className = BUTTON_CLASS;
    btn.textContent = "⬇ Download";
    btn.title = "Send this video to Download Manager";
    btn.addEventListener("click", function (e) {
      e.preventDefault();
      e.stopPropagation();
      // Read the direct link at click time: it can change as you seek.
      var videoUrl = "";
      try { videoUrl = getVideoUrl ? getVideoUrl() : ""; } catch (err) { videoUrl = ""; }
      sendToApp(pageUrl, videoUrl, btn);
    });
    return btn;
  }

  function directVideoSrc(video) {
    // A direct mp4 the page already exposed (common on Facebook).
    var src = video.currentSrc || video.src || "";
    if (src && /\.(mp4|webm|mov)(\?|$)/i.test(src)) return src;
    var source = video.querySelector("source");
    if (source && source.src && /\.(mp4|webm|mov)(\?|$)/i.test(source.src)) return source.src;
    return "";
  }

  function attachToVideo(video) {
    if (!video || video.dataset.dmAttached) return;
    video.dataset.dmAttached = "1";
    // Place the button on the video's container, or on the page player.
    var container = video.closest("div") || video.parentElement;
    if (!container) return;
    if (container.querySelector(":scope > ." + BUTTON_CLASS)) return;
    var btn = makeButton(window.location.href, function () { return directVideoSrc(video); });
    container.style.position = container.style.position || "relative";
    container.appendChild(btn);
  }

  function scan() {
    var videos = document.querySelectorAll("video");
    videos.forEach(function (video) {
      // Skip tiny/preview videos (stories, hover previews).
      if (video.videoWidth && video.videoWidth < 120) return;
      if (video.clientWidth && video.clientWidth < 120) return;
      attachToVideo(video);
    });
    // YouTube watch page: if no button appeared yet, put one on the player.
    if (window.location.hostname.indexOf("youtube.com") !== -1) {
      var player = document.getElementById("movie_player");
      if (player && !player.querySelector(":scope > ." + BUTTON_CLASS)) {
        var btn = makeButton(window.location.href, function () { return ""; });
        btn.classList.add("dm-youtube");
        player.appendChild(btn);
      }
    }
  }

  // YouTube/Facebook are single-page apps: the video changes without a
  // full page reload, so re-scan on DOM changes (throttled).
  var scheduled = false;
  function scheduleScan() {
    if (scheduled) return;
    scheduled = true;
    setTimeout(function () { scheduled = false; scan(); }, 800);
  }

  var observer = new MutationObserver(scheduleScan);
  observer.observe(document.documentElement, { childList: true, subtree: true });
  document.addEventListener("yt-navigate-finish", scheduleScan);
  window.addEventListener("popstate", scheduleScan);
  scan();
})();
