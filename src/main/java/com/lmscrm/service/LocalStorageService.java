package com.lmscrm.service;

import com.lmscrm.domain.StoredFile;
import com.lmscrm.web.Downloads;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** Stores uploaded files on local disk. Used on your laptop; files are lost on hosts with a temporary disk (like Vercel). */
public class LocalStorageService implements StorageService {

    private final Path root;

    public LocalStorageService(String location) {
        this.root = Path.of(location).toAbsolutePath().normalize();
        try {
            Files.createDirectories(root);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot create storage folder " + root, e);
        }
    }

    @Override
    public String store(MultipartFile file) {
        if (file == null || file.isEmpty()) throw new IllegalArgumentException("Please choose a file to upload.");
        String stored = StorageService.newStoredName(file.getOriginalFilename());
        try (InputStream in = file.getInputStream()) {
            Files.copy(in, resolve(stored), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not save file", e);
        }
        return stored;
    }

    @Override
    public ResponseEntity<?> download(StoredFile m) {
        try {
            Resource r = new UrlResource(resolve(m.getStoredFileName()).toUri());
            if (!r.exists()) throw new NotFoundException("File");
            return Downloads.of(m, r);
        } catch (MalformedURLException e) {
            throw new NotFoundException("File");
        }
    }

    @Override
    public void delete(String storedName) {
        try {
            Files.deleteIfExists(resolve(storedName));
        } catch (IOException ignored) {
            // A missing file should not block deleting its database row.
        }
    }

    private Path resolve(String storedName) {
        Path p = root.resolve(storedName).normalize();
        if (!p.startsWith(root)) throw new IllegalArgumentException("Bad file path");
        return p;
    }
}
