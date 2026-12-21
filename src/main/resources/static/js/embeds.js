// Embedded media in course content.
//  - YouTube: a thumbnail with a play button (.yt-play[data-yt]); clicking swaps in the player (youtube-nocookie),
//    so pages with many videos stay light and nothing loads from YouTube until a video is played.
//  - PDF: .pdfview[data-src] renders the file in the page with pdf.js, served from /vendor/pdfjs/ (no CDN).
//    The library loads only when a PDF scrolls into view, and each page renders when it is about to be seen.
(function () {
    function playYoutube(btn) {
        var id = btn.getAttribute('data-yt');
        if (!/^[A-Za-z0-9_-]{11}$/.test(id)) return;
        var f = document.createElement('iframe');
        f.src = 'https://www.youtube-nocookie.com/embed/' + id + '?autoplay=1&rel=0';
        f.title = btn.getAttribute('aria-label') || 'YouTube video';
        f.allow = 'accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture';
        f.allowFullscreen = true;
        btn.replaceWith(f);
        f.focus();
    }

    document.addEventListener('click', function (e) {
        var btn = e.target.closest && e.target.closest('.yt-play');
        if (btn) { e.preventDefault(); playYoutube(btn); }
    });

    var lib = null;
    function pdfjs(base) {
        if (!lib) lib = import(base + 'pdf.min.mjs').then(function (m) {
            m.GlobalWorkerOptions.workerSrc = base + 'pdf.worker.min.mjs';
            return m;
        });
        return lib;
    }

    function renderPdf(box) {
        var base = box.getAttribute('data-lib');
        var pages = box.querySelector('.pdf-pages');
        var status = box.querySelector('.pdf-status');
        pdfjs(base).then(function (m) {
            return m.getDocument({
                url: box.getAttribute('data-src'),
                disableRange: true, disableStream: true, disableAutoFetch: true,
                cMapUrl: base + 'cmaps/', cMapPacked: true,
                standardFontDataUrl: base + 'standard_fonts/', wasmUrl: base + 'wasm/', iccUrl: base + 'iccs/'
            }).promise;
        }).then(function (doc) {
            status.textContent = doc.numPages + (doc.numPages === 1 ? ' page' : ' pages');
            var seen = new IntersectionObserver(function (entries) {
                entries.forEach(function (en) {
                    if (!en.isIntersecting) return;
                    seen.unobserve(en.target);
                    drawPage(doc, en.target);
                });
            }, { root: pages, rootMargin: '600px 0px' });
            for (var n = 1; n <= doc.numPages; n++) {
                var slot = document.createElement('div');
                slot.className = 'pdf-page';
                slot.setAttribute('data-page', n);
                slot.style.aspectRatio = '1 / 1.414';
                pages.appendChild(slot);
                seen.observe(slot);
            }
        }).catch(function (err) {
            status.textContent = 'This PDF could not be shown here. Use the download link instead.';
            box.classList.add('pdf-failed');
            if (window.console) console.warn('PDF preview failed', err);
        });
    }

    function drawPage(doc, slot) {
        doc.getPage(+slot.getAttribute('data-page')).then(function (page) {
            var width = slot.clientWidth || 800;
            var unscaled = page.getViewport({ scale: 1 });
            var scale = width / unscaled.width;
            var ratio = window.devicePixelRatio || 1;
            var vp = page.getViewport({ scale: scale * ratio });
            var canvas = document.createElement('canvas');
            canvas.width = Math.floor(vp.width);
            canvas.height = Math.floor(vp.height);
            slot.style.aspectRatio = unscaled.width + ' / ' + unscaled.height;
            slot.appendChild(canvas);
            return page.render({ canvas: canvas, canvasContext: canvas.getContext('2d'), viewport: vp }).promise;
        });
    }

    function start() {
        var boxes = document.querySelectorAll('.pdfview[data-src]');
        if (!boxes.length) return;
        var watch = new IntersectionObserver(function (entries) {
            entries.forEach(function (en) {
                if (!en.isIntersecting) return;
                watch.unobserve(en.target);
                renderPdf(en.target);
            });
        }, { rootMargin: '300px 0px' });
        boxes.forEach(function (b) { watch.observe(b); });
        document.addEventListener('click', function (e) {
            var fs = e.target.closest && e.target.closest('.pdf-full');
            if (!fs) return;
            var box = fs.closest('.pdfview');
            if (document.fullscreenElement) document.exitFullscreen();
            else if (box.requestFullscreen) box.requestFullscreen();
        });
    }

    if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', start); else start();
})();
