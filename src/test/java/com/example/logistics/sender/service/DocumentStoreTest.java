package com.example.logistics.sender.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DocumentStoreTest {
    @TempDir Path dir;

    @Test
    void acceptsRealDocumentsAndRefusesRenamedFiles() {
        DocumentStore store = new DocumentStore(dir.toString());

        assertThat(store.open(store.save(file("a.PDF", "%PDF-1.7".getBytes()))).getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(store.save(file("a.jpg", new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 1}))).endsWith(".jpg");

        assertThatThrownBy(() -> store.save(file("a.pdf", "<script>".getBytes()))).hasMessageContaining("not a valid");
        assertThatThrownBy(() -> store.save(file("a.png", "%PDF-1.7".getBytes()))).hasMessageContaining("not a valid");
        assertThatThrownBy(() -> store.save(file("a.exe", "%PDF-1.7".getBytes()))).hasMessageContaining("Attach");
    }

    private static MockMultipartFile file(String name, byte[] content) {
        return new MockMultipartFile("file", name, null, content);
    }
}
