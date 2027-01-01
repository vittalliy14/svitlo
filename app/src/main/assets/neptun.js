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

// Turns on the site's "TV mode" once after the page loads, as if the user chose it in the tools menu.
(function () {
  if (window.xsvitloTv) return;
  window.xsvitloTv = true;
  var tries = 0, opened = 0;

  function visible(e) { return e.getClientRects().length > 0; }

  function tvItem() {
    var all = document.body.querySelectorAll('button,a,span,div,li,p');
    // From the end: the innermost element with the caption, so that the click reaches its handler.
    for (var i = all.length - 1; i >= 0; i--) {
      if (all[i].textContent.trim() === 'Режим ТВ' && visible(all[i])) return all[i];
    }
    return null;
  }

  // The "three dots" button: named as tools or more, else the lowest icon button on the right edge.
  function toolsButton() {
    var best = null, bottom = 0;
    var all = document.body.querySelectorAll('button,[role=button]');
    for (var i = 0; i < all.length; i++) {
      var e = all[i];
      if (!visible(e)) continue;
      var name = (e.getAttribute('aria-label') || '') + ' ' + (e.getAttribute('title') || '');
      if (/інструмент|більше|^ще\b|(^|\s)ще(\s|$)/i.test(name)) return e;
      var r = e.getBoundingClientRect();
      var onRight = r.left > window.innerWidth * 0.75 && r.top > window.innerHeight * 0.4 && r.width < 90;
      if (onRight && /^[\s.…⋯]*$/.test(e.textContent) && r.bottom > bottom) { best = e; bottom = r.bottom; }
    }
    return best;
  }

  // The app keeps the page covered until this is set.
  function ready() { setTimeout(function () { window.xsvitloReady = true; }, 800); }

  function step() {
    var item = tvItem();
    if (item) { item.click(); ready(); return; }
    // The menu did not offer TV mode: close it and stop rather than press other things.
    if (opened && ++opened > 4) {
      document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }));
      ready();
      return;
    }
    if (!opened) {
      var button = toolsButton();
      if (button) { opened = 1; button.click(); }
    }
    if (++tries < 20) setTimeout(step, 500);
    else ready();
  }

  // Gives the map and its buttons time to appear.
  setTimeout(step, 1500);
})();
