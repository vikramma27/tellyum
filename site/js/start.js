// Runs before the page is drawn: may this visitor see the moving scene? Without it the page is a calm one with still pictures.
(function () {
  var r = document.documentElement, ok = false;
  try {
    ok = !matchMedia('(prefers-reduced-motion: reduce)').matches && location.search !== '?still' && !(navigator.connection && navigator.connection.saveData);
    if (ok) { var g = document.createElement('canvas').getContext('webgl2', { failIfMajorPerformanceCaveat: true }); ok = !!g; if (g) { var x = g.getExtension('WEBGL_lose_context'); if (x) x.loseContext(); } }
  } catch (e) { ok = false; }
  if (ok) r.classList.add('live');
})();
