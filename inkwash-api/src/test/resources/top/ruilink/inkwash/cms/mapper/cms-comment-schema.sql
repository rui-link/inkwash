DROP TABLE IF EXISTS cms_comment;

CREATE TABLE cms_comment (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    article_id BIGINT,
    commenter_id BIGINT,
    parent_id BIGINT,
    content TEXT,
    agree_count INT DEFAULT 0,
    status TINYINT DEFAULT 1,
    creator BIGINT,
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updater BIGINT,
    update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);
