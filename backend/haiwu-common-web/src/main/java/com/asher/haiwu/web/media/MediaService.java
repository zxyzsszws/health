package com.asher.haiwu.web.media;

import com.asher.haiwu.common.api.ErrorCode;
import com.asher.haiwu.common.exception.BizException;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

/** 所有 SQL 均使用当前服务的数据源，绝不限定或跨读 schema。 */
@Service
@ConditionalOnProperty(name = "haiwu.media.enabled", havingValue = "true")
public class MediaService {
    private final S3Client s3;
    private final JdbcTemplate jdbc;
    private final String bucket;
    private final String domain;
    private final org.springframework.transaction.support.TransactionTemplate transaction;

    public MediaService(S3Client s3, JdbcTemplate jdbc, org.springframework.transaction.PlatformTransactionManager manager,
        @Value("${haiwu.media.bucket:haiwu-media}") String bucket,
        @Value("${spring.application.name}") String application) {
        this.s3 = s3;
        this.jdbc = jdbc;
        this.transaction = new org.springframework.transaction.support.TransactionTemplate(manager);
        this.bucket = bucket;
        this.domain = application.substring("haiwu-".length());
    }

    public record Uploaded(String fileId, String url) { }

    public Uploaded uploadAvatar(Long owner, MultipartFile file) {
        if (file.isEmpty() || file.getSize() > 5 * 1024 * 1024) {
            throw new BizException(ErrorCode.BAD_REQUEST, "图片需为 1 字节至 5 MiB");
        }
        byte[] bytes;
        String ext;
        String type;
        try {
            bytes = file.getBytes();
            // ImageIO 先读取尺寸，不完整解码超大图片，避免解压炸弹。
            try (var input = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
                var readers = ImageIO.getImageReaders(input);
                if (!readers.hasNext()) throw new IOException("unsupported image");
                ImageReader reader = readers.next();
                try {
                    reader.setInput(input);
                    String format = reader.getFormatName().toLowerCase();
                    if (!List.of("jpeg", "png").contains(format)) throw new IOException("unsupported image");
                    int width = reader.getWidth(0);
                    int height = reader.getHeight(0);
                    if (width < 1 || height < 1 || (long) width * height > 16_000_000) throw new IOException("image dimensions");
                    if (reader.read(0) == null) throw new IOException("invalid image");
                    ext = format.equals("jpeg") ? "jpg" : "png";
                    type = "image/" + format;
                } finally { reader.dispose(); }
            }
        } catch (IOException | RuntimeException invalid) {
            throw new BizException(ErrorCode.BAD_REQUEST, "只支持有效 JPEG/PNG 图片，最多 1600 万像素");
        }
        String key = "media/" + domain + "/" + LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMM"))
            + "/" + UUID.randomUUID() + "." + ext;
        s3.putObject(PutObjectRequest.builder().bucket(bucket).key(key).contentType(type).build(), RequestBody.fromBytes(bytes));
        // 元数据落库失败只清理本次刚上传对象，不触碰历史文件。
        try {
            return transaction.execute(status -> {
            var holder = new org.springframework.jdbc.support.GeneratedKeyHolder();
            String contentType = type;
            jdbc.update(connection -> {
                var statement = connection.prepareStatement(
                    "INSERT INTO MEDIA_FILE (owner_id, bucket, object_key, content_type, size_bytes, purpose) VALUES (?, ?, ?, ?, ?, 'avatar')",
                    java.sql.Statement.RETURN_GENERATED_KEYS);
                statement.setLong(1, owner);
                statement.setString(2, bucket);
                statement.setString(3, key);
                statement.setString(4, contentType);
                statement.setInt(5, bytes.length);
                return statement;
            }, holder);
            long id = holder.getKey().longValue();
            int changed = jdbc.update("UPDATE USER SET avatar_file_id=? WHERE id=? AND deleted_at IS NULL", id, owner);
            if (changed != 1) throw new BizException(ErrorCode.UNAUTHORIZED);
            return new Uploaded(Long.toString(id), url(id));
            });
        } catch (RuntimeException failure) {
            try { s3.deleteObject(b -> b.bucket(bucket).key(key)); } catch (RuntimeException ignored) { }
            throw failure;
        }
    }

    public String url(Long id) {
        return id == null || id == 0 ? null : "/api/v1/" + domain + "/media/" + id;
    }

    public ResponseEntity<byte[]> read(Long id) {
        String predicate = domain.equals("user")
            ? "purpose='avatar' AND EXISTS (SELECT 1 FROM USER u WHERE u.avatar_file_id=m.id AND u.deleted_at IS NULL)"
            : "purpose='product'";
        var rows = jdbc.queryForList("SELECT bucket, object_key, content_type FROM MEDIA_FILE m WHERE id=? AND " + predicate, id);
        if (rows.isEmpty()) return ResponseEntity.notFound().build();
        var row = rows.get(0);
        byte[] bytes = s3.getObjectAsBytes(GetObjectRequest.builder().bucket((String) row.get("bucket"))
            .key((String) row.get("object_key")).build()).asByteArray();
        return ResponseEntity.ok().contentType(MediaType.parseMediaType((String) row.get("content_type")))
            .header("X-Content-Type-Options", "nosniff")
            .cacheControl(CacheControl.noCache()).body(bytes);
    }
}
