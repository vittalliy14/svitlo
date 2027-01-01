// Hides the bottom promotion bar of neptun.in.ua (subscribe, support, app stores).
// The bar is found by its captions, so it does not depend on the site's class names.
(function () {
  if (window.xsvitloHide) return;
  window.xsvitloHide = true;
  var captions = ['Підтримати', 'Google Play', 'App Store', 'Підписатись'];
  var hidden = null, waiting = false;

  function hide() {
    waiting = false;
    if (hidden && hidden.isConnected && hidden.style.display === 'none') return;
    var found = captions.map(function (text) {
      var all = document.body.querySelectorAll('a,button,span,div,p');
      for (var i = 0; i < all.length; i++) {
        if (all[i].textContent.trim() === text && all[i].getClientRects().length) return all[i];
      }
      return null;
    }).filter(Boolean);
    // One caption alone may belong to a menu; the bar shows several together.
    if (found.length < 2) return;
    var bar = found[0];
    while (bar && !found.every(function (e) { return bar.contains(e); })) bar = bar.parentElement;
    // Never hide a large part of the page.
    var limit = window.innerHeight * 0.35;
    if (!bar || bar === document.body || bar.offsetHeight > limit) return;
    while (bar.parentElement && bar.parentElement !== document.body &&
           bar.parentElement.offsetHeight <= bar.offsetHeight + 24) bar = bar.parentElement;
    bar.style.setProperty('display', 'none', 'important');
    hidden = bar;
    // Lets the map take the freed space.
    window.dispatchEvent(new Event('resize'));
  }

  new MutationObserver(function () {
    if (!waiting) { waiting = true; setTimeout(hide, 500); }
  }).observe(document.body, { childList: true, subtree: true });
  hide();
})();
