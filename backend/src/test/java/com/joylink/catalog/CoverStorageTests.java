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
    void newStorageInstancePreservesExistingAndUploadedFiles() throws Exception {
        var storage = new CoverStorage(directory);
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB), "jpeg", bytes);
        Files.write(directory.resolve("existing.jpg"), bytes.toByteArray());
        String url = storage.upload(bytes.toByteArray());
        var uploaded = Files.readAllBytes(directory.resolve(url.substring(CoverStorage.PREFIX.length())));
        var restarted = new CoverStorage(directory);
        restarted.requireExisting(url);
        restarted.requireExisting("/api/media/covers/existing.jpg");
        try (var files = Files.list(directory)) { assertThat(files.count()).isEqualTo(3); }
        assertThat(Files.readAllBytes(directory.resolve(url.substring(CoverStorage.PREFIX.length())))).isEqualTo(uploaded);
        assertThatThrownBy(() -> restarted.requireExisting("/api/media/covers/../secret.png")).isInstanceOf(BusinessException.class);
    }

    @Test
    void thumbnailsArePersistentSmallAndDoNotCropOrMatchForeignUrls() throws Exception {
        var storage = new CoverStorage(directory);
        var source = new BufferedImage(1024, 512, BufferedImage.TYPE_INT_ARGB);
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(source, "png", bytes);
        var url = storage.upload(bytes.toByteArray());
        var thumbnailUrl = storage.thumbnailUrl(url);
        assertThat(thumbnailUrl).startsWith(CoverStorage.PREFIX + "thumbnails/");
        var thumbnail = ImageIO.read(directory.resolve(thumbnailUrl.substring(CoverStorage.PREFIX.length())).toFile());
        assertThat(thumbnail.getWidth()).isEqualTo(384);
        assertThat(thumbnail.getHeight()).isEqualTo(192);
        assertThat(thumbnail.getRGB(0, 0) & 0xffffff).isEqualTo(0xffffff);
        assertThat(ImageIO.read(directory.resolve(url.substring(CoverStorage.PREFIX.length())).toFile()).getWidth()).isEqualTo(1024);
        assertThat(new CoverStorage(directory).thumbnailUrl(url)).isEqualTo(thumbnailUrl);
        for (var unmatched : new String[] {"https://example.test" + url, "/another/" + url, "/api/media/covers/missing.jpg", "/api/media/covers/../secret.jpg"}) {
            assertThat(storage.thumbnailUrl(unmatched)).isEqualTo(unmatched);
        }
    }

    @Test
    void thumbnailFailureDoesNotLeaveAnUploadedOriginal() throws Exception {
        var storage = new CoverStorage(directory);
        Files.writeString(directory.resolve("thumbnails"), "cannot create a directory here");
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB), "jpeg", bytes);
        assertThatThrownBy(() -> storage.upload(bytes.toByteArray())).isInstanceOf(java.io.IOException.class);
        try (var files = Files.list(directory)) { assertThat(files.map(p -> p.getFileName().toString())).containsExactly("thumbnails"); }
    }
}
