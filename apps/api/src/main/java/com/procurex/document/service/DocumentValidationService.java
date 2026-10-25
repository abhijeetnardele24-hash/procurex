package com.procurex.document.service;

import com.procurex.common.error.ApiException;
import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import org.apache.tika.Tika;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class DocumentValidationService {

    public static final long MAX_FILE_SIZE = 10 * 1024 * 1024; // 10MB limit (FR-DOC-001)

    private static final Set<String> PROHIBITED_EXTENSIONS = Set.of(
            "exe", "bat", "cmd", "sh", "vbs", "js", "jar", "msi", "dll",
            "scr", "com", "pif", "app", "elf", "ps1", "vbe", "wsf", "wsh", "hta"
    );

    private static final Set<String> ALLOWED_MIME_TYPES = Set.of(
            "application/pdf",
            "image/png",
            "image/jpeg",
            "text/plain",
            "text/csv",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/vnd.ms-excel",
            "application/msword",
            "application/zip"
    );

    // Magic byte signatures
    private static final byte[] MAGIC_PDF = { 0x25, 0x50, 0x44, 0x46 }; // %PDF
    private static final byte[] MAGIC_PNG = { (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A };
    private static final byte[] MAGIC_JPEG = { (byte) 0xFF, (byte) 0xD8, (byte) 0xFF };
    private static final byte[] MAGIC_ZIP = { 0x50, 0x4B, 0x03, 0x04 }; // PK.. (DOCX, XLSX, ZIP)
    private static final byte[] MAGIC_MZ_EXE = { 0x4D, 0x5A }; // MZ (Windows EXE/DLL)
    private static final byte[] MAGIC_ELF_EXE = { 0x7F, 0x45, 0x4C, 0x46 }; // .ELF (Linux executable)

    private final Tika tika = new Tika();

    public String validateAndDetectContentType(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "File is empty or missing");
        }

        // 1. Enforce 10MB file size limit (FR-DOC-001)
        if (file.getSize() > MAX_FILE_SIZE) {
            throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "File size (" + file.getSize() + " bytes) exceeds 10MB limit");
        }

        String originalFilename = file.getOriginalFilename() != null ? file.getOriginalFilename() : "unknown";
        String extension = getFileExtension(originalFilename);

        // 2. Reject prohibited/executable extensions (FR-DOC-001)
        if (PROHIBITED_EXTENSIONS.contains(extension)) {
            throw new ApiException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Prohibited file extension: ." + extension);
        }

        // 3. Inspect magic bytes directly
        try (InputStream is = new BufferedInputStream(file.getInputStream())) {
            byte[] header = new byte[16];
            int read = is.read(header);
            if (read >= 2) {
                // Reject Windows executable
                if (matchesSignature(header, MAGIC_MZ_EXE)) {
                    throw new ApiException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Executable files (MZ header) are strictly prohibited");
                }
            }
            if (read >= 4) {
                // Reject Linux executable
                if (matchesSignature(header, MAGIC_ELF_EXE)) {
                    throw new ApiException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Executable files (ELF header) are strictly prohibited");
                }
            }
        } catch (IOException e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to read file stream for inspection");
        }

        // 4. Use Apache Tika for content inspection
        String detectedMime;
        try (InputStream is = new BufferedInputStream(file.getInputStream())) {
            detectedMime = tika.detect(is, originalFilename);
        } catch (IOException e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to inspect file MIME type");
        }

        if (detectedMime.contains("dosexec") || detectedMime.contains("executable") || detectedMime.contains("x-sh")) {
            throw new ApiException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Executable content detected by signature inspection: " + detectedMime);
        }

        // Verify detected MIME is in allowed set or matches safe types
        boolean allowed = ALLOWED_MIME_TYPES.contains(detectedMime)
                || detectedMime.startsWith("image/")
                || detectedMime.startsWith("text/");

        if (!allowed) {
            throw new ApiException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Unsupported file format: " + detectedMime);
        }

        return detectedMime;
    }

    private boolean matchesSignature(byte[] data, byte[] magic) {
        if (data.length < magic.length) return false;
        for (int i = 0; i < magic.length; i++) {
            if (data[i] != magic[i]) return false;
        }
        return true;
    }

    private String getFileExtension(String filename) {
        int dotIdx = filename.lastIndexOf('.');
        if (dotIdx == -1 || dotIdx == filename.length() - 1) {
            return "";
        }
        return filename.substring(dotIdx + 1).toLowerCase(Locale.ROOT);
    }
}
