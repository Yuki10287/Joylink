package com.joylink.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.joylink.shared.error.BusinessException;
import com.joylink.shared.error.ErrorCode;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CoverStorageTests {
    @TempDir Path directory;

    @Test
    void rejectsOversizedCorruptAndNonRasterUploadsWithoutSavingThem() throws Exception {
        var storage = new CoverStorage(directory);
        long before;
        try (var files = Files.list(directory)) { before = files.count(); }
        for (byte[] invalid : new byte[][] {new byte[0], "<svg xmlns='http://www.w3.org/2000/svg'/>".getBytes(),
                new byte[] {(byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a}}) {
            assertThatThrownBy(() -> storage.upload(invalid)).isInstanceOfSatisfying(BusinessException.class,
                    error -> assertThat(error.getCode()).isEqualTo(ErrorCode.INVALID_REQUEST));
        }
        assertThatThrownBy(() -> storage.upload(new byte[5 * 1024 * 1024 + 1]))
                .isInstanceOfSatisfying(BusinessException.class, error -> assertThat(error.getCode()).isEqualTo(ErrorCode.REQUEST_TOO_LARGE));
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(4097, 1, BufferedImage.TYPE_INT_RGB), "png", bytes);
        assertThatThrownBy(() -> storage.upload(bytes.toByteArray())).isInstanceOf(BusinessException.class);
        try (var files = Files.list(directory)) { assertThat(files.count()).isEqualTo(before); }
    }

    @Test
    void newStorageInstancePreservesUploadedFilesAndDemoResources() throws Exception {
        var storage = new CoverStorage(directory);
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB), "jpeg", bytes);
        String url = storage.upload(bytes.toByteArray());
        var uploaded = Files.readAllBytes(directory.resolve(url.substring(CoverStorage.PREFIX.length())));
        var restarted = new CoverStorage(directory);
        restarted.requireExisting(url);
        restarted.requireExisting("/media/covers/zelda-tears-of-the-kingdom.jpg");
        try (var files = Files.list(directory)) {
            var bundled = files.filter(path -> !path.getFileName().toString().equals(url.substring(CoverStorage.PREFIX.length()))).toList();
            assertThat(bundled).hasSize(24);
            for (var cover : bundled) assertThat(ImageIO.read(cover.toFile())).as(cover.toString()).isNotNull();
        }
        assertThat(Files.readAllBytes(directory.resolve(url.substring(CoverStorage.PREFIX.length())))).isEqualTo(uploaded);
        assertThatThrownBy(() -> restarted.requireExisting("/media/covers/../secret.png")).isInstanceOf(BusinessException.class);
    }
}
