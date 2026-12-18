USE classroom;

DROP PROCEDURE IF EXISTS sp_v11_add_column;

DELIMITER $$

CREATE PROCEDURE sp_v11_add_column(IN p_table VARCHAR(64), IN p_column VARCHAR(64), IN p_definition TEXT)
BEGIN
  IF NOT EXISTS (
    SELECT 1 FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = p_table AND COLUMN_NAME = p_column
  ) THEN
    SET @v11_sql = CONCAT('ALTER TABLE `', p_table, '` ADD COLUMN `', p_column, '` ', p_definition);
    PREPARE v11_stmt FROM @v11_sql;
    EXECUTE v11_stmt;
    DEALLOCATE PREPARE v11_stmt;
  END IF;
END$$

DROP PROCEDURE IF EXISTS sp_v11_add_index$$

CREATE PROCEDURE sp_v11_add_index(IN p_table VARCHAR(64), IN p_index VARCHAR(64), IN p_columns VARCHAR(255))
BEGIN
  IF NOT EXISTS (
    SELECT 1 FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = p_table AND INDEX_NAME = p_index
  ) THEN
    SET @v11_sql = CONCAT('ALTER TABLE `', p_table, '` ADD INDEX `', p_index, '` (', p_columns, ')');
    PREPARE v11_stmt FROM @v11_sql;
    EXECUTE v11_stmt;
    DEALLOCATE PREPARE v11_stmt;
  END IF;
END$$

DELIMITER ;

CALL sp_v11_add_column('user', 'phone', 'VARCHAR(30) NULL');
CALL sp_v11_add_column('user', 'create_time', 'DATETIME NULL DEFAULT CURRENT_TIMESTAMP');
CALL sp_v11_add_column('user', 'pwd_update_time', 'DATETIME NULL DEFAULT CURRENT_TIMESTAMP');
CALL sp_v11_add_column('user', 'account_expire_time', 'DATETIME NULL');
CALL sp_v11_add_column('user', 'last_login_time', 'DATETIME NULL');
CALL sp_v11_add_column('user', 'last_login_ip', 'VARCHAR(64) NULL');
CALL sp_v11_add_column('user', 'login_whitelist', 'VARCHAR(255) NULL');

CALL sp_v11_add_column('login_log', 'device', 'VARCHAR(255) NULL');
CALL sp_v11_add_column('login_log', 'location', 'VARCHAR(100) NULL');

CALL sp_v11_add_index('user', 'idx_user_role_status', '`role`, `status`');
CALL sp_v11_add_index('user', 'idx_user_create_time', '`create_time`');
CALL sp_v11_add_index('user', 'idx_user_last_login', '`last_login_time`');
CALL sp_v11_add_index('login_log', 'idx_login_time', '`login_time`');
CALL sp_v11_add_index('login_log', 'idx_login_success_time', '`success`, `login_time`');
CALL sp_v11_add_index('login_log', 'idx_login_user_time', '`user_id`, `login_time`');

UPDATE `login_log`
SET `location` = CASE
  WHEN `ip` IN ('127.0.0.1', '::1', '0:0:0:0:0:0:0:1', 'localhost') THEN '本地'
  WHEN `ip` LIKE '10.%' OR `ip` LIKE '192.168.%' OR `ip` LIKE '172.16.%' OR `ip` LIKE '172.17.%'
    OR `ip` LIKE '172.18.%' OR `ip` LIKE '172.19.%' OR `ip` LIKE '172.20.%' OR `ip` LIKE '172.21.%'
    OR `ip` LIKE '172.22.%' OR `ip` LIKE '172.23.%' OR `ip` LIKE '172.24.%' OR `ip` LIKE '172.25.%'
    OR `ip` LIKE '172.26.%' OR `ip` LIKE '172.27.%' OR `ip` LIKE '172.28.%' OR `ip` LIKE '172.29.%'
    OR `ip` LIKE '172.30.%' OR `ip` LIKE '172.31.%' OR `ip` LIKE '169.254.%'
    OR LOWER(`ip`) LIKE 'fc%' OR LOWER(`ip`) LIKE 'fd%' OR LOWER(`ip`) LIKE 'fe80%' THEN '局域网'
  ELSE '外部网络'
END
WHERE `location` IS NULL;

UPDATE `user` u
JOIN (
  SELECT user_id, login_time, ip
  FROM (
    SELECT user_id, login_time, ip,
           ROW_NUMBER() OVER (PARTITION BY user_id ORDER BY login_time DESC, id DESC) AS rn
    FROM `login_log`
    WHERE success = 1 AND user_id IS NOT NULL
  ) ranked
  WHERE rn = 1
) x ON x.user_id = u.id
SET u.last_login_time = x.login_time,
    u.last_login_ip = x.ip
WHERE u.last_login_time IS NULL;

DROP PROCEDURE IF EXISTS sp_v11_add_column;
DROP PROCEDURE IF EXISTS sp_v11_add_index;
