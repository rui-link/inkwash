DROP TABLE IF EXISTS sys_notice_action;
DROP TABLE IF EXISTS sys_notice;

CREATE TABLE sys_notice (
    id INT AUTO_INCREMENT PRIMARY KEY,
    title VARCHAR(120) NOT NULL,
    type TINYINT DEFAULT 1,
    content TEXT,
    status TINYINT DEFAULT 1,
    recipient_id BIGINT NULL,
    read_time TIMESTAMP NULL,
    creator BIGINT,
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updater BIGINT,
    update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE sys_notice_action (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    notice_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    read_time TIMESTAMP NOT NULL,
    CONSTRAINT uk_notice_action UNIQUE (notice_id, user_id)
);
