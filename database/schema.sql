-- AI 辅助：本初始化脚本经 Codex 协助草拟，并按项目使用者确认的 JoyLink 需求审查。
-- 本脚本只创建数据库对象，不删除已有表、不写入测试账户或任何密钥。
-- CHECK 约束要求 MySQL 8.0.16 或更高版本；Docker 开发/联调使用 MySQL 8.4。

CREATE DATABASE IF NOT EXISTS `joylink`
  CHARACTER SET utf8mb4
  COLLATE utf8mb4_0900_ai_ci;

ALTER DATABASE `joylink`
  CHARACTER SET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

USE `joylink`;

CREATE TABLE IF NOT EXISTS `user_account` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `email` VARCHAR(254) NOT NULL,
  `password_hash` VARCHAR(255) NOT NULL,
  `nickname` VARCHAR(50) NOT NULL,
  `role` VARCHAR(20) NOT NULL DEFAULT 'CUSTOMER',
  `status` VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
    ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_account_email` (`email`),
  CONSTRAINT `chk_user_account_role`
    CHECK (`role` IN ('CUSTOMER', 'ADMIN')),
  CONSTRAINT `chk_user_account_status`
    CHECK (`status` IN ('ACTIVE', 'DISABLED'))
) ENGINE = InnoDB;

CREATE TABLE IF NOT EXISTS `user_address` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `user_id` BIGINT UNSIGNED NOT NULL,
  `receiver_name` VARCHAR(50) NOT NULL,
  `phone` VARCHAR(30) NOT NULL,
  `province` VARCHAR(50) NOT NULL,
  `city` VARCHAR(50) NOT NULL,
  `district` VARCHAR(50) NOT NULL,
  `detail` VARCHAR(255) NOT NULL,
  `postal_code` VARCHAR(20) NULL,
  `is_default` BOOLEAN NOT NULL DEFAULT FALSE,
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
    ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  KEY `idx_user_address_user` (`user_id`, `is_default`),
  CONSTRAINT `fk_user_address_user`
    FOREIGN KEY (`user_id`) REFERENCES `user_account` (`id`)
    ON DELETE RESTRICT,
  CONSTRAINT `chk_user_address_default`
    CHECK (`is_default` IN (0, 1))
) ENGINE = InnoDB;

CREATE TABLE IF NOT EXISTS `category` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `name` VARCHAR(80) NOT NULL,
  `description` VARCHAR(255) NULL,
  `sort_order` INT UNSIGNED NOT NULL DEFAULT 0,
  `is_enabled` BOOLEAN NOT NULL DEFAULT TRUE,
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
    ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_category_name` (`name`),
  CONSTRAINT `chk_category_enabled`
    CHECK (`is_enabled` IN (0, 1))
) ENGINE = InnoDB;

CREATE TABLE IF NOT EXISTS `game` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `category_id` BIGINT UNSIGNED NOT NULL,
  `name` VARCHAR(120) NOT NULL,
  `description` TEXT NULL,
  `cover_url` VARCHAR(500) NULL,
  `min_players` SMALLINT UNSIGNED NOT NULL DEFAULT 1,
  `max_players` SMALLINT UNSIGNED NOT NULL DEFAULT 1,
  `daily_rent` DECIMAL(10, 2) NOT NULL,
  `deposit` DECIMAL(10, 2) NOT NULL,
  `shelf_status` VARCHAR(20) NOT NULL DEFAULT 'OFF_SHELF',
  `deleted_at` DATETIME(3) NULL,
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
    ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  KEY `idx_game_name` (`name`),
  KEY `idx_game_category` (`category_id`),
  KEY `idx_game_catalog` (`shelf_status`, `category_id`, `deleted_at`),
  CONSTRAINT `fk_game_category`
    FOREIGN KEY (`category_id`) REFERENCES `category` (`id`)
    ON DELETE RESTRICT,
  CONSTRAINT `chk_game_players`
    CHECK (`min_players` >= 1 AND `max_players` >= `min_players`),
  CONSTRAINT `chk_game_daily_rent`
    CHECK (`daily_rent` >= 0),
  CONSTRAINT `chk_game_deposit`
    CHECK (`deposit` >= 0),
  CONSTRAINT `chk_game_shelf_status`
    CHECK (`shelf_status` IN ('ON_SHELF', 'OFF_SHELF'))
) ENGINE = InnoDB;

