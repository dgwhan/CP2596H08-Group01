package com.example.logistics.accountant.service;

import com.example.logistics.accountant.exception.ArBillingException;
import com.example.logistics.sender.service.DocumentStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ArDocumentServiceTest {
    @TempDir Path directory;

    private ArDocumentService documents() {
        return new ArDocumentService(new DocumentStore(directory.toString()), null, null);
    }

    private MockMultipartFile pdf() {
        return new MockMultipartFile("file", "receipt.pdf", "application/pdf", "%PDF-1.4".getBytes());
    }

    @Test
    void passesStoredNameToOperation() {
        String name = documents().withDocument(pdf(), true, value -> value);
        assertTrue(Files.exists(directory.resolve(name)));
    }

    @Test
    void removesUploadWhenOperationFails() throws IOException {
        assertThrows(ArBillingException.class, () -> documents().withDocument(pdf(), true, name -> {
            throw new ArBillingException("Invalid adjustment");
        }));
        try (var files = Files.list(directory)) {
            assertEquals(List.of(), files.toList());
        }
    }

    @Test
    void requiresAdjustmentDocumentButAllowsOptionalPaymentDocument() {
        assertThrows(ArBillingException.class, () -> documents().withDocument(null, true, name -> name));
        assertEquals("no document", documents().withDocument(null, false, name -> "no document"));
    }
}
