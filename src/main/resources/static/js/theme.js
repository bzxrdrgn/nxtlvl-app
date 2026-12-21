// Light / dark mode: remembers the choice; until one is made it follows the device setting.
// Loaded in <head> so the page never flashes the wrong theme. Also: "/" jumps to the search box.
(function () {
    var root = document.documentElement;
    function system() { return window.matchMedia && matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light'; }
    function saved() { try { return localStorage.getItem('theme'); } catch (e) { return null; } }
    function apply(t) { root.setAttribute('data-theme', t); }
    apply(saved() || system());
    if (window.matchMedia) matchMedia('(prefers-color-scheme: dark)').addEventListener('change', function () { if (!saved()) apply(system()); });

    document.addEventListener('click', function (e) {
        var b = e.target.closest('[data-theme-toggle]');
        if (!b) return;
        var next = root.getAttribute('data-theme') === 'dark' ? 'light' : 'dark';
        try { localStorage.setItem('theme', next); } catch (err) {}
        apply(next);
    });
    document.addEventListener('keydown', function (e) {
        if (e.key !== '/' || e.ctrlKey || e.metaKey || e.altKey) return;
        var t = e.target.tagName;
        if (t === 'INPUT' || t === 'TEXTAREA' || t === 'SELECT' || e.target.isContentEditable) return;
        var box = document.querySelector('.tools input[type=search]');
        if (box) { e.preventDefault(); box.focus(); }
    });
})();