CREATE TABLE IF NOT EXISTS `supported_language` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `code` VARCHAR(20) NOT NULL,
  `name` VARCHAR(50) NOT NULL,
  `is_enabled` BOOLEAN NOT NULL DEFAULT TRUE,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_supported_language_code` (`code`),
  UNIQUE KEY `uk_supported_language_name` (`name`),
  CONSTRAINT `chk_supported_language_enabled`
    CHECK (`is_enabled` IN (0, 1))
) ENGINE = InnoDB;

CREATE TABLE IF NOT EXISTS `game_language` (
  `game_id` BIGINT UNSIGNED NOT NULL,
  `language_id` BIGINT UNSIGNED NOT NULL,
  PRIMARY KEY (`game_id`, `language_id`),
  KEY `idx_game_language_language` (`language_id`, `game_id`),
  CONSTRAINT `fk_game_language_game`
    FOREIGN KEY (`game_id`) REFERENCES `game` (`id`)
    ON DELETE CASCADE,
  CONSTRAINT `fk_game_language_language`
    FOREIGN KEY (`language_id`) REFERENCES `supported_language` (`id`)
    ON DELETE RESTRICT
) ENGINE = InnoDB;

CREATE TABLE IF NOT EXISTS `game_inventory` (
  `game_id` BIGINT UNSIGNED NOT NULL,
  `total_quantity` INT UNSIGNED NOT NULL DEFAULT 0,
  `available_quantity` INT UNSIGNED NOT NULL DEFAULT 0,
  `version` INT UNSIGNED NOT NULL DEFAULT 0,
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
    ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`game_id`),
  CONSTRAINT `fk_game_inventory_game`
    FOREIGN KEY (`game_id`) REFERENCES `game` (`id`)
    ON DELETE RESTRICT,
  CONSTRAINT `chk_game_inventory_quantity`
    CHECK (
      `total_quantity` >= 0
      AND `available_quantity` >= 0
      AND `available_quantity` <= `total_quantity`
    )
) ENGINE = InnoDB;

CREATE TABLE IF NOT EXISTS `rental_cart` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `user_id` BIGINT UNSIGNED NOT NULL,
  `rental_days` TINYINT UNSIGNED NOT NULL DEFAULT 3,
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
    ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_rental_cart_user` (`user_id`),
  CONSTRAINT `fk_rental_cart_user`
    FOREIGN KEY (`user_id`) REFERENCES `user_account` (`id`)
    ON DELETE RESTRICT,
  CONSTRAINT `chk_rental_cart_days`
    CHECK (`rental_days` IN (3, 7, 14))
) ENGINE = InnoDB;

CREATE TABLE IF NOT EXISTS `rental_cart_item` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `cart_id` BIGINT UNSIGNED NOT NULL,
  `game_id` BIGINT UNSIGNED NOT NULL,
  `added_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_rental_cart_item_game` (`cart_id`, `game_id`),
  KEY `idx_rental_cart_item_game` (`game_id`),
  CONSTRAINT `fk_rental_cart_item_cart`
    FOREIGN KEY (`cart_id`) REFERENCES `rental_cart` (`id`)
    ON DELETE CASCADE,
  CONSTRAINT `fk_rental_cart_item_game`
    FOREIGN KEY (`game_id`) REFERENCES `game` (`id`)
    ON DELETE RESTRICT
) ENGINE = InnoDB;

