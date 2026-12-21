// Trello-style drag and drop for the sales board. Dropping a card in another column saves the new stage
// right away; if saving fails the card goes back. The menu on each card still works without JavaScript.
(function () {
    var board = document.getElementById('board');
    if (!board) return;
    var csrf = board.querySelector('input[name=_csrf]').value;
    var dragged = null, from = null;

    function cardsOf(col) { return col.querySelector('.cards'); }
    function refresh(col) {
        var n = cardsOf(col).querySelectorAll('.lead').length;
        col.querySelector('.count').textContent = n;
        var empty = col.querySelector('.empty');
        if (!empty) { empty = document.createElement('div'); empty.className = 'empty'; empty.textContent = 'Drop a card here'; col.appendChild(empty); }
        empty.style.display = n ? 'none' : '';
    }
    function placeBefore(list, y) {
        var cards = Array.prototype.slice.call(list.querySelectorAll('.lead:not(.dragging)'));
        for (var i = 0; i < cards.length; i++) {
            var r = cards[i].getBoundingClientRect();
            if (y < r.top + r.height / 2) return cards[i];
        }
        return null;
    }

    board.querySelectorAll('.lead').forEach(function (card) {
        card.addEventListener('dragstart', function (e) {
            dragged = card; from = card.closest('.col');
            card.classList.add('dragging');
            e.dataTransfer.effectAllowed = 'move';
            e.dataTransfer.setData('text/plain', card.dataset.id);
        });
        card.addEventListener('dragend', function () {
            card.classList.remove('dragging');
            board.querySelectorAll('.col.over').forEach(function (c) { c.classList.remove('over'); });
        });
    });

    board.querySelectorAll('.col').forEach(function (col) {
        col.addEventListener('dragover', function (e) {
            if (!dragged) return;
            e.preventDefault();
            col.classList.add('over');
            var list = cardsOf(col), before = placeBefore(list, e.clientY);
            if (before) list.insertBefore(dragged, before); else list.appendChild(dragged);
            refresh(col); if (from && from !== col) refresh(from);
        });
        col.addEventListener('dragleave', function (e) {
            if (!col.contains(e.relatedTarget)) col.classList.remove('over');
        });
        col.addEventListener('drop', function (e) {
            e.preventDefault();
            col.classList.remove('over');
            if (!dragged) return;
            var card = dragged, source = from, stage = col.dataset.stage;
            dragged = null;
            if (source === col) return; // only the order changed
            var body = new URLSearchParams({ stage: stage, _csrf: csrf });
            fetch(board.dataset.url + card.dataset.id + '/stage', {
                method: 'POST', body: body, credentials: 'same-origin', headers: { 'X-Requested-With': 'fetch' }
            }).then(function (r) {
                if (!r.ok) throw new Error(r.status);
                return r.json();
            }).then(function (res) {
                var select = card.querySelector('select[name=stage]');
                if (select) select.value = stage;
                var signup = card.querySelector('.signup');
                if (stage === 'SIGNED' && res.signed && !signup) {
                    signup = document.createElement('div'); signup.className = 'signup'; signup.style.marginTop = '8px';
                    var a = document.createElement('a'); a.className = 'btn sm'; a.textContent = 'Create student account';
                    a.href = board.dataset.url.replace(/leads\/$/, 'students/new?fromLead=') + card.dataset.id;
                    signup.appendChild(a); card.insertBefore(signup, card.querySelector('form'));
                } else if (stage !== 'SIGNED' && signup) signup.remove();
            }).catch(function () {
                cardsOf(source).appendChild(card); refresh(source); refresh(col);
                var msg = document.createElement('div'); msg.className = 'flash err';
                msg.textContent = 'Could not move the card. Please try again.';
                board.parentNode.insertBefore(msg, board);
            });
        });
    });
})();
