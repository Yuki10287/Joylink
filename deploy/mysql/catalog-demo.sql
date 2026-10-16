-- AI 辅助：真实 Switch 游戏与官方图片；租金、押金参考公开租赁报价。
-- 来源和价格适用范围见 catalog-demo-sources.md。库存、上下架状态仅用于开发演示。
-- 配合当前建表脚本初始化；结构或整套演示数据变更后重新创建开发库。
USE joylink;
SET NAMES utf8mb4;
START TRANSACTION;

CREATE TEMPORARY TABLE demo_game_seed (
  name VARCHAR(100), category_name VARCHAR(30),
  cover_url VARCHAR(2048), description VARCHAR(2000), languages JSON, player_counts JSON,
  daily_rent DECIMAL(12,2), deposit DECIMAL(12,2), total_stock INT, published BOOLEAN
);
INSERT INTO demo_game_seed VALUES
  ('塞尔达传说 王国之泪', '动作冒险', '/media/covers/zelda-tears-of-the-kingdom.jpg', '探索海拉鲁大地、天空岛屿与地下世界，运用林克的新能力组合道具、破解机关，寻找塞尔达公主的下落。', JSON_ARRAY('zh-CN', 'zh-TW', 'en-US', 'ja-JP', 'ko-KR', 'fr-FR', 'it-IT', 'de-DE', 'es-ES', 'nl-NL', 'ru-RU'), JSON_ARRAY(1), 1.20, 228.00, 2, TRUE),
  ('马力欧派对 超级巨星', '家庭派对', '/media/covers/mario-party-superstars.jpg', '在经典棋盘上掷骰前进、收集星星，并挑战历代系列精选的小游戏。支持同机多人竞技。', JSON_ARRAY('zh-CN', 'zh-TW', 'en-US', 'ja-JP', 'ko-KR', 'fr-FR', 'it-IT', 'de-DE', 'es-ES', 'nl-NL', 'pt-PT', 'ru-RU'), JSON_ARRAY(1, 2, 3, 4), 1.20, 162.00, 0, TRUE),
  ('密特罗德 生存恐惧', '动作冒险', '/media/covers/metroid-dread.jpg', '操控萨姆斯探索神秘行星，在相互连通的区域获取能力、寻找出口，并躲避 E.M.M.I. 的追踪。', JSON_ARRAY('zh-CN', 'zh-TW', 'en-US', 'ja-JP', 'ko-KR', 'fr-FR', 'it-IT', 'de-DE', 'es-ES', 'nl-NL', 'ru-RU'), JSON_ARRAY(1), 1.20, 282.00, 1, FALSE),
  ('星之卡比 探索发现', '动作冒险', '/media/covers/kirby-forgotten-land.jpg', '卡比来到文明遗迹与自然交织的世界，以复制能力和塞满嘴变形探索立体关卡，营救瓦豆鲁迪。', JSON_ARRAY('zh-CN', 'zh-TW', 'en-US', 'ja-JP', 'ko-KR', 'fr-FR', 'it-IT', 'de-DE', 'es-ES', 'nl-NL'), JSON_ARRAY(1, 2), 1.20, 228.00, 6, TRUE),
  ('超级马力欧 奥德赛', '动作冒险', '/media/covers/super-mario-odyssey.jpg', '与帽子伙伴凯皮一起乘坐奥德赛号旅行，探索不同国度，运用附身能力收集力量之月。', JSON_ARRAY('zh-CN', 'zh-TW', 'en-US', 'ja-JP', 'ko-KR', 'fr-FR', 'it-IT', 'de-DE', 'es-ES', 'nl-NL', 'ru-RU'), JSON_ARRAY(1, 2), 1.20, 228.00, 4, TRUE),
  ('路易吉洋馆 3', '动作冒险', '/media/covers/luigis-mansion-3.jpg', '胆小的路易吉在幽灵旅馆中寻找同伴，使用鬼怪吸尘器与傀易吉破解机关；另有多人合作和对战模式。', JSON_ARRAY('zh-CN', 'zh-TW', 'en-US', 'ja-JP', 'ko-KR', 'fr-FR', 'it-IT', 'de-DE', 'es-ES', 'nl-NL'), JSON_ARRAY(1, 2, 3, 4, 5, 6, 7, 8), 1.20, 225.60, 3, TRUE),
  ('超级马力欧派对', '家庭派对', '/media/covers/super-mario-party.jpg', '与马力欧和伙伴们在棋盘上争夺星星，游玩使用 Joy-Con 的小游戏，也可组队挑战合作模式。', JSON_ARRAY('zh-CN', 'zh-TW', 'en-US', 'ja-JP', 'ko-KR', 'fr-FR', 'it-IT', 'de-DE', 'es-ES', 'nl-NL', 'ru-RU'), JSON_ARRAY(1, 2, 3, 4), 1.20, 192.00, 8, TRUE),
  ('分享同乐！瓦力欧制造', '家庭派对', '/media/covers/warioware-get-it-together.jpg', '操控拥有不同能力的瓦力欧伙伴，在短促的小关卡中迅速完成任务；故事模式支持双人合作。', JSON_ARRAY('zh-CN', 'zh-TW', 'en-US', 'ja-JP', 'ko-KR', 'fr-FR', 'it-IT', 'de-DE', 'es-ES', 'nl-NL', 'ru-RU'), JSON_ARRAY(1, 2, 3, 4), 1.20, 120.00, 5, TRUE),
  ('任天堂明星大乱斗 特别版', '家庭派对', '/media/covers/super-smash-bros-ultimate.jpg', '来自不同游戏的斗士齐聚竞技场，通过攻击积累对手伤害并将其击出场外，支持同机多人对战。', JSON_ARRAY('zh-CN', 'zh-TW', 'en-US', 'ja-JP', 'ko-KR', 'fr-FR', 'it-IT', 'de-DE', 'es-ES', 'nl-NL', 'ru-RU'), JSON_ARRAY(1, 2, 3, 4, 5, 6, 7, 8), 1.20, 225.60, 4, TRUE),
  ('马力欧赛车 8 豪华版', '运动竞速', '/media/covers/mario-kart-8-deluxe.jpg', '在经典与反重力赛道驾驶卡丁车，用道具争夺名次，或参加专用场地的对战模式。本体不包含付费新增赛道。', JSON_ARRAY('zh-CN', 'zh-TW', 'en-US', 'ja-JP', 'ko-KR', 'fr-FR', 'it-IT', 'de-DE', 'es-ES', 'nl-NL', 'pt-PT', 'ru-RU'), JSON_ARRAY(1, 2, 3, 4), 1.20, 214.80, 6, TRUE),
  ('Nintendo Switch 运动', '运动竞速', '/media/covers/nintendo-switch-sports.jpg', '挥动 Joy-Con 参与网球、保龄球、羽毛球等运动，与家人朋友同机比赛。部分玩法需要腿部固定带。', JSON_ARRAY('zh-CN', 'zh-TW', 'en-US', 'ja-JP', 'ko-KR', 'fr-FR', 'it-IT', 'de-DE', 'es-ES', 'nl-NL', 'pt-PT', 'ru-RU'), JSON_ARRAY(1, 2, 3, 4), 1.20, 204.00, 3, TRUE),
  ('马力欧网球 王牌', '运动竞速', '/media/covers/mario-tennis-aces.jpg', '在网球比赛中运用击球时机、能量与特别招式，与马力欧系列角色展开单打、双打或冒险挑战。', JSON_ARRAY('zh-CN', 'zh-TW', 'en-US', 'ja-JP', 'ko-KR', 'fr-FR', 'it-IT', 'de-DE', 'es-ES', 'nl-NL', 'ru-RU'), JSON_ARRAY(1, 2, 3, 4), 1.20, 126.00, 0, TRUE),
  ('马力欧高尔夫 超级冲冲冲', '运动竞速', '/media/covers/mario-golf-super-rush.jpg', '调整力度与方向击球入洞，体验标准高尔夫和击球后追赶球位的快速高尔夫，也可使用体感挥杆。', JSON_ARRAY('zh-CN', 'zh-TW', 'en-US', 'ja-JP', 'ko-KR', 'fr-FR', 'it-IT', 'de-DE', 'es-ES', 'nl-NL', 'ru-RU'), JSON_ARRAY(1, 2, 3, 4), 1.20, 144.00, 7, TRUE),
  ('异度神剑 3', '角色扮演', '/media/covers/xenoblade-chronicles-3.jpg', '跟随来自敌对阵营的六位主角穿越艾欧尼翁，在广阔区域探索、切换职业并与伙伴协同战斗。', JSON_ARRAY('zh-CN', 'zh-TW', 'en-US', 'ja-JP', 'ko-KR', 'fr-FR', 'it-IT', 'de-DE', 'es-ES'), JSON_ARRAY(1), 1.20, 132.00, 5, TRUE),
  ('宝可梦传说 阿尔宙斯', '角色扮演', '/media/covers/pokemon-legends-arceus.jpg', '前往过去的洗翠地区，观察、捕捉并研究野生宝可梦，完成当地第一本宝可梦图鉴。', JSON_ARRAY('zh-CN', 'zh-TW', 'en-US', 'ja-JP', 'ko-KR', 'fr-FR', 'it-IT', 'de-DE', 'es-ES'), JSON_ARRAY(1), 1.20, 198.00, 4, TRUE),
  ('Fire Emblem Engage', '角色扮演', '/media/covers/fire-emblem-engage.jpg', '在回合制战场上指挥伙伴，借助纹章士戒指的力量安排职业、站位与攻击，守护艾雷欧斯大陆。', JSON_ARRAY('zh-CN', 'zh-TW', 'en-US', 'ja-JP', 'ko-KR', 'fr-FR', 'it-IT', 'de-DE', 'es-ES'), JSON_ARRAY(1), 1.20, 288.00, 2, TRUE),
  ('超级马力欧 RPG', '角色扮演', '/media/covers/super-mario-rpg.jpg', '马力欧与熟悉及全新的伙伴组成队伍，在带有按键时机机制的回合制战斗中寻找星星碎片。', JSON_ARRAY('zh-CN', 'zh-TW', 'en-US', 'ja-JP', 'ko-KR', 'fr-FR', 'it-IT', 'de-DE', 'es-ES', 'nl-NL'), JSON_ARRAY(1), 1.20, 108.00, 3, TRUE),
  ('世界游戏大全 51', '益智解谜', '/media/covers/clubhouse-games-51.jpg', '收录棋类、牌类和轻松运动等 51 种桌面游戏，通过教学了解规则，按不同项目与朋友一起游玩。', JSON_ARRAY('zh-CN', 'zh-TW', 'en-US', 'ja-JP', 'fr-FR', 'it-IT', 'de-DE', 'es-ES', 'nl-NL'), JSON_ARRAY(1, 2, 3, 4), 1.20, 178.80, 10, TRUE),
  ('马力欧 vs. 咚奇刚', '益智解谜', '/media/covers/mario-vs-donkey-kong.jpg', '观察机关、搬运物品并取得钥匙，在平台解谜关卡中追回迷你马力欧，也可与另一位玩家合作。', JSON_ARRAY('zh-CN', 'zh-TW', 'en-US', 'ja-JP', 'ko-KR', 'fr-FR', 'it-IT', 'de-DE', 'es-ES', 'nl-NL'), JSON_ARRAY(1, 2), 1.20, 142.80, 6, TRUE),
  ('前进！奇诺比奥队长', '益智解谜', '/media/covers/captain-toad-treasure-tracker.jpg', '转动视角观察箱庭关卡，引导无法跳跃的奇诺比奥队长避开敌人、寻找宝石与力量之星。此版本不含中文。', JSON_ARRAY('en-US', 'ja-JP', 'fr-FR', 'de-DE', 'es-ES', 'nl-NL'), JSON_ARRAY(1, 2), 1.20, 156.00, 8, TRUE),
  ('灵活脑学校 一起伸展大脑', '益智解谜', '/media/covers/big-brain-academy.jpg', '通过直觉、记忆、分析、计算和知觉五类题目练习思考，支持不同难度下的同机多人比拼。', JSON_ARRAY('zh-CN', 'zh-TW', 'en-US', 'ja-JP', 'ko-KR', 'fr-FR', 'it-IT', 'de-DE', 'es-ES', 'nl-NL', 'ru-RU'), JSON_ARRAY(1, 2, 3, 4), 1.20, 174.00, 0, TRUE),
  ('集合啦！动物森友会', '休闲探索', '/media/covers/animal-crossing-new-horizons.jpg', '从无人岛生活开始，收集素材、制作家具、钓鱼捉虫并布置家园，随着季节变化与岛上居民相处。', JSON_ARRAY('zh-CN', 'zh-TW', 'en-US', 'ja-JP', 'ko-KR', 'fr-FR', 'it-IT', 'de-DE', 'es-ES', 'nl-NL', 'ru-RU'), JSON_ARRAY(1, 2, 3, 4), 3.00, 450.00, 7, TRUE),
  ('New 宝可梦随乐拍', '休闲探索', '/media/covers/new-pokemon-snap.jpg', '乘坐调查车探索蓝蒂尔地区，观察野生宝可梦的姿态与生态，用照片记录它们的特别瞬间。', JSON_ARRAY('zh-CN', 'zh-TW', 'en-US', 'ja-JP', 'ko-KR', 'fr-FR', 'it-IT', 'de-DE', 'es-ES'), JSON_ARRAY(1), 1.20, 130.80, 5, TRUE),
  ('永恒蔚蓝 流光', '休闲探索', '/media/covers/endless-ocean-luminous.jpg', '潜入每次探索都会变化的海域，发现海洋生物、调查海底遗迹，并记录沿途遇见的海中景观。', JSON_ARRAY('zh-CN', 'zh-TW', 'en-US', 'ja-JP', 'ko-KR', 'fr-FR', 'it-IT', 'de-DE', 'es-ES', 'nl-NL'), JSON_ARRAY(1), 3.00, 450.00, 4, FALSE);

INSERT INTO category (name, enabled)
SELECT DISTINCT seed.category_name, TRUE FROM demo_game_seed seed
WHERE NOT EXISTS (SELECT 1 FROM category WHERE name = seed.category_name);

INSERT INTO game (category_id, name, cover_url, description, languages, player_counts,
                  daily_rent, deposit, total_stock, occupied_stock, published)
SELECT c.id, seed.name, seed.cover_url, seed.description, seed.languages, seed.player_counts,
       seed.daily_rent, seed.deposit, seed.total_stock, 0, seed.published
FROM demo_game_seed seed
JOIN category c ON c.id = (SELECT MIN(id) FROM category WHERE name = seed.category_name)
WHERE NOT EXISTS (SELECT 1 FROM game WHERE category_id = c.id AND name = seed.name);

DROP TEMPORARY TABLE demo_game_seed;
COMMIT;
