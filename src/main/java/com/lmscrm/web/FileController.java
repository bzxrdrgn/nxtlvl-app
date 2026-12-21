package com.lmscrm.web;

import com.lmscrm.service.StorageService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Direct uploads (production): the browser asks for a short-lived signed link, PUTs the file straight to object
 * storage, then submits its form with the stored name instead of the file. See static/js/direct-upload.js.
 */
@RestController
public class FileController {

    private final StorageService storage;

    public FileController(StorageService storage) { this.storage = storage; }

    @PostMapping(value = "/files/presign", produces = "application/json")
    public Map<String, String> presign(@RequestParam String fileName, @RequestParam(required = false) String contentType) {
        StorageService.DirectUpload up = storage.prepareDirectUpload(fileName, contentType);
        return Map.of("storedName", up.storedName(), "uploadUrl", up.uploadUrl());
    }
}
