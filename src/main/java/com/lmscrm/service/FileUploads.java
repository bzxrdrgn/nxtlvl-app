package com.lmscrm.service;

import com.lmscrm.repository.MaterialRepository;
import com.lmscrm.repository.SubmissionRepository;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * Accepts a file from a form, whichever way it arrived: as a normal upload through the app (local disk),
 * or straight from the browser to object storage (production), in which case the form only sends its stored name.
 */
@Service
public class FileUploads {

    public record Upload(String storedName, String originalName, String contentType, long size) {}

    private final StorageService storage;
    private final MaterialRepository materials;
    private final SubmissionRepository submissions;

    public FileUploads(StorageService storage, MaterialRepository materials, SubmissionRepository submissions) {
        this.storage = storage;
        this.materials = materials;
        this.submissions = submissions;
    }

    /** Returns null when the form carried no file. */
    public Upload accept(MultipartFile file, String storedName, String fileName, String contentType) {
        if (storedName != null && !storedName.isBlank()) {
            if (!StorageService.isValidStoredName(storedName)
                    || materials.existsByStoredFileName(storedName) || submissions.existsByStoredFileName(storedName))
                throw new IllegalArgumentException("Upload failed, please try again.");
            long size = storage.sizeOf(storedName);
            if (size < 0) throw new IllegalArgumentException("The file did not finish uploading, please try again.");
            String type = contentType == null || contentType.isBlank() ? "application/octet-stream" : contentType;
            return new Upload(storedName, clean(fileName), type, size);
        }
        if (file == null || file.isEmpty()) return null;
        String stored = storage.store(file);
        return new Upload(stored, clean(file.getOriginalFilename()), file.getContentType(), file.getSize());
    }

    private static String clean(String name) {
        if (name == null || name.isBlank()) return "file";
        String base = name.replace('\\', '/');
        base = base.substring(base.lastIndexOf('/') + 1);
        return base.length() > 200 ? base.substring(base.length() - 200) : base;
    }
}
