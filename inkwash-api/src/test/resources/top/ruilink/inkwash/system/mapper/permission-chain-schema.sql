DROP TABLE IF EXISTS sys_role;
DROP TABLE IF EXISTS sys_group;
DROP TABLE IF EXISTS sys_group_role;
DROP TABLE IF EXISTS sys_user_group;
DROP TABLE IF EXISTS sys_role_permission;
DROP TABLE IF EXISTS sys_permission;

CREATE TABLE sys_role (
    id INT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(50),
    code VARCHAR(50),
    status TINYINT DEFAULT 1,
    remark VARCHAR(200),
    creator BIGINT,
    updater BIGINT,
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE sys_group (
    id INT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(50),
    parent_id INT,
    level INT,
    status TINYINT DEFAULT 1,
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE sys_group_role (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    group_id INT,
    role_id INT
);

CREATE TABLE sys_user_group (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT,
    group_id INT
);

CREATE TABLE sys_role_permission (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    role_id INT,
    permission_id INT
);

CREATE TABLE sys_permission (
    id INT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(60),
    type TINYINT,
    module VARCHAR(40),
    resource VARCHAR(40),
    action VARCHAR(40),
    status TINYINT DEFAULT 1,
    remark VARCHAR(200),
    creator BIGINT,
    updater BIGINT,
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);
