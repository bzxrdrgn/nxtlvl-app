// Filters a key-figures list by group (chips) and by text (search box). Remembers the group in the URL hash.
(function () {
    document.querySelectorAll('.figlist').forEach(function (box) {
        var chips = box.querySelectorAll('.chips button');
        var search = box.querySelector('.chips input');
        var rows = box.querySelectorAll('tr[data-group]');
        var none = box.querySelector('tr.none');
        var group = '';
        function apply() {
            var q = (search.value || '').trim().toLowerCase();
            var shown = 0;
            rows.forEach(function (r) {
                var ok = (!group || r.dataset.group === group) && (!q || r.textContent.toLowerCase().indexOf(q) >= 0);
                r.classList.toggle('hidden', !ok);
                if (ok) shown++;
            });
            none.classList.toggle('hidden', shown > 0);
            chips.forEach(function (c) { c.classList.toggle('on', c.dataset.group === group); });
        }
        chips.forEach(function (c) {
            c.addEventListener('click', function () {
                group = c.dataset.group;
                history.replaceState(null, '', group ? '#' + encodeURIComponent(group) : location.pathname + location.search);
                apply();
            });
        });
        search.addEventListener('input', apply);
        var fromHash = decodeURIComponent(location.hash.slice(1));
        chips.forEach(function (c) { if (c.dataset.group && c.dataset.group === fromHash) group = fromHash; });
        apply();
    });
})();
