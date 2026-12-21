// When files are kept in S3-compatible storage (production), the browser sends them straight to the bucket
// (Vercel caps request bodies at 4.5 MB). Any form with class "upload-form" and data-direct="true":
// 1. asks the app for a signed upload link, 2. PUTs the file there, 3. submits the form with the stored name
// in place of the file. Without direct uploads the form posts the file normally.
(function () {
    function setup(form) {
        if (form.dataset.direct !== 'true') return;
        var status = form.querySelector('.upload-status');
        var button = form.querySelector('button');
        var input = form.querySelector('input[type=file]');
        function say(t) { if (status) status.textContent = t; }
        function csrf() { var el = form.querySelector('[name="_csrf"]'); return el ? el.value : ''; }
        function hidden(name, value) {
            var el = document.createElement('input');
            el.type = 'hidden'; el.name = name; el.value = value;
            form.appendChild(el);
        }
        function put(url, file) {
            return new Promise(function (resolve, reject) {
                var xhr = new XMLHttpRequest();
                xhr.open('PUT', url);
                xhr.setRequestHeader('Content-Type', file.type || 'application/octet-stream');
                xhr.upload.onprogress = function (e) {
                    if (e.lengthComputable) say('Uploading… ' + Math.round(100 * e.loaded / e.total) + '%');
                };
                xhr.onload = function () { xhr.status < 300 ? resolve() : reject(new Error('Storage answered ' + xhr.status)); };
                xhr.onerror = function () { reject(new Error('Could not reach file storage')); };
                xhr.send(file);
            });
        }
        form.addEventListener('submit', function (e) {
            var file = input && input.files[0];
            if (!file) return; // nothing to upload: submit as usual
            e.preventDefault();
            if (button) button.disabled = true;
            say('Preparing upload…');
            var type = file.type || 'application/octet-stream';
            var body = new URLSearchParams({ fileName: file.name, contentType: type, _csrf: csrf() });
            fetch(form.dataset.presign, { method: 'POST', body: body, credentials: 'same-origin' })
                .then(function (r) { if (!r.ok) throw new Error('The app answered ' + r.status); return r.json(); })
                .then(function (up) { return put(up.uploadUrl, file).then(function () { return up.storedName; }); })
                .then(function (storedName) {
                    say('Saving…');
                    hidden('storedName', storedName);
                    hidden('fileName', file.name);
                    hidden('contentType', type);
                    input.disabled = true; // don't send the bytes through the app
                    form.submit();
                })
                .catch(function (err) {
                    say('Upload failed: ' + err.message);
                    if (button) button.disabled = false;
                });
        });
    }
    document.querySelectorAll('form.upload-form').forEach(setup);
})();
