// Ribbon of tabs: shows one dashboard section at a time. Remembers the choice in the URL hash.
(function () {
    var tabs = document.querySelectorAll('.ribbon [data-tab]');
    var panels = document.querySelectorAll('[data-panel]');
    function show(name) {
        tabs.forEach(function (t) { t.setAttribute('aria-selected', String(t.dataset.tab === name)); });
        panels.forEach(function (p) { p.hidden = p.dataset.panel !== name; });
        // Keep the open tab when moving to another period.
        document.querySelectorAll('.periodbar a').forEach(function (a) { a.hash = name; });
    }
    tabs.forEach(function (t) {
        t.addEventListener('click', function () {
            history.replaceState(null, '', '#' + t.dataset.tab);
            show(t.dataset.tab);
        });
    });
    if (!tabs.length) return;
    var start = location.hash.slice(1);
    show(Array.prototype.some.call(tabs, function (t) { return t.dataset.tab === start; }) ? start : tabs[0].dataset.tab);
})();
