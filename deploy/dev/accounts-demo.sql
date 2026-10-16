-- AI 辅助：仅用于本机开发的公开演示账号，不用于部署真实业务。
-- 三个账号的初始密码均为 JoyLinkDemo2026；只插入缺失账号，不重置密码、角色或资料。
USE joylink;
SET NAMES utf8mb4;
START TRANSACTION;

INSERT INTO account (username, password_hash, nickname, email, role)
SELECT seed.username, '$2b$10$3Y5r5Yyoxaoite9WSjaw4eBH/lqtdJ4CHV30N90.JcnhYc5ipFoxm',
  seed.nickname, seed.email, seed.role
FROM (
  SELECT 'demo_admin' AS username, '演示管理员' AS nickname,
    'demo-admin@example.test' AS email, 'ADMIN' AS role
  UNION ALL
  SELECT 'demo_customer', '演示顾客', 'demo-customer@example.test', 'CUSTOMER'
  UNION ALL
  SELECT 'demo_customer2', '演示顾客二', 'demo-customer2@example.test', 'CUSTOMER'
) AS seed
WHERE NOT EXISTS (SELECT 1 FROM account WHERE username = seed.username);

COMMIT;
