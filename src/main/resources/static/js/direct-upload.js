// When files are kept in S3-compatible storage, the browser sends them straight to the bucket
// (Vercel caps request bodies at 4.5 MB), then tells the app the upload is done.
(function () {
    var form = document.getElementById('upload-form');
    if (!form || form.dataset.direct !== 'true') return;
    var status = document.getElementById('upload-status');
    var button = form.querySelector('button');

    function field(name) { var el = form.querySelector('[name="' + name + '"]'); return el ? el.value : ''; }

    function post(url, data) {
        var body = new URLSearchParams(data);
        body.append('_csrf', field('_csrf'));
        return fetch(url, { method: 'POST', body: body, credentials: 'same-origin' });
    }

    function put(url, file) {
        return new Promise(function (resolve, reject) {
            var xhr = new XMLHttpRequest();
            xhr.open('PUT', url);
            xhr.setRequestHeader('Content-Type', file.type || 'application/octet-stream');
            xhr.upload.onprogress = function (e) {
                if (e.lengthComputable) status.textContent = 'Uploading… ' + Math.round(100 * e.loaded / e.total) + '%';
            };
            xhr.onload = function () { xhr.status < 300 ? resolve() : reject(new Error('Storage answered ' + xhr.status)); };
            xhr.onerror = function () { reject(new Error('Could not reach file storage (check the bucket CORS settings)')); };
            xhr.send(file);
        });
    }

    form.addEventListener('submit', function (e) {
        e.preventDefault();
        var file = form.querySelector('input[type=file]').files[0];
        if (!file) return;
        button.disabled = true;
        status.textContent = 'Preparing upload…';
        var type = file.type || 'application/octet-stream';
        post(form.dataset.presign, { fileName: file.name, contentType: type })
            .then(function (r) { if (!r.ok) throw new Error('The app answered ' + r.status); return r.json(); })
            .then(function (up) {
                return put(up.uploadUrl, file).then(function () { return up.storedName; });
            })
            .then(function (storedName) {
                status.textContent = 'Saving…';
                var done = document.createElement('form');
                done.method = 'post';
                done.action = form.dataset.complete;
                var values = { storedName: storedName, fileName: file.name, contentType: type,
                               title: field('title'), description: field('description'), _csrf: field('_csrf') };
                Object.keys(values).forEach(function (k) {
                    var input = document.createElement('input');
                    input.type = 'hidden'; input.name = k; input.value = values[k];
                    done.appendChild(input);
                });
                document.body.appendChild(done);
                done.submit();
            })
            .catch(function (err) {
                status.textContent = 'Upload failed: ' + err.message;
                button.disabled = false;
            });
    });
})();
