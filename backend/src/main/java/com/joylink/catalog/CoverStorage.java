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
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Component;

/** 游戏封面专用存储；公开读取，写入只允许管理员。 */
@Component
public class CoverStorage {
    public static final String PREFIX = "/media/covers/";
    private final Path directory;

    public CoverStorage(@Value("${joylink.catalog.cover-directory}") Path directory) throws IOException {
        this.directory = directory.toAbsolutePath().normalize();
        Files.createDirectories(this.directory);
        // 随应用分发的官方游戏图片复制到同一持久化目录供 Nginx 读取。
        for (var resource : new PathMatchingResourcePatternResolver().getResources("classpath:/demo-covers/*.jpg")) {
            var target = this.directory.resolve(resource.getFilename());
            if (!Files.exists(target)) {
                try (var input = resource.getInputStream()) { Files.copy(input, target); }
            }
        }
    }

    public Path directory() { return directory; }

    public void requireExisting(String url) {
        if (url == null || !url.matches("/media/covers/[a-zA-Z0-9-]+\\.(png|jpg)")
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
                try {
                    if (!ImageIO.write(image, format, target.toFile())) throw new IOException("Image encoder unavailable");
                } catch (IOException exception) {
                    Files.deleteIfExists(target);
                    throw exception;
                }
                return PREFIX + filename;
            } finally { reader.dispose(); }
        }
    }

    private BusinessException invalidImage() {
        return new BusinessException(ErrorCode.INVALID_REQUEST, "封面必须是有效的 JPG 或 PNG 图片");
    }
}
