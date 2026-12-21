package com.lmscrm.web;

import com.lmscrm.domain.StoredFile;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.nio.charset.StandardCharsets;

public final class Downloads {
    private Downloads() {}

    public static ResponseEntity<Resource> of(StoredFile m, Resource file) {
        MediaType type;
        try {
            type = m.getContentType() == null ? MediaType.APPLICATION_OCTET_STREAM : MediaType.parseMediaType(m.getContentType());
        } catch (Exception e) {
            type = MediaType.APPLICATION_OCTET_STREAM;
        }
        return ResponseEntity.ok()
                .contentType(type)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(m.getOriginalFileName() == null ? "material" : m.getOriginalFileName(), StandardCharsets.UTF_8)
                        .build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(file);
    }
}
