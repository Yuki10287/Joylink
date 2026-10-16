-- AI 辅助：开发目录演示数据，名称、价格与库存均为虚构样例。
-- 只补充缺失记录；按单进程顺序执行，不重置已有价格、上下架状态或库存。
USE joylink;
SET NAMES utf8mb4;
START TRANSACTION;

INSERT INTO category (name, enabled)
SELECT seed.name, TRUE
FROM (
  SELECT 'JoyLink Demo · 动作冒险' AS name
  UNION ALL
  SELECT 'JoyLink Demo · 家庭派对'
  UNION ALL
  SELECT 'JoyLink Demo · 赛车竞速'
  UNION ALL
  SELECT 'JoyLink Demo · 角色扮演'
  UNION ALL
  SELECT 'JoyLink Demo · 益智解谜'
  UNION ALL
  SELECT 'JoyLink Demo · 模拟经营'
) AS seed
WHERE NOT EXISTS (SELECT 1 FROM category WHERE name = seed.name);

-- 缺货用 total_stock = 0 表示；没有订单的样例不设置库存占用。
INSERT INTO game
  (category_id, name, languages, player_counts, daily_rent, deposit, total_stock, occupied_stock, published)
SELECT category.id, seed.name, seed.languages, seed.player_counts,
  seed.daily_rent, seed.deposit, seed.total_stock, 0, seed.published
