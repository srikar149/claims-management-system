package com.srikar.claims.storage;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LocalDocumentStorageTest {

    @TempDir
    Path dir;

    @Test
    void storesReadsAndDeletes() throws Exception {
        LocalDocumentStorage storage = new LocalDocumentStorage(dir);
        storage.store("claims/1/abc", new byte[]{1, 2, 3}, "application/pdf");
        try (InputStream in = storage.open("claims/1/abc")) {
            assertThat(in.readAllBytes()).containsExactly(1, 2, 3);
        }
        storage.delete("claims/1/abc");
        assertThat(Files.exists(dir.resolve("claims/1/abc"))).isFalse();
    }

    @Test
    void refusesKeysThatEscapeTheBaseDirectory() {
        LocalDocumentStorage storage = new LocalDocumentStorage(dir);
        assertThatThrownBy(() -> storage.resolve("../../etc/passwd")).isInstanceOf(IllegalArgumentException.class);
    }
}