CREATE TABLE IF NOT EXISTS `rental_order` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `order_no` VARCHAR(32) NOT NULL,
  `user_id` BIGINT UNSIGNED NOT NULL,
  `status` VARCHAR(30) NOT NULL DEFAULT 'PENDING_PAYMENT',
  `rental_days` TINYINT UNSIGNED NOT NULL,
  `rent_amount` DECIMAL(10, 2) NOT NULL,
  `deposit_amount` DECIMAL(10, 2) NOT NULL,
  `payable_amount` DECIMAL(10, 2) NOT NULL,
  `outbound_carrier` VARCHAR(80) NULL,
  `outbound_tracking_no` VARCHAR(100) NULL,
  `cancel_reason` VARCHAR(255) NULL,
  `version` INT UNSIGNED NOT NULL DEFAULT 0,
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `paid_at` DATETIME(3) NULL,
  `shipped_at` DATETIME(3) NULL,
  `received_at` DATETIME(3) NULL,
  `return_due_at` DATETIME(3) NULL,
  `return_requested_at` DATETIME(3) NULL,
  `completed_at` DATETIME(3) NULL,
  `cancelled_at` DATETIME(3) NULL,
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
    ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_rental_order_no` (`order_no`),
  KEY `idx_rental_order_user_created` (`user_id`, `created_at`),
  KEY `idx_rental_order_user_status_created` (`user_id`, `status`, `created_at`),
  KEY `idx_rental_order_status_created` (`status`, `created_at`),
  KEY `idx_rental_order_status_due` (`status`, `return_due_at`),
  CONSTRAINT `fk_rental_order_user`
    FOREIGN KEY (`user_id`) REFERENCES `user_account` (`id`)
    ON DELETE RESTRICT,
  CONSTRAINT `chk_rental_order_status`
    CHECK (
      `status` IN (
        'PENDING_PAYMENT',
        'PENDING_SHIPMENT',
        'SHIPPED',
        'RENTING',
        'RETURN_REQUESTED',
        'COMPLETED',
        'CANCELLED'
      )
    ),
  CONSTRAINT `chk_rental_order_days`
    CHECK (`rental_days` IN (3, 7, 14)),
  CONSTRAINT `chk_rental_order_amounts`
    CHECK (
      `rent_amount` >= 0
      AND `deposit_amount` >= 0
      AND `payable_amount` = `rent_amount` + `deposit_amount`
    )
) ENGINE = InnoDB;

CREATE TABLE IF NOT EXISTS `order_shipping_address` (
  `order_id` BIGINT UNSIGNED NOT NULL,
  `receiver_name` VARCHAR(50) NOT NULL,
  `phone` VARCHAR(30) NOT NULL,
  `province` VARCHAR(50) NOT NULL,
  `city` VARCHAR(50) NOT NULL,
  `district` VARCHAR(50) NOT NULL,
  `detail` VARCHAR(255) NOT NULL,
  `postal_code` VARCHAR(20) NULL,
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`order_id`),
  CONSTRAINT `fk_order_shipping_order`
    FOREIGN KEY (`order_id`) REFERENCES `rental_order` (`id`)
    ON DELETE RESTRICT
) ENGINE = InnoDB;

CREATE TABLE IF NOT EXISTS `rental_order_item` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `order_id` BIGINT UNSIGNED NOT NULL,
  `game_id` BIGINT UNSIGNED NOT NULL,
  `game_name_snapshot` VARCHAR(120) NOT NULL,
  `daily_rent_snapshot` DECIMAL(10, 2) NOT NULL,
  `deposit_snapshot` DECIMAL(10, 2) NOT NULL,
  `rent_subtotal` DECIMAL(10, 2) NOT NULL,
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_rental_order_item_game` (`order_id`, `game_id`),
  KEY `idx_rental_order_item_game` (`game_id`),
  CONSTRAINT `fk_rental_order_item_order`
    FOREIGN KEY (`order_id`) REFERENCES `rental_order` (`id`)
    ON DELETE RESTRICT,
  CONSTRAINT `fk_rental_order_item_game`
    FOREIGN KEY (`game_id`) REFERENCES `game` (`id`)
    ON DELETE RESTRICT,
  CONSTRAINT `chk_rental_order_item_amounts`
    CHECK (
      `daily_rent_snapshot` >= 0
      AND `deposit_snapshot` >= 0
      AND `rent_subtotal` >= 0
    )
) ENGINE = InnoDB;

CREATE TABLE IF NOT EXISTS `payment_record` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `order_id` BIGINT UNSIGNED NOT NULL,
  `record_type` VARCHAR(30) NOT NULL,
  `status` VARCHAR(20) NOT NULL DEFAULT 'PENDING',
  `amount` DECIMAL(10, 2) NOT NULL,
  `request_no` VARCHAR(64) NOT NULL,
  `attempt_count` INT UNSIGNED NOT NULL DEFAULT 0,
  `failure_reason` VARCHAR(500) NULL,
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `completed_at` DATETIME(3) NULL,
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
    ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_payment_record_request` (`request_no`),
  UNIQUE KEY `uk_payment_record_order_type` (`order_id`, `record_type`),
  CONSTRAINT `fk_payment_record_order`
    FOREIGN KEY (`order_id`) REFERENCES `rental_order` (`id`)
    ON DELETE RESTRICT,
  CONSTRAINT `chk_payment_record_type`
    CHECK (
      `record_type` IN (
        'PAYMENT',
        'CANCELLATION_REFUND',
        'DEPOSIT_REFUND'
      )
    ),
  CONSTRAINT `chk_payment_record_status`
    CHECK (`status` IN ('PENDING', 'SUCCESS', 'FAILED')),
  CONSTRAINT `chk_payment_record_amount`
    CHECK (`amount` >= 0)
) ENGINE = InnoDB;

CREATE TABLE IF NOT EXISTS `email_record` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `order_id` BIGINT UNSIGNED NOT NULL,
  `email_type` VARCHAR(30) NOT NULL,
  `recipient` VARCHAR(254) NOT NULL,
  `subject` VARCHAR(200) NOT NULL,
  `status` VARCHAR(20) NOT NULL DEFAULT 'PENDING',
  `attempt_count` INT UNSIGNED NOT NULL DEFAULT 0,
  `provider_message_id` VARCHAR(255) NULL,
  `last_error` VARCHAR(1000) NULL,
  `last_attempted_at` DATETIME(3) NULL,
  `sent_at` DATETIME(3) NULL,
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
    ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_email_record_order_type` (`order_id`, `email_type`),
  KEY `idx_email_record_status` (`status`, `created_at`),
  CONSTRAINT `fk_email_record_order`
    FOREIGN KEY (`order_id`) REFERENCES `rental_order` (`id`)
    ON DELETE RESTRICT,
  CONSTRAINT `chk_email_record_type`
    CHECK (
      `email_type` IN (
        'PAYMENT_SUCCESS',
        'SHIPMENT_CONFIRMATION',
        'RETURN_CONFIRMATION'
      )
    ),
  CONSTRAINT `chk_email_record_status`
    CHECK (`status` IN ('PENDING', 'SENT', 'FAILED'))
) ENGINE = InnoDB;

