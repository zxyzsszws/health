-- 非破坏性增量：分别在两个服务自己的 schema 建元数据表，不改历史快照。
CREATE TABLE IF NOT EXISTS haiwu_user.MEDIA_FILE (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    owner_id BIGINT NULL,
    bucket VARCHAR(63) NOT NULL,
    object_key VARCHAR(255) NOT NULL,
    content_type VARCHAR(64) NOT NULL,
    size_bytes INT NOT NULL,
    purpose VARCHAR(16) NOT NULL,
    source_name VARCHAR(128) NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_media_key (object_key),
    KEY idx_media_owner (owner_id),
    CONSTRAINT chk_media_size CHECK (size_bytes > 0),
    CONSTRAINT chk_media_purpose CHECK (purpose IN ('avatar', 'product'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
CREATE TABLE IF NOT EXISTS haiwu_shop.MEDIA_FILE LIKE haiwu_user.MEDIA_FILE;
