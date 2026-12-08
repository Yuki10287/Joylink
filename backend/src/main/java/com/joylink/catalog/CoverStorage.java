package com.joylink.catalog;

import com.joylink.shared.error.BusinessException;
import com.joylink.shared.error.ErrorCode;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Component;

/** 游戏封面专用存储；公开读取，写入只允许管理员。 */
@Component
public class CoverStorage {
    public static final String PREFIX = "/api/media/covers/";
    private final Path directory;

    public CoverStorage(@Value("${joylink.catalog.cover-directory}") Path directory) throws IOException {
        this.directory = directory.toAbsolutePath().normalize();
        Files.createDirectories(this.directory);
    }

    public Path directory() { return directory; }

    /** 缩略图与原封面同属持久化媒体目录；旧封面尚未生成时继续返回原地址。 */
    public String thumbnailUrl(String coverUrl) {
        if (coverUrl == null || !coverUrl.matches("/api/media/covers/[a-zA-Z0-9-]+\\.(png|jpg)")) return coverUrl;
        String filename = coverUrl.substring(PREFIX.length()) + ".jpg";
        return Files.isRegularFile(directory.resolve("thumbnails").resolve(filename))
                ? PREFIX + "thumbnails/" + filename : coverUrl;
    }

    public void requireExisting(String url) {
        if (url == null || !url.matches("/api/media/covers/[a-zA-Z0-9-]+\\.(png|jpg)")
                || !Files.isRegularFile(directory.resolve(url.substring(PREFIX.length())))) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "请选择已上传的游戏封面");
        }
    }

    @PreAuthorize("hasRole('ADMIN')")
    public String upload(byte[] content) throws IOException {
        if (content.length > 5 * 1024 * 1024) throw new BusinessException(ErrorCode.REQUEST_TOO_LARGE);
        if (content.length == 0) throw invalidImage();
        try (var input = ImageIO.createImageInputStream(new ByteArrayInputStream(content))) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw invalidImage();
            var reader = readers.next();
            try {
                reader.setInput(input);
                String format = reader.getFormatName();
                if (!(format.equalsIgnoreCase("png") || format.equalsIgnoreCase("JPEG"))) throw invalidImage();
                // 先完整解码，再编码保存，拒绝伪造的扩展名和损坏图片，也不保留原始文件名及元数据。
                java.awt.image.BufferedImage image;
                try {
                    if (reader.getWidth(0) > 4096 || reader.getHeight(0) > 4096) {
                        throw new BusinessException(ErrorCode.INVALID_REQUEST, "封面宽高均不能超过 4096 像素");
                    }
                    image = reader.read(0);
                }
                catch (IOException exception) { throw invalidImage(); }
                String filename = UUID.randomUUID() + (format.equalsIgnoreCase("png") ? ".png" : ".jpg");
                var target = directory.resolve(filename);
                var thumbnail = directory.resolve("thumbnails").resolve(filename + ".jpg");
                try {
                    if (!ImageIO.write(image, format, target.toFile())) throw new IOException("Image encoder unavailable");
                    Files.createDirectories(thumbnail.getParent());
                    writeThumbnail(image, thumbnail);
                } catch (IOException exception) {
                    Files.deleteIfExists(target);
                    Files.deleteIfExists(thumbnail);
                    throw exception;
                }
                return PREFIX + filename;
            } finally { reader.dispose(); }
        }
    }

    private void writeThumbnail(java.awt.image.BufferedImage image, Path target) throws IOException {
        double scale = Math.min(1, 384.0 / Math.max(image.getWidth(), image.getHeight()));
        var small = new java.awt.image.BufferedImage(Math.max(1, (int) Math.round(image.getWidth() * scale)),
                Math.max(1, (int) Math.round(image.getHeight() * scale)), java.awt.image.BufferedImage.TYPE_INT_RGB);
        var graphics = small.createGraphics();
        try {
            graphics.setColor(java.awt.Color.WHITE);
            graphics.fillRect(0, 0, small.getWidth(), small.getHeight());
            graphics.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            graphics.drawImage(image, 0, 0, small.getWidth(), small.getHeight(), null);
        } finally { graphics.dispose(); }
        var writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        try (var output = ImageIO.createImageOutputStream(target.toFile())) {
            writer.setOutput(output);
            var parameters = writer.getDefaultWriteParam();
            parameters.setCompressionMode(javax.imageio.ImageWriteParam.MODE_EXPLICIT);
            parameters.setCompressionQuality(0.82f);
            writer.write(null, new javax.imageio.IIOImage(small, null, null), parameters);
        } finally { writer.dispose(); }
    }

    private BusinessException invalidImage() {
        return new BusinessException(ErrorCode.INVALID_REQUEST, "封面必须是有效的 JPG 或 PNG 图片");
    }
}
