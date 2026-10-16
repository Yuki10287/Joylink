-- AI 辅助：开发演示收件信息均为虚构；只补充缺失地址，不修改已有地址或默认选择。
USE joylink;
SET NAMES utf8mb4;
START TRANSACTION;

SET @first_customer = (SELECT id FROM account WHERE username = 'demo_customer'
  AND role = 'CUSTOMER' AND NOT EXISTS (SELECT 1 FROM address WHERE customer_id = account.id));
SET @second_customer = (SELECT id FROM account WHERE username = 'demo_customer2'
  AND role = 'CUSTOMER' AND NOT EXISTS (SELECT 1 FROM address WHERE customer_id = account.id));

INSERT INTO address (customer_id, recipient_name, phone, address_text, is_default)
SELECT account.id, seed.recipient, seed.phone, seed.address_text, FALSE
FROM (
  SELECT 'demo_customer' AS username, '演示收件人' AS recipient, '13800000001' AS phone,
    '江苏省南京市栖霞区演示路 1 号（虚构地址）' AS address_text
  UNION ALL SELECT 'demo_customer', '演示收件人', '13800000001', '江苏省南京市鼓楼区演示街 2 号（虚构地址）'
  UNION ALL SELECT 'demo_customer2', '演示收件人二', '13800000002', '江苏省南京市玄武区演示路 3 号（虚构地址）'
) seed JOIN account ON account.username = seed.username AND account.role = 'CUSTOMER'
WHERE NOT EXISTS (SELECT 1 FROM address WHERE customer_id = account.id AND address_text = seed.address_text);

-- 只为首次补充地址的演示账号设置默认，保留已有顾客的选择（包括未设置默认）。
UPDATE address a
JOIN account u ON u.id = a.customer_id
LEFT JOIN address current_default ON current_default.customer_id = a.customer_id AND current_default.is_default
SET a.is_default = TRUE
WHERE current_default.id IS NULL AND a.customer_id IN (@first_customer, @second_customer) AND (
  (u.username = 'demo_customer' AND a.address_text = '江苏省南京市栖霞区演示路 1 号（虚构地址）') OR
  (u.username = 'demo_customer2' AND a.address_text = '江苏省南京市玄武区演示路 3 号（虚构地址）'));

COMMIT;
