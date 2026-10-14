-- AI 辅助：12 表模型的本地目录演示数据；只在缺失时插入，不重置现存库存。
-- 用于本地开发，按单进程执行；分类/游戏名称在正式模型中允许重复。
USE joylink;
START TRANSACTION;

INSERT INTO category (name, enabled)
SELECT 'JoyLink Demo · 动作冒险', TRUE
WHERE NOT EXISTS (SELECT 1 FROM category WHERE name = 'JoyLink Demo · 动作冒险');
INSERT INTO category (name, enabled)
SELECT 'JoyLink Demo · 家庭派对', TRUE
WHERE NOT EXISTS (SELECT 1 FROM category WHERE name = 'JoyLink Demo · 家庭派对');

SET @demo_action_category_id := (
  SELECT id FROM category WHERE name = 'JoyLink Demo · 动作冒险' ORDER BY id LIMIT 1);
SET @demo_party_category_id := (
  SELECT id FROM category WHERE name = 'JoyLink Demo · 家庭派对' ORDER BY id LIMIT 1);

INSERT INTO game
  (category_id, name, languages, player_counts, daily_rent, deposit, total_stock, occupied_stock, published)
SELECT @demo_action_category_id, 'JoyLink Demo · 星海远征',
  JSON_ARRAY('zh-CN', 'en-US'), JSON_ARRAY(1, 2, 3, 4), 12.00, 80.00, 2, 0, TRUE
WHERE NOT EXISTS (
  SELECT 1 FROM game WHERE category_id = @demo_action_category_id AND name = 'JoyLink Demo · 星海远征');

-- 无库存通过总量 0 表达，不伪造没有订单明细对应的占用量。
INSERT INTO game
  (category_id, name, languages, player_counts, daily_rent, deposit, total_stock, occupied_stock, published)
SELECT @demo_party_category_id, 'JoyLink Demo · 迷你派对',
  JSON_ARRAY('zh-CN'), JSON_ARRAY(2, 3, 4), 8.00, 60.00, 0, 0, TRUE
WHERE NOT EXISTS (
  SELECT 1 FROM game WHERE category_id = @demo_party_category_id AND name = 'JoyLink Demo · 迷你派对');

INSERT INTO game
  (category_id, name, languages, player_counts, daily_rent, deposit, total_stock, occupied_stock, published)
SELECT @demo_action_category_id, 'JoyLink Demo · 下架样例',
  JSON_ARRAY('en-US'), JSON_ARRAY(1, 2), 5.00, 40.00, 1, 0, FALSE
WHERE NOT EXISTS (
  SELECT 1 FROM game WHERE category_id = @demo_action_category_id AND name = 'JoyLink Demo · 下架样例');

COMMIT;

SELECT id, name, published, total_stock, occupied_stock,
  total_stock - occupied_stock AS available_stock
FROM game WHERE name LIKE 'JoyLink Demo ·%' ORDER BY id;
