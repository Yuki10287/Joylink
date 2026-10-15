-- AI 辅助：按 docs/design/database-transactions.md 的 12 表模型编写。
-- 仅用于全新数据库；不迁移、覆盖或清空旧 16 表数据，不预置凭据。
-- 已有同名表时 CREATE TABLE 失败，避免 IF NOT EXISTS 掩盖模型不兼容。
-- MySQL 8.0.16+，InnoDB；业务连接和本脚本统一使用 UTC。
CREATE DATABASE IF NOT EXISTS joylink
  CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
USE joylink;
SET time_zone = '+00:00';

CREATE TABLE account (
  id BIGINT NOT NULL AUTO_INCREMENT,
  username VARCHAR(30) CHARACTER SET ascii COLLATE ascii_general_ci NOT NULL,
  password_hash VARCHAR(100) NOT NULL,
  auth_version BIGINT NOT NULL DEFAULT 0,
  nickname VARCHAR(30) NOT NULL,
  email TEXT NOT NULL,
  role VARCHAR(16) COLLATE utf8mb4_0900_as_cs NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id),
  UNIQUE KEY uk_account_username (username),
  CONSTRAINT ck_account_username CHECK (REGEXP_LIKE(username, '^[A-Za-z0-9_]{3,30}$')),
  CONSTRAINT ck_account_auth_version CHECK (auth_version >= 0),
  CONSTRAINT ck_account_nickname CHECK (CHAR_LENGTH(TRIM(nickname)) BETWEEN 1 AND 30),
  CONSTRAINT ck_account_role CHECK (role IN ('CUSTOMER', 'ADMIN'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE address (
  id BIGINT NOT NULL AUTO_INCREMENT,
  customer_id BIGINT NOT NULL,
  recipient_name VARCHAR(30) NOT NULL,
  phone CHAR(11) NOT NULL,
  address_text VARCHAR(200) NOT NULL,
  PRIMARY KEY (id),
  KEY ix_address_customer (customer_id, id),
  CONSTRAINT fk_address_customer FOREIGN KEY (customer_id) REFERENCES account (id),
  CONSTRAINT ck_address_recipient CHECK (CHAR_LENGTH(TRIM(recipient_name)) BETWEEN 1 AND 30),
  CONSTRAINT ck_address_phone CHECK (REGEXP_LIKE(phone, '^[0-9]{11}$')),
  CONSTRAINT ck_address_text CHECK (CHAR_LENGTH(TRIM(address_text)) BETWEEN 1 AND 200)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE category (
  id BIGINT NOT NULL AUTO_INCREMENT,
  name TEXT NOT NULL,
  enabled BOOLEAN NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT ck_category_enabled CHECK (enabled IN (0, 1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE game (
  id BIGINT NOT NULL AUTO_INCREMENT,
  category_id BIGINT NOT NULL,
  name TEXT NOT NULL,
  languages JSON NOT NULL,
  player_counts JSON NOT NULL,
  daily_rent DECIMAL(12,2) NOT NULL,
  deposit DECIMAL(12,2) NOT NULL,
  total_stock INT NOT NULL,
  occupied_stock INT NOT NULL DEFAULT 0,
  published BOOLEAN NOT NULL,
  PRIMARY KEY (id),
  KEY ix_game_category_published (category_id, published, id),
  CONSTRAINT fk_game_category FOREIGN KEY (category_id) REFERENCES category (id),
  CONSTRAINT ck_game_languages CHECK (JSON_TYPE(languages) = 'ARRAY'),
  CONSTRAINT ck_game_players CHECK (JSON_TYPE(player_counts) = 'ARRAY'),
  CONSTRAINT ck_game_prices CHECK (daily_rent >= 0 AND deposit >= 0),
  CONSTRAINT ck_game_stock CHECK (0 <= occupied_stock AND occupied_stock <= total_stock),
  CONSTRAINT ck_game_published CHECK (published IN (0, 1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE rental_cart (
  customer_id BIGINT NOT NULL,
  rental_days TINYINT NULL,
  PRIMARY KEY (customer_id),
  CONSTRAINT fk_cart_customer FOREIGN KEY (customer_id) REFERENCES account (id),
  CONSTRAINT ck_cart_days CHECK (rental_days IS NULL OR rental_days BETWEEN 3 AND 30)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE cart_item (
  customer_id BIGINT NOT NULL,
  game_id BIGINT NOT NULL,
  PRIMARY KEY (customer_id, game_id),
  KEY ix_cart_item_game (game_id),
  CONSTRAINT fk_cart_item_cart FOREIGN KEY (customer_id) REFERENCES rental_cart (customer_id),
  CONSTRAINT fk_cart_item_game FOREIGN KEY (game_id) REFERENCES game (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE checkout_confirmation (
  id BIGINT NOT NULL AUTO_INCREMENT,
  customer_id BIGINT NOT NULL,
  confirmation_key BINARY(16) NOT NULL,
  request_content JSON NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id),
  UNIQUE KEY uk_confirmation_customer_key (customer_id, confirmation_key),
  CONSTRAINT fk_confirmation_customer FOREIGN KEY (customer_id) REFERENCES account (id),
  CONSTRAINT ck_confirmation_content CHECK (JSON_TYPE(request_content) = 'OBJECT')
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE rental_order (
  id BIGINT NOT NULL AUTO_INCREMENT,
  customer_id BIGINT NOT NULL,
  confirmation_id BIGINT NOT NULL,
  status VARCHAR(24) COLLATE utf8mb4_0900_as_cs NOT NULL,
  rental_days TINYINT NOT NULL,
  rent_amount DECIMAL(18,2) NOT NULL,
  deposit_amount DECIMAL(18,2) NOT NULL,
  recipient_name VARCHAR(30) NOT NULL,
  phone CHAR(11) NOT NULL,
  address_text VARCHAR(200) NOT NULL,
  created_at DATETIME(6) NOT NULL,
  payment_due_at DATETIME(6) NOT NULL,
  payment_result VARCHAR(16) COLLATE utf8mb4_0900_as_cs NULL,
  paid_at DATETIME(6) NULL,
  cancelled_at DATETIME(6) NULL,
  cancel_reason VARCHAR(24) COLLATE utf8mb4_0900_as_cs NULL,
  refund_result VARCHAR(16) COLLATE utf8mb4_0900_as_cs NULL,
  refund_amount DECIMAL(18,2) NULL,
  refunded_at DATETIME(6) NULL,
  shipping_tracking TEXT NULL,
  shipped_at DATETIME(6) NULL,
  auto_receive_at DATETIME(6) NULL,
  received_at DATETIME(6) NULL,
  receipt_source VARCHAR(16) COLLATE utf8mb4_0900_as_cs NULL,
  return_due_at DATETIME(6) NULL,
  return_tracking TEXT NULL,
  return_submitted_at DATETIME(6) NULL,
  completed_at DATETIME(6) NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_order_confirmation (confirmation_id),
  KEY ix_order_customer_created (customer_id, created_at, id),
  KEY ix_order_payment_due (status, payment_due_at, id),
  KEY ix_order_auto_receive (status, auto_receive_at, id),
  CONSTRAINT fk_order_customer FOREIGN KEY (customer_id) REFERENCES account (id),
  CONSTRAINT fk_order_confirmation FOREIGN KEY (confirmation_id) REFERENCES checkout_confirmation (id),
  CONSTRAINT ck_order_status CHECK (status IN
    ('PENDING_PAYMENT', 'PENDING_SHIPMENT', 'SHIPPED', 'RENTING', 'RETURNING', 'COMPLETED', 'CANCELLED')),
  CONSTRAINT ck_order_days CHECK (rental_days BETWEEN 3 AND 30),
  CONSTRAINT ck_order_amounts CHECK (rent_amount >= 0 AND deposit_amount >= 0),
  CONSTRAINT ck_order_recipient CHECK (CHAR_LENGTH(TRIM(recipient_name)) BETWEEN 1 AND 30),
  CONSTRAINT ck_order_phone CHECK (REGEXP_LIKE(phone, '^[0-9]{11}$')),
  CONSTRAINT ck_order_address CHECK (CHAR_LENGTH(TRIM(address_text)) BETWEEN 1 AND 200),
  CONSTRAINT ck_order_payment_due CHECK (payment_due_at = created_at + INTERVAL 5 MINUTE),
  -- 显式 IS NOT NULL 防止 SQL CHECK 的 UNKNOWN 放过不完整字段组。
  CONSTRAINT ck_order_payment_group CHECK (
    (payment_result IS NULL AND paid_at IS NULL) OR
    (payment_result IS NOT NULL AND payment_result = 'SUCCESS' AND paid_at IS NOT NULL
      AND paid_at >= created_at AND paid_at < payment_due_at)),
  CONSTRAINT ck_order_payment_state CHECK (
    (status = 'PENDING_PAYMENT' AND paid_at IS NULL) OR status = 'CANCELLED' OR
    (status IN ('PENDING_SHIPMENT', 'SHIPPED', 'RENTING', 'RETURNING', 'COMPLETED') AND paid_at IS NOT NULL)),
  CONSTRAINT ck_order_cancel_group CHECK (
    (cancelled_at IS NULL AND cancel_reason IS NULL) OR
    (cancelled_at IS NOT NULL AND cancel_reason IS NOT NULL
      AND cancel_reason IN ('CUSTOMER', 'PAYMENT_TIMEOUT') AND cancelled_at >= created_at
      AND (paid_at IS NULL OR cancelled_at >= paid_at)
      AND (cancel_reason <> 'PAYMENT_TIMEOUT' OR (paid_at IS NULL AND cancelled_at >= payment_due_at)))),
  CONSTRAINT ck_order_cancel_state CHECK (
    (status = 'CANCELLED' AND cancelled_at IS NOT NULL) OR (status <> 'CANCELLED' AND cancelled_at IS NULL)),
  CONSTRAINT ck_order_refund_group CHECK (
    (refund_result IS NULL AND refund_amount IS NULL AND refunded_at IS NULL) OR
    (refund_result IS NOT NULL AND refund_result = 'SUCCESS'
      AND refund_amount IS NOT NULL AND refund_amount >= 0 AND refunded_at IS NOT NULL
      AND paid_at IS NOT NULL AND refunded_at >= paid_at)),
  CONSTRAINT ck_order_refund_state CHECK (
    (status = 'COMPLETED' AND refunded_at IS NOT NULL AND refund_amount = deposit_amount AND refunded_at = completed_at) OR
    (status = 'CANCELLED' AND paid_at IS NOT NULL AND refunded_at IS NOT NULL
      AND refund_amount = rent_amount + deposit_amount AND refunded_at = cancelled_at) OR
    (status = 'CANCELLED' AND paid_at IS NULL AND refunded_at IS NULL) OR
    (status NOT IN ('COMPLETED', 'CANCELLED') AND refunded_at IS NULL)),
  CONSTRAINT ck_order_shipping_group CHECK (
    (shipping_tracking IS NULL AND shipped_at IS NULL AND auto_receive_at IS NULL) OR
    (shipping_tracking IS NOT NULL AND CHAR_LENGTH(TRIM(shipping_tracking)) > 0
      AND shipped_at IS NOT NULL AND auto_receive_at IS NOT NULL AND paid_at IS NOT NULL
      AND shipped_at >= paid_at AND auto_receive_at = shipped_at + INTERVAL 72 HOUR)),
  CONSTRAINT ck_order_shipping_state CHECK (
    (status IN ('SHIPPED', 'RENTING', 'RETURNING', 'COMPLETED') AND shipped_at IS NOT NULL) OR
    (status IN ('PENDING_PAYMENT', 'PENDING_SHIPMENT', 'CANCELLED') AND shipped_at IS NULL)),
  CONSTRAINT ck_order_receipt_group CHECK (
    (received_at IS NULL AND receipt_source IS NULL AND return_due_at IS NULL) OR
    (received_at IS NOT NULL AND receipt_source IS NOT NULL AND return_due_at IS NOT NULL
      AND shipped_at IS NOT NULL AND received_at >= shipped_at
      AND ((receipt_source = 'CUSTOMER' AND received_at < auto_receive_at) OR
           (receipt_source = 'SYSTEM' AND received_at = auto_receive_at))
      AND return_due_at = TIMESTAMPADD(DAY, rental_days, received_at))),
  CONSTRAINT ck_order_receipt_state CHECK (
    (status IN ('RENTING', 'RETURNING', 'COMPLETED') AND received_at IS NOT NULL) OR
    (status IN ('PENDING_PAYMENT', 'PENDING_SHIPMENT', 'SHIPPED', 'CANCELLED') AND received_at IS NULL)),
  CONSTRAINT ck_order_return_group CHECK (
    (return_tracking IS NULL AND return_submitted_at IS NULL) OR
    (return_tracking IS NOT NULL AND CHAR_LENGTH(TRIM(return_tracking)) > 0
      AND return_submitted_at IS NOT NULL AND received_at IS NOT NULL AND return_submitted_at >= received_at)),
  CONSTRAINT ck_order_return_state CHECK (
    (status IN ('RETURNING', 'COMPLETED') AND return_submitted_at IS NOT NULL) OR
    (status NOT IN ('RETURNING', 'COMPLETED') AND return_submitted_at IS NULL)),
  CONSTRAINT ck_order_completion CHECK (
    (status = 'COMPLETED' AND completed_at IS NOT NULL AND return_submitted_at IS NOT NULL
      AND completed_at >= return_submitted_at) OR (status <> 'COMPLETED' AND completed_at IS NULL))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE order_item (
  order_id BIGINT NOT NULL,
  game_id BIGINT NOT NULL,
  game_name_snapshot TEXT NOT NULL,
  daily_rent_snapshot DECIMAL(12,2) NOT NULL,
  deposit_snapshot DECIMAL(12,2) NOT NULL,
  PRIMARY KEY (order_id, game_id),
  KEY ix_order_item_game (game_id, order_id),
  CONSTRAINT fk_order_item_order FOREIGN KEY (order_id) REFERENCES rental_order (id),
  CONSTRAINT fk_order_item_game FOREIGN KEY (game_id) REFERENCES game (id),
  CONSTRAINT ck_order_item_prices CHECK (daily_rent_snapshot >= 0 AND deposit_snapshot >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE shipment_notice (
  order_id BIGINT NOT NULL,
  recipient_email TEXT NOT NULL,
  message_id VARCHAR(255) COLLATE utf8mb4_0900_as_cs NOT NULL,
  subject TEXT NOT NULL,
  body TEXT NOT NULL,
  created_at DATETIME(6) NOT NULL,
  round_no INT NOT NULL,
  attempt_no TINYINT NOT NULL,
  state VARCHAR(16) COLLATE utf8mb4_0900_as_cs NOT NULL,
  next_attempt_at DATETIME(6) NULL,
  PRIMARY KEY (order_id),
  UNIQUE KEY uk_notice_message (message_id),
  KEY ix_notice_due (state, next_attempt_at, order_id),
  CONSTRAINT fk_notice_order FOREIGN KEY (order_id) REFERENCES rental_order (id),
  CONSTRAINT ck_notice_round CHECK (round_no >= 1),
  CONSTRAINT ck_notice_attempt CHECK (attempt_no BETWEEN 0 AND 4),
  CONSTRAINT ck_notice_state CHECK (state IN ('READY', 'SENDING', 'WAITING', 'SUCCEEDED', 'EXHAUSTED')),
  CONSTRAINT ck_notice_schedule CHECK (
    (state IN ('READY', 'WAITING') AND next_attempt_at IS NOT NULL) OR
    (state IN ('SENDING', 'SUCCEEDED', 'EXHAUSTED') AND next_attempt_at IS NULL)),
  CONSTRAINT ck_notice_progress CHECK (
    (state = 'READY' AND attempt_no = 0) OR
    (state = 'WAITING' AND attempt_no BETWEEN 1 AND 3) OR
    (state IN ('SENDING', 'SUCCEEDED') AND attempt_no BETWEEN 1 AND 4) OR
    (state = 'EXHAUSTED' AND attempt_no = 4))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE mail_attempt (
  id BIGINT NOT NULL AUTO_INCREMENT,
  notice_order_id BIGINT NOT NULL,
  round_no INT NOT NULL,
  attempt_no TINYINT NOT NULL,
  started_at DATETIME(6) NOT NULL,
  finished_at DATETIME(6) NOT NULL,
  recipient_email TEXT NOT NULL,
  result VARCHAR(16) COLLATE utf8mb4_0900_as_cs NOT NULL,
  failure_reason TEXT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_mail_attempt (notice_order_id, round_no, attempt_no),
  CONSTRAINT fk_attempt_notice FOREIGN KEY (notice_order_id) REFERENCES shipment_notice (order_id),
  CONSTRAINT ck_attempt_round CHECK (round_no >= 1),
  CONSTRAINT ck_attempt_number CHECK (attempt_no BETWEEN 1 AND 4),
  CONSTRAINT ck_attempt_time CHECK (finished_at >= started_at),
  CONSTRAINT ck_attempt_result CHECK (result IN ('SUCCESS', 'FAILURE')),
  CONSTRAINT ck_attempt_failure CHECK (
    result <> 'FAILURE' OR (failure_reason IS NOT NULL AND CHAR_LENGTH(TRIM(failure_reason)) > 0))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE operation_log (
  id BIGINT NOT NULL AUTO_INCREMENT,
  actor_kind VARCHAR(16) COLLATE utf8mb4_0900_as_cs NOT NULL,
  actor_id BIGINT NULL,
  source VARCHAR(16) COLLATE utf8mb4_0900_as_cs NOT NULL,
  action VARCHAR(48) COLLATE utf8mb4_0900_as_cs NOT NULL,
  entity_type VARCHAR(32) COLLATE utf8mb4_0900_as_cs NOT NULL,
  entity_id BIGINT NULL,
  result VARCHAR(16) COLLATE utf8mb4_0900_as_cs NOT NULL,
  detail JSON NULL,
  occurred_at DATETIME(6) NOT NULL,
  recorded_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id),
  KEY ix_log_entity (entity_type, entity_id, id),
  KEY ix_log_recorded (recorded_at, id),
  KEY ix_log_actor (actor_id),
  CONSTRAINT fk_log_actor FOREIGN KEY (actor_id) REFERENCES account (id),
  CONSTRAINT ck_log_actor_kind CHECK (actor_kind IN ('CUSTOMER', 'ADMIN', 'SYSTEM', 'ANONYMOUS')),
  CONSTRAINT ck_log_actor CHECK (
    (actor_kind IN ('CUSTOMER', 'ADMIN') AND actor_id IS NOT NULL) OR
    (actor_kind IN ('SYSTEM', 'ANONYMOUS') AND actor_id IS NULL)),
  CONSTRAINT ck_log_source CHECK (source IN ('REQUEST', 'SCHEDULER')),
  CONSTRAINT ck_log_result CHECK (result IN ('SUCCESS', 'REJECTED', 'FAILED')),
  -- action/entity_type 的其他编码随业务用例确定，不在基础持久层臆造全集。
  CONSTRAINT ck_log_action CHECK (CHAR_LENGTH(TRIM(action)) > 0),
  CONSTRAINT ck_log_entity_type CHECK (CHAR_LENGTH(TRIM(entity_type)) > 0),
  CONSTRAINT ck_log_detail CHECK (detail IS NULL OR JSON_TYPE(detail) = 'OBJECT'),
  CONSTRAINT ck_log_order_event CHECK (
    action <> 'ORDER_STATE_CHANGED' OR
    (entity_type = 'ORDER' AND entity_id IS NOT NULL AND result = 'SUCCESS'
      AND detail IS NOT NULL
      AND JSON_CONTAINS_PATH(detail, 'all', '$.from_status', '$.to_status', '$.reason') = 1
      AND (JSON_TYPE(JSON_EXTRACT(detail, '$.from_status')) = 'NULL' OR
        JSON_UNQUOTE(JSON_EXTRACT(detail, '$.from_status')) COLLATE utf8mb4_0900_as_cs IN
        ('PENDING_PAYMENT', 'PENDING_SHIPMENT', 'SHIPPED', 'RENTING', 'RETURNING', 'COMPLETED', 'CANCELLED'))
      AND JSON_UNQUOTE(JSON_EXTRACT(detail, '$.to_status')) COLLATE utf8mb4_0900_as_cs IN
        ('PENDING_PAYMENT', 'PENDING_SHIPMENT', 'SHIPPED', 'RENTING', 'RETURNING', 'COMPLETED', 'CANCELLED')
      AND JSON_TYPE(JSON_EXTRACT(detail, '$.reason')) = 'STRING'
      AND CHAR_LENGTH(TRIM(JSON_UNQUOTE(JSON_EXTRACT(detail, '$.reason')))) > 0))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
