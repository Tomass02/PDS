package sk.uniza.veterina.controller;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URLConnection;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

final class StoredFileResponse {
    private static final Set<String> INLINE_IMAGES = Set.of(
            "image/png", "image/jpeg", "image/gif", "image/webp", "image/bmp");

    private StoredFileResponse() {}

    static ResponseEntity<byte[]> open(byte[] data, String name, boolean allowPdf) throws IOException {
        if (data == null || data.length == 0) {
            return ResponseEntity.notFound().build();
        }

        String type = URLConnection.guessContentTypeFromStream(new ByteArrayInputStream(data));
        if (data.length >= 12 && new String(data, 0, 4, StandardCharsets.US_ASCII).equals("RIFF")
                && new String(data, 8, 4, StandardCharsets.US_ASCII).equals("WEBP")) {
            type = "image/webp";
        }
        if (allowPdf && data.length >= 5
                && new String(data, 0, 5, StandardCharsets.US_ASCII).equals("%PDF-")) {
            type = MediaType.APPLICATION_PDF_VALUE;
        }

        boolean inline = type != null && (INLINE_IMAGES.contains(type)
                || (allowPdf && MediaType.APPLICATION_PDF_VALUE.equals(type)));
        String extension = inline ? type.substring(type.indexOf('/') + 1) : "bin";
        ContentDisposition disposition = (inline ? ContentDisposition.inline() : ContentDisposition.attachment())
                .filename(name + "." + extension)
                .build();
        return ResponseEntity.ok()
                .contentType(inline ? MediaType.parseMediaType(type) : MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
                .body(data);
    }
}