CREATE TABLE IF NOT EXISTS `order_status_history` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `order_id` BIGINT UNSIGNED NOT NULL,
  `from_status` VARCHAR(30) NULL,
  `to_status` VARCHAR(30) NOT NULL,
  `operator_type` VARCHAR(20) NOT NULL,
  `operator_user_id` BIGINT UNSIGNED NULL,
  `reason` VARCHAR(255) NULL,
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  KEY `idx_order_status_history_order` (`order_id`, `created_at`),
  KEY `idx_order_status_history_operator` (`operator_user_id`, `created_at`),
  CONSTRAINT `fk_order_status_history_order`
    FOREIGN KEY (`order_id`) REFERENCES `rental_order` (`id`)
    ON DELETE RESTRICT,
  CONSTRAINT `fk_order_status_history_operator`
    FOREIGN KEY (`operator_user_id`) REFERENCES `user_account` (`id`)
    ON DELETE SET NULL,
  CONSTRAINT `chk_order_status_history_from`
    CHECK (
      `from_status` IS NULL
      OR `from_status` IN (
        'PENDING_PAYMENT',
        'PENDING_SHIPMENT',
        'SHIPPED',
        'RENTING',
        'RETURN_REQUESTED',
        'COMPLETED',
        'CANCELLED'
      )
    ),
  CONSTRAINT `chk_order_status_history_to`
    CHECK (
      `to_status` IN (
        'PENDING_PAYMENT',
        'PENDING_SHIPMENT',
        'SHIPPED',
        'RENTING',
        'RETURN_REQUESTED',
        'COMPLETED',
        'CANCELLED'
      )
    ),
  CONSTRAINT `chk_order_status_history_changed`
    CHECK (`from_status` IS NULL OR `from_status` <> `to_status`),
  CONSTRAINT `chk_order_status_history_operator`
    CHECK (`operator_type` IN ('CUSTOMER', 'ADMIN', 'SYSTEM'))
) ENGINE = InnoDB;

CREATE TABLE IF NOT EXISTS `operation_log` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `log_type` VARCHAR(30) NOT NULL,
  `actor_user_id` BIGINT UNSIGNED NULL,
  `action` VARCHAR(80) NOT NULL,
  `target_type` VARCHAR(50) NULL,
  `target_id` VARCHAR(64) NULL,
  `result` VARCHAR(20) NOT NULL,
  `detail_json` JSON NULL,
  `ip_address` VARCHAR(45) NULL,
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  KEY `idx_operation_log_actor` (`actor_user_id`, `created_at`),
  KEY `idx_operation_log_type` (`log_type`, `created_at`),
  KEY `idx_operation_log_target` (`target_type`, `target_id`, `created_at`),
  KEY `idx_operation_log_created` (`created_at`),
  CONSTRAINT `fk_operation_log_actor`
    FOREIGN KEY (`actor_user_id`) REFERENCES `user_account` (`id`)
    ON DELETE SET NULL,
  CONSTRAINT `chk_operation_log_type`
    CHECK (`log_type` IN ('USER_BEHAVIOR', 'ADMIN_OPERATION', 'SYSTEM')),
  CONSTRAINT `chk_operation_log_result`
    CHECK (`result` IN ('SUCCESS', 'FAILURE'))
) ENGINE = InnoDB;
