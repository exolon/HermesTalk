try {
  var savedScheme = localStorage.getItem('hermestalk_color_scheme');
  if (savedScheme === 'light' || savedScheme === 'dark') {
    var meta = document.querySelector('meta[name="color-scheme"]');
    if (meta) meta.content = savedScheme;
  }
} catch (_e) {
  // Ignore storage restrictions
}
