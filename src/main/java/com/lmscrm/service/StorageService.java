package com.lmscrm.service;

import com.lmscrm.domain.StoredFile;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;

/** Keeps the bytes of uploaded learning materials. See LocalStorageService and S3StorageService. */
public interface StorageService {

    /** Saves an uploaded file and returns its new stored name. */
    String store(MultipartFile file);

    void delete(String storedName);

    /** Sends the file to the browser: streamed from disk, or a redirect to a short-lived signed link. */
    ResponseEntity<?> download(StoredFile m);

    /** True when the browser uploads straight to object storage instead of through the app. */
    default boolean directUpload() { return false; }

    /** Reserves a stored name and returns a short-lived URL that the browser can PUT the file to. */
    default DirectUpload prepareDirectUpload(String originalFileName, String contentType) {
        throw new UnsupportedOperationException("Direct uploads are not enabled");
    }

    /** Size in bytes of a file the browser uploaded directly, or -1 if it isn't there. */
    default long sizeOf(String storedName) {
        throw new UnsupportedOperationException("Direct uploads are not enabled");
    }

    record DirectUpload(String storedName, String uploadUrl) {}

    /** Random stored name that keeps only a safe extension, so user-supplied names never reach the storage layer. */
    static String newStoredName(String originalFileName) {
        String ext = org.springframework.util.StringUtils.getFilenameExtension(originalFileName);
        String clean = ext == null ? "" : ext.replaceAll("[^A-Za-z0-9]", "");
        if (clean.length() > 10) clean = clean.substring(0, 10);
        return java.util.UUID.randomUUID() + (clean.isEmpty() ? "" : "." + clean);
    }

    /** Stored names are always UUID-based; anything else is rejected before it touches storage. */
    static boolean isValidStoredName(String storedName) {
        return storedName != null && storedName.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}(\\.[A-Za-z0-9]{1,10})?");
    }
}
