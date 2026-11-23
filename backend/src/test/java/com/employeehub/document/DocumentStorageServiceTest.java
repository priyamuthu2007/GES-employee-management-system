package com.employeehub.document;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class DocumentStorageServiceTest {
    @TempDir Path temporaryDirectory;

    @Test
    void storesPdfWithOpaqueKeyOutsidePublicWebRoot() throws IOException {
        DocumentStorageService storage = new DocumentStorageService(temporaryDirectory.toString());
        byte[] pdf = "%PDF-1.7\nbody".getBytes(java.nio.charset.StandardCharsets.US_ASCII);

        var stored = storage.store(new MockMultipartFile("file", "certificate.pdf", "application/pdf", pdf));

        assertEquals("pdf", stored.extension());
        assertNotEquals("certificate.pdf", stored.key());
        assertTrue(Files.exists(storage.resolve(stored.key())));
        assertArrayEquals(pdf, Files.readAllBytes(storage.resolve(stored.key())));
    }

    @Test
    void rejectsUnsupportedExtensionAndMismatchedFileSignature() throws IOException {
        DocumentStorageService storage = new DocumentStorageService(temporaryDirectory.toString());

        assertThrows(IllegalArgumentException.class, () -> storage.store(
                new MockMultipartFile("file", "script.html", "text/html", "<script/>".getBytes())));
        assertThrows(IllegalArgumentException.class, () -> storage.store(
                new MockMultipartFile("file", "fake.pdf", "application/pdf", "not a pdf".getBytes())));
    }

    @Test
    void profilePhotosRejectPdfEvenWhenDocumentUploadsAcceptIt() throws IOException {
        DocumentStorageService storage = new DocumentStorageService(temporaryDirectory.toString());
        byte[] pdf = "%PDF-1.7\nbody".getBytes(java.nio.charset.StandardCharsets.US_ASCII);

        assertThrows(IllegalArgumentException.class, () -> storage.storeImage(
                new MockMultipartFile("file", "profile.pdf", "application/pdf", pdf)));
    }

    @Test
    void storedDocumentRemainsAccessibleAfterStorageServiceRestart() throws IOException {
        DocumentStorageService firstInstance = new DocumentStorageService(temporaryDirectory.toString());
        byte[] jpg = new byte[]{(byte) 0xff, (byte) 0xd8, (byte) 0xff, 1, 2, 3};

        var stored = firstInstance.store(new MockMultipartFile("file", "certificate.jpg", "image/jpeg", jpg));

        DocumentStorageService restartedInstance = new DocumentStorageService(temporaryDirectory.toString());
        assertArrayEquals(jpg, Files.readAllBytes(restartedInstance.resolve(stored.key())));
    }
}