FROM (
  SELECT 'JoyLink Demo · 动作冒险' AS category_name, 'JoyLink Demo · 星海远征' AS name, JSON_ARRAY('zh-CN', 'en-US') AS languages, JSON_ARRAY(1, 2, 3, 4) AS player_counts, 12.00 AS daily_rent, 80.00 AS deposit, 2 AS total_stock, TRUE AS published
  UNION ALL
  SELECT 'JoyLink Demo · 家庭派对', 'JoyLink Demo · 迷你派对', JSON_ARRAY('zh-CN'), JSON_ARRAY(2, 3, 4), 8.00, 60.00, 0, TRUE
  UNION ALL
  SELECT 'JoyLink Demo · 动作冒险', 'JoyLink Demo · 下架样例', JSON_ARRAY('en-US'), JSON_ARRAY(1, 2), 5.00, 40.00, 1, FALSE
  UNION ALL
  SELECT 'JoyLink Demo · 动作冒险', 'JoyLink Demo · 森林守望者', JSON_ARRAY('zh-CN', 'en-US'), JSON_ARRAY(1), 9.00, 70.00, 6, TRUE
  UNION ALL
  SELECT 'JoyLink Demo · 动作冒险', 'JoyLink Demo · 天空遗迹', JSON_ARRAY('zh-CN', 'ja-JP'), JSON_ARRAY(1, 2), 11.00, 90.00, 4, TRUE
  UNION ALL
  SELECT 'JoyLink Demo · 动作冒险', 'JoyLink Demo · 极地探险', JSON_ARRAY('en-US'), JSON_ARRAY(1, 2), 7.00, 55.00, 3, TRUE
  UNION ALL
  SELECT 'JoyLink Demo · 家庭派对', 'JoyLink Demo · 厨房大作战', JSON_ARRAY('zh-CN', 'en-US'), JSON_ARRAY(1, 2, 3, 4), 8.00, 60.00, 8, TRUE
  UNION ALL
  SELECT 'JoyLink Demo · 家庭派对', 'JoyLink Demo · 欢乐运动会', JSON_ARRAY('zh-CN', 'ja-JP'), JSON_ARRAY(1, 2, 3, 4), 10.00, 80.00, 5, TRUE
  UNION ALL
  SELECT 'JoyLink Demo · 家庭派对', 'JoyLink Demo · 星光舞台', JSON_ARRAY('zh-CN', 'en-US'), JSON_ARRAY(1, 2, 3, 4), 6.00, 50.00, 4, TRUE
  UNION ALL
  SELECT 'JoyLink Demo · 赛车竞速', 'JoyLink Demo · 彩虹卡丁车', JSON_ARRAY('zh-CN', 'en-US'), JSON_ARRAY(1, 2, 3, 4), 12.00, 100.00, 6, TRUE
  UNION ALL
  SELECT 'JoyLink Demo · 赛车竞速', 'JoyLink Demo · 疾风拉力赛', JSON_ARRAY('zh-CN', 'en-US'), JSON_ARRAY(1, 2), 9.00, 70.00, 3, TRUE
  UNION ALL
  SELECT 'JoyLink Demo · 赛车竞速', 'JoyLink Demo · 未来极速', JSON_ARRAY('en-US', 'ja-JP'), JSON_ARRAY(1, 2), 8.00, 60.00, 0, TRUE
  UNION ALL
  SELECT 'JoyLink Demo · 赛车竞速', 'JoyLink Demo · 山地骑行', JSON_ARRAY('zh-CN'), JSON_ARRAY(1), 5.00, 40.00, 7, TRUE
  UNION ALL
  SELECT 'JoyLink Demo · 角色扮演', 'JoyLink Demo · 月影传说', JSON_ARRAY('zh-CN', 'ja-JP'), JSON_ARRAY(1), 15.00, 120.00, 5, TRUE
  UNION ALL
  SELECT 'JoyLink Demo · 角色扮演', 'JoyLink Demo · 勇者的旅途', JSON_ARRAY('zh-CN', 'en-US'), JSON_ARRAY(1), 13.00, 100.00, 4, TRUE
  UNION ALL
  SELECT 'JoyLink Demo · 角色扮演', 'JoyLink Demo · 星辰物语', JSON_ARRAY('zh-CN', 'en-US', 'ja-JP'), JSON_ARRAY(1, 2), 14.00, 110.00, 2, TRUE
  UNION ALL
  SELECT 'JoyLink Demo · 角色扮演', 'JoyLink Demo · 机械之心', JSON_ARRAY('en-US'), JSON_ARRAY(1), 10.00, 80.00, 3, TRUE
  UNION ALL
  SELECT 'JoyLink Demo · 益智解谜', 'JoyLink Demo · 方块实验室', JSON_ARRAY('zh-CN', 'en-US'), JSON_ARRAY(1, 2), 4.00, 30.00, 10, TRUE
  UNION ALL
  SELECT 'JoyLink Demo · 益智解谜', 'JoyLink Demo · 双人密室', JSON_ARRAY('zh-CN'), JSON_ARRAY(2), 6.00, 40.00, 6, TRUE
  UNION ALL
  SELECT 'JoyLink Demo · 益智解谜', 'JoyLink Demo · 时光拼图', JSON_ARRAY('zh-CN', 'ja-JP'), JSON_ARRAY(1), 3.00, 20.00, 8, TRUE
  UNION ALL
  SELECT 'JoyLink Demo · 益智解谜', 'JoyLink Demo · 机关小岛', JSON_ARRAY('en-US'), JSON_ARRAY(1, 2), 5.00, 35.00, 0, TRUE
  UNION ALL
  SELECT 'JoyLink Demo · 模拟经营', 'JoyLink Demo · 温馨农场', JSON_ARRAY('zh-CN', 'en-US'), JSON_ARRAY(1, 2, 3, 4), 8.00, 60.00, 7, TRUE
  UNION ALL
  SELECT 'JoyLink Demo · 模拟经营', 'JoyLink Demo · 海岛生活', JSON_ARRAY('zh-CN', 'en-US', 'ja-JP'), JSON_ARRAY(1, 2), 10.00, 80.00, 5, TRUE
  UNION ALL
  SELECT 'JoyLink Demo · 模拟经营', 'JoyLink Demo · 城市建造师', JSON_ARRAY('zh-CN'), JSON_ARRAY(1), 7.00, 50.00, 4, FALSE
) AS seed
JOIN category ON category.id = (
  SELECT id FROM category WHERE name = seed.category_name ORDER BY id LIMIT 1)
WHERE NOT EXISTS (
  SELECT 1 FROM game WHERE category_id = category.id AND name = seed.name);

COMMIT;
