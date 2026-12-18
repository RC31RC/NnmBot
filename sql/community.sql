-- 新数据库在 sql/init.sql 后执行；已运行带种子的旧版 init/01 的数据库无需因本次拆分重跑。
-- 紫卡售卖候选由应用资源加载。社区基线只初始化仍在使用的映射和人工资料。
-- 仅承载游戏业务资料初始化：社区白名单及官方业务表的 SELF_MAINTAINED 记录。
-- 数据集锁行、权限、菜单、群聊主题及 JM 命令模板等应用固定数据由 init.sql 提供。
BEGIN;

-- 回廊战甲和灵化适配器按官方业务键保存每周顺序。
-- https://wiki.warframe.com/w/The_Circuit · https://www.warframe.com/en/patch-notes/android/43-0-0
INSERT INTO nnmbot.wf_community_circuit_week (record_key, track, week_number, item_keys, updated_at, version) VALUES
    ('circuit:EXC_NORMAL:1', 'NORMAL', 1, '["/Lotus/Powersuits/Excalibur/Excalibur", "/Lotus/Powersuits/Trinity/Trinity", "/Lotus/Powersuits/Ember/Ember"]'::jsonb, CURRENT_TIMESTAMP, 0),
    ('circuit:EXC_NORMAL:2', 'NORMAL', 2, '["/Lotus/Powersuits/Loki/Loki", "/Lotus/Powersuits/Mag/Mag", "/Lotus/Powersuits/Rhino/Rhino"]'::jsonb, CURRENT_TIMESTAMP, 0),
    ('circuit:EXC_NORMAL:3', 'NORMAL', 3, '["/Lotus/Powersuits/Ninja/Ninja", "/Lotus/Powersuits/Frost/Frost", "/Lotus/Powersuits/Jade/Jade"]'::jsonb, CURRENT_TIMESTAMP, 0),
    ('circuit:EXC_NORMAL:4', 'NORMAL', 4, '["/Lotus/Powersuits/Saryn/Saryn", "/Lotus/Powersuits/Trapper/Trapper", "/Lotus/Powersuits/AntiMatter/Anti"]'::jsonb, CURRENT_TIMESTAMP, 0),
    ('circuit:EXC_NORMAL:5', 'NORMAL', 5, '["/Lotus/Powersuits/Necro/Necro", "/Lotus/Powersuits/Berserker/Berserker", "/Lotus/Powersuits/Paladin/Paladin"]'::jsonb, CURRENT_TIMESTAMP, 0),
    ('circuit:EXC_NORMAL:6', 'NORMAL', 6, '["/Lotus/Powersuits/Pirate/Pirate", "/Lotus/Powersuits/Harlequin/Harlequin", "/Lotus/Powersuits/Magician/Magician"]'::jsonb, CURRENT_TIMESTAMP, 0),
    ('circuit:EXC_NORMAL:7', 'NORMAL', 7, '["/Lotus/Powersuits/Cowgirl/Cowgirl", "/Lotus/Powersuits/Dragon/Dragon", "/Lotus/Powersuits/Brawler/Brawler"]'::jsonb, CURRENT_TIMESTAMP, 0),
    ('circuit:EXC_NORMAL:8', 'NORMAL', 8, '["/Lotus/Powersuits/Ranger/Ranger", "/Lotus/Powersuits/Sandman/Sandman", "/Lotus/Powersuits/Fairy/Fairy"]'::jsonb, CURRENT_TIMESTAMP, 0),
    ('circuit:EXC_NORMAL:9', 'NORMAL', 9, '["/Lotus/Powersuits/Infestation/Infestation", "/Lotus/Powersuits/Bard/Bard", "/Lotus/Powersuits/Priest/Priest"]'::jsonb, CURRENT_TIMESTAMP, 0),
    ('circuit:EXC_NORMAL:10', 'NORMAL', 10, '["/Lotus/Powersuits/Glass/Glass", "/Lotus/Powersuits/Khora/Khora", "/Lotus/Powersuits/Revenant/Revenant"]'::jsonb, CURRENT_TIMESTAMP, 0),
    ('circuit:EXC_NORMAL:11', 'NORMAL', 11, '["/Lotus/Powersuits/Garuda/Garuda", "/Lotus/Powersuits/Pacifist/Pacifist", "/Lotus/Powersuits/IronFrame/IronFrame"]'::jsonb, CURRENT_TIMESTAMP, 0),
    ('circuit:EXC_HARD:1', 'HARD', 1, '["/Lotus/Weapons/Tenno/Rifle/Rifle", "/Lotus/Weapons/Tenno/Pistol/Pistol", "/Lotus/Weapons/Tenno/Melee/LongSword/LongSword", "/Lotus/Weapons/Tenno/Bows/HuntingBow", "/Lotus/Weapons/Tenno/ThrowingWeapons/Kunai"]'::jsonb, CURRENT_TIMESTAMP, 0),
    ('circuit:EXC_HARD:2', 'HARD', 2, '["/Lotus/Weapons/Tenno/Shotgun/FullAutoShotgun", "/Lotus/Weapons/Syndicates/CephalonSuda/Pistols/CSDroidArray", "/Lotus/Weapons/Corpus/Pistols/CrpHandRL/CorpusHandRocketLauncher", "/Lotus/Weapons/Tenno/Rifle/HeavyRifle", "/Lotus/Weapons/Tenno/Melee/Scythe/ParisScythe/ParisScythe"]'::jsonb, CURRENT_TIMESTAMP, 0),
    ('circuit:EXC_HARD:3', 'HARD', 3, '["/Lotus/Weapons/Tenno/Melee/Staff/Staff", "/Lotus/Weapons/Tenno/Rifle/SemiAutoRifle", "/Lotus/Weapons/Tenno/Pistol/AutoPistol", "/Lotus/Weapons/Tenno/Melee/Fist/Fist", "/Lotus/Weapons/Tenno/Shotgun/Shotgun"]'::jsonb, CURRENT_TIMESTAMP, 0),
    ('circuit:EXC_HARD:4', 'HARD', 4, '["/Lotus/Weapons/Tenno/Pistol/HeavyPistol", "/Lotus/Weapons/Tenno/Melee/Maces/PaladinMace/PaladinMaceWeapon", "/Lotus/Weapons/Tenno/Rifle/BoltoRifle", "/Lotus/Weapons/Tenno/Pistol/HandShotGun", "/Lotus/Weapons/Tenno/Melee/Dagger/CeramicDagger"]'::jsonb, CURRENT_TIMESTAMP, 0),
    ('circuit:EXC_HARD:5', 'HARD', 5, '["/Lotus/Weapons/ClanTech/Bio/BioWeapon", "/Lotus/Weapons/Infested/Pistols/InfVomitGun/InfVomitGunWep", "/Lotus/Weapons/Tenno/Melee/Axe/DualInfestedAxesWeapon", "/Lotus/Weapons/Grineer/LongGuns/GrineerSawbladeGun/SawBladeGun", "/Lotus/Weapons/Grineer/Pistols/HeatGun/GrnHeatGun"]'::jsonb, CURRENT_TIMESTAMP, 0),
    ('circuit:EXC_HARD:6', 'HARD', 6, '["/Lotus/Weapons/Grineer/Melee/GrineerTylAxeAndBoar/RegorAxeShield", "/Lotus/Weapons/Tenno/Rifle/TennoAR", "/Lotus/Weapons/Tenno/Pistol/RevolverPistol", "/Lotus/Weapons/Tenno/Melee/Swords/CutlassAndPoignard/TennoCutlass", "/Lotus/Weapons/Tenno/Rifle/BurstRifle"]'::jsonb, CURRENT_TIMESTAMP, 0),
    ('circuit:EXC_HARD:7', 'HARD', 7, '["/Lotus/Weapons/Tenno/Pistols/ConclaveLeverPistol/ConclaveLeverPistol", "/Lotus/Weapons/Tenno/Melee/Hammer/IceHammer/IceHammer", "/Lotus/Weapons/Tenno/Bows/StalkerBow", "/Lotus/Weapons/Tenno/ThrowingWeapons/StalkerKunai", "/Lotus/Weapons/Tenno/Melee/Scythe/StalkerScytheWeapon"]'::jsonb, CURRENT_TIMESTAMP, 0),
    ('circuit:EXC_HARD:8', 'HARD', 8, '["/Lotus/Weapons/ClanTech/Energy/EnergyRifle", "/Lotus/Weapons/Tenno/LongGuns/TnoLeverAction/TnoLeverActionRifle", "/Lotus/Weapons/Corpus/Pistols/CorpusMinigun/CorpusMinigun", "/Lotus/Weapons/Tenno/Pistol/BurstPistol", "/Lotus/Weapons/Tenno/Melee/Swords/TennoSai/TennoSais"]'::jsonb, CURRENT_TIMESTAMP, 0),
    ('circuit:EXC_HARD:9', 'HARD', 9, '["/Lotus/Weapons/Tenno/Rifle/TennoSniperRifle", "/Lotus/Weapons/Grineer/Pistols/GrineerCrossbow/GrineerGooGun", "/Lotus/Weapons/Tenno/Pistols/AutomaticHandCrossbow/AutoCrossBow", "/Lotus/Weapons/Tenno/Melee/Swords/TnoRapier/TnoRapier", "/Lotus/Weapons/Corpus/Melee/KickAndPunch/KickPunchWeapon"]'::jsonb, CURRENT_TIMESTAMP, 0)
ON CONFLICT (record_key) DO NOTHING;

-- 原有纯人工紫卡中文别名及组合；已有同业务身份的记录优先。
INSERT INTO nnmbot.wf_community_riven_alias (record_key, attribute_code, alias_name, updated_at, version)
SELECT '暴击', 'critical_chance', '暴击', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_riven_alias WHERE record_key='暴击');
INSERT INTO nnmbot.wf_community_riven_alias (record_key, attribute_code, alias_name, updated_at, version)
SELECT '基础伤害', 'base_damage_/_melee_damage', '基础伤害', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_riven_alias WHERE record_key='基础伤害');
INSERT INTO nnmbot.wf_community_riven_alias (record_key, attribute_code, alias_name, updated_at, version)
SELECT '基双爆', 'base_damage_/_melee_damage+critical_chance+critical_damage', '基双爆', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_riven_alias WHERE record_key='基双爆');
INSERT INTO nnmbot.wf_community_riven_alias (record_key, attribute_code, alias_name, updated_at, version)
SELECT '多双爆', 'multishot+critical_chance+critical_damage', '多双爆', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_riven_alias WHERE record_key='多双爆');
INSERT INTO nnmbot.wf_community_riven_alias (record_key, attribute_code, alias_name, updated_at, version)
SELECT '滑爆', 'critical_chance_on_slide_attack', '滑爆', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_riven_alias WHERE record_key='滑爆');
INSERT INTO nnmbot.wf_community_riven_alias (record_key, attribute_code, alias_name, updated_at, version)
SELECT '划爆', 'critical_chance_on_slide_attack', '划爆', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_riven_alias WHERE record_key='划爆');

-- BEGIN WARFRAME REFERENCE SEED
-- 离线来源、取舍和校验摘要见 scripts/database/data/warframe-reference-review.json。
-- 中文解释与逐项清单见 scripts/database/data/参考数据核对说明.md。
-- 只插入缺失自维护资料，不覆盖人工记录，不推进缓存版本；请在应用启动前执行。
-- BOSS：只补充本领域的名称／描述，其他业务主表的完整属性保持独立。
INSERT INTO nnmbot.wf_official_boss_root (maintenance_type, bkey, official_name, localized_name, description, enabled, created_at, updated_at, root_state, name_state, name, nameen_state, nameen, namekey_state, namekey, namezh_state, namezh, shardcategory_selection_state, shardcategory_variants_state)
SELECT 'SELF_MAINTAINED', 'SORTIE_BOSS_ALAD', 'Alad V', '阿拉德 V', NULL, true, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 5, 2, 'Alad V', 2, 'Alad V', 2, '/Lotus/Language/Bosses/BossAladV', 2, '阿拉德 V', 0, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_official_boss_root WHERE lower(bkey)=lower('SORTIE_BOSS_ALAD'));
-- BOSS：只补充本领域的名称／描述，其他业务主表的完整属性保持独立。
INSERT INTO nnmbot.wf_official_boss_root (maintenance_type, bkey, official_name, localized_name, description, enabled, created_at, updated_at, root_state, name_state, name, nameen_state, nameen, namekey_state, namekey, namezh_state, namezh, shardcategory_selection_state, shardcategory_variants_state)
SELECT 'SELF_MAINTAINED', 'SORTIE_BOSS_AMBULAS', 'Ambulas', '智踱恐鸟', NULL, true, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 5, 2, 'Ambulas', 2, 'Ambulas', 2, '/Lotus/Language/Game/BossAmbulas', 2, '智踱恐鸟', 0, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_official_boss_root WHERE lower(bkey)=lower('SORTIE_BOSS_AMBULAS'));
-- BOSS：只补充本领域的名称／描述，其他业务主表的完整属性保持独立。
INSERT INTO nnmbot.wf_official_boss_root (maintenance_type, bkey, official_name, localized_name, description, enabled, created_at, updated_at, root_state, name_state, name, nameen_state, nameen, namekey_state, namekey, namezh_state, namezh, shardcategory_selection_state, shardcategory_variants_state)
SELECT 'SELF_MAINTAINED', 'SORTIE_BOSS_CORRUPTED_VOR', 'Corrupted Vor', '堕落的沃尔', NULL, true, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 5, 2, 'Corrupted Vor', 2, 'Corrupted Vor', 2, '/Lotus/Language/Game/VorTwo', 2, '堕落的沃尔', 0, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_official_boss_root WHERE lower(bkey)=lower('SORTIE_BOSS_CORRUPTED_VOR'));
-- BOSS：只补充本领域的名称／描述，其他业务主表的完整属性保持独立。
INSERT INTO nnmbot.wf_official_boss_root (maintenance_type, bkey, official_name, localized_name, description, enabled, created_at, updated_at, root_state, name_state, name, nameen_state, nameen, namekey_state, namekey, namezh_state, namezh, shardcategory_selection_state, shardcategory_variants_state)
SELECT 'SELF_MAINTAINED', 'SORTIE_BOSS_HEK', 'Councilor Vay Hek', '韦·海克议员', NULL, true, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 5, 2, 'Councilor Vay Hek', 2, 'Councilor Vay Hek', 2, '/Lotus/Language/Bosses/BossCouncilorVayHek', 2, '韦·海克议员', 0, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_official_boss_root WHERE lower(bkey)=lower('SORTIE_BOSS_HEK'));
-- BOSS：只补充本领域的名称／描述，其他业务主表的完整属性保持独立。
INSERT INTO nnmbot.wf_official_boss_root (maintenance_type, bkey, official_name, localized_name, description, enabled, created_at, updated_at, root_state, name_state, name, nameen_state, nameen, namekey_state, namekey, namezh_state, namezh, shardcategory_selection_state, shardcategory_variants_state)
SELECT 'SELF_MAINTAINED', 'SORTIE_BOSS_HYENA', 'Hyena Pack', '鬣狗群', NULL, true, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 5, 2, 'Hyena Pack', 2, 'Hyena Pack', 2, '/Lotus/Language/Game/QuadHyena', 2, '鬣狗群', 0, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_official_boss_root WHERE lower(bkey)=lower('SORTIE_BOSS_HYENA'));
-- BOSS：只补充本领域的名称／描述，其他业务主表的完整属性保持独立。
INSERT INTO nnmbot.wf_official_boss_root (maintenance_type, bkey, official_name, localized_name, description, enabled, created_at, updated_at, root_state, name_state, name, nameen_state, nameen, namekey_state, namekey, namezh_state, namezh, shardcategory_selection_state, shardcategory_variants_state)
SELECT 'SELF_MAINTAINED', 'SORTIE_BOSS_INFALAD', 'Mutalist Alad V', '异融阿拉德 V', NULL, true, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 5, 2, 'Mutalist Alad V', 2, 'Mutalist Alad V', 2, '/Lotus/Language/Bosses/BossInfestedAladV', 2, '异融阿拉德 V', 0, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_official_boss_root WHERE lower(bkey)=lower('SORTIE_BOSS_INFALAD'));
-- BOSS：只补充本领域的名称／描述，其他业务主表的完整属性保持独立。
INSERT INTO nnmbot.wf_official_boss_root (maintenance_type, bkey, official_name, localized_name, description, enabled, created_at, updated_at, root_state, name_state, name, nameen_state, nameen, namekey_state, namekey, namezh_state, namezh, shardcategory_selection_state, shardcategory_variants_state)
SELECT 'SELF_MAINTAINED', 'SORTIE_BOSS_JACKAL', 'Jackal', '豺狼', NULL, true, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 5, 2, 'Jackal', 2, 'Jackal', 2, '/Lotus/Language/Game/QuadRobot', 2, '豺狼', 0, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_official_boss_root WHERE lower(bkey)=lower('SORTIE_BOSS_JACKAL'));
-- BOSS：只补充本领域的名称／描述，其他业务主表的完整属性保持独立。
INSERT INTO nnmbot.wf_official_boss_root (maintenance_type, bkey, official_name, localized_name, description, enabled, created_at, updated_at, root_state, name_state, name, nameen_state, nameen, namekey_state, namekey, namezh_state, namezh, shardcategory_selection_state, shardcategory_variants_state)
SELECT 'SELF_MAINTAINED', 'SORTIE_BOSS_KELA', 'Kela De Thaym', '凯拉·德·塞姆', NULL, true, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 5, 2, 'Kela De Thaym', 2, 'Kela De Thaym', 2, '/Lotus/Language/Bosses/BossKelaDeThaym', 2, '凯拉·德·塞姆', 0, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_official_boss_root WHERE lower(bkey)=lower('SORTIE_BOSS_KELA'));
-- BOSS：只补充本领域的名称／描述，其他业务主表的完整属性保持独立。
INSERT INTO nnmbot.wf_official_boss_root (maintenance_type, bkey, official_name, localized_name, description, enabled, created_at, updated_at, root_state, name_state, name, nameen_state, nameen, namekey_state, namekey, namezh_state, namezh, shardcategory_selection_state, shardcategory_variants_state)
SELECT 'SELF_MAINTAINED', 'SORTIE_BOSS_KRIL', 'Lech Kril', 'Lech Kril 中尉', NULL, true, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 5, 2, 'Lech Kril', 2, 'Lech Kril', 2, '/Lotus/Language/Bosses/BossLieutenantLechKril', 2, 'Lech Kril 中尉', 0, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_official_boss_root WHERE lower(bkey)=lower('SORTIE_BOSS_KRIL'));
-- BOSS：只补充本领域的名称／描述，其他业务主表的完整属性保持独立。
INSERT INTO nnmbot.wf_official_boss_root (maintenance_type, bkey, official_name, localized_name, description, enabled, created_at, updated_at, root_state, name_state, name, nameen_state, nameen, namekey_state, namekey, namezh_state, namezh, shardcategory_selection_state, shardcategory_variants_state)
SELECT 'SELF_MAINTAINED', 'SORTIE_BOSS_LEPHANTIS', 'Lephantis', '雷凡魔像', NULL, true, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 5, 2, 'Lephantis', 2, 'Lephantis', 2, '/Lotus/Language/Bosses/BossLephantis', 2, '雷凡魔像', 0, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_official_boss_root WHERE lower(bkey)=lower('SORTIE_BOSS_LEPHANTIS'));
-- BOSS：只补充本领域的名称／描述，其他业务主表的完整属性保持独立。
INSERT INTO nnmbot.wf_official_boss_root (maintenance_type, bkey, official_name, localized_name, description, enabled, created_at, updated_at, root_state, name_state, name, nameen_state, nameen, namekey_state, namekey, namezh_state, namezh, shardcategory_selection_state, shardcategory_variants_state)
SELECT 'SELF_MAINTAINED', 'SORTIE_BOSS_NEF', 'Nef Anyo', '奈富·安尤', NULL, true, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 5, 2, 'Nef Anyo', 2, 'Nef Anyo', 2, '/Lotus/Language/Bosses/NefAnyoName', 2, '奈富·安尤', 0, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_official_boss_root WHERE lower(bkey)=lower('SORTIE_BOSS_NEF'));
-- BOSS：只补充本领域的名称／描述，其他业务主表的完整属性保持独立。
INSERT INTO nnmbot.wf_official_boss_root (maintenance_type, bkey, official_name, localized_name, description, enabled, created_at, updated_at, root_state, name_state, name, nameen_state, nameen, namekey_state, namezh_state, namezh, shardcategory_selection_state, shardcategory_variants_state)
SELECT 'SELF_MAINTAINED', 'SORTIE_BOSS_PAAZUL', 'Archon Paazul', '帕祖', NULL, true, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 5, 2, 'Archon Paazul', 2, 'Archon Paazul', 0, 2, '帕祖', 0, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_official_boss_root WHERE lower(bkey)=lower('SORTIE_BOSS_PAAZUL'));
-- BOSS：只补充本领域的名称／描述，其他业务主表的完整属性保持独立。
INSERT INTO nnmbot.wf_official_boss_root (maintenance_type, bkey, official_name, localized_name, description, enabled, created_at, updated_at, root_state, name_state, name, nameen_state, nameen, namekey_state, namekey, namezh_state, namezh, shardcategory_selection_state, shardcategory_variants_state)
SELECT 'SELF_MAINTAINED', 'SORTIE_BOSS_PHORID', 'Phorid', 'Phorid', NULL, true, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 5, 2, 'Phorid', 2, 'Phorid', 2, '/Lotus/Language/Bosses/BossPhorid', 2, 'Phorid', 0, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_official_boss_root WHERE lower(bkey)=lower('SORTIE_BOSS_PHORID'));
-- BOSS：只补充本领域的名称／描述，其他业务主表的完整属性保持独立。
INSERT INTO nnmbot.wf_official_boss_root (maintenance_type, bkey, official_name, localized_name, description, enabled, created_at, updated_at, root_state, name_state, name, nameen_state, nameen, namekey_state, namekey, namezh_state, namezh, shardcategory_selection_state, shardcategory_variants_state)
SELECT 'SELF_MAINTAINED', 'SORTIE_BOSS_RAPTOR', 'Raptor', '猛禽', NULL, true, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 5, 2, 'Raptor', 2, 'Raptor', 2, '/Lotus/Language/Game/Raptor', 2, '猛禽', 0, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_official_boss_root WHERE lower(bkey)=lower('SORTIE_BOSS_RAPTOR'));
-- BOSS：只补充本领域的名称／描述，其他业务主表的完整属性保持独立。
INSERT INTO nnmbot.wf_official_boss_root (maintenance_type, bkey, official_name, localized_name, description, enabled, created_at, updated_at, root_state, name_state, name, nameen_state, nameen, namekey_state, namekey, namezh_state, namezh, shardcategory_selection_state, shardcategory_variants_state)
SELECT 'SELF_MAINTAINED', 'SORTIE_BOSS_RUK', 'General Sargas Ruk', 'Sargas Ruk 将军', NULL, true, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 5, 2, 'General Sargas Ruk', 2, 'General Sargas Ruk', 2, '/Lotus/Language/Bosses/BossGeneralSargasRuk', 2, 'Sargas Ruk 将军', 0, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_official_boss_root WHERE lower(bkey)=lower('SORTIE_BOSS_RUK'));
-- BOSS：只补充本领域的名称／描述，其他业务主表的完整属性保持独立。
INSERT INTO nnmbot.wf_official_boss_root (maintenance_type, bkey, official_name, localized_name, description, enabled, created_at, updated_at, root_state, name_state, name, nameen_state, nameen, namekey_state, namekey, namezh_state, namezh, shardcategory_selection_state, shardcategory_variants_state)
SELECT 'SELF_MAINTAINED', 'SORTIE_BOSS_TYL', 'Tyl Regor', '泰尔·雷工', NULL, true, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 5, 2, 'Tyl Regor', 2, 'Tyl Regor', 2, '/Lotus/Language/Bosses/BossTylRegor', 2, '泰尔·雷工', 0, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_official_boss_root WHERE lower(bkey)=lower('SORTIE_BOSS_TYL'));
-- BOSS：只补充本领域的名称／描述，其他业务主表的完整属性保持独立。
INSERT INTO nnmbot.wf_official_boss_root (maintenance_type, bkey, official_name, localized_name, description, enabled, created_at, updated_at, root_state, name_state, name, nameen_state, nameen, namekey_state, namekey, namezh_state, namezh, shardcategory_selection_state, shardcategory_variants_state)
SELECT 'SELF_MAINTAINED', 'SORTIE_BOSS_VOR', 'Captain Vor', '沃尔上尉', NULL, true, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 5, 2, 'Captain Vor', 2, 'Captain Vor', 2, '/Lotus/Language/Bosses/BossCaptainVor', 2, '沃尔上尉', 0, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_official_boss_root WHERE lower(bkey)=lower('SORTIE_BOSS_VOR'));
-- ITEM_LOCALIZATION：只补充本领域的名称／描述，其他业务主表的完整属性保持独立。
INSERT INTO nnmbot.wf_official_item_localization_root (maintenance_type, bkey, official_name, localized_name, description, enabled, created_at, updated_at, root_state, description_value_state, iconurl_state, name_state, uniquename_state, uniquename, zhdescription_state, zhdescription, zhname_state, zhname)
SELECT 'SELF_MAINTAINED', '/Lotus/Upgrades/Calendar/AbilityStrength', NULL, '力量飙升', '增加25%技能强度。', true, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 5, 0, 0, 0, 2, '/Lotus/Upgrades/Calendar/AbilityStrength', 2, '增加25%技能强度。', 2, '力量飙升'
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_official_item_localization_root WHERE lower(bkey)=lower('/Lotus/Upgrades/Calendar/AbilityStrength'));
-- ITEM_LOCALIZATION：只补充本领域的名称／描述，其他业务主表的完整属性保持独立。
INSERT INTO nnmbot.wf_official_item_localization_root (maintenance_type, bkey, official_name, localized_name, description, enabled, created_at, updated_at, root_state, description_value_state, iconurl_state, name_state, uniquename_state, uniquename, zhdescription_state, zhdescription, zhname_state, zhname)
SELECT 'SELF_MAINTAINED', '/Lotus/Upgrades/Calendar/Armor', NULL, '硬化装甲', '增加250护甲。', true, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 5, 0, 0, 0, 2, '/Lotus/Upgrades/Calendar/Armor', 2, '增加250护甲。', 2, '硬化装甲'
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_official_item_localization_root WHERE lower(bkey)=lower('/Lotus/Upgrades/Calendar/Armor'));
-- ITEM_LOCALIZATION：只补充本领域的名称／描述，其他业务主表的完整属性保持独立。
INSERT INTO nnmbot.wf_official_item_localization_root (maintenance_type, bkey, official_name, localized_name, description, enabled, created_at, updated_at, root_state, description_value_state, iconurl_state, name_state, uniquename_state, uniquename, zhdescription_state, zhdescription, zhname_state, zhname)
SELECT 'SELF_MAINTAINED', '/Lotus/Upgrades/Calendar/AttackAndMovementSpeedOnCritMelee', NULL, '快刀斩乱麻', '近战暴击有几率增加5%攻击速度和移动速度，持续10秒。', true, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 5, 0, 0, 0, 2, '/Lotus/Upgrades/Calendar/AttackAndMovementSpeedOnCritMelee', 2, '近战暴击有几率增加5%攻击速度和移动速度，持续10秒。', 2, '快刀斩乱麻'
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_official_item_localization_root WHERE lower(bkey)=lower('/Lotus/Upgrades/Calendar/AttackAndMovementSpeedOnCritMelee'));
-- ITEM_LOCALIZATION：只补充本领域的名称／描述，其他业务主表的完整属性保持独立。
INSERT INTO nnmbot.wf_official_item_localization_root (maintenance_type, bkey, official_name, localized_name, description, enabled, created_at, updated_at, root_state, description_value_state, iconurl_state, name_state, uniquename_state, uniquename, zhdescription_state, zhdescription, zhname_state, zhname)
SELECT 'SELF_MAINTAINED', '/Lotus/Upgrades/Calendar/CompanionsRadiationChance', NULL, '友军余波', '分身或同伴的攻击有25%几率造成辐射异常状态。', true, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 5, 0, 0, 0, 2, '/Lotus/Upgrades/Calendar/CompanionsRadiationChance', 2, '分身或同伴的攻击有25%几率造成辐射异常状态。', 2, '友军余波'
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_official_item_localization_root WHERE lower(bkey)=lower('/Lotus/Upgrades/Calendar/CompanionsRadiationChance'));
-- ITEM_LOCALIZATION：只补充本领域的名称／描述，其他业务主表的完整属性保持独立。
INSERT INTO nnmbot.wf_official_item_localization_root (maintenance_type, bkey, official_name, localized_name, description, enabled, created_at, updated_at, root_state, description_value_state, iconurl_state, name_state, uniquename_state, uniquename, zhdescription_state, zhname_state, zhname)
SELECT 'SELF_MAINTAINED', '/Lotus/Upgrades/Calendar/ElectricDamagePerDistance', NULL, '远距电击', NULL, true, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 5, 0, 0, 0, 2, '/Lotus/Upgrades/Calendar/ElectricDamagePerDistance', 0, 2, '远距电击'
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_official_item_localization_root WHERE lower(bkey)=lower('/Lotus/Upgrades/Calendar/ElectricDamagePerDistance'));
-- ITEM_LOCALIZATION：只补充本领域的名称／描述，其他业务主表的完整属性保持独立。
INSERT INTO nnmbot.wf_official_item_localization_root (maintenance_type, bkey, official_name, localized_name, description, enabled, created_at, updated_at, root_state, description_value_state, iconurl_state, name_state, uniquename_state, uniquename, zhdescription_state, zhdescription, zhname_state, zhname)
SELECT 'SELF_MAINTAINED', '/Lotus/Upgrades/Calendar/ElectricStatusDamageAndChance', NULL, '瓶装闪电', '为所有武器增加25%的异常状态伤害和电击异常状态触发几率。', true, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 5, 0, 0, 0, 2, '/Lotus/Upgrades/Calendar/ElectricStatusDamageAndChance', 2, '为所有武器增加25%的异常状态伤害和电击异常状态触发几率。', 2, '瓶装闪电'
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_official_item_localization_root WHERE lower(bkey)=lower('/Lotus/Upgrades/Calendar/ElectricStatusDamageAndChance'));
-- ITEM_LOCALIZATION：只补充本领域的名称／描述，其他业务主表的完整属性保持独立。
INSERT INTO nnmbot.wf_official_item_localization_root (maintenance_type, bkey, official_name, localized_name, description, enabled, created_at, updated_at, root_state, description_value_state, iconurl_state, name_state, uniquename_state, uniquename, zhdescription_state, zhdescription, zhname_state, zhname)
SELECT 'SELF_MAINTAINED', '/Lotus/Upgrades/Calendar/EnergyRestoration', NULL, '特浓咖啡', '增加每秒2能量恢复。', true, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 5, 0, 0, 0, 2, '/Lotus/Upgrades/Calendar/EnergyRestoration', 2, '增加每秒2能量恢复。', 2, '特浓咖啡'
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_official_item_localization_root WHERE lower(bkey)=lower('/Lotus/Upgrades/Calendar/EnergyRestoration'));
-- ITEM_LOCALIZATION：只补充本领域的名称／描述，其他业务主表的完整属性保持独立。
INSERT INTO nnmbot.wf_official_item_localization_root (maintenance_type, bkey, official_name, localized_name, description, enabled, created_at, updated_at, root_state, description_value_state, iconurl_state, name_state, uniquename_state, uniquename, zhdescription_state, zhdescription, zhname_state, zhname)
SELECT 'SELF_MAINTAINED', '/Lotus/Upgrades/Calendar/ExplodingHealthOrbs', NULL, '劣质医疗', '生命球拾取后会产生范围10米的爆炸，伤害附近的敌人。每击中一个敌人，增加50护甲，持续30秒。', true, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 5, 0, 0, 0, 2, '/Lotus/Upgrades/Calendar/ExplodingHealthOrbs', 2, '生命球拾取后会产生范围10米的爆炸，伤害附近的敌人。每击中一个敌人，增加50护甲，持续30秒。', 2, '劣质医疗'
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_official_item_localization_root WHERE lower(bkey)=lower('/Lotus/Upgrades/Calendar/ExplodingHealthOrbs'));
-- ITEM_LOCALIZATION：只补充本领域的名称／描述，其他业务主表的完整属性保持独立。
INSERT INTO nnmbot.wf_official_item_localization_root (maintenance_type, bkey, official_name, localized_name, description, enabled, created_at, updated_at, root_state, description_value_state, iconurl_state, name_state, uniquename_state, uniquename, zhdescription_state, zhdescription, zhname_state, zhname)
SELECT 'SELF_MAINTAINED', '/Lotus/Upgrades/Calendar/FinisherChancePerComboMultiplier', NULL, '杀意连段', '连击倍率将增加敌人在受到近战攻击后进入可处决状态的几率。每层倍率提高5%几率，使用凯旋之爪Prime时最大可达65%', true, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 5, 0, 0, 0, 2, '/Lotus/Upgrades/Calendar/FinisherChancePerComboMultiplier', 2, '连击倍率将增加敌人在受到近战攻击后进入可处决状态的几率。每层倍率提高5%几率，使用凯旋之爪Prime时最大可达65%', 2, '杀意连段'
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_official_item_localization_root WHERE lower(bkey)=lower('/Lotus/Upgrades/Calendar/FinisherChancePerComboMultiplier'));
-- ITEM_LOCALIZATION：只补充本领域的名称／描述，其他业务主表的完整属性保持独立。
INSERT INTO nnmbot.wf_official_item_localization_root (maintenance_type, bkey, official_name, localized_name, description, enabled, created_at, updated_at, root_state, description_value_state, iconurl_state, name_state, uniquename_state, uniquename, zhdescription_state, zhdescription, zhname_state, zhname)
SELECT 'SELF_MAINTAINED', '/Lotus/Upgrades/Calendar/GasChanceToPrimaryAndSecondary', NULL, '毒气弹头', '主要武器和副武器增加25%毒气触发几率。', true, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 5, 0, 0, 0, 2, '/Lotus/Upgrades/Calendar/GasChanceToPrimaryAndSecondary', 2, '主要武器和副武器增加25%毒气触发几率。', 2, '毒气弹头'
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_official_item_localization_root WHERE lower(bkey)=lower('/Lotus/Upgrades/Calendar/GasChanceToPrimaryAndSecondary'));
-- ITEM_LOCALIZATION：只补充本领域的名称／描述，其他业务主表的完整属性保持独立。
INSERT INTO nnmbot.wf_official_item_localization_root (maintenance_type, bkey, official_name, localized_name, description, enabled, created_at, updated_at, root_state, description_value_state, iconurl_state, name_state, uniquename_state, uniquename, zhdescription_state, zhdescription, zhname_state, zhname)
SELECT 'SELF_MAINTAINED', '/Lotus/Upgrades/Calendar/HealingEffects', NULL, '应急特效药', '所有补给球拾取物提供的恢复效果提高25%。', true, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 5, 0, 0, 0, 2, '/Lotus/Upgrades/Calendar/HealingEffects', 2, '所有补给球拾取物提供的恢复效果提高25%。', 2, '应急特效药'
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_official_item_localization_root WHERE lower(bkey)=lower('/Lotus/Upgrades/Calendar/HealingEffects'));
-- ITEM_LOCALIZATION：只补充本领域的名称／描述，其他业务主表的完整属性保持独立。
INSERT INTO nnmbot.wf_official_item_localization_root (maintenance_type, bkey, official_name, localized_name, description, enabled, created_at, updated_at, root_state, description_value_state, iconurl_state, name_state, uniquename_state, uniquename, zhdescription_state, zhdescription, zhname_state, zhname)
SELECT 'SELF_MAINTAINED', '/Lotus/Upgrades/Calendar/MagazineCapacity', NULL, '重型弹夹', '增加25% 的弹匣容量。', true, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 5, 0, 0, 0, 2, '/Lotus/Upgrades/Calendar/MagazineCapacity', 2, '增加25% 的弹匣容量。', 2, '重型弹夹'
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_official_item_localization_root WHERE lower(bkey)=lower('/Lotus/Upgrades/Calendar/MagazineCapacity'));
-- ITEM_LOCALIZATION：只补充本领域的名称／描述，其他业务主表的完整属性保持独立。
INSERT INTO nnmbot.wf_official_item_localization_root (maintenance_type, bkey, official_name, localized_name, description, enabled, created_at, updated_at, root_state, description_value_state, iconurl_state, name_state, uniquename_state, uniquename, zhdescription_state, zhdescription, zhname_state, zhname)
SELECT 'SELF_MAINTAINED', '/Lotus/Upgrades/Calendar/MagnetStatusPull', NULL, '引力', 'C:磁力异常状态会将1米范围内的敌人拉近，每层磁力异常状态将增加1米范围。', true, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 5, 0, 0, 0, 2, '/Lotus/Upgrades/Calendar/MagnetStatusPull', 2, 'C:磁力异常状态会将1米范围内的敌人拉近，每层磁力异常状态将增加1米范围。', 2, '引力'
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_official_item_localization_root WHERE lower(bkey)=lower('/Lotus/Upgrades/Calendar/MagnetStatusPull'));
-- ITEM_LOCALIZATION：只补充本领域的名称／描述，其他业务主表的完整属性保持独立。
INSERT INTO nnmbot.wf_official_item_localization_root (maintenance_type, bkey, official_name, localized_name, description, enabled, created_at, updated_at, root_state, description_value_state, iconurl_state, name_state, uniquename_state, uniquename, zhdescription_state, zhdescription, zhname_state, zhname)
SELECT 'SELF_MAINTAINED', '/Lotus/Upgrades/Calendar/MeleeAttackSpeed', NULL, '绝不留情', '近战攻击速度 +25%。', true, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 5, 0, 0, 0, 2, '/Lotus/Upgrades/Calendar/MeleeAttackSpeed', 2, '近战攻击速度 +25%。', 2, '绝不留情'
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_official_item_localization_root WHERE lower(bkey)=lower('/Lotus/Upgrades/Calendar/MeleeAttackSpeed'));
-- ITEM_LOCALIZATION：只补充本领域的名称／描述，其他业务主表的完整属性保持独立。
INSERT INTO nnmbot.wf_official_item_localization_root (maintenance_type, bkey, official_name, localized_name, description, enabled, created_at, updated_at, root_state, description_value_state, iconurl_state, name_state, uniquename_state, uniquename, zhdescription_state, zhdescription, zhname_state, zhname)
SELECT 'SELF_MAINTAINED', '/Lotus/Upgrades/Calendar/MeleeCritChance', NULL, '熟能生巧', '增加20%近战暴击几率(重击时x2)', true, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 5, 0, 0, 0, 2, '/Lotus/Upgrades/Calendar/MeleeCritChance', 2, '增加20%近战暴击几率(重击时x2)', 2, '熟能生巧'
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_official_item_localization_root WHERE lower(bkey)=lower('/Lotus/Upgrades/Calendar/MeleeCritChance'));
-- ITEM_LOCALIZATION：只补充本领域的名称／描述，其他业务主表的完整属性保持独立。
INSERT INTO nnmbot.wf_official_item_localization_root (maintenance_type, bkey, official_name, localized_name, description, enabled, created_at, updated_at, root_state, description_value_state, iconurl_state, name_state, uniquename_state, uniquename, zhdescription_state, zhdescription, zhname_state, zhname)
SELECT 'SELF_MAINTAINED', '/Lotus/Upgrades/Calendar/OrbsDuplicateOnPickup', NULL, '靶向治疗', '可通过射击生命球来拾取它们。生命球拾取后有25%的几率复制。', true, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 5, 0, 0, 0, 2, '/Lotus/Upgrades/Calendar/OrbsDuplicateOnPickup', 2, '可通过射击生命球来拾取它们。生命球拾取后有25%的几率复制。', 2, '靶向治疗'
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_official_item_localization_root WHERE lower(bkey)=lower('/Lotus/Upgrades/Calendar/OrbsDuplicateOnPickup'));
-- ITEM_LOCALIZATION：只补充本领域的名称／描述，其他业务主表的完整属性保持独立。
INSERT INTO nnmbot.wf_official_item_localization_root (maintenance_type, bkey, official_name, localized_name, description, enabled, created_at, updated_at, root_state, description_value_state, iconurl_state, name_state, uniquename_state, uniquename, zhdescription_state, zhdescription, zhname_state, zhname)
SELECT 'SELF_MAINTAINED', '/Lotus/Upgrades/Calendar/ReviveEnemyAsSpectreOnKill', NULL, '救赎契机', '敌人死亡时每有一层异常状态，就增加1%的几率复活为友方魅影。持续30秒。', true, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 5, 0, 0, 0, 2, '/Lotus/Upgrades/Calendar/ReviveEnemyAsSpectreOnKill', 2, '敌人死亡时每有一层异常状态，就增加1%的几率复活为友方魅影。持续30秒。', 2, '救赎契机'
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_official_item_localization_root WHERE lower(bkey)=lower('/Lotus/Upgrades/Calendar/ReviveEnemyAsSpectreOnKill'));
-- 社区alias：按业务内容去重，多目标别名分别保留，既有人工记录优先。
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:d47deffa0afaedec5e17b7916c5ff6c40a04cd4f592c33fbeea23e20deaf9392', 'C喷', '弧电离子枪', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:d47deffa0afaedec5e17b7916c5ff6c40a04cd4f592c33fbeea23e20deaf9392' OR (alias_name='C喷' AND target_name='弧电离子枪'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:69ac9bd897914f77a055f61e6ac8be1611ea4ee213c431e8493009fb0aed66cf', 'C矛', '铁晶磁轨炮', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:69ac9bd897914f77a055f61e6ac8be1611ea4ee213c431e8493009fb0aed66cf' OR (alias_name='C矛' AND target_name='铁晶磁轨炮'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:6195617da4ebed89b5d869f0206351f46e9de41eb4228262d03378030f79e8f0', 'DJ P', 'Octavia Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:6195617da4ebed89b5d869f0206351f46e9de41eb4228262d03378030f79e8f0' OR (alias_name='DJ P' AND target_name='Octavia Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:e6bed4933b7759da3ab328b1c02b73887d809bb8d7854298e03f7a6147a2e65b', 'Dj', 'Octavia', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:e6bed4933b7759da3ab328b1c02b73887d809bb8d7854298e03f7a6147a2e65b' OR (alias_name='Dj' AND target_name='Octavia'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:0702db8bb6124cdda0be0951b7a5b2b95c313fe094138e6226b618af0cabc728', 'I鞭', '脊椎节鞭', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:0702db8bb6124cdda0be0951b7a5b2b95c313fe094138e6226b618af0cabc728' OR (alias_name='I鞭' AND target_name='脊椎节鞭'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:c840a2a85b55333fb06d24a293df6b3453ef493a9119d84eb95a0f19f95a9572', 'O炮', '奥堤克光子枪', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:c840a2a85b55333fb06d24a293df6b3453ef493a9119d84eb95a0f19f95a9572' OR (alias_name='O炮' AND target_name='奥堤克光子枪'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:97a8f64ee4de8fafb0b9f8ab7a42b1af5e09af4e5d22a70dec3fe6c0f013e131', '☯️暗影阴阳双子生 PRIME', 'EQUINOX PRIME', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:97a8f64ee4de8fafb0b9f8ab7a42b1af5e09af4e5d22a70dec3fe6c0f013e131' OR (alias_name='☯️暗影阴阳双子生 PRIME' AND target_name='EQUINOX PRIME'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:6bd776af8e306a9a23becbe47c1746ee4332bb5e37cf71dbd5f252e229604fb6', '☵♒︎💧水男 PRIME', 'HYDROID PRIME', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:6bd776af8e306a9a23becbe47c1746ee4332bb5e37cf71dbd5f252e229604fb6' OR (alias_name='☵♒︎💧水男 PRIME' AND target_name='HYDROID PRIME'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:de81d9983fddf5973161b19ecc9f97bb3b082d3dd89b8da9bbf51e53ed42097f', '✝主教 PRIME', 'HARROW PRIME', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:de81d9983fddf5973161b19ecc9f97bb3b082d3dd89b8da9bbf51e53ed42097f' OR (alias_name='✝主教 PRIME' AND target_name='HARROW PRIME'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:c417071123179494c8897ada591201462560da1550fc5144d9c5bfb1ea25a7af', '一拳超人', 'Atlas', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:c417071123179494c8897ada591201462560da1550fc5144d9c5bfb1ea25a7af' OR (alias_name='一拳超人' AND target_name='Atlas'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:cf1cfc70ef76984f7ba41a6d73c8b0f4d78f68a26641b0a08aeab3216a2ddaf3', '三位一体 PRIME', 'TRINITY PRIME', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:cf1cfc70ef76984f7ba41a6d73c8b0f4d78f68a26641b0a08aeab3216a2ddaf3' OR (alias_name='三位一体 PRIME' AND target_name='TRINITY PRIME'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:61a373f9b67277f05ecac69bac5497e26628a4270c09cf3768f49a1b6c39c8bf', '三傻', 'Hydrolyst', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:61a373f9b67277f05ecac69bac5497e26628a4270c09cf3768f49a1b6c39c8bf' OR (alias_name='三傻' AND target_name='Hydrolyst'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:5f73719962746d75c44d90dc8e59490ca7932577c05b003ad2feaa50cdc34260', '主教', 'Harrow', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:5f73719962746d75c44d90dc8e59490ca7932577c05b003ad2feaa50cdc34260' OR (alias_name='主教' AND target_name='Harrow'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:21c51e82db6dca4d1ca778a004f93f00a60e385fe8635eec1561425040b00fc1', '主教 P', 'Harrow Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:21c51e82db6dca4d1ca778a004f93f00a60e385fe8635eec1561425040b00fc1' OR (alias_name='主教 P' AND target_name='Harrow Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:2ad781d938b682c48a429d3c1c27c568aa8d6ff393787939d278c158ed93d2a6', '二傻', 'Gantulyst', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:2ad781d938b682c48a429d3c1c27c568aa8d6ff393787939d278c158ed93d2a6' OR (alias_name='二傻' AND target_name='Gantulyst'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:a2bc925b25db9c491b4165eee797a86c32fda571f55f51a38194e4706565ca13', '人马', 'Dagath', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:a2bc925b25db9c491b4165eee797a86c32fda571f55f51a38194e4706565ca13' OR (alias_name='人马' AND target_name='Dagath'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:2106b0e34775829b1c087e02c1483f6265396f7b292be487d4c170aebefaf532', '人马 P', 'Dagath Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:2106b0e34775829b1c087e02c1483f6265396f7b292be487d4c170aebefaf532' OR (alias_name='人马 P' AND target_name='Dagath Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:a6b732309d90c4a1725f16771f02470e6afe743d8462740a8c4f1687158148e4', '但丁', 'Dante', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:a6b732309d90c4a1725f16771f02470e6afe743d8462740a8c4f1687158148e4' OR (alias_name='但丁' AND target_name='Dante'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:4b71639711715142f239450c32e0818def5b5aafb01d2eef2f014cbe2e7743be', '但丁 P', 'Dante Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:4b71639711715142f239450c32e0818def5b5aafb01d2eef2f014cbe2e7743be' OR (alias_name='但丁 P' AND target_name='Dante Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:468e69cbf8c9510f5f6495b1d8f579d1b0b105b94022b6a6140de676e4188375', '僧甲', 'Baruuk', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:468e69cbf8c9510f5f6495b1d8f579d1b0b105b94022b6a6140de676e4188375' OR (alias_name='僧甲' AND target_name='Baruuk'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:ab7c3a0b33d58898a006c6ed9ac2332c75d4a08e3212dd9a39fd2562283282ae', '兆力使', 'Teralyst', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:ab7c3a0b33d58898a006c6ed9ac2332c75d4a08e3212dd9a39fd2562283282ae' OR (alias_name='兆力使' AND target_name='Teralyst'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:6da8dbc382d90867711286db5af32ed408ac4e8bf9e687c11c91b1b8de91677b', '冰男', 'Frost', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:6da8dbc382d90867711286db5af32ed408ac4e8bf9e687c11c91b1b8de91677b' OR (alias_name='冰男' AND target_name='Frost'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:3f730d765c2625a7e210267daebac7b6c4b667c33e19bac1f78b780868ec53ca', '冰男 P', 'Frost Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:3f730d765c2625a7e210267daebac7b6c4b667c33e19bac1f78b780868ec53ca' OR (alias_name='冰男 P' AND target_name='Frost Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:38321e71bbeed072a9678ea60556c22b66ced3aa74ba0867cc7d820775f4a319', '冰队', 'Frost', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:38321e71bbeed072a9678ea60556c22b66ced3aa74ba0867cc7d820775f4a319' OR (alias_name='冰队' AND target_name='Frost'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:30fbdee6d45b4132d62d27593af540fbe3cc184744f2795ad4a5df646a9fafa1', '冰队 P', 'Frost Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:30fbdee6d45b4132d62d27593af540fbe3cc184744f2795ad4a5df646a9fafa1' OR (alias_name='冰队 P' AND target_name='Frost Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:d69930053b0b862063017487b9096754c22d58ce83cc8209d8dae9479d7eb583', '冰雪寒霜', 'Frost', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:d69930053b0b862063017487b9096754c22d58ce83cc8209d8dae9479d7eb583' OR (alias_name='冰雪寒霜' AND target_name='Frost'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:ad955c775e3b0a2e46e5ac00ba660cdcaed2dbd54706c6a89f8e218366ddca1f', '减速娃', 'Nova', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:ad955c775e3b0a2e46e5ac00ba660cdcaed2dbd54706c6a89f8e218366ddca1f' OR (alias_name='减速娃' AND target_name='Nova'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:962c1678fd0f73a97de2072259094cea3bcf14de667ae14e42f93f551a38f418', '刀哥', 'Kullervo', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:962c1678fd0f73a97de2072259094cea3bcf14de667ae14e42f93f551a38f418' OR (alias_name='刀哥' AND target_name='Kullervo'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:df8642fbbd7246a0e0573e9d61380c6ef18b641dd11a2dab3ff63c112297d822', '刀哥 P', 'Kullervo Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:df8642fbbd7246a0e0573e9d61380c6ef18b641dd11a2dab3ff63c112297d822' OR (alias_name='刀哥 P' AND target_name='Kullervo Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:745e202621df604b35953c5cebea6bf21e1d2c7d6886a94ed8f6adf5969d685b', '加速娃', 'Nova', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:745e202621df604b35953c5cebea6bf21e1d2c7d6886a94ed8f6adf5969d685b' OR (alias_name='加速娃' AND target_name='Nova'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:eead4639351a3e465ab8ef6662bb982300b28c7c49caf3669b426048d4c64ea0', '加速娃 P', 'Nova Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:eead4639351a3e465ab8ef6662bb982300b28c7c49caf3669b426048d4c64ea0' OR (alias_name='加速娃 P' AND target_name='Nova Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:204d92fa4d231882c7e4825417a8b9672c740a3bcbda06485e061015a3453e7d', '卡利班', 'Caliban', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:204d92fa4d231882c7e4825417a8b9672c740a3bcbda06485e061015a3453e7d' OR (alias_name='卡利班' AND target_name='Caliban'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:5a537c144d918493e8e4b36a768df64f27aaa7841a8d98f4727961c98704fd2b', '卡利班 P', 'Caliban Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:5a537c144d918493e8e4b36a768df64f27aaa7841a8d98f4727961c98704fd2b' OR (alias_name='卡利班 P' AND target_name='Caliban Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:d790eeb48a9521cd1ddc6494f6a5474dbe70e9598d780b22a5d2a48d2f4415e3', '双子', 'Equinox', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:d790eeb48a9521cd1ddc6494f6a5474dbe70e9598d780b22a5d2a48d2f4415e3' OR (alias_name='双子' AND target_name='Equinox'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:070910ddaab71cc8e4f7c69875af58bc51a77a262618d93f0df65f0f9039c5ab', '双子', 'Orion', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:070910ddaab71cc8e4f7c69875af58bc51a77a262618d93f0df65f0f9039c5ab' OR (alias_name='双子' AND target_name='Orion'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:75251c6bda06c4acac3edf4edd6d69a92202494c92be88b69eddf86bb0ac19a9', '双子', 'Sirius', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:75251c6bda06c4acac3edf4edd6d69a92202494c92be88b69eddf86bb0ac19a9' OR (alias_name='双子' AND target_name='Sirius'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:bb47b791d07fe315ce169e128ec3a243f3adfe5eea38362cb805c793a73ae933', '双子 p', 'Orion Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:bb47b791d07fe315ce169e128ec3a243f3adfe5eea38362cb805c793a73ae933' OR (alias_name='双子 p' AND target_name='Orion Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:99ca0d8edf5b1083c7c9047eeebb37fd348566f16b6cd6e7aea8703bc33a9983', '双子 p', 'Sirius Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:99ca0d8edf5b1083c7c9047eeebb37fd348566f16b6cd6e7aea8703bc33a9983' OR (alias_name='双子 p' AND target_name='Sirius Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:a4e68040df2e093e42121d9a26a8754e6d0a92557fdfb816279268cf9572b438', '吉他 p', 'Temple Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:a4e68040df2e093e42121d9a26a8754e6d0a92557fdfb816279268cf9572b438' OR (alias_name='吉他 p' AND target_name='Temple Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:c632d36407c37b19b015692bbc8c0da3f28eecc14a6f1e3af17ccdb6586e6bab', '吉他甲', 'Temple', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:c632d36407c37b19b015692bbc8c0da3f28eecc14a6f1e3af17ccdb6586e6bab' OR (alias_name='吉他甲' AND target_name='Temple'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:a2831bb9948406c8cae93c10c2d45cadd430fdd8ec5180ba2f522a9bead1dd16', '吹风机', '寇恩热能枪', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:a2831bb9948406c8cae93c10c2d45cadd430fdd8ec5180ba2f522a9bead1dd16' OR (alias_name='吹风机' AND target_name='寇恩热能枪'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:b2f03db1f969717c46889ec670797027f37415c7a78efff2957a9cfbcff585fe', '咖喱', 'Excalibur', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:b2f03db1f969717c46889ec670797027f37415c7a78efff2957a9cfbcff585fe' OR (alias_name='咖喱' AND target_name='Excalibur'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:1086ee81215c431c8dab8ddd5967a5c62ecb649a10d3f9186abc716b10917689', '咖喱 P', 'Excalibur Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:1086ee81215c431c8dab8ddd5967a5c62ecb649a10d3f9186abc716b10917689' OR (alias_name='咖喱 P' AND target_name='Excalibur Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:36fd773ac83ed866a751ea2afa6e7d089872398be01a805179ab74fcbd9cb149', '咖喱棒', 'Excalibur', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:36fd773ac83ed866a751ea2afa6e7d089872398be01a805179ab74fcbd9cb149' OR (alias_name='咖喱棒' AND target_name='Excalibur'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:93c1ed05a31f617923a3e839858dab3cf568f9245b5d2017cfd22ccbdd38ef99', '咖喱棒 P', 'Excalibur Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:93c1ed05a31f617923a3e839858dab3cf568f9245b5d2017cfd22ccbdd38ef99' OR (alias_name='咖喱棒 P' AND target_name='Excalibur Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:29be6da31ec7e6f642b7a2fc5efeb22a53edd2480267ff84655186bdbee18216', '哪吒', 'Nezha', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:29be6da31ec7e6f642b7a2fc5efeb22a53edd2480267ff84655186bdbee18216' OR (alias_name='哪吒' AND target_name='Nezha'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:8aea5721c1378dcc2ded82466ecf62336230aa28bb038e3e6e982f588223aee3', '哪吒 P', 'Nezha Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:8aea5721c1378dcc2ded82466ecf62336230aa28bb038e3e6e982f588223aee3' OR (alias_name='哪吒 P' AND target_name='Nezha Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:d1b578ba93aad06ec9f34ef68d6c4adb341aa7ba5bd199fcc230a21e39a55a1c', '哪吒 PRIME', 'NEZHA PRIME', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:d1b578ba93aad06ec9f34ef68d6c4adb341aa7ba5bd199fcc230a21e39a55a1c' OR (alias_name='哪吒 PRIME' AND target_name='NEZHA PRIME'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:e4baf0f83fd43524dad4fa7980752629acfd10cd49c0a11f5cc14a61ced420ca', '啊什', 'Ash', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:e4baf0f83fd43524dad4fa7980752629acfd10cd49c0a11f5cc14a61ced420ca' OR (alias_name='啊什' AND target_name='Ash'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:4e91d5a044df5303f285d6f6d6814b3e85f2c4529a7f327a0fdd743da77564b5', '啊屎', 'Ash', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:4e91d5a044df5303f285d6f6d6814b3e85f2c4529a7f327a0fdd743da77564b5' OR (alias_name='啊屎' AND target_name='Ash'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:46931e9ce059e354872e6987fb2b466c985ab24d6fb54d50d3197fbc61679bb8', '喵猫😺😸😹😻😼😽🙀😿😾🐱甲 PRIME', 'KHORA PRIME', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:46931e9ce059e354872e6987fb2b466c985ab24d6fb54d50d3197fbc61679bb8' OR (alias_name='喵猫😺😸😹😻😼😽🙀😿😾🐱甲 PRIME' AND target_name='KHORA PRIME'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:c5a6f4cb9c4f2394ecf10ac3d8fb7d2dcd5189adc576162e4e36e79836c4590d', '喷火器', 'Ignis', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:c5a6f4cb9c4f2394ecf10ac3d8fb7d2dcd5189adc576162e4e36e79836c4590d' OR (alias_name='喷火器' AND target_name='Ignis'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:5bbaf4c7e018f8efaf0ccc1b2366e7f6c8e194fe670d7a885b8899138a4d8268', '土甲', 'Atlas', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:5bbaf4c7e018f8efaf0ccc1b2366e7f6c8e194fe670d7a885b8899138a4d8268' OR (alias_name='土甲' AND target_name='Atlas'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:7d6ceec6700ed75b93e54c02aaf9d537efffe44878ab1a4d57c5d984cace5115', '土甲 P', 'Atlas Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:7d6ceec6700ed75b93e54c02aaf9d537efffe44878ab1a4d57c5d984cace5115' OR (alias_name='土甲 P' AND target_name='Atlas Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:2f57c10da8a3913b95d31fe35e992f9167685539bfe07b58942a02a8e3ac02f1', '土甲 PRIME', 'ATLAS PRIME', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:2f57c10da8a3913b95d31fe35e992f9167685539bfe07b58942a02a8e3ac02f1' OR (alias_name='土甲 PRIME' AND target_name='ATLAS PRIME'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:f2d099711d659418ac6dbbe431be7defdcfb655f237780b264565a1cd531cbba', '圣剑', 'Excalibur', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:f2d099711d659418ac6dbbe431be7defdcfb655f237780b264565a1cd531cbba' OR (alias_name='圣剑' AND target_name='Excalibur'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:29fd44f66346b7aa7fa9ba0b6f4fd3b7d6544cee024794b78511a86f9c78a1b3', '圣剑 p', 'Excalibur Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:29fd44f66346b7aa7fa9ba0b6f4fd3b7d6544cee024794b78511a86f9c78a1b3' OR (alias_name='圣剑 p' AND target_name='Excalibur Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:25a1e513e6615f6813795610d56b47fc8300214dc3453278cc37cbf58c7b427c', '圣拳武僧', 'Baruuk', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:25a1e513e6615f6813795610d56b47fc8300214dc3453278cc37cbf58c7b427c' OR (alias_name='圣拳武僧' AND target_name='Baruuk'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:22a84b5ee2b136b05f310d37420017ffabb8bfa61812fdb02d3aab09a035a836', '圣枪弥撒', 'Mesa', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:22a84b5ee2b136b05f310d37420017ffabb8bfa61812fdb02d3aab09a035a836' OR (alias_name='圣枪弥撒' AND target_name='Mesa'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:305a8e9c2837a29a507672d03cbb9ce08174973849bb3c6dbef3d1c39e4f2f78', '圣殿', 'Arca Plasmor', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:305a8e9c2837a29a507672d03cbb9ce08174973849bb3c6dbef3d1c39e4f2f78' OR (alias_name='圣殿' AND target_name='Arca Plasmor'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:ee15fb4d3bc81c67ae962c2d5dc9b8cd1351ee00a7353512374877fc24ae6765', '夜店', 'Revenant', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:ee15fb4d3bc81c67ae962c2d5dc9b8cd1351ee00a7353512374877fc24ae6765' OR (alias_name='夜店' AND target_name='Revenant'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:cb448339365f036c14a9dc067891d9eb075d2cc0b35b31b25876c828b5192608', '夜店 P', 'Revenant Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:cb448339365f036c14a9dc067891d9eb075d2cc0b35b31b25876c828b5192608' OR (alias_name='夜店 P' AND target_name='Revenant Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:6dce4bab69917437a617c3fdfe29fc28ad084f6370034126d64c27b3f633b3d6', '夜灵', 'Revenant', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:6dce4bab69917437a617c3fdfe29fc28ad084f6370034126d64c27b3f633b3d6' OR (alias_name='夜灵' AND target_name='Revenant'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:ac8363caa25fa993ef1b48930f6faffc909933b6c88f8b4d6fef6dfeb6968d90', '夜灵夜店 PRIME', 'REVENANT PRIME', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:ac8363caa25fa993ef1b48930f6faffc909933b6c88f8b4d6fef6dfeb6968d90' OR (alias_name='夜灵夜店 PRIME' AND target_name='REVENANT PRIME'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:4442df71b25e98377c15b9edda04ccd5c10e28aaf00d16c394ecf6f2097d33c6', '夜灵甲', 'Revenant', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:4442df71b25e98377c15b9edda04ccd5c10e28aaf00d16c394ecf6f2097d33c6' OR (alias_name='夜灵甲' AND target_name='Revenant'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:c4485d1da107083b2325b26f4bc59750c8c87645dc121551c782e6a987239bc5', '夜灵甲 P', 'Revenant Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:c4485d1da107083b2325b26f4bc59750c8c87645dc121551c782e6a987239bc5' OR (alias_name='夜灵甲 P' AND target_name='Revenant Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:bfff4dfe6491669366750055d188e0fa910dad11b74c583dfd54c433c73e3f5a', '大neinei', 'Trinity', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:bfff4dfe6491669366750055d188e0fa910dad11b74c583dfd54c433c73e3f5a' OR (alias_name='大neinei' AND target_name='Trinity'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:515e019632e67c86fe4511cd3fad3bba8f428f18e9197445e7fce002e6b9dad8', '大傻', 'Teralyst', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:515e019632e67c86fe4511cd3fad3bba8f428f18e9197445e7fce002e6b9dad8' OR (alias_name='大傻' AND target_name='Teralyst'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:8a0aab5e5782d3d6243d71211926dabd94e76a692588dce3679c52a3623a35ae', '女枪', 'Mesa', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:8a0aab5e5782d3d6243d71211926dabd94e76a692588dce3679c52a3623a35ae' OR (alias_name='女枪' AND target_name='Mesa'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:2d29b3dbdb99387225361158ceb1649924e1c33ed24131398bf053276e8b823d', '女枪 P', 'Mesa Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:2d29b3dbdb99387225361158ceb1649924e1c33ed24131398bf053276e8b823d' OR (alias_name='女枪 P' AND target_name='Mesa Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:e9f1dbfb1c79cd8e8719adc08629f4310abc781814262ff558cee7aa12601269', '女枪🔫 PRIME', 'MESA PRIME', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:e9f1dbfb1c79cd8e8719adc08629f4310abc781814262ff558cee7aa12601269' OR (alias_name='女枪🔫 PRIME' AND target_name='MESA PRIME'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:64f29842376d40c187972c80872957e8b578030c92cbd513bb0e91fd2dfc6341', '女汉 P', 'Valkyr Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:64f29842376d40c187972c80872957e8b578030c92cbd513bb0e91fd2dfc6341' OR (alias_name='女汉 P' AND target_name='Valkyr Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:8e1c178bf1109033f0128015b991fed71b11b448484a1f677dc9bfec9a608891', '女汉子', 'Valkyr', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:8e1c178bf1109033f0128015b991fed71b11b448484a1f677dc9bfec9a608891' OR (alias_name='女汉子' AND target_name='Valkyr'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:41294008b44b94d0b74531bd2b9ff138bb16f3b2f54d8576c8e68e8b1fbe63f8', '女汉子 PRIME', 'VALKYR PRIME', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:41294008b44b94d0b74531bd2b9ff138bb16f3b2f54d8576c8e68e8b1fbe63f8' OR (alias_name='女汉子 PRIME' AND target_name='VALKYR PRIME'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:694a199cac3121a7206dfe2eeff6375cbde49f67af300e6663df18b3a50ea88c', '奶', 'Trinity', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:694a199cac3121a7206dfe2eeff6375cbde49f67af300e6663df18b3a50ea88c' OR (alias_name='奶' AND target_name='Trinity'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:1416c01c20d73fe6675a816fbf571aec877684eea980d2ab784ff449f3cdea10', '奶 P', 'Trinity Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:1416c01c20d73fe6675a816fbf571aec877684eea980d2ab784ff449f3cdea10' OR (alias_name='奶 P' AND target_name='Trinity Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:0e93a2d59cbda37f09d26aa63c9d8f08e04edf60909db0c645059d5aa0076681', '奶妈', 'Trinity', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:0e93a2d59cbda37f09d26aa63c9d8f08e04edf60909db0c645059d5aa0076681' OR (alias_name='奶妈' AND target_name='Trinity'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:675b66b33016e1a942147f4fcf938abf4285e179bd5d8719747a9a24ddde418a', '奶妈 P', 'Trinity Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:675b66b33016e1a942147f4fcf938abf4285e179bd5d8719747a9a24ddde418a' OR (alias_name='奶妈 P' AND target_name='Trinity Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:964adc00f0e1770982f92a757f760c1379f9a94027f488cb2a0d987f7b5dec2d', '奶爸', 'Oberon', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:964adc00f0e1770982f92a757f760c1379f9a94027f488cb2a0d987f7b5dec2d' OR (alias_name='奶爸' AND target_name='Oberon'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:e89699bb4b9cab60ed7f57a65b37c69373902db6a5aab9ad6b105ba5b540abcb', '奶爸 p', 'Oberon Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:e89699bb4b9cab60ed7f57a65b37c69373902db6a5aab9ad6b105ba5b540abcb' OR (alias_name='奶爸 p' AND target_name='Oberon Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:05d15e4a1f6e9801114a1fe6298c6666c5b3a547b2d84ef2a47b07a97a634463', '奶🍼👵🐄👨‍🍼爸 PRIME', 'OBERON PRIME', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:05d15e4a1f6e9801114a1fe6298c6666c5b3a547b2d84ef2a47b07a97a634463' OR (alias_name='奶🍼👵🐄👨‍🍼爸 PRIME' AND target_name='OBERON PRIME'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:25b6e01dc1b4fd8fcc3273d723ad0e700ccffd07a0d91bc6b4c0c5dd52ee784b', '奶🍼👵🐄👩‍🍼妈 PRIME', 'TRINITY PRIME', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:25b6e01dc1b4fd8fcc3273d723ad0e700ccffd07a0d91bc6b4c0c5dd52ee784b' OR (alias_name='奶🍼👵🐄👩‍🍼妈 PRIME' AND target_name='TRINITY PRIME'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:efa136607d31396da424f1f88aac77e45eb78165fd2c22e3cdac6d51e3c81e90', '奸商', 'Baro Ki''Teer', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:efa136607d31396da424f1f88aac77e45eb78165fd2c22e3cdac6d51e3c81e90' OR (alias_name='奸商' AND target_name='Baro Ki''Teer'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:09fe91f3a10346d7fdd0baf6ab32a6e4597a2ca3db9b198f54e9acbdfb866bd8', '姐妹', 'Sister', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:09fe91f3a10346d7fdd0baf6ab32a6e4597a2ca3db9b198f54e9acbdfb866bd8' OR (alias_name='姐妹' AND target_name='Sister'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:a6c9d7dea700d55d48b8f49ace750209f321b3e285426134265b3f59d660e73e', '孔梅', 'Koumei', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:a6c9d7dea700d55d48b8f49ace750209f321b3e285426134265b3f59d660e73e' OR (alias_name='孔梅' AND target_name='Koumei'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:08a248b047181afb7fe8ad853dd4e5386ced859beef6566d89e001910f8f9504', '孔梅 P', 'Koumei Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:08a248b047181afb7fe8ad853dd4e5386ced859beef6566d89e001910f8f9504' OR (alias_name='孔梅 P' AND target_name='Koumei Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:6dab087bc03a12dde7255e498dfc3a101ae59bc2fc83c6c5396af8338c832895', '孙悟空 PRIME', 'WUKONG PRIME', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:6dab087bc03a12dde7255e498dfc3a101ae59bc2fc83c6c5396af8338c832895' OR (alias_name='孙悟空 PRIME' AND target_name='WUKONG PRIME'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:5d78619c7491da9708b14a1a2ed5b67b51a0bcd8e02b413a48845374d30d411f', '宝石妹', 'Citrine', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:5d78619c7491da9708b14a1a2ed5b67b51a0bcd8e02b413a48845374d30d411f' OR (alias_name='宝石妹' AND target_name='Citrine'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:a683defd17080358d72588636476b0767bb9a38308e9c6008686c996a8539c1f', '宝石妹 P', 'Citrine Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:a683defd17080358d72588636476b0767bb9a38308e9c6008686c996a8539c1f' OR (alias_name='宝石妹 P' AND target_name='Citrine Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:9110ace7389c8c225c97e250304e1369b021d6a386c9b57bc925099d9a69d6dc', '宝石甲', 'Citrine', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:9110ace7389c8c225c97e250304e1369b021d6a386c9b57bc925099d9a69d6dc' OR (alias_name='宝石甲' AND target_name='Citrine'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:f8d5c1fdd8b94a7a37f6f5998267409cf8045ccf2e0d4b34921ff4225aedce35', '小丑', 'Mirage', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:f8d5c1fdd8b94a7a37f6f5998267409cf8045ccf2e0d4b34921ff4225aedce35' OR (alias_name='小丑' AND target_name='Mirage'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:6aa65cca54695ce23c44d483e5d995be7718676f3f3978d465b3f3b1c08368af', '小丑 P', 'Mirage Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:6aa65cca54695ce23c44d483e5d995be7718676f3f3978d465b3f3b1c08368af' OR (alias_name='小丑 P' AND target_name='Mirage Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:a53c9be97611ef30444e900887deacaa678aaa89723a30fade817041aebd58b0', '小丑🃠🃏🤡🃏 PRIME', 'MIRAGE PRIME', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:a53c9be97611ef30444e900887deacaa678aaa89723a30fade817041aebd58b0' OR (alias_name='小丑🃠🃏🤡🃏 PRIME' AND target_name='MIRAGE PRIME'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:0eb6ec0e0f409d5f610a7df3c63850cd9c51821fad8f2a36aaf426aaba118167', '小明', 'Limbo', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:0eb6ec0e0f409d5f610a7df3c63850cd9c51821fad8f2a36aaf426aaba118167' OR (alias_name='小明' AND target_name='Limbo'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:da19d853caa34fbb794651b2944c037339635c1b2f1891cf697203bff8caff88', '小明 P', 'Limbo Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:da19d853caa34fbb794651b2944c037339635c1b2f1891cf697203bff8caff88' OR (alias_name='小明 P' AND target_name='Limbo Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:ad84b602af0757894e11f6ffe04f94c524ea1fb123434696be419b9968a69b32', '小李明博 PRIME', 'LIMBO PRIME', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:ad84b602af0757894e11f6ffe04f94c524ea1fb123434696be419b9968a69b32' OR (alias_name='小李明博 PRIME' AND target_name='LIMBO PRIME'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:3d8599085a952cc45f59959d2eaf576f2112b2c143fb3eb21dcfa4b29512772c', '工程', 'Vauban', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:3d8599085a952cc45f59959d2eaf576f2112b2c143fb3eb21dcfa4b29512772c' OR (alias_name='工程' AND target_name='Vauban'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:a7e3c553d589d147c5fc57a7c45ce96c9a04bac82157b30f5b7a2ec53f17a23f', '工程 P', 'Vauban Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:a7e3c553d589d147c5fc57a7c45ce96c9a04bac82157b30f5b7a2ec53f17a23f' OR (alias_name='工程 P' AND target_name='Vauban Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:4b0540571b533cab61ddcc3a46586e3f3e95392c77b811de8720e74b8263b43b', '工程 PRIME', 'VAUBAN PRIME', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:4b0540571b533cab61ddcc3a46586e3f3e95392c77b811de8720e74b8263b43b' OR (alias_name='工程 PRIME' AND target_name='VAUBAN PRIME'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:85b1b691a6c1eec17bf54b72b8ce263d75b99d293808f31ad156d63f30c3b9eb', '巨力使', 'Gantulyst', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:85b1b691a6c1eec17bf54b72b8ce263d75b99d293808f31ad156d63f30c3b9eb' OR (alias_name='巨力使' AND target_name='Gantulyst'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:c2cd8fcffcac16f06faa91712718baf86fb41aea311468a30e358b4d3a2bfa1a', '弓妹', 'Ivara', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:c2cd8fcffcac16f06faa91712718baf86fb41aea311468a30e358b4d3a2bfa1a' OR (alias_name='弓妹' AND target_name='Ivara'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:ba5c0f1c533835b6d00e455dcd70f1aad0f4d006325b0df5877dec8541f83d44', '弓妹 P', 'Ivara Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:ba5c0f1c533835b6d00e455dcd70f1aad0f4d006325b0df5877dec8541f83d44' OR (alias_name='弓妹 P' AND target_name='Ivara Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:37a657a21fdfe4ad591190271a88bec0a1003a678b58fa838ad4180f8de1028d', '弓🏹️妹 PRIME', 'IVARA PRIME', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:37a657a21fdfe4ad591190271a88bec0a1003a678b58fa838ad4180f8de1028d' OR (alias_name='弓🏹️妹 PRIME' AND target_name='IVARA PRIME'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:fba427e4e9e51851ab572afdb81745763475f415cbbae3eca0e311b159025b3d', '弱鸡', 'Loki', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:fba427e4e9e51851ab572afdb81745763475f415cbbae3eca0e311b159025b3d' OR (alias_name='弱鸡' AND target_name='Loki'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:28219f09976acc6b3eae54fd77a4a1330531e18bca62e021d3fa5f43716c7d0e', '御魂主宰', 'Nekros', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:28219f09976acc6b3eae54fd77a4a1330531e18bca62e021d3fa5f43716c7d0e' OR (alias_name='御魂主宰' AND target_name='Nekros'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:43e3edd33f1779b3c54f8d70a411b5fd31b1e14e7cad2e27f3ecce02b96e86db', '恶魔甲', 'Uriel', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:43e3edd33f1779b3c54f8d70a411b5fd31b1e14e7cad2e27f3ecce02b96e86db' OR (alias_name='恶魔甲' AND target_name='Uriel'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:c2442e1bfdcc6fa61bf1e722e302d17265fef124f3d1ee45626cef04d03e9081', '恶魔甲 p', 'Uriel Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:c2442e1bfdcc6fa61bf1e722e302d17265fef124f3d1ee45626cef04d03e9081' OR (alias_name='恶魔甲 p' AND target_name='Uriel Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:381c95c55ce2117e5ba13388c5d1f3bed0ad17ede37e52baf53c1e5d684c5c58', '恸哭女妖', 'Banshee', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:381c95c55ce2117e5ba13388c5d1f3bed0ad17ede37e52baf53c1e5d684c5c58' OR (alias_name='恸哭女妖' AND target_name='Banshee'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:81e16a2bc349e3fc295898d964d49cb29ea2de24e0f8c18228787225bbd170a3', '悟空', 'Wukong', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:81e16a2bc349e3fc295898d964d49cb29ea2de24e0f8c18228787225bbd170a3' OR (alias_name='悟空' AND target_name='Wukong'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:055b85d84083b066ec44ba21a54dad32400d010d0db406b36fb34fc480a421d2', '悟空 P', 'Wukong Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:055b85d84083b066ec44ba21a54dad32400d010d0db406b36fb34fc480a421d2' OR (alias_name='悟空 P' AND target_name='Wukong Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:8539bf54a9cb5de2ec20b4ed35e2aaee11a446ea94bf43f20e40841090cf424b', '惊涛骇浪', 'Hydroid', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:8539bf54a9cb5de2ec20b4ed35e2aaee11a446ea94bf43f20e40841090cf424b' OR (alias_name='惊涛骇浪' AND target_name='Hydroid'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:298fa8885cbd52e6f52036c48780b55a6a95dfdd9c3c1bce3a4616b4195af57f', '感染甲', 'Nidus', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:298fa8885cbd52e6f52036c48780b55a6a95dfdd9c3c1bce3a4616b4195af57f' OR (alias_name='感染甲' AND target_name='Nidus'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:04b4f41d32d949aace1410b254523e142b6fb7a38ecd904988955e19827e719d', '扶他', 'Equinox', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:04b4f41d32d949aace1410b254523e142b6fb7a38ecd904988955e19827e719d' OR (alias_name='扶他' AND target_name='Equinox'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:afb4c94be32531cf469eed39c5aed1e653b3a44673d6cd0e9a463b064bf5e7bd', '扶她', 'Equinox', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:afb4c94be32531cf469eed39c5aed1e653b3a44673d6cd0e9a463b064bf5e7bd' OR (alias_name='扶她' AND target_name='Equinox'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:77615e76381f8fd9bc6b96cae512f3ba2c91d901218631ee6b0a6a5f1b45a5e5', '扶她 P', 'Equinox Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:77615e76381f8fd9bc6b96cae512f3ba2c91d901218631ee6b0a6a5f1b45a5e5' OR (alias_name='扶她 P' AND target_name='Equinox Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:8e81fa62d575f65f1b1dab5cb4e55f3b2ce73596ac1f2992120b55c6a21d372f', '扶她 PRIME', 'EQUINOX PRIME', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:8e81fa62d575f65f1b1dab5cb4e55f3b2ce73596ac1f2992120b55c6a21d372f' OR (alias_name='扶她 PRIME' AND target_name='EQUINOX PRIME'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:448ac17515f5192beb5141860483401e908b1af2db845dcdb38b129bbf8908bd', '摸', 'Nekros', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:448ac17515f5192beb5141860483401e908b1af2db845dcdb38b129bbf8908bd' OR (alias_name='摸' AND target_name='Nekros'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:f97f99a32f2f3a63df9c7d0d1393291d9dfcc0524b9f629b5e3f599e667b6e04', '摸尸', 'Nekros', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:f97f99a32f2f3a63df9c7d0d1393291d9dfcc0524b9f629b5e3f599e667b6e04' OR (alias_name='摸尸' AND target_name='Nekros'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:38e243e566b94aad91ed5397ec7acae2a96418f5b09d0a138aa95ae576b8538d', '摸尸 P', 'Nekros Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:38e243e566b94aad91ed5397ec7acae2a96418f5b09d0a138aa95ae576b8538d' OR (alias_name='摸尸 P' AND target_name='Nekros Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:0acb76e0b4618f06fb863afc94330cc0c7c44f1b7031741ae4c693f01c39e71c', '摸尸 PRIME', 'NEKROS PRIME', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:0acb76e0b4618f06fb863afc94330cc0c7c44f1b7031741ae4c693f01c39e71c' OR (alias_name='摸尸 PRIME' AND target_name='NEKROS PRIME'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:bee89ce7b29ae7fd11fb99e7c4187708cd202cf86fe91080843918ac449c8c52', '撼天', 'Atlas', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:bee89ce7b29ae7fd11fb99e7c4187708cd202cf86fe91080843918ac449c8c52' OR (alias_name='撼天' AND target_name='Atlas'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:3ba8a3ffcd4289672ac79d513db485c750556c102fe2d1f4ee1d4830eee87849', '撼天刑者', 'Atlas', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:3ba8a3ffcd4289672ac79d513db485c750556c102fe2d1f4ee1d4830eee87849' OR (alias_name='撼天刑者' AND target_name='Atlas'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:c0f4cd1d64c78425a62e0e4a2e02c90e39f8e4053637288a9165fe91aab90e7a', '救赎者', 'Redeemer', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:c0f4cd1d64c78425a62e0e4a2e02c90e39f8e4053637288a9165fe91aab90e7a' OR (alias_name='救赎者' AND target_name='Redeemer'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:5289da220d1c0bc8ca5da25f013a5234757eca1e4dfb9f8db17d9981918c1b0a', '斯巴达', 'Styanax', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:5289da220d1c0bc8ca5da25f013a5234757eca1e4dfb9f8db17d9981918c1b0a' OR (alias_name='斯巴达' AND target_name='Styanax'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:5d1a0840204bc9ab5afadbc076c4c833a753de936722f7601aaa2ad283fde7d4', '斯巴达 P', 'Styanax Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:5d1a0840204bc9ab5afadbc076c4c833a753de936722f7601aaa2ad283fde7d4' OR (alias_name='斯巴达 P' AND target_name='Styanax Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:edc0ad9c8db7274cdccdbf5989deb2cdf60448b0f39292e7b5a22db9dd7a1c82', '无头', 'Dagath', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:edc0ad9c8db7274cdccdbf5989deb2cdf60448b0f39292e7b5a22db9dd7a1c82' OR (alias_name='无头' AND target_name='Dagath'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:0cb13da2985d515bdac2f7713e268f55ac1cba9bad767c7b3e50231b550f0d4e', '无头 P', 'Dagath Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:0cb13da2985d515bdac2f7713e268f55ac1cba9bad767c7b3e50231b550f0d4e' OR (alias_name='无头 P' AND target_name='Dagath Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:79d3ce2660cc265ee1f4cdd7a81576259b21fda3e82f131be2241f71a1e9de05', '易爆反弹', 'Volatile Rebound', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:79d3ce2660cc265ee1f4cdd7a81576259b21fda3e82f131be2241f71a1e9de05' OR (alias_name='易爆反弹' AND target_name='Volatile Rebound'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:cfbdcf7d3379e6cf9445422449604b2655478770b45959148044a32c064cb1b2', '易爆速返', 'Volatile Quick Return', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:cfbdcf7d3379e6cf9445422449604b2655478770b45959148044a32c064cb1b2' OR (alias_name='易爆速返' AND target_name='Volatile Quick Return'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:d53ae4c1cdb5cb76787e1e96b0e483cf74618c77f4dd1fde88f32dc7c0d3ea95', '杀妈刀', 'Paracesis', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:d53ae4c1cdb5cb76787e1e96b0e483cf74618c77f4dd1fde88f32dc7c0d3ea95' OR (alias_name='杀妈刀' AND target_name='Paracesis'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:b96baf628aae250164ee84313d49608d4ccb08e27ff98bdf64b406536b0c7bb5', '李明博', 'Limbo', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:b96baf628aae250164ee84313d49608d4ccb08e27ff98bdf64b406536b0c7bb5' OR (alias_name='李明博' AND target_name='Limbo'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:a923d03c5f5998f32b0edf43ae2ca6892f8f0fdf57cc0d656c7e84c05a3da796', '杰德', 'Jade', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:a923d03c5f5998f32b0edf43ae2ca6892f8f0fdf57cc0d656c7e84c05a3da796' OR (alias_name='杰德' AND target_name='Jade'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:58101216ca400bef582145f12be4aeaa052a4224cf474f9bfb4a0c034409ece5', '杰德 P', 'Jade Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:58101216ca400bef582145f12be4aeaa052a4224cf474f9bfb4a0c034409ece5' OR (alias_name='杰德 P' AND target_name='Jade Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:9ecc208070ca2316c8cd78b1b5df5ea694dfe20e268edfee588eecdd22f5cdf6', '核桃', 'Relic', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:9ecc208070ca2316c8cd78b1b5df5ea694dfe20e268edfee588eecdd22f5cdf6' OR (alias_name='核桃' AND target_name='Relic'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:1e0a289cd34aaf90cc19ac5d25b855ba4cf8389893d8c3f3561dd2409db89dc8', '歌姬', 'Octavia', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:1e0a289cd34aaf90cc19ac5d25b855ba4cf8389893d8c3f3561dd2409db89dc8' OR (alias_name='歌姬' AND target_name='Octavia'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:fdfc92a6fe6c012f1f1c17c12a12aae164da3bd6d9d555eaf00157d71a8e9f05', '武僧', 'Baruuk', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:fdfc92a6fe6c012f1f1c17c12a12aae164da3bd6d9d555eaf00157d71a8e9f05' OR (alias_name='武僧' AND target_name='Baruuk'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:4a1c7c5ba066d3a1376d1b83213e1d4b3040001b3f9612c8cedd6ce6d15e04cc', '武僧拳师 PRIME', 'BARUUK PRIME', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:4a1c7c5ba066d3a1376d1b83213e1d4b3040001b3f9612c8cedd6ce6d15e04cc' OR (alias_name='武僧拳师 PRIME' AND target_name='BARUUK PRIME'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:c7a435bb4f4c624142728f7f0b694089d12293a168984622a250562f1f9739ef', '武增', 'Baruuk', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:c7a435bb4f4c624142728f7f0b694089d12293a168984622a250562f1f9739ef' OR (alias_name='武增' AND target_name='Baruuk'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:f748e967e42e3c3505c0099fa5c7ce3c256bc9b32099df79e2e4a348a867f3fe', '武增', 'Baruuk Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:f748e967e42e3c3505c0099fa5c7ce3c256bc9b32099df79e2e4a348a867f3fe' OR (alias_name='武增' AND target_name='Baruuk Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:7f28fe937af655813c4d0d7622463b91535a37d9dd693344dbc8a248660214c2', '母牛', 'Hildryn', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:7f28fe937af655813c4d0d7622463b91535a37d9dd693344dbc8a248660214c2' OR (alias_name='母牛' AND target_name='Hildryn'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:73714ee5fa7bcdfbf77f12647e61d1471deba50521cdeae02eece7c7851db1f5', '母牛 P', 'Hildryn Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:73714ee5fa7bcdfbf77f12647e61d1471deba50521cdeae02eece7c7851db1f5' OR (alias_name='母牛 P' AND target_name='Hildryn Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:eae47c04fd6301326fcf0d45866fe2429e033488ef8fadd3425a505f82ebad77', '毒妈', 'Saryn', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:eae47c04fd6301326fcf0d45866fe2429e033488ef8fadd3425a505f82ebad77' OR (alias_name='毒妈' AND target_name='Saryn'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:ed283ee5adfe8f8cc525e56ffbffc45234dff731c611cf7209bc11130121fb19', '毒妈 P', 'Saryn Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:ed283ee5adfe8f8cc525e56ffbffc45234dff731c611cf7209bc11130121fb19' OR (alias_name='毒妈 P' AND target_name='Saryn Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:4fc625148314a7714a7c56d2d367aa7fd5c55f43a60b350660f32b29219c4dfb', '水力使', 'Hydrolyst', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:4fc625148314a7714a7c56d2d367aa7fd5c55f43a60b350660f32b29219c4dfb' OR (alias_name='水力使' AND target_name='Hydrolyst'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:f7b4ea5d8ec77d93039cb9c338901741e255a83be6c2b6dc387ce475faf5e28b', '水妹', 'Yareli', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:f7b4ea5d8ec77d93039cb9c338901741e255a83be6c2b6dc387ce475faf5e28b' OR (alias_name='水妹' AND target_name='Yareli'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:4d250cc1e0d086653200e5e0c3ee3e290d079873cef76433321081e59970cd54', '水妹 P', 'Yareli Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:4d250cc1e0d086653200e5e0c3ee3e290d079873cef76433321081e59970cd54' OR (alias_name='水妹 P' AND target_name='Yareli Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:0221fefd26054f335ec28069fee02e71a0da9f67c525ae44eaf55c88f1a38fa0', '水晶', 'Citrine', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:0221fefd26054f335ec28069fee02e71a0da9f67c525ae44eaf55c88f1a38fa0' OR (alias_name='水晶' AND target_name='Citrine'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:26943687bb8b2a32e42bce5c651079015709b8974bb6645ae9922036ac5f80f3', '水晶 P', 'Citrine Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:26943687bb8b2a32e42bce5c651079015709b8974bb6645ae9922036ac5f80f3' OR (alias_name='水晶 P' AND target_name='Citrine Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:88e04a826a179046855bfc5cdb7574d89bcadfe2b1e8326624179fcad8cfa191', '水甲', 'Hydroid', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:88e04a826a179046855bfc5cdb7574d89bcadfe2b1e8326624179fcad8cfa191' OR (alias_name='水甲' AND target_name='Hydroid'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:0218859d4812a4c651328a109423993d1f9744800346e88654086c28794e9229', '水男', 'Hydroid', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:0218859d4812a4c651328a109423993d1f9744800346e88654086c28794e9229' OR (alias_name='水男' AND target_name='Hydroid'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:6268d28e74744cf6bcf259a2cd63624e80f2b02e0c658ffa93376d145fde995e', '水男 P', 'Hydroid Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:6268d28e74744cf6bcf259a2cd63624e80f2b02e0c658ffa93376d145fde995e' OR (alias_name='水男 P' AND target_name='Hydroid Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:add7732ca6ca5da2bec1311a0a4c492b83e4a6a0d6a0f51e3168ed74f9628618', '永恒烈焰', 'Ember', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:add7732ca6ca5da2bec1311a0a4c492b83e4a6a0d6a0f51e3168ed74f9628618' OR (alias_name='永恒烈焰' AND target_name='Ember'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:095202cf438958ab813bd237ab2fc0f923351ce637510e2d0555d9806bf94056', '沙⏳🏜️甲 PRIME', 'INAROS PRIME', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:095202cf438958ab813bd237ab2fc0f923351ce637510e2d0555d9806bf94056' OR (alias_name='沙⏳🏜️甲 PRIME' AND target_name='INAROS PRIME'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:1c624cf37393de7bbf2e4810e68cad11d9e17f1bf1bf6b5346d41888021a54fe', '沙甲', 'Inaros', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:1c624cf37393de7bbf2e4810e68cad11d9e17f1bf1bf6b5346d41888021a54fe' OR (alias_name='沙甲' AND target_name='Inaros'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:993e9b949e1207109e439ce19e04b1f54d4e74a28371e664ffe3699c0d5fb2be', '沙甲 P', 'Inaros Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:993e9b949e1207109e439ce19e04b1f54d4e74a28371e664ffe3699c0d5fb2be' OR (alias_name='沙甲 P' AND target_name='Inaros Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:ca25daec5f0238d34a7960fd1c2f2218d6779dd060dce2e4817ee796b6876fed', '洛基', 'Loki', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:ca25daec5f0238d34a7960fd1c2f2218d6779dd060dce2e4817ee796b6876fed' OR (alias_name='洛基' AND target_name='Loki'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:bb24385e4e40c00a7e16bd9709db2e8f31ab5c644410d4a8fbaad330b4a5da0a', '洛基 P', 'Loki Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:bb24385e4e40c00a7e16bd9709db2e8f31ab5c644410d4a8fbaad330b4a5da0a' OR (alias_name='洛基 P' AND target_name='Loki Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:7a4f0fc82cd6c771945a1518afda1f70f76996542e2a31cee308ae761f3f7217', '洛弱基鸡🐔🐤🐓🐥🐣 PRIME', 'LOKI PRIME', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:7a4f0fc82cd6c771945a1518afda1f70f76996542e2a31cee308ae761f3f7217' OR (alias_name='洛弱基鸡🐔🐤🐓🐥🐣 PRIME' AND target_name='LOKI PRIME'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:02a735ff208d921ecb7f40752cc44bfb467703cdb3d7d37135332fa516bb5700', '海王', 'Hydroid', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:02a735ff208d921ecb7f40752cc44bfb467703cdb3d7d37135332fa516bb5700' OR (alias_name='海王' AND target_name='Hydroid'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:7c9f19762c91a6ac7e037ed55b593135fe5edd65a84db1eb6c1435f8ce7e861a', '滑板妹', 'Yareli', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:7c9f19762c91a6ac7e037ed55b593135fe5edd65a84db1eb6c1435f8ce7e861a' OR (alias_name='滑板妹' AND target_name='Yareli'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:2fd803c6dfb42921497d39848b22324eebac4e8aadb1e016beab6dc4840e7955', '滑板妹 P', 'Yareli Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:2fd803c6dfb42921497d39848b22324eebac4e8aadb1e016beab6dc4840e7955' OR (alias_name='滑板妹 P' AND target_name='Yareli Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:7073e52180791a7ff03016282fd9ce6206e3f42a358a8dbe6c8352836a36a562', '火女', 'Ember', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:7073e52180791a7ff03016282fd9ce6206e3f42a358a8dbe6c8352836a36a562' OR (alias_name='火女' AND target_name='Ember'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:5fc7f499d39d86ef9746685e561729813328ee9613f233c9129f306c8e50f101', '火妹', 'Ember', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:5fc7f499d39d86ef9746685e561729813328ee9613f233c9129f306c8e50f101' OR (alias_name='火妹' AND target_name='Ember'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:625e2c536d9bb28c23e20b9c3f0c925530df23e5b8d299f07e8d567c584e290b', '火妹 P', 'Ember Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:625e2c536d9bb28c23e20b9c3f0c925530df23e5b8d299f07e8d567c584e290b' OR (alias_name='火妹 P' AND target_name='Ember Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:69f16c29ebd0973c76d52e27b2d4e6573f0d84adcb5f75d50054f976e4de19c9', '火甲', 'Ember', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:69f16c29ebd0973c76d52e27b2d4e6573f0d84adcb5f75d50054f976e4de19c9' OR (alias_name='火甲' AND target_name='Ember'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:72a009d84952ad0e2a648afcdd1fe2675a74a8a9206ee1bc95d78ed29221c88c', '火男', 'Ember', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:72a009d84952ad0e2a648afcdd1fe2675a74a8a9206ee1bc95d78ed29221c88c' OR (alias_name='火男' AND target_name='Ember'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:5f5be036c92da660c614276f80f4b6782ee1d01da98c4fa75f952cdd8179e377', '火鸡', 'Ember', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:5f5be036c92da660c614276f80f4b6782ee1d01da98c4fa75f952cdd8179e377' OR (alias_name='火鸡' AND target_name='Ember'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:d1651a1350dd46bed886474b83f4092e7efe5926ea28718f08e032a3d7a730a2', '火鸡 P', 'Ember Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:d1651a1350dd46bed886474b83f4092e7efe5926ea28718f08e032a3d7a730a2' OR (alias_name='火鸡 P' AND target_name='Ember Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:77952df917df613779bffec99f881844e580c2fc867f8d54449cbbbc573a390d', '火鸡🦃️🐔🐤🐓🐥🐣 PRIME', 'EMBER PRIME', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:77952df917df613779bffec99f881844e580c2fc867f8d54449cbbbc573a390d' OR (alias_name='火鸡🦃️🐔🐤🐓🐥🐣 PRIME' AND target_name='EMBER PRIME'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:c35d94e3d89cd731059f7d6f9ec690eb25ef3e9a295d9c1282a8e7a580d1569f', '灰烬', 'Ash', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:c35d94e3d89cd731059f7d6f9ec690eb25ef3e9a295d9c1282a8e7a580d1569f' OR (alias_name='灰烬' AND target_name='Ash'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:a37730661fc11db9a2007892f3c2311ed93d2262d9f324578f8fcbcbd6f1f1e6', '炼金', 'Lavos', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:a37730661fc11db9a2007892f3c2311ed93d2262d9f324578f8fcbcbd6f1f1e6' OR (alias_name='炼金' AND target_name='Lavos'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:e7eee83a310e931ec9215f2dd49b0160a076402da412ec0aefbda8d93ab116b1', '炼金 P', 'Lavos Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:e7eee83a310e931ec9215f2dd49b0160a076402da412ec0aefbda8d93ab116b1' OR (alias_name='炼金 P' AND target_name='Lavos Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:257c0efe111c0a01f690ae91b02a4629fc6277675fb00bcac5a0bccfb14df699', '牛', 'Rhino', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:257c0efe111c0a01f690ae91b02a4629fc6277675fb00bcac5a0bccfb14df699' OR (alias_name='牛' AND target_name='Rhino'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:b9f4dcb630504e67b9c53b66fa9cbd27d816768879a78ffb49d76e1dce231bec', '牛 P', 'Rhino Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:b9f4dcb630504e67b9c53b66fa9cbd27d816768879a78ffb49d76e1dce231bec' OR (alias_name='牛 P' AND target_name='Rhino Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:4a66705fbfd430fbb14832e572a3a31861206e524d36299812da25a36bc2da30', '牛甲', 'Rhino', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:4a66705fbfd430fbb14832e572a3a31861206e524d36299812da25a36bc2da30' OR (alias_name='牛甲' AND target_name='Rhino'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:63924561cb0afcce6a773f9c31356642172e4cd5586e907934f9ea5ad2e77e2b', '牛甲 P', 'Rhino Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:63924561cb0afcce6a773f9c31356642172e4cd5586e907934f9ea5ad2e77e2b' OR (alias_name='牛甲 P' AND target_name='Rhino Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:28584285500b440c364e509c4c1c27abc5f5269092c1c9199f553575324e17e5', '牢九', 'Cyte-09', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:28584285500b440c364e509c4c1c27abc5f5269092c1c9199f553575324e17e5' OR (alias_name='牢九' AND target_name='Cyte-09'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:53ac7d30ced8d03fe36e4e8e6ff4731dbeb3cd75b943c308f6bc103ca08f8ac0', '牢九 P', 'Cyte-09 Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:53ac7d30ced8d03fe36e4e8e6ff4731dbeb3cd75b943c308f6bc103ca08f8ac0' OR (alias_name='牢九 P' AND target_name='Cyte-09 Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:b10cbf1029fe535d182eccd9b586f6fd73aa10908d9240955ebd352511a7a775', '犀牛', 'Rhino', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:b10cbf1029fe535d182eccd9b586f6fd73aa10908d9240955ebd352511a7a775' OR (alias_name='犀牛' AND target_name='Rhino'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:76b0c07fdda5445122ebc3167f217994956e34ffe3895e19328634639e5c8147', '犀牛🐂🐄🐃🦏🐌🐮 PRIME', 'RHINO PRIME', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:76b0c07fdda5445122ebc3167f217994956e34ffe3895e19328634639e5c8147' OR (alias_name='犀牛🐂🐄🐃🦏🐌🐮 PRIME' AND target_name='RHINO PRIME'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:3b20b80f046def557ab771e94a3a107adfd0fe5221d996fb97eb3ee4be13eaf2', '狼妹', 'Voruna', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:3b20b80f046def557ab771e94a3a107adfd0fe5221d996fb97eb3ee4be13eaf2' OR (alias_name='狼妹' AND target_name='Voruna'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:aa755a00888098878c4df2105b75c0edd8587751b796b6f113c96b799cd3ceda', '狼妹 P', 'Voruna Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:aa755a00888098878c4df2105b75c0edd8587751b796b6f113c96b799cd3ceda' OR (alias_name='狼妹 P' AND target_name='Voruna Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:bc68598913ff95c12c1d203f6c8191a2e6487d6a9340f64bda53ebe2885a4357', '狼甲', 'Voruna', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:bc68598913ff95c12c1d203f6c8191a2e6487d6a9340f64bda53ebe2885a4357' OR (alias_name='狼甲' AND target_name='Voruna'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:aa18d4096478832e2f71f1ea85c8139ff2e2e67e00768c7c74dc06185e0a046f', '狼甲 P', 'Voruna Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:aa18d4096478832e2f71f1ea85c8139ff2e2e67e00768c7c74dc06185e0a046f' OR (alias_name='狼甲 P' AND target_name='Voruna Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:68d85093e4a40a2a70804455257d8ac35f51564df7fa2f86e7e5a2daf630ab19', '猫甲', 'Khora', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:68d85093e4a40a2a70804455257d8ac35f51564df7fa2f86e7e5a2daf630ab19' OR (alias_name='猫甲' AND target_name='Khora'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:ff31615eb781f9a0427630b611aea2242bffdfd9cc9ab9f6c44079320f7eb524', '猫甲 P', 'Khora Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:ff31615eb781f9a0427630b611aea2242bffdfd9cc9ab9f6c44079320f7eb524' OR (alias_name='猫甲 P' AND target_name='Khora Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:b37f82813678b4c5853256028c8979d7e188ccc907fad3d7cf2a2df271f4ec15', '猴', 'Wukong', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:b37f82813678b4c5853256028c8979d7e188ccc907fad3d7cf2a2df271f4ec15' OR (alias_name='猴' AND target_name='Wukong'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:6bd8c11b2c9bbf523f17b0d0a01c68cbcf08eafbc951e11d3d6810f558a59e90', '猴子', 'Wukong', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:6bd8c11b2c9bbf523f17b0d0a01c68cbcf08eafbc951e11d3d6810f558a59e90' OR (alias_name='猴子' AND target_name='Wukong'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:0cee3b8a07bdcc466febaac06ae1ecdb7f9c36e5735446e2b33f599e6ec7e4b4', '猴子 P', 'Wukong Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:0cee3b8a07bdcc466febaac06ae1ecdb7f9c36e5735446e2b33f599e6ec7e4b4' OR (alias_name='猴子 P' AND target_name='Wukong Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:d6a83e52f7364c8944b247e5f77d31d7cfeac4f4e259f8e68bb4212a595a8555', '玄骸', 'Kuva Lich', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:d6a83e52f7364c8944b247e5f77d31d7cfeac4f4e259f8e68bb4212a595a8555' OR (alias_name='玄骸' AND target_name='Kuva Lich'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:f72461cb5592b9e8f581ac105a7e0636d7def88de7c1920e63d2c2037d9f7fe1', '玻琉璃 PRIME', 'GARA PRIME', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:f72461cb5592b9e8f581ac105a7e0636d7def88de7c1920e63d2c2037d9f7fe1' OR (alias_name='玻琉璃 PRIME' AND target_name='GARA PRIME'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:fb5bc6d778a1bf298f74f4ac0b40f7de0e7d1e41332e3a81dc99e98223f90bde', '玻璃', 'Gara', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:fb5bc6d778a1bf298f74f4ac0b40f7de0e7d1e41332e3a81dc99e98223f90bde' OR (alias_name='玻璃' AND target_name='Gara'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:e68982bafff8bbb44557c8a5be170d0653905f675ff03d99d9259a5df088e52a', '玻璃 P', 'Gara Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:e68982bafff8bbb44557c8a5be170d0653905f675ff03d99d9259a5df088e52a' OR (alias_name='玻璃 P' AND target_name='Gara Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:8f2e35129c771048b1c810b912e11794ff0fc3123e0d0abee051f256f35b48bb', '玻璃喷', '碎裂者', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:8f2e35129c771048b1c810b912e11794ff0fc3123e0d0abee051f256f35b48bb' OR (alias_name='玻璃喷' AND target_name='碎裂者'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:200612b3e20e475c1b9a14ee00272cb93fce34eb21ff317e9c959b0ac98b4b69', '玻璃甲', 'Gara', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:200612b3e20e475c1b9a14ee00272cb93fce34eb21ff317e9c959b0ac98b4b69' OR (alias_name='玻璃甲' AND target_name='Gara'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:e85955e93cbbd8f330515ee4a6a2c7ef53eed543bb5d15646b6d9516d60f32f1', '琉璃仕女', 'Gara', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:e85955e93cbbd8f330515ee4a6a2c7ef53eed543bb5d15646b6d9516d60f32f1' OR (alias_name='琉璃仕女' AND target_name='Gara'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:cb41617bd2fe4a2454a5313dcf9aa45042389ed476ebf8b183c7bb66c9474fc6', '瓦喵', 'Valkyr', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:cb41617bd2fe4a2454a5313dcf9aa45042389ed476ebf8b183c7bb66c9474fc6' OR (alias_name='瓦喵' AND target_name='Valkyr'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:5d879548ce513b3a6ef887d1ac2fe7ea08fe1fb921413014eb57e88f60ea1185', '瓦喵 P', 'Valkyr Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:5d879548ce513b3a6ef887d1ac2fe7ea08fe1fb921413014eb57e88f60ea1185' OR (alias_name='瓦喵 P' AND target_name='Valkyr Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:5712e0e0e3dd15f8182d9edd8f0193b25a04cf4fa54b760f27ab4f2e314e84d2', '瓦姐', 'Valkyr', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:5712e0e0e3dd15f8182d9edd8f0193b25a04cf4fa54b760f27ab4f2e314e84d2' OR (alias_name='瓦姐' AND target_name='Valkyr'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:88d87953c7bf2057a1d4e670652b518c7389360fc88d2d4bad8e18884d24480d', '瓦尔基里喵 PRIME', 'VALKYR PRIME', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:88d87953c7bf2057a1d4e670652b518c7389360fc88d2d4bad8e18884d24480d' OR (alias_name='瓦尔基里喵 PRIME' AND target_name='VALKYR PRIME'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:f941d5b7628ba41d73e309adbd2c886deaefc5316025cf91bcab43cada24df85', '电⚡️男队 PRIME', 'VOLT PRIME', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:f941d5b7628ba41d73e309adbd2c886deaefc5316025cf91bcab43cada24df85' OR (alias_name='电⚡️男队 PRIME' AND target_name='VOLT PRIME'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:91ac1e0030a287f255e67def1c329a3806af1a2d251a09f3a3416df0f740890b', '电妹', 'Gyre', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:91ac1e0030a287f255e67def1c329a3806af1a2d251a09f3a3416df0f740890b' OR (alias_name='电妹' AND target_name='Gyre'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:64de2848c86151b929c9395a24e6daf59f0d014a7dc67e1dc7fce1233aff5785', '电妹 P', 'Gyre Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:64de2848c86151b929c9395a24e6daf59f0d014a7dc67e1dc7fce1233aff5785' OR (alias_name='电妹 P' AND target_name='Gyre Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:78e18c5a815b065d11a81af86d389e3696d72ce36771eab0c491447543dbdb99', '电浆炮', 'Arca Plasmor', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:78e18c5a815b065d11a81af86d389e3696d72ce36771eab0c491447543dbdb99' OR (alias_name='电浆炮' AND target_name='Arca Plasmor'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:85980f5dbe4ff9502803b203addc5181e2b747a8e9dbaac1c5a1c25770215236', '电男', 'Volt', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:85980f5dbe4ff9502803b203addc5181e2b747a8e9dbaac1c5a1c25770215236' OR (alias_name='电男' AND target_name='Volt'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:08638e5c17c4664d203d16b752d3edd93732bcd236bb86b6c6117277aef49949', '电男 P', 'Volt Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:08638e5c17c4664d203d16b752d3edd93732bcd236bb86b6c6117277aef49949' OR (alias_name='电男 P' AND target_name='Volt Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:7d03574e6f234d8436c13787792f1094c51fc99100720e9adbf82bac8dbfc327', '电队', 'Volt', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:7d03574e6f234d8436c13787792f1094c51fc99100720e9adbf82bac8dbfc327' OR (alias_name='电队' AND target_name='Volt'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:f5e9a6dde1f41e4cc28ca658a3046ee0fd63aefdbaaded4034ddd2a8db3d97c3', '矛兵', 'Styanax', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:f5e9a6dde1f41e4cc28ca658a3046ee0fd63aefdbaaded4034ddd2a8db3d97c3' OR (alias_name='矛兵' AND target_name='Styanax'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:e50647ff978e329703af2dbe82fff2a399a831e63861b08ab704a92c07462da5', '石头', 'Atlas', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:e50647ff978e329703af2dbe82fff2a399a831e63861b08ab704a92c07462da5' OR (alias_name='石头' AND target_name='Atlas'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:42fa0297323dd8083baf09cf926168777891f25bdecadc64b60631e7080d6bff', '石甲', 'Atlas', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:42fa0297323dd8083baf09cf926168777891f25bdecadc64b60631e7080d6bff' OR (alias_name='石甲' AND target_name='Atlas'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:c8a5f9a10c6ea8f5ca7767660623941a56154fff405e33f80e0633973b05bfdb', '石甲 P', 'Atlas Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:c8a5f9a10c6ea8f5ca7767660623941a56154fff405e33f80e0633973b05bfdb' OR (alias_name='石甲 P' AND target_name='Atlas Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:379adaf74d156d1c6c480c1b754e4e5ef699532f673d99883d705585d65ef606', '石男', 'Atlas', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:379adaf74d156d1c6c480c1b754e4e5ef699532f673d99883d705585d65ef606' OR (alias_name='石男' AND target_name='Atlas'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:b36a9a9917466b8be5ff77b7b96109aca9d6e04902d3a117693ebc0dac708377', '磁力', 'Mag', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:b36a9a9917466b8be5ff77b7b96109aca9d6e04902d3a117693ebc0dac708377' OR (alias_name='磁力' AND target_name='Mag'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:0fa783b99f3afdcdabec69e6f6d20b3bd445be46f3ada625bbb23972e07be191', '磁妹', 'Mag', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:0fa783b99f3afdcdabec69e6f6d20b3bd445be46f3ada625bbb23972e07be191' OR (alias_name='磁妹' AND target_name='Mag'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:a128e59719d3423de3f3949cceec86d7523277fe8de0c376ec0c4a09a2cf7de0', '磁妹 P', 'Mag Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:a128e59719d3423de3f3949cceec86d7523277fe8de0c376ec0c4a09a2cf7de0' OR (alias_name='磁妹 P' AND target_name='Mag Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:1056673ac31fb8b6997eec5f98686ba1cb92cec45614bb32d44b39a4fe0cc841', '磁🧲妹 PRIME', 'MAG PRIME', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:1056673ac31fb8b6997eec5f98686ba1cb92cec45614bb32d44b39a4fe0cc841' OR (alias_name='磁🧲妹 PRIME' AND target_name='MAG PRIME'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:26ef076641b6b7df1c56dab568531a7f75105f402e8cad47abd32d6874849cc0', '神弓游侠', 'Ivara', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:26ef076641b6b7df1c56dab568531a7f75105f402e8cad47abd32d6874849cc0' OR (alias_name='神弓游侠' AND target_name='Ivara'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:f3b9fdc774b58cba18ed6ed3f9fc17f9ae693b44b0486da34e08241278f7dfa4', '紫卡', 'Riven Mod', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:f3b9fdc774b58cba18ed6ed3f9fc17f9ae693b44b0486da34e08241278f7dfa4' OR (alias_name='紫卡' AND target_name='Riven Mod'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:e0afb990def18374d7b30e273e8141458d72353843f426cd770d315216281c03', '翡翠', 'Jade', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:e0afb990def18374d7b30e273e8141458d72353843f426cd770d315216281c03' OR (alias_name='翡翠' AND target_name='Jade'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:7e7738fb73d140e081812edd8f7b31e2bd4b4eda82fb89e45c570b11cb6247bc', '翡翠 P', 'Jade Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:7e7738fb73d140e081812edd8f7b31e2bd4b4eda82fb89e45c570b11cb6247bc' OR (alias_name='翡翠 P' AND target_name='Jade Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:a57b0b14aae11df895301c738ce475bcb54a97c228fa43e770dd7567dd7fe8b4', '肥宅', 'Grendel', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:a57b0b14aae11df895301c738ce475bcb54a97c228fa43e770dd7567dd7fe8b4' OR (alias_name='肥宅' AND target_name='Grendel'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:3e8faf6f2ca38176f329fc2eb57ef7f0bfdf7d044386cdf355ceac51c9eda463', '肥宅 P', 'Grendel Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:3e8faf6f2ca38176f329fc2eb57ef7f0bfdf7d044386cdf355ceac51c9eda463' OR (alias_name='肥宅 P' AND target_name='Grendel Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:150825e36f4be2baf17567916ace9db5611e0673399428c211e2c6301633aa01', '胖哥', 'Grendel', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:150825e36f4be2baf17567916ace9db5611e0673399428c211e2c6301633aa01' OR (alias_name='胖哥' AND target_name='Grendel'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:902b3d1a6e9dd7dbed52fee1b043c526f40d30a2922080877612ef7057c20f77', '脑淤血', 'Nyx', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:902b3d1a6e9dd7dbed52fee1b043c526f40d30a2922080877612ef7057c20f77' OR (alias_name='脑淤血' AND target_name='Nyx'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:eddbe4c370caac2ddc6a74a6620239bc2a8c271e44c49d82b08320be3fc76571', '脑溢血', 'Nyx', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:eddbe4c370caac2ddc6a74a6620239bc2a8c271e44c49d82b08320be3fc76571' OR (alias_name='脑溢血' AND target_name='Nyx'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:22b47a270d728d9bc7b81b2a296d4863efa5f59e63bf81b49bbb6dd20ac4dca9', '脑溢血 PRIME', 'NYX PRIME', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:22b47a270d728d9bc7b81b2a296d4863efa5f59e63bf81b49bbb6dd20ac4dca9' OR (alias_name='脑溢血 PRIME' AND target_name='NYX PRIME'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:79152c248e0dcb9e2618df214a23e463c2b5c138b63afe65f166f0e48baf4eb5', '脑溢血 p', 'Nyx Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:79152c248e0dcb9e2618df214a23e463c2b5c138b63afe65f166f0e48baf4eb5' OR (alias_name='脑溢血 p' AND target_name='Nyx Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:9205863e81e739b255f93fd9ba27b6669195ec2c067dffde273fd0519d557706', '花女', 'Wisp', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:9205863e81e739b255f93fd9ba27b6669195ec2c067dffde273fd0519d557706' OR (alias_name='花女' AND target_name='Wisp'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:49ad5003ae741b942e26d6d0c9211486c3d87364ce88577fccd1190646a5aa04', '花妈', 'Wisp', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:49ad5003ae741b942e26d6d0c9211486c3d87364ce88577fccd1190646a5aa04' OR (alias_name='花妈' AND target_name='Wisp'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:f07bd7d69106de7b95d6e1f7e9874331170a880cec1d7ac6bc4da807189c6e7f', '花甲', 'Wisp', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:f07bd7d69106de7b95d6e1f7e9874331170a880cec1d7ac6bc4da807189c6e7f' OR (alias_name='花甲' AND target_name='Wisp'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:fc3e7b58e7094510ed52b77b76ea265541d138472aab88703b2b6b9fa6705c81', '花甲 P', 'Wisp Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:fc3e7b58e7094510ed52b77b76ea265541d138472aab88703b2b6b9fa6705c81' OR (alias_name='花甲 P' AND target_name='Wisp Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:c6600dbd8c2fc08a9aefb2741ca2431285d2b226ea4cd22e6d5e91b0620d59d4', '茶妹', 'Protea', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:c6600dbd8c2fc08a9aefb2741ca2431285d2b226ea4cd22e6d5e91b0620d59d4' OR (alias_name='茶妹' AND target_name='Protea'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:58d77712211acedbd89896d1c9ded9db477a45ffb39f194fb5cf6516077ce83a', '茶妹 P', 'Protea Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:58d77712211acedbd89896d1c9ded9db477a45ffb39f194fb5cf6516077ce83a' OR (alias_name='茶妹 P' AND target_name='Protea Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:2e0349dffed060ebbfd276bc29a408681e72e3c01dded01513d6eb730936822e', '菊花', '阿耶檀识 Anasa 塑像', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:2e0349dffed060ebbfd276bc29a408681e72e3c01dded01513d6eb730936822e' OR (alias_name='菊花' AND target_name='阿耶檀识 Anasa 塑像'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:33b4206d47387632909346da1cb819820f239cce5b58635bc0f0f9e6838b3253', '蓝星', 'Ayatan Cyan Star', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:33b4206d47387632909346da1cb819820f239cce5b58635bc0f0f9e6838b3253' OR (alias_name='蓝星' AND target_name='Ayatan Cyan Star'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:a2110bf767bec722337975e57f20e15b49ef46f983f402a775e2566e6e68199b', '蘑菇 p', 'Nokko Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:a2110bf767bec722337975e57f20e15b49ef46f983f402a775e2566e6e68199b' OR (alias_name='蘑菇 p' AND target_name='Nokko Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:f05e135c448c70986a50ee71ef364b93936873af8e00cde4b0509fc1b67cd1e7', '蘑菇甲', 'Nokko', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:f05e135c448c70986a50ee71ef364b93936873af8e00cde4b0509fc1b67cd1e7' OR (alias_name='蘑菇甲' AND target_name='Nokko'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:94c78ddb8a03b2d0dc2d691b258ac9266ce859a44eee8b8029b3ee2cf5f8cb9e', '虚空甲', 'Xaku', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:94c78ddb8a03b2d0dc2d691b258ac9266ce859a44eee8b8029b3ee2cf5f8cb9e' OR (alias_name='虚空甲' AND target_name='Xaku'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:b25c1359e9620b1ac592bdf03189386a93823673f75f17bd8d6a08752146baee', '虚空甲 P', 'Xaku Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:b25c1359e9620b1ac592bdf03189386a93823673f75f17bd8d6a08752146baee' OR (alias_name='虚空甲 P' AND target_name='Xaku Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:51992e7ef319e49a3267c72a6620f39e8ec25630fa645d35c28efa8d2561da1f', '蛆', 'Nidus', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:51992e7ef319e49a3267c72a6620f39e8ec25630fa645d35c28efa8d2561da1f' OR (alias_name='蛆' AND target_name='Nidus'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:36dea77f2b06f6a2113786a8e77362ebd276557c229c18501197d5772f5d3c69', '蛆爹', 'Nidus', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:36dea77f2b06f6a2113786a8e77362ebd276557c229c18501197d5772f5d3c69' OR (alias_name='蛆爹' AND target_name='Nidus'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:721eafe5a3f460903ad60df9cf09a6600cdb5ebcf0a938cf31db5b8430af75b1', '蛆甲', 'Nidus', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:721eafe5a3f460903ad60df9cf09a6600cdb5ebcf0a938cf31db5b8430af75b1' OR (alias_name='蛆甲' AND target_name='Nidus'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:75b72cfa38bff63f6a4cfc09512a98f9426b36d9f5457537584109c9b4dd35bf', '蛆甲 P', 'Nidus Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:75b72cfa38bff63f6a4cfc09512a98f9426b36d9f5457537584109c9b4dd35bf' OR (alias_name='蛆甲 P' AND target_name='Nidus Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:f41dc0d88b74aa1c0dbc1559889c9f76377a39a5a05f1a88b45b3ef07480822f', '蛇发女妖', 'Gorgon', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:f41dc0d88b74aa1c0dbc1559889c9f76377a39a5a05f1a88b45b3ef07480822f' OR (alias_name='蛇发女妖' AND target_name='Gorgon'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:fda3ea44dec98c3d2badbc22b3181c0f67ea34c72a0ef59dc148f92b38738ae5', '蛇甲', 'Lavos', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:fda3ea44dec98c3d2badbc22b3181c0f67ea34c72a0ef59dc148f92b38738ae5' OR (alias_name='蛇甲' AND target_name='Lavos'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:fa36c96d533559242072cca3e8fa55e775e0986a1d6eb4e87dd7f7c0452fa905', '蛇甲 P', 'Lavos Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:fa36c96d533559242072cca3e8fa55e775e0986a1d6eb4e87dd7f7c0452fa905' OR (alias_name='蛇甲 P' AND target_name='Lavos Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:6a6778264b660aa2997f306ae86d285cbf509605400d9ab482e78da4b49f09a4', '蜘蛛', 'Khora', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:6a6778264b660aa2997f306ae86d285cbf509605400d9ab482e78da4b49f09a4' OR (alias_name='蜘蛛' AND target_name='Khora'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:5bf404f33f6fb4ebcf96213687a4746c4446cb213c789b86afb445e87b042714', '蜘蛛 p', 'Oraxia Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:5bf404f33f6fb4ebcf96213687a4746c4446cb213c789b86afb445e87b042714' OR (alias_name='蜘蛛 p' AND target_name='Oraxia Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:287f42ff7bbbe889aa541621b3cf4fd24a1637394f71ec6ba408dee0a51b62e8', '蜘蛛甲', 'Oraxia', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:287f42ff7bbbe889aa541621b3cf4fd24a1637394f71ec6ba408dee0a51b62e8' OR (alias_name='蜘蛛甲' AND target_name='Oraxia'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:ed3c7eac681aba27e91450e5506b8085d7222e9d53e4224d1aae9ed40b065ffb', '蝶', 'Titania', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:ed3c7eac681aba27e91450e5506b8085d7222e9d53e4224d1aae9ed40b065ffb' OR (alias_name='蝶' AND target_name='Titania'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:0e1a6421d8d4c39f89c787205e9da531201a13087236625e8a200634929140f9', '蝶妹', 'Titania', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:0e1a6421d8d4c39f89c787205e9da531201a13087236625e8a200634929140f9' OR (alias_name='蝶妹' AND target_name='Titania'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:58bcb0ba3663b379c34602e74008504bc8677cf53b9655817ca4be6fe4f046e2', '蝶妹 P', 'Titania Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:58bcb0ba3663b379c34602e74008504bc8677cf53b9655817ca4be6fe4f046e2' OR (alias_name='蝶妹 P' AND target_name='Titania Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:aa0a46bc9870e0e8fbb6a853c7b8726b3b1be1c63a2cfc39dc9d47755933b0c9', '蝶甲', 'Titania', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:aa0a46bc9870e0e8fbb6a853c7b8726b3b1be1c63a2cfc39dc9d47755933b0c9' OR (alias_name='蝶甲' AND target_name='Titania'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:7320f1cb398f4b10604ac5134101018bdff9a1d523e90be2faa2603c320336e3', '蝶甲 P', 'Titania Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:7320f1cb398f4b10604ac5134101018bdff9a1d523e90be2faa2603c320336e3' OR (alias_name='蝶甲 P' AND target_name='Titania Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:c42f933b2572453f9057b3556ce96673a1e33d2246858c4f5c1dfdd89ec70147', '血妈', 'Garuda', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:c42f933b2572453f9057b3556ce96673a1e33d2246858c4f5c1dfdd89ec70147' OR (alias_name='血妈' AND target_name='Garuda'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:2d50be928af1ac2b0645bd86dc0b3a11e83e9b32d5856603c1edf2ca74b313e9', '血妈 P', 'Garuda Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:2d50be928af1ac2b0645bd86dc0b3a11e83e9b32d5856603c1edf2ca74b313e9' OR (alias_name='血妈 P' AND target_name='Garuda Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:8a5a0ffa65b614f334295a2e3fbd40633a9c9706dc65be7cd73bcd308623401b', '裂罅', 'Riven Mod', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:8a5a0ffa65b614f334295a2e3fbd40633a9c9706dc65be7cd73bcd308623401b' OR (alias_name='裂罅' AND target_name='Riven Mod'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:c9ac971b6160180c3c3463155f093a087e402eac48be8a2d08a94a4a83b78c85', '诺加减速娃 PRIME', 'NOVA PRIME', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:c9ac971b6160180c3c3463155f093a087e402eac48be8a2d08a94a4a83b78c85' OR (alias_name='诺加减速娃 PRIME' AND target_name='NOVA PRIME'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:f0721d9db4005ee2663d5a6f7c1b9408452ffc279482df43f1c12704df370bd7', '诺娃', 'Nova', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:f0721d9db4005ee2663d5a6f7c1b9408452ffc279482df43f1c12704df370bd7' OR (alias_name='诺娃' AND target_name='Nova'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:6da45057102496d9aa57e888e249b2443b1e2d44472d91875025f1785476c000', '诺娃 P', 'Nova Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:6da45057102496d9aa57e888e249b2443b1e2d44472d91875025f1785476c000' OR (alias_name='诺娃 P' AND target_name='Nova Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:45616e45da68afa49ebbceb9c7dbd80f5e8f1d5e30a4b743e9e8803eb89a6250', '轮椅', 'Ash', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:45616e45da68afa49ebbceb9c7dbd80f5e8f1d5e30a4b743e9e8803eb89a6250' OR (alias_name='轮椅' AND target_name='Ash'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:fe2e83e43441058e884ea5cbbb8089286cb1eaa27ab0bba49e748eca78973cff', '辐射甲', 'Qorvex', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:fe2e83e43441058e884ea5cbbb8089286cb1eaa27ab0bba49e748eca78973cff' OR (alias_name='辐射甲' AND target_name='Qorvex'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:a68931f9b3fc95997e197f327a1cfd3e696600fd447d91c66c92e41f3d49e94b', '辐射甲 P', 'Qorvex Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:a68931f9b3fc95997e197f327a1cfd3e696600fd447d91c66c92e41f3d49e94b' OR (alias_name='辐射甲 P' AND target_name='Qorvex Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:4b0f5e83d789f327373b89f7912448ec0ce574ec9e10a857a4360e5895074c2e', '迦楼罗', 'Garuda', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:4b0f5e83d789f327373b89f7912448ec0ce574ec9e10a857a4360e5895074c2e' OR (alias_name='迦楼罗' AND target_name='Garuda'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:fa990d2ae3b9eca1952db0a822580af2672873b20d8550af3577e0e84fd78ba8', '邪神', 'Loki', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:fa990d2ae3b9eca1952db0a822580af2672873b20d8550af3577e0e84fd78ba8' OR (alias_name='邪神' AND target_name='Loki'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:3e20da9625b465bc8e56535ae1b9646833fa67d667b2878f34163e5955c177db', '金首发', '膛室 Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:3e20da9625b465bc8e56535ae1b9646833fa67d667b2878f34163e5955c177db' OR (alias_name='金首发' AND target_name='膛室 Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:4ae4cbb277b4e93bab36ebfd260a4f138f3e6501565969802e9ca153ea5ef426', '阴阳', 'Equinox', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:4ae4cbb277b4e93bab36ebfd260a4f138f3e6501565969802e9ca153ea5ef426' OR (alias_name='阴阳' AND target_name='Equinox'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:cb7865411a634f3ce302bbf85ec0b713744d82623dffa716170bf2ad051095c3', '阴阳 P', 'Equinox Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:cb7865411a634f3ce302bbf85ec0b713744d82623dffa716170bf2ad051095c3' OR (alias_name='阴阳 P' AND target_name='Equinox Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:3e6bd43a8c31863282ce01c773f7641062a53cb66b1e6580a20d70d4709fb825', '阴阳甲', 'Equinox', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:3e6bd43a8c31863282ce01c773f7641062a53cb66b1e6580a20d70d4709fb825' OR (alias_name='阴阳甲' AND target_name='Equinox'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:297548d400d21d4619898730fc6fec26f95e500d773dae64af7627722dade841', '阿什屎💩 PRIME', 'ASH PRIME', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:297548d400d21d4619898730fc6fec26f95e500d773dae64af7627722dade841' OR (alias_name='阿什屎💩 PRIME' AND target_name='ASH PRIME'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:ce69feb0bf8234e4e232da42bb0ab835e931c8ed6691e6bc3af2f6f6e3046e61', '阿屎', 'Ash', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:ce69feb0bf8234e4e232da42bb0ab835e931c8ed6691e6bc3af2f6f6e3046e61' OR (alias_name='阿屎' AND target_name='Ash'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:1205bcb1d94e66e8de3c25180ebc8622cbc45457db0e0e1415c9a7a727fb41a8', '阿屎', 'Ash Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:1205bcb1d94e66e8de3c25180ebc8622cbc45457db0e0e1415c9a7a727fb41a8' OR (alias_name='阿屎' AND target_name='Ash Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:e53c64de0b922083bb3d5a74aa8ad14e6be4000d917abdd051270ed28ebfbf5e', '雕像', '阿耶檀识 Anasa 塑像', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:e53c64de0b922083bb3d5a74aa8ad14e6be4000d917abdd051270ed28ebfbf5e' OR (alias_name='雕像' AND target_name='阿耶檀识 Anasa 塑像'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:3f5d33ec6fcdbab24e2e3e313cb2015f1630e77eac3f190beba06bb32d1aa403', '音妈', 'Banshee', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:3f5d33ec6fcdbab24e2e3e313cb2015f1630e77eac3f190beba06bb32d1aa403' OR (alias_name='音妈' AND target_name='Banshee'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:d9f6567f672e752505f797cfe166732fee4dfadb88438f4f86faef2ef0e19352', '音妈 P', 'Banshee Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:d9f6567f672e752505f797cfe166732fee4dfadb88438f4f86faef2ef0e19352' OR (alias_name='音妈 P' AND target_name='Banshee Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:2ba112057d73144b6234cd43637be54c62a264240c66a0262763acd86e1f8d2d', '音妈 PRIME', 'BANSHEE PRIME', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:2ba112057d73144b6234cd43637be54c62a264240c66a0262763acd86e1f8d2d' OR (alias_name='音妈 PRIME' AND target_name='BANSHEE PRIME'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:6fac1fd54932cc2bdc0fb408845daf3d01d0376d75d59cd48e8fd84fe9c0af04', '马哥 PRIME', 'MAG PRIME', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:6fac1fd54932cc2bdc0fb408845daf3d01d0376d75d59cd48e8fd84fe9c0af04' OR (alias_name='马哥 PRIME' AND target_name='MAG PRIME'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:e0e018d2f3a00f7f29cc294c8adf4d6f89a63d825fe5712b187a5b104032f2be', '马良', 'Follie', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:e0e018d2f3a00f7f29cc294c8adf4d6f89a63d825fe5712b187a5b104032f2be' OR (alias_name='马良' AND target_name='Follie'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:14728e3835dfe39926fb6e0c246a1c9cd93265bf5ed26bcc67b8251b8e78b43b', '马良 P', 'Follie Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:14728e3835dfe39926fb6e0c246a1c9cd93265bf5ed26bcc67b8251b8e78b43b' OR (alias_name='马良 P' AND target_name='Follie Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:319a71a70a93e9bc76f061eebd2d60db81fc741a5519348279fac606f7b4caf4', '驱魔使者', 'Harrow', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:319a71a70a93e9bc76f061eebd2d60db81fc741a5519348279fac606f7b4caf4' OR (alias_name='驱魔使者' AND target_name='Harrow'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:92282c77732de1181b38f6f6aed351623f784cb7bd040b1ce04b31d282b6a5ff', '驴龙王奥博勃 PRIME', 'OBERON PRIME', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:92282c77732de1181b38f6f6aed351623f784cb7bd040b1ce04b31d282b6a5ff' OR (alias_name='驴龙王奥博勃 PRIME' AND target_name='OBERON PRIME'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:75b24fd672816961638eecedf516e047cb026bcfce29e3d0a22991974cd3a791', '骰子 P', 'Koumei Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:75b24fd672816961638eecedf516e047cb026bcfce29e3d0a22991974cd3a791' OR (alias_name='骰子 P' AND target_name='Koumei Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:413131070002c9e862d8f167db0079947dd9f13fc1b836ea38df6d5fab80ba4f', '骰子甲', 'Koumei', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:413131070002c9e862d8f167db0079947dd9f13fc1b836ea38df6d5fab80ba4f' OR (alias_name='骰子甲' AND target_name='Koumei'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:2378eb6eebe093497947664ceacd19b98bdff27d850de2c570b813cbe15a3bf5', '高斯', 'Gauss', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:2378eb6eebe093497947664ceacd19b98bdff27d850de2c570b813cbe15a3bf5' OR (alias_name='高斯' AND target_name='Gauss'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:d4ee9ec423d4e995f2d793be428fca2b75b3144bfec07842355389b16d570df0', '高斯 P', 'Gauss Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:d4ee9ec423d4e995f2d793be428fca2b75b3144bfec07842355389b16d570df0' OR (alias_name='高斯 P' AND target_name='Gauss Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:5f9b34446685a7e31c5dd3c5a15011c34ad96b87ea73ac9da215cbe9e9a92e2a', '鬼妹', 'Wisp', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:5f9b34446685a7e31c5dd3c5a15011c34ad96b87ea73ac9da215cbe9e9a92e2a' OR (alias_name='鬼妹' AND target_name='Wisp'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:cdf0ba276a9288e5083c0cfb40a6c4b28bcd467475e75b94df808554fcb6433a', '鬼妹 P', 'Wisp Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:cdf0ba276a9288e5083c0cfb40a6c4b28bcd467475e75b94df808554fcb6433a' OR (alias_name='鬼妹 P' AND target_name='Wisp Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:f1098ce1eda4a900e97241ccecae6422d62cc5058dfb98b89eb16d07b8f7c271', '鬼甲', 'Sevagoth', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:f1098ce1eda4a900e97241ccecae6422d62cc5058dfb98b89eb16d07b8f7c271' OR (alias_name='鬼甲' AND target_name='Sevagoth'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:f17555c0c1f0a32f6593c42db2bc62691cfd839e9b53726d78417bb8b75819ec', '鬼甲 P', 'Sevagoth Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:f17555c0c1f0a32f6593c42db2bc62691cfd839e9b53726d78417bb8b75819ec' OR (alias_name='鬼甲 P' AND target_name='Sevagoth Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:42a2599d56fe04d17557b639bea1b58cb24987b2c4d9f9e4dfc8e345c61dc7a0', '魅影精灵', 'Mirage', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:42a2599d56fe04d17557b639bea1b58cb24987b2c4d9f9e4dfc8e345c61dc7a0' OR (alias_name='魅影精灵' AND target_name='Mirage'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:d1ee5b0a336d303dfae2b7b41f5a8afc992d31640901f8dc1a4095bd667dbaf9', '鱼刀', '鲮鲤剑', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:d1ee5b0a336d303dfae2b7b41f5a8afc992d31640901f8dc1a4095bd667dbaf9' OR (alias_name='鱼刀' AND target_name='鲮鲤剑'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:151af65f23f130353cc64653b036cf3c495478974f71cd012a0da6cdda1d46bd', '鸟', 'Zephyr', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:151af65f23f130353cc64653b036cf3c495478974f71cd012a0da6cdda1d46bd' OR (alias_name='鸟' AND target_name='Zephyr'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:c5337f828f4fc58ebf6ad60d8d4493c0dca6abcbcd81bd46b09f05fdf32532f0', '鸟姐', 'Zephyr', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:c5337f828f4fc58ebf6ad60d8d4493c0dca6abcbcd81bd46b09f05fdf32532f0' OR (alias_name='鸟姐' AND target_name='Zephyr'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:f44857d8a65029bbe7cacb9607fecf4882e2a2d8f300c39b84c257a68e2deba7', '鸟姐 P', 'Zephyr Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:f44857d8a65029bbe7cacb9607fecf4882e2a2d8f300c39b84c257a68e2deba7' OR (alias_name='鸟姐 P' AND target_name='Zephyr Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:d4089f3a68bbba09aba2f716cdbe792dba275b3b95c2f219e099a15287e17ced', '鸡', 'Ember', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:d4089f3a68bbba09aba2f716cdbe792dba275b3b95c2f219e099a15287e17ced' OR (alias_name='鸡' AND target_name='Ember'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:f268bbea300c6ff83c75995c53c23b85fb37fc63f3cf01fe7adf6ba1107f7079', '鸭梨', 'Yareli', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:f268bbea300c6ff83c75995c53c23b85fb37fc63f3cf01fe7adf6ba1107f7079' OR (alias_name='鸭梨' AND target_name='Yareli'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:83afbd681ac3916c3ca621f046e8026443edb73cf4cf87241f2b75142008bbe9', '鸭梨 P', 'Yareli Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:83afbd681ac3916c3ca621f046e8026443edb73cf4cf87241f2b75142008bbe9' OR (alias_name='鸭梨 P' AND target_name='Yareli Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:e15e9fca371ff3b9d5adc039a634f002aa5f0771634cbf8d6ec2a541514a662a', '黄星', '阿耶檀识琥珀星', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:e15e9fca371ff3b9d5adc039a634f002aa5f0771634cbf8d6ec2a541514a662a' OR (alias_name='黄星' AND target_name='阿耶檀识琥珀星'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:1476bc17217e883d7fed456e4400f1fd6b1fa6e46ea9bdad07527821a0599967', '黑咖喱', 'Excalibur Umbra', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:1476bc17217e883d7fed456e4400f1fd6b1fa6e46ea9bdad07527821a0599967' OR (alias_name='黑咖喱' AND target_name='Excalibur Umbra'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:ffd593bec308090c624e237af02c2b0aa9ea7140e92719681eedde561377d335', '齐天大圣', 'Wukong', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:ffd593bec308090c624e237af02c2b0aa9ea7140e92719681eedde561377d335' OR (alias_name='齐天大圣' AND target_name='Wukong'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:f9ef41484b0e85e7619c9846ceae329c73e9b56a9b7c0563d5d9dcf2b6c6fb00', '龙甲', 'Chroma', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:f9ef41484b0e85e7619c9846ceae329c73e9b56a9b7c0563d5d9dcf2b6c6fb00' OR (alias_name='龙甲' AND target_name='Chroma'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:ec714d742e7138e88909c32e6d6bf3db9b749710d6428cb4508f892cc5e544c0', '龙甲 P', 'Chroma Prime', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:ec714d742e7138e88909c32e6d6bf3db9b749710d6428cb4508f892cc5e544c0' OR (alias_name='龙甲 P' AND target_name='Chroma Prime'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:90481a7cc3c40b449b09725611639efabbf4afe68692c33b27fbbf3d77d0fd78', '龙🐲🐉甲 PRIME', 'CHROMA PRIME', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:90481a7cc3c40b449b09725611639efabbf4afe68692c33b27fbbf3d77d0fd78' OR (alias_name='龙🐲🐉甲 PRIME' AND target_name='CHROMA PRIME'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:01e1948dde924fcf80b01ab995f3df22e313aa1cdeb0267de13ec0e33a4a44a3', '龟', 'Atlas', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:01e1948dde924fcf80b01ab995f3df22e313aa1cdeb0267de13ec0e33a4a44a3' OR (alias_name='龟' AND target_name='Atlas'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:2bf5ebb22c4df2e296fca7bbf749decf0743333ae50a8b5272ee86cf1d752a98', '🎵🎶🎼音乐甲 PRIME', 'OCTAVIA PRIME', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:2bf5ebb22c4df2e296fca7bbf749decf0743333ae50a8b5272ee86cf1d752a98' OR (alias_name='🎵🎶🎼音乐甲 PRIME' AND target_name='OCTAVIA PRIME'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:37f42dc849dcd06d2de2783769f1c47323d7ca6afa4aa672e47e54b418de22a7', '🐒🐵🙈🙉🙊🦍🦧猴子 PRIME', 'WUKONG PRIME', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:37f42dc849dcd06d2de2783769f1c47323d7ca6afa4aa672e47e54b418de22a7' OR (alias_name='🐒🐵🙈🙉🙊🦍🦧猴子 PRIME' AND target_name='WUKONG PRIME'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:be17084ce9f8e78dfd5dce5b28db3a91dc60f49127cc47bd332c949f1e6879e0', '🐛🪱🪰蛆 PRIME', 'NIDUS PRIME', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:be17084ce9f8e78dfd5dce5b28db3a91dc60f49127cc47bd332c949f1e6879e0' OR (alias_name='🐛🪱🪰蛆 PRIME' AND target_name='NIDUS PRIME'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:fff7056455cfd7a6808fb34ead8ee45e47b63293faacd547684d2cb886b122de', '🐦🦜🕊🦩🦢鸟姐 PRIME', 'ZEPHYR PRIME', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:fff7056455cfd7a6808fb34ead8ee45e47b63293faacd547684d2cb886b122de' OR (alias_name='🐦🦜🕊🦩🦢鸟姐 PRIME' AND target_name='ZEPHYR PRIME'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:a7bcfd830505649cf0190cd06ba8a6f19306da869bc4e20dfebe058192dba36c', '💿DJ PRIME', 'OCTAVIA PRIME', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:a7bcfd830505649cf0190cd06ba8a6f19306da869bc4e20dfebe058192dba36c' OR (alias_name='💿DJ PRIME' AND target_name='OCTAVIA PRIME'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:88476d258c7a3d3f4cc617f5342fc83afaab0f3e811defd1ee152b6d99aba855', '🦋蝴蝶妹 PRIME', 'TITANIA PRIME', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:88476d258c7a3d3f4cc617f5342fc83afaab0f3e811defd1ee152b6d99aba855' OR (alias_name='🦋蝴蝶妹 PRIME' AND target_name='TITANIA PRIME'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:4eef693cb5fd0cf0f7f9fe067cef7567f9689a789174a02dbbb64fc38d1d86a2', '🦠毒妈 PRIME', 'SARYN PRIME', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:4eef693cb5fd0cf0f7f9fe067cef7567f9689a789174a02dbbb64fc38d1d86a2' OR (alias_name='🦠毒妈 PRIME' AND target_name='SARYN PRIME'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:fb43755336d4e3221f4b41a030aa2d383d6c271a7f2050b75811bb5a76872322', '🦽 🦼 ♿︎♿♿️轮椅 PRIME', 'ASH PRIME', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:fb43755336d4e3221f4b41a030aa2d383d6c271a7f2050b75811bb5a76872322' OR (alias_name='🦽 🦼 ♿︎♿♿️轮椅 PRIME' AND target_name='ASH PRIME'));
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:7fc2aab6fbf86fe70f864a4369f0bd3f3ff1130f76f0e8192dea0666a5046a0b', '🧊冰男队 PRIME', 'FROST PRIME', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_alias WHERE record_key='alias:7fc2aab6fbf86fe70f864a4369f0bd3f3ff1130f76f0e8192dea0666a5046a0b' OR (alias_name='🧊冰男队 PRIME' AND target_name='FROST PRIME'));
-- 社区riven_alias：按业务内容去重，多目标别名分别保留，既有人工记录优先。
INSERT INTO nnmbot.wf_community_riven_alias (record_key, alias_name, attribute_code, updated_at, version)
SELECT '备弹', '备弹', 'ammo_maximum', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_riven_alias WHERE record_key='备弹' OR alias_name='备弹');
INSERT INTO nnmbot.wf_community_riven_alias (record_key, alias_name, attribute_code, updated_at, version)
SELECT '弹药', '弹药', 'ammo_maximum', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_riven_alias WHERE record_key='弹药' OR (alias_name='弹药' AND attribute_code='ammo_maximum'));
INSERT INTO nnmbot.wf_community_riven_alias (record_key, alias_name, attribute_code, updated_at, version)
SELECT '基伤', '基伤', 'base_damage_/_melee_damage', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_riven_alias WHERE record_key='基伤' OR (alias_name='基伤' AND attribute_code='base_damage_/_melee_damage'));
INSERT INTO nnmbot.wf_community_riven_alias (record_key, alias_name, attribute_code, updated_at, version)
SELECT '额外连击效率', '额外连击效率', 'chance_to_gain_extra_combo_count', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_riven_alias WHERE record_key='额外连击效率' OR (alias_name='额外连击效率' AND attribute_code='chance_to_gain_extra_combo_count'));
INSERT INTO nnmbot.wf_community_riven_alias (record_key, alias_name, attribute_code, updated_at, version)
SELECT '初始连击', '初始连击', 'channeling_damage', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_riven_alias WHERE record_key='初始连击' OR (alias_name='初始连击' AND attribute_code='channeling_damage'));
INSERT INTO nnmbot.wf_community_riven_alias (record_key, alias_name, attribute_code, updated_at, version)
SELECT '重击效率', '重击效率', 'channeling_efficiency', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_riven_alias WHERE record_key='重击效率' OR (alias_name='重击效率' AND attribute_code='channeling_efficiency'));
INSERT INTO nnmbot.wf_community_riven_alias (record_key, alias_name, attribute_code, updated_at, version)
SELECT '冰', '冰', 'cold_damage', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_riven_alias WHERE record_key='冰' OR (alias_name='冰' AND attribute_code='cold_damage'));
INSERT INTO nnmbot.wf_community_riven_alias (record_key, alias_name, attribute_code, updated_at, version)
SELECT '连击持续时间', '连击持续时间', 'combo_duration', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_riven_alias WHERE record_key='连击持续时间' OR (alias_name='连击持续时间' AND attribute_code='combo_duration'));
INSERT INTO nnmbot.wf_community_riven_alias (record_key, alias_name, attribute_code, updated_at, version)
SELECT '暴率', '暴率', 'critical_chance', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_riven_alias WHERE record_key='暴率' OR (alias_name='暴率' AND attribute_code='critical_chance'));
INSERT INTO nnmbot.wf_community_riven_alias (record_key, alias_name, attribute_code, updated_at, version)
SELECT '爆率', '爆率', 'critical_chance', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_riven_alias WHERE record_key='爆率' OR (alias_name='爆率' AND attribute_code='critical_chance'));
INSERT INTO nnmbot.wf_community_riven_alias (record_key, alias_name, attribute_code, updated_at, version)
SELECT '滑爆', '滑爆', 'critical_chance_on_slide_attack', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_riven_alias WHERE record_key='滑爆' OR (alias_name='滑爆' AND attribute_code='critical_chance_on_slide_attack'));
INSERT INTO nnmbot.wf_community_riven_alias (record_key, alias_name, attribute_code, updated_at, version)
SELECT '暴伤', '暴伤', 'critical_damage', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_riven_alias WHERE record_key='暴伤' OR (alias_name='暴伤' AND attribute_code='critical_damage'));
INSERT INTO nnmbot.wf_community_riven_alias (record_key, alias_name, attribute_code, updated_at, version)
SELECT '爆伤', '爆伤', 'critical_damage', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_riven_alias WHERE record_key='爆伤' OR (alias_name='爆伤' AND attribute_code='critical_damage'));
INSERT INTO nnmbot.wf_community_riven_alias (record_key, alias_name, attribute_code, updated_at, version)
SELECT 'C', 'C', 'damage_vs_corpus', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_riven_alias WHERE record_key='C' OR (alias_name='C' AND attribute_code='damage_vs_corpus'));
INSERT INTO nnmbot.wf_community_riven_alias (record_key, alias_name, attribute_code, updated_at, version)
SELECT '对C佬', '对C佬', 'damage_vs_corpus', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_riven_alias WHERE record_key='对C佬' OR (alias_name='对C佬' AND attribute_code='damage_vs_corpus'));
INSERT INTO nnmbot.wf_community_riven_alias (record_key, alias_name, attribute_code, updated_at, version)
SELECT 'G', 'G', 'damage_vs_grineer', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_riven_alias WHERE record_key='G' OR (alias_name='G' AND attribute_code='damage_vs_grineer'));
INSERT INTO nnmbot.wf_community_riven_alias (record_key, alias_name, attribute_code, updated_at, version)
SELECT '对G佬', '对G佬', 'damage_vs_grineer', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_riven_alias WHERE record_key='对G佬' OR (alias_name='对G佬' AND attribute_code='damage_vs_grineer'));
INSERT INTO nnmbot.wf_community_riven_alias (record_key, alias_name, attribute_code, updated_at, version)
SELECT 'I', 'I', 'damage_vs_infested', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_riven_alias WHERE record_key='I' OR (alias_name='I' AND attribute_code='damage_vs_infested'));
INSERT INTO nnmbot.wf_community_riven_alias (record_key, alias_name, attribute_code, updated_at, version)
SELECT '对I佬', '对I佬', 'damage_vs_infested', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_riven_alias WHERE record_key='对I佬' OR (alias_name='对I佬' AND attribute_code='damage_vs_infested'));
INSERT INTO nnmbot.wf_community_riven_alias (record_key, alias_name, attribute_code, updated_at, version)
SELECT '电', '电', 'electric_damage', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_riven_alias WHERE record_key='电' OR (alias_name='电' AND attribute_code='electric_damage'));
INSERT INTO nnmbot.wf_community_riven_alias (record_key, alias_name, attribute_code, updated_at, version)
SELECT '终结伤害', '终结伤害', 'finisher_damage', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_riven_alias WHERE record_key='终结伤害' OR (alias_name='终结伤害' AND attribute_code='finisher_damage'));
INSERT INTO nnmbot.wf_community_riven_alias (record_key, alias_name, attribute_code, updated_at, version)
SELECT '射速/攻速', '射速/攻速', 'fire_rate_/_attack_speed', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_riven_alias WHERE record_key='射速/攻速' OR (alias_name='射速/攻速' AND attribute_code='fire_rate_/_attack_speed'));
INSERT INTO nnmbot.wf_community_riven_alias (record_key, alias_name, attribute_code, updated_at, version)
SELECT '火', '火', 'heat_damage', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_riven_alias WHERE record_key='火' OR (alias_name='火' AND attribute_code='heat_damage'));
INSERT INTO nnmbot.wf_community_riven_alias (record_key, alias_name, attribute_code, updated_at, version)
SELECT '冲', '冲', 'impact_damage', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_riven_alias WHERE record_key='冲' OR (alias_name='冲' AND attribute_code='impact_damage'));
INSERT INTO nnmbot.wf_community_riven_alias (record_key, alias_name, attribute_code, updated_at, version)
SELECT '冲击', '冲击', 'impact_damage', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_riven_alias WHERE record_key='冲击' OR (alias_name='冲击' AND attribute_code='impact_damage'));
INSERT INTO nnmbot.wf_community_riven_alias (record_key, alias_name, attribute_code, updated_at, version)
SELECT '多重', '多重', 'multishot', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_riven_alias WHERE record_key='多重' OR (alias_name='多重' AND attribute_code='multishot'));
INSERT INTO nnmbot.wf_community_riven_alias (record_key, alias_name, attribute_code, updated_at, version)
SELECT '飞行速度', '飞行速度', 'projectile_speed', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_riven_alias WHERE record_key='飞行速度' OR (alias_name='飞行速度' AND attribute_code='projectile_speed'));
INSERT INTO nnmbot.wf_community_riven_alias (record_key, alias_name, attribute_code, updated_at, version)
SELECT '穿透', '穿透', 'punch_through', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_riven_alias WHERE record_key='穿透' OR (alias_name='穿透' AND attribute_code='punch_through'));
INSERT INTO nnmbot.wf_community_riven_alias (record_key, alias_name, attribute_code, updated_at, version)
SELECT '穿刺', '穿刺', 'puncture_damage', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_riven_alias WHERE record_key='穿刺' OR (alias_name='穿刺' AND attribute_code='puncture_damage'));
INSERT INTO nnmbot.wf_community_riven_alias (record_key, alias_name, attribute_code, updated_at, version)
SELECT '范围', '范围', 'range', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_riven_alias WHERE record_key='范围' OR (alias_name='范围' AND attribute_code='range'));
INSERT INTO nnmbot.wf_community_riven_alias (record_key, alias_name, attribute_code, updated_at, version)
SELECT '后座', '后座', 'recoil', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_riven_alias WHERE record_key='后座' OR (alias_name='后座' AND attribute_code='recoil'));
INSERT INTO nnmbot.wf_community_riven_alias (record_key, alias_name, attribute_code, updated_at, version)
SELECT '换弹', '换弹', 'reload_speed', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_riven_alias WHERE record_key='换弹' OR (alias_name='换弹' AND attribute_code='reload_speed'));
INSERT INTO nnmbot.wf_community_riven_alias (record_key, alias_name, attribute_code, updated_at, version)
SELECT '切割', '切割', 'slash_damage', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_riven_alias WHERE record_key='切割' OR (alias_name='切割' AND attribute_code='slash_damage'));
INSERT INTO nnmbot.wf_community_riven_alias (record_key, alias_name, attribute_code, updated_at, version)
SELECT '触发', '触发', 'status_chance', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_riven_alias WHERE record_key='触发' OR (alias_name='触发' AND attribute_code='status_chance'));
INSERT INTO nnmbot.wf_community_riven_alias (record_key, alias_name, attribute_code, updated_at, version)
SELECT '触发几率', '触发几率', 'status_chance', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_riven_alias WHERE record_key='触发几率' OR (alias_name='触发几率' AND attribute_code='status_chance'));
INSERT INTO nnmbot.wf_community_riven_alias (record_key, alias_name, attribute_code, updated_at, version)
SELECT '触发时间', '触发时间', 'status_duration', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_riven_alias WHERE record_key='触发时间' OR (alias_name='触发时间' AND attribute_code='status_duration'));
INSERT INTO nnmbot.wf_community_riven_alias (record_key, alias_name, attribute_code, updated_at, version)
SELECT '毒', '毒', 'toxin_damage', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_riven_alias WHERE record_key='毒' OR (alias_name='毒' AND attribute_code='toxin_damage'));
INSERT INTO nnmbot.wf_community_riven_alias (record_key, alias_name, attribute_code, updated_at, version)
SELECT '变焦', '变焦', 'zoom', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM nnmbot.wf_community_riven_alias WHERE record_key='变焦' OR (alias_name='变焦' AND attribute_code='zoom'));
-- 已核实用途的科研整词与赏金短码由解析映射按作用域读取。
INSERT INTO nnmbot.wf_community_reference_mapping (record_key, mapping_scope, source_key, target_key, updated_at, version)
VALUES ('archimedea:EMP Black Hole', 'archimedea', 'EMP Black Hole', 'EMP 黑洞', CURRENT_TIMESTAMP, 0)
ON CONFLICT (record_key) DO NOTHING;
INSERT INTO nnmbot.wf_community_reference_mapping (record_key, mapping_scope, source_key, target_key, updated_at, version)
VALUES ('archimedea:EMPBlackHole', 'archimedea', 'EMPBlackHole', 'EMP 黑洞', CURRENT_TIMESTAMP, 0)
ON CONFLICT (record_key) DO NOTHING;
INSERT INTO nnmbot.wf_community_reference_mapping (record_key, mapping_scope, source_key, target_key, updated_at, version)
VALUES ('archimedea:Operator Only', 'archimedea', 'Operator Only', '仅限操作者', CURRENT_TIMESTAMP, 0)
ON CONFLICT (record_key) DO NOTHING;
INSERT INTO nnmbot.wf_community_reference_mapping (record_key, mapping_scope, source_key, target_key, updated_at, version)
VALUES ('archimedea:Shieldless', 'archimedea', 'Shieldless', '无护盾', CURRENT_TIMESTAMP, 0)
ON CONFLICT (record_key) DO NOTHING;
INSERT INTO nnmbot.wf_community_reference_mapping (record_key, mapping_scope, source_key, target_key, updated_at, version)
VALUES ('archimedea:Vampire Rock', 'archimedea', 'Vampire Rock', '吸血岩', CURRENT_TIMESTAMP, 0)
ON CONFLICT (record_key) DO NOTHING;
INSERT INTO nnmbot.wf_community_reference_mapping (record_key, mapping_scope, source_key, target_key, updated_at, version)
VALUES ('archimedea:Warframe Only', 'archimedea', 'Warframe Only', '仅限战甲', CURRENT_TIMESTAMP, 0)
ON CONFLICT (record_key) DO NOTHING;
INSERT INTO nnmbot.wf_community_reference_mapping (record_key, mapping_scope, source_key, target_key, updated_at, version)
VALUES ('bounty_stage:ChamberA', 'bounty_stage', 'ChamberA', '隔离库（等级2）', CURRENT_TIMESTAMP, 0)
ON CONFLICT (record_key) DO NOTHING;
INSERT INTO nnmbot.wf_community_reference_mapping (record_key, mapping_scope, source_key, target_key, updated_at, version)
VALUES ('bounty_stage:ChamberB', 'bounty_stage', 'ChamberB', '隔离库（等级1）', CURRENT_TIMESTAMP, 0)
ON CONFLICT (record_key) DO NOTHING;
INSERT INTO nnmbot.wf_community_reference_mapping (record_key, mapping_scope, source_key, target_key, updated_at, version)
VALUES ('bounty_stage:ChamberC', 'bounty_stage', 'ChamberC', '隔离库（等级3）', CURRENT_TIMESTAMP, 0)
ON CONFLICT (record_key) DO NOTHING;
-- END WARFRAME REFERENCE SEED
-- 2026-11-21 从 arbi.wf.wiki 的 tierlist.default.json 与 leaderboard 导入；估值为近 180 天 19,716 条玩家记录 perHour 中位数。
-- 共 88 个节点，80 个有估值、8 个无样本；16 个网站评级原样保留，另外 64 个按 80 个估值节点的六分位推算。
-- 网站 S/A+/A/A-/B/C 映射为本项目 A/B/C/D/E/F；推算边界为 459/563/614/694/781，8 个无估值节点仍为 NULL。
WITH arbitration_nodes(node_key, efficiency_grade, essence_amount) AS (
    VALUES
        ('SolNode450', 'A', 904), ('SolNode106', 'A', 798), ('SolNode25', 'A', 806), ('SolNode64', 'A', 637),
        ('SolNode23', 'B', 764), ('SolNode172', 'B', 725), ('SolNode719', 'B', 719), ('SolNode147', 'B', 624),
        ('SolNode224', 'C', 547), ('SolNode167', 'C', 635), ('SolNode412', 'C', 534), ('SolNode211', 'C', 563),
        ('SolNode43', 'D', 387), ('SolNode85', 'D', 421), ('SolNode185', 'F', 230), ('SolNode18', 'F', 337),
        ('ClanNode14', NULL, 863), ('ClanNode16', NULL, 879), ('ClanNode17', NULL, 876), ('ClanNode19', NULL, 694),
        ('ClanNode2', NULL, 579), ('ClanNode20', NULL, NULL), ('ClanNode21', NULL, 744), ('ClanNode23', NULL, 770),
        ('ClanNode25', NULL, 226), ('ClanNode3', NULL, NULL), ('ClanNode4', NULL, 636), ('ClanNode5', NULL, 734),
        ('ClanNode7', NULL, NULL), ('ClanNode9', NULL, 757), ('SettlementNode11', NULL, 399), ('SettlementNode3', NULL, 609),
        ('SolNode100', NULL, 769), ('SolNode101', NULL, NULL), ('SolNode118', NULL, 850), ('SolNode123', NULL, 632),
        ('SolNode125', NULL, 574), ('SolNode146', NULL, 719), ('SolNode16', NULL, NULL), ('SolNode166', NULL, 735),
        ('SolNode17', NULL, 511), ('SolNode177', NULL, 882), ('SolNode187', NULL, 683), ('SolNode216', NULL, 101),
        ('SolNode22', NULL, 547), ('SolNode230', NULL, 367), ('SolNode233', NULL, NULL), ('SolNode26', NULL, 541),
        ('SolNode30', NULL, 639), ('SolNode302', NULL, 534), ('SolNode308', NULL, 708), ('SolNode309', NULL, 495),
        ('SolNode39', NULL, 208), ('SolNode405', NULL, 909), ('SolNode409', NULL, 829), ('SolNode6', NULL, NULL),
        ('SolNode711', NULL, 900), ('SolNode718', NULL, 459), ('SolNode81', NULL, 761), ('SolNode87', NULL, 790),
        ('SolNode94', NULL, 798), ('SolNode96', NULL, 781), ('SolNode232', NULL, NULL), ('ClanNode12', NULL, 282),
        ('ClanNode11', NULL, 643), ('ClanNode13', NULL, 614), ('ClanNode0', NULL, 526), ('ClanNode1', NULL, 692),
        ('ClanNode10', NULL, 190), ('ClanNode22', NULL, 650), ('SolNode149', NULL, 644), ('SolNode42', NULL, 589),
        ('SolNode195', NULL, 590), ('ClanNode24', NULL, 619), ('SolNode707', NULL, 590), ('SolNode72', NULL, 548),
        ('ClanNode18', NULL, 606), ('SolNode122', NULL, 556), ('SolNode164', NULL, 605), ('SolNode212', NULL, 551),
        ('ClanNode6', NULL, 620), ('ClanNode8', NULL, 603), ('SolNode46', NULL, 588), ('SolNode305', NULL, 443),
        ('SolNode402', NULL, 575), ('SolNode408', NULL, 582), ('ClanNode15', NULL, 460), ('SolNode130', NULL, 454)
), official_nodes AS (
    SELECT bkey,
        COALESCE(MAX(NULLIF(localized_name, '')), MAX(NULLIF(official_name, '')), bkey) AS node_name,
        COALESCE(MAX(NULLIF(zhsystemname, '')), MAX(NULLIF(parent_name, ''))) AS system_name
    FROM nnmbot.wf_official_region_root
    WHERE bkey IN (SELECT node_key FROM arbitration_nodes)
      AND enabled
    GROUP BY bkey
)
INSERT INTO nnmbot.wf_community_arbitration_essence
    (record_key, node_key, node_name, system_name, essence_amount, efficiency_grade, updated_at, version)
SELECT nodes.node_key, nodes.node_key,
    COALESCE(official.node_name, nodes.node_key), official.system_name,
    nodes.essence_amount,
    CASE
        WHEN nodes.efficiency_grade IS NOT NULL THEN nodes.efficiency_grade
        WHEN nodes.essence_amount IS NULL THEN NULL
        WHEN nodes.essence_amount <= 459 THEN 'F'
        WHEN nodes.essence_amount <= 563 THEN 'E'
        WHEN nodes.essence_amount <= 614 THEN 'D'
        WHEN nodes.essence_amount <= 694 THEN 'C'
        WHEN nodes.essence_amount <= 781 THEN 'B'
        ELSE 'A'
    END,
    CURRENT_TIMESTAMP, 0
FROM arbitration_nodes AS nodes
LEFT JOIN official_nodes AS official ON official.bkey = nodes.node_key
ON CONFLICT (node_key) DO NOTHING;

-- BEGIN COMMUNITY WORLDSTATE STATIC SEEDS


-- 回廊简称指向玩家装备，而不是同名的 BaseStaff 模板；只在灵化轮换查这个别名。
INSERT INTO nnmbot.wf_community_reference_mapping (record_key, mapping_scope, source_key, target_key, updated_at, version)
VALUES ('circuit:Bo', 'circuit', 'Bo', '/Lotus/Weapons/Tenno/Melee/Staff/Staff', CURRENT_TIMESTAMP, 0)
ON CONFLICT (record_key) DO NOTHING;

-- 已核对的原值、奖池及图标关系由解析映射维护。
INSERT INTO nnmbot.wf_community_reference_mapping (record_key, mapping_scope, source_key, target_key, updated_at, version)
SELECT mapping_key, split_part(mapping_key, ':', 1), substring(mapping_key from position(':' in mapping_key) + 1),
    target_key, CURRENT_TIMESTAMP, CASE WHEN mapping_key = 'worldstate-image:regal-aya' THEN 1 ELSE 0 END
FROM (VALUES
    ('mission-type:Assassination', 'MT_ASSASSINATION'),
    ('mission-type:Capture', 'MT_CAPTURE'),
    ('mission-type:Defense', 'MT_DEFENSE'),
    ('mission-type:Exterminate', 'MT_EXTERMINATION'),
    ('mission-type:MobileDefense', 'MT_MOBILE_DEFENSE'),
    ('mission-type:Sabotage', 'MT_SABOTAGE'),
    ('mission-type:Spy', 'MT_INTEL'),
    ('mission-type:Survival', 'MT_SURVIVAL'),
    ('mission-type:Rescue', 'MT_RESCUE'),
    ('mission-type:Territory', 'MT_TERRITORY'),
    ('bounty-pool:HexSyndicate', 'rewardPools/Hex Bounty Rewards'),
    ('bounty-pool:ZarimanSyndicate', 'rewardPools/Zariman Bounty Rewards'),
    ('bounty-pool:EntratiLabSyndicate', 'rewardPools/Albrecht''s Laboratories Bounty Rewards'),
    -- 阿耶精华来自已采纳的 IMAGE，御品阿耶精华使用 Prime 宝库官网的独立图标。
    ('worldstate-image:aya', '/Lotus/Interface/Icons/StoreIcons/Currency/Aya.png'),
    ('worldstate-image:regal-aya', '/api/bot-template-assets/built-in/regal-aya.png?v=67d004c299f3'),
    ('worldstate-image:cetus', '/Lotus/Interface/Icons/StoreIcons/Captura/PlainsOfEidolonLandscape.png'),
    ('worldstate-image:vallis', '/Lotus/Interface/Icons/StoreIcons/Captura/VallisLandscape.png'),
    ('worldstate-image:cambion', '/Lotus/Interface/Icons/StoreIcons/Captura/DeimosCambionDriftLandscape.png'),
    ('worldstate-image:earth', '/Lotus/Interface/Icons/StoreIcons/Captura/TeacherEarth.png'),
    ('worldstate-image:zariman', '/Lotus/Interface/Icons/StoreIcons/Captura/Zariman/ZarParkHub.png'),
    ('worldstate-image:duviri', '/Lotus/Interface/Icons/StoreIcons/Captura/Duviri/DuviriMainlandA.png'),
    ('item-icon:/Lotus/Types/Recipes/Components/UmbraFormaBlueprint', '/Lotus/Types/Items/MiscItems/FormaUmbra'),
    ('item-icon:/Lotus/Types/BoosterPacks/CalendarRivenPack', '/Lotus/Upgrades/Mods/Randomized/RawMeleeRandomMod'),
    ('worldstate-reward:Endo', '/Lotus/Upgrades/Mods/FusionBundles/AlertFusionBundleLarge'),
    ('worldstate-reward:Kuva', '/Lotus/Types/Items/MiscItems/Kuva'),
    ('worldstate-reward:Steel Essence', '/Lotus/Types/Items/MiscItems/SteelEssence'),
    ('worldstate-reward:内融核心', '/Lotus/Upgrades/Mods/FusionBundles/AlertFusionBundleLarge'),
    ('worldstate-reward:赤毒', '/Lotus/Types/Items/MiscItems/Kuva'),
    ('worldstate-reward:钢铁精华', '/Lotus/Types/Items/MiscItems/SteelEssence')
) AS mapping(mapping_key, target_key)
ON CONFLICT (record_key) DO NOTHING;

-- Oracle 友军对象并非官方物品；完整路径只在赏金友军词条分组内解释。
INSERT INTO nnmbot.wf_community_reference_mapping (record_key, mapping_scope, source_key, target_key, updated_at, version)
SELECT 'bounty_ally:' || source_key, 'bounty_ally', source_key, display_name, CURRENT_TIMESTAMP, 0
FROM (VALUES
    ('Arthur', '亚瑟'),
    ('Lettie', '莱蒂'),
    ('Amir', '阿米尔'),
    ('Aoi', '碧'),
    ('Eleanor', '埃莉诺'),
    ('Quincy', '昆西')
) AS ally(agent, display_name)
CROSS JOIN LATERAL (SELECT '/Lotus/Types/Gameplay/1999Wf/ProtoframeAllies/' || agent || 'AllyAgent') AS identity(source_key)
ON CONFLICT (record_key) DO NOTHING;

-- 普通隔离库的官方 Final Stage 与游戏池下标 2 对应；下标 3 是秘典隔离库的最终阶段字段。
INSERT INTO nnmbot.wf_community_reference_mapping (record_key, mapping_scope, source_key, target_key, updated_at, version)
SELECT 'vault-clear-pool:' || source_key, 'vault-clear-pool', source_key, '2', CURRENT_TIMESTAMP, 0
FROM (VALUES ('A'), ('B'), ('C')) AS tier(code)
CROSS JOIN (VALUES ('A'), ('B'), ('C')) AS rotation(code)
CROSS JOIN LATERAL (SELECT '/Lotus/Types/Game/MissionDecks/DeimosMissionRewards/VaultBountyTier'
    || tier.code || 'Table' || rotation.code || 'Rewards') AS identity(source_key)
ON CONFLICT (record_key) DO NOTHING;

-- 固定目标用于普通隔离库展示，额外开启储藏室单独标为可选步骤。
INSERT INTO nnmbot.wf_community_reference_mapping (record_key, mapping_scope, source_key, target_key, updated_at, version)
SELECT 'isolation_vault_phase:' || code, 'isolation_vault_phase', code, display_name, CURRENT_TIMESTAMP, 0
FROM (VALUES
    ('BAIT', '收集残留物，制备诱饵并开启洞口'),
    ('TOXICITY', '抵御感染者并控制毒性'),
    ('GUARDIANS', '击败守卫殁世机甲（完成奖励）'),
    ('BONUS', '护送洛德并解锁储藏室（可选）')
) AS phase(code, display_name)
ON CONFLICT (record_key) DO NOTHING;

-- 灰机 Wiki 专用页名和查询别名，仅由 Wiki 命令读取。先保留原有人工映射，再加载已确认的分类、索引及重定向种子。
INSERT INTO nnmbot.wf_community_term (record_key, term_group, english_text, chinese_text, updated_at, version) VALUES
    ('wiki:土豆', 'wiki', 'Orokin Catalyst', '土豆', CURRENT_TIMESTAMP, 0),
    ('wiki:普通福马', 'wiki', 'Forma', '普通福马', CURRENT_TIMESTAMP, 0),
    ('wiki:暗影福马', 'wiki', 'Umbra Forma', '暗影福马', CURRENT_TIMESTAMP, 0),
    ('wiki:白金', 'wiki', 'Platinum', '白金', CURRENT_TIMESTAMP, 0),
    ('wiki:福马', 'wiki', 'Forma', '福马', CURRENT_TIMESTAMP, 0),
    ('wiki:豆子', 'wiki', 'Endo', '豆子', CURRENT_TIMESTAMP, 0),
    ('wiki:赤毒', 'wiki', 'Kuva', '赤毒', CURRENT_TIMESTAMP, 0),
    ('wiki:金土豆', 'wiki', 'Orokin Catalyst', '金土豆', CURRENT_TIMESTAMP, 0),
    ('wiki:银土豆', 'wiki', 'Orokin Reactor', '银土豆', CURRENT_TIMESTAMP, 0)
ON CONFLICT (record_key) DO NOTHING;

-- 灰机 Wiki 分类条目和页面标题，只收录已核实的页名及能唯一对应的本地名称。
-- 武器页名来自灰机维基的「武器」「主武器」「副武器」「长柄武器」分类索引。
-- 活动短名、重定向和同名消歧来自实际页面，英文武器名来自本地已采纳的唯一武器身份。
INSERT INTO nnmbot.wf_community_term (record_key, term_group, english_text, chinese_text, updated_at, version) VALUES
    ('wiki:AX-52', 'wiki', 'AX-52', 'AX-52', CURRENT_TIMESTAMP, 0),
    ('wiki:Acrid', 'wiki', '阿克里德', 'Acrid', CURRENT_TIMESTAMP, 0),
    ('wiki:Aegrit', 'wiki', '骇敌榴弹', 'Aegrit', CURRENT_TIMESTAMP, 0),
    ('wiki:Afuris', 'wiki', '盗贼双枪', 'Afuris', CURRENT_TIMESTAMP, 0),
    ('wiki:Afuris Prime', 'wiki', '盗贼双枪Prime', 'Afuris Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Akarius', 'wiki', '阿利乌双枪', 'Akarius', CURRENT_TIMESTAMP, 0),
    ('wiki:Akarius Prime', 'wiki', '阿利乌双枪Prime', 'Akarius Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Akaten', 'wiki', '阿卡腾', 'Akaten', CURRENT_TIMESTAMP, 0),
    ('wiki:Akbolto', 'wiki', '螺钉双枪', 'Akbolto', CURRENT_TIMESTAMP, 0),
    ('wiki:Akbolto Prime', 'wiki', '螺钉双枪Prime', 'Akbolto Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Akbronco', 'wiki', '野马双枪', 'Akbronco', CURRENT_TIMESTAMP, 0),
    ('wiki:Akbronco Prime', 'wiki', '野马双枪Prime', 'Akbronco Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Akjagara', 'wiki', '觉醒双枪', 'Akjagara', CURRENT_TIMESTAMP, 0),
    ('wiki:Akjagara Prime', 'wiki', '觉醒双枪Prime', 'Akjagara Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Aklato', 'wiki', '拉托双枪', 'Aklato', CURRENT_TIMESTAMP, 0),
    ('wiki:Aklex', 'wiki', '雷克斯双枪', 'Aklex', CURRENT_TIMESTAMP, 0),
    ('wiki:Akmagnus', 'wiki', '麦格努斯双枪', 'Akmagnus', CURRENT_TIMESTAMP, 0),
    ('wiki:Akmagnus Prime', 'wiki', '麦格努斯双枪Prime', 'Akmagnus Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Aksomati', 'wiki', '轻灵月神双枪', 'Aksomati', CURRENT_TIMESTAMP, 0),
    ('wiki:Aksomati Prime', 'wiki', '轻灵月神双枪Prime', 'Aksomati Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Akstiletto', 'wiki', '史提托双枪', 'Akstiletto', CURRENT_TIMESTAMP, 0),
    ('wiki:Akstiletto Prime', 'wiki', '史提托双枪Prime', 'Akstiletto Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Akvasto', 'wiki', '瓦斯托双枪', 'Akvasto', CURRENT_TIMESTAMP, 0),
    ('wiki:Akvasto Prime', 'wiki', '瓦斯托双枪Prime', 'Akvasto Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Akzani', 'wiki', '荒谬双枪', 'Akzani', CURRENT_TIMESTAMP, 0),
    ('wiki:Amanata', 'wiki', '天薙刀', 'Amanata', CURRENT_TIMESTAMP, 0),
    ('wiki:Amprex', 'wiki', '安培克斯', 'Amprex', CURRENT_TIMESTAMP, 0),
    ('wiki:Angstrum', 'wiki', '安格斯壮', 'Angstrum', CURRENT_TIMESTAMP, 0),
    ('wiki:Artax', 'wiki', '阿塔克斯', 'Artax', CURRENT_TIMESTAMP, 0),
    ('wiki:Athodai', 'wiki', '阿索代', 'Athodai', CURRENT_TIMESTAMP, 0),
    ('wiki:Athodai Prime', 'wiki', '阿索代Prime', 'Athodai Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Atterax', 'wiki', '阿特拉克斯', 'Atterax', CURRENT_TIMESTAMP, 0),
    ('wiki:Attica', 'wiki', '阿提卡', 'Attica', CURRENT_TIMESTAMP, 0),
    ('wiki:Azima', 'wiki', '方位角', 'Azima', CURRENT_TIMESTAMP, 0),
    ('wiki:Balla', 'wiki', '宝拉', 'Balla', CURRENT_TIMESTAMP, 0),
    ('wiki:Ballistica', 'wiki', '布里斯提卡', 'Ballistica', CURRENT_TIMESTAMP, 0),
    ('wiki:Ballistica Prime', 'wiki', '布里斯提卡Prime', 'Ballistica Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Basmu', 'wiki', '巴什穆', 'Basmu', CURRENT_TIMESTAMP, 0),
    ('wiki:Batoten', 'wiki', '巴托腾', 'Batoten', CURRENT_TIMESTAMP, 0),
    ('wiki:Battacor', 'wiki', '武使之力', 'Battacor', CURRENT_TIMESTAMP, 0),
    ('wiki:Baza', 'wiki', '苍鹰', 'Baza', CURRENT_TIMESTAMP, 0),
    ('wiki:Baza Prime', 'wiki', '苍鹰Prime', 'Baza Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Bo', 'wiki', '玻之武杖', 'Bo', CURRENT_TIMESTAMP, 0),
    ('wiki:Bo Prime', 'wiki', '玻之武杖Prime', 'Bo Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Boltace', 'wiki', '螺钉拐刃', 'Boltace', CURRENT_TIMESTAMP, 0),
    ('wiki:Bolto', 'wiki', '螺钉手枪', 'Bolto', CURRENT_TIMESTAMP, 0),
    ('wiki:Boltor Prime', 'wiki', '螺钉步枪Prime', 'Boltor Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Brakk', 'wiki', '布拉克', 'Brakk', CURRENT_TIMESTAMP, 0),
    ('wiki:Braton', 'wiki', '布莱顿', 'Braton', CURRENT_TIMESTAMP, 0),
    ('wiki:Braton Prime', 'wiki', '布莱顿Prime', 'Braton Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Braton Vandal', 'wiki', '布莱顿破坏者', 'Braton Vandal', CURRENT_TIMESTAMP, 0),
    ('wiki:Bronco', 'wiki', '野马', 'Bronco', CURRENT_TIMESTAMP, 0),
    ('wiki:Bronco Prime', 'wiki', '野马Prime', 'Bronco Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Burst Laser', 'wiki', '激光点发', 'Burst Laser', CURRENT_TIMESTAMP, 0),
    ('wiki:Burston', 'wiki', '伯斯顿', 'Burston', CURRENT_TIMESTAMP, 0),
    ('wiki:Burston Prime', 'wiki', '伯斯顿Prime', 'Burston Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Buzlok', 'wiki', '巴兹火枪', 'Buzlok', CURRENT_TIMESTAMP, 0),
    ('wiki:Cassowar', 'wiki', '鹤鸵长戟', 'Cassowar', CURRENT_TIMESTAMP, 0),
    ('wiki:Castanas', 'wiki', '雷爆信镖', 'Castanas', CURRENT_TIMESTAMP, 0),
    ('wiki:Catabolyst', 'wiki', '异化者', 'Catabolyst', CURRENT_TIMESTAMP, 0),
    ('wiki:Cerata', 'wiki', '裸鳃刃', 'Cerata', CURRENT_TIMESTAMP, 0),
    ('wiki:Cestra', 'wiki', '锡斯特', 'Cestra', CURRENT_TIMESTAMP, 0),
    ('wiki:Coda Catabolyst', 'wiki', '终幕异化者', 'Coda Catabolyst', CURRENT_TIMESTAMP, 0),
    ('wiki:Coda Pox', 'wiki', '终幕脓痘', 'Coda Pox', CURRENT_TIMESTAMP, 0),
    ('wiki:Coda Tysis', 'wiki', '终幕啐沫者', 'Coda Tysis', CURRENT_TIMESTAMP, 0),
    ('wiki:Convectrix', 'wiki', '导热聚焦枪', 'Convectrix', CURRENT_TIMESTAMP, 0),
    ('wiki:Cyanex', 'wiki', '氰毒', 'Cyanex', CURRENT_TIMESTAMP, 0),
    ('wiki:Cycron', 'wiki', '循环离子枪', 'Cycron', CURRENT_TIMESTAMP, 0),
    ('wiki:Daikyu', 'wiki', '大久和弓', 'Daikyu', CURRENT_TIMESTAMP, 0),
    ('wiki:Daikyu Prime', 'wiki', '大久和弓Prime', 'Daikyu Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Dark Dagger', 'wiki', '暗黑匕首', 'Dark Dagger', CURRENT_TIMESTAMP, 0),
    ('wiki:Dark Split-Sword', 'wiki', '暗黑分合剑', 'Dark Split-Sword', CURRENT_TIMESTAMP, 0),
    ('wiki:Dark Sword', 'wiki', '暗黑长剑', 'Dark Sword', CURRENT_TIMESTAMP, 0),
    ('wiki:Dera', 'wiki', '德拉', 'Dera', CURRENT_TIMESTAMP, 0),
    ('wiki:Dera Vandal', 'wiki', '德拉破坏者', 'Dera Vandal', CURRENT_TIMESTAMP, 0),
    ('wiki:Despair', 'wiki', '绝望', 'Despair', CURRENT_TIMESTAMP, 0),
    ('wiki:Detron', 'wiki', '德特昂', 'Detron', CURRENT_TIMESTAMP, 0),
    ('wiki:Dex Furis', 'wiki', 'Dex盗贼双枪', 'Dex Furis', CURRENT_TIMESTAMP, 0),
    ('wiki:Dex Sybaris', 'wiki', 'Dex席芭莉丝', 'Dex Sybaris', CURRENT_TIMESTAMP, 0),
    ('wiki:Dex席芭莉丝', 'wiki', 'Dex席芭莉丝', 'Dex席芭莉丝', CURRENT_TIMESTAMP, 0),
    ('wiki:Dex盗贼双枪', 'wiki', 'Dex盗贼双枪', 'Dex盗贼双枪', CURRENT_TIMESTAMP, 0),
    ('wiki:Dual Cestra', 'wiki', '锡斯特双枪', 'Dual Cestra', CURRENT_TIMESTAMP, 0),
    ('wiki:Dual Coda Torxica', 'wiki', '终幕孢蚀双枪', 'Dual Coda Torxica', CURRENT_TIMESTAMP, 0),
    ('wiki:Dual Toxocyst', 'wiki', '毒囊双枪', 'Dual Toxocyst', CURRENT_TIMESTAMP, 0),
    ('wiki:EFV-5 Jupiter', 'wiki', '艾弗旺-5木星', 'EFV-5 Jupiter', CURRENT_TIMESTAMP, 0),
    ('wiki:EFV-8 Mars', 'wiki', '艾弗旺-8火星', 'EFV-8 Mars', CURRENT_TIMESTAMP, 0),
    ('wiki:Embolist', 'wiki', '安柏勒斯', 'Embolist', CURRENT_TIMESTAMP, 0),
    ('wiki:Epitaph', 'wiki', '葬铭', 'Epitaph', CURRENT_TIMESTAMP, 0),
    ('wiki:Epitaph Prime', 'wiki', '葬铭Prime', 'Epitaph Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Evensong', 'wiki', '晚祷', 'Evensong', CURRENT_TIMESTAMP, 0),
    ('wiki:Exard Scaffold', 'wiki', '艾克萨德支架', 'Exard Scaffold', CURRENT_TIMESTAMP, 0),
    ('wiki:Furis', 'wiki', '盗贼', 'Furis', CURRENT_TIMESTAMP, 0),
    ('wiki:Fusilai', 'wiki', '齐射玻刃', 'Fusilai', CURRENT_TIMESTAMP, 0),
    ('wiki:Gammacor', 'wiki', '咖玛腕甲枪', 'Gammacor', CURRENT_TIMESTAMP, 0),
    ('wiki:Grimoire', 'wiki', '魔典', 'Grimoire', CURRENT_TIMESTAMP, 0),
    ('wiki:Guandao', 'wiki', '关刀', 'Guandao', CURRENT_TIMESTAMP, 0),
    ('wiki:Guandao prime', 'wiki', '关刀Prime', 'Guandao prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Hikou', 'wiki', '飞扬', 'Hikou', CURRENT_TIMESTAMP, 0),
    ('wiki:Hikou Prime', 'wiki', '飞扬Prime', 'Hikou Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Hind', 'wiki', '雌鹿', 'Hind', CURRENT_TIMESTAMP, 0),
    ('wiki:Hirudo', 'wiki', '蚂蟥', 'Hirudo', CURRENT_TIMESTAMP, 0),
    ('wiki:Hystrix', 'wiki', '豪猪', 'Hystrix', CURRENT_TIMESTAMP, 0),
    ('wiki:Hystrix Prime', 'wiki', '豪猪Prime', 'Hystrix Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Kesheg', 'wiki', '怯薛', 'Kesheg', CURRENT_TIMESTAMP, 0),
    ('wiki:Knell', 'wiki', '丧钟', 'Knell', CURRENT_TIMESTAMP, 0),
    ('wiki:Knell Prime', 'wiki', '丧钟Prime', 'Knell Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Kohmak', 'wiki', '寇恩霰机枪', 'Kohmak', CURRENT_TIMESTAMP, 0),
    ('wiki:Komorex', 'wiki', '猛毒', 'Komorex', CURRENT_TIMESTAMP, 0),
    ('wiki:Kompressa Prime', 'wiki', '卡帕压力枪Prime', 'Kompressa Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Korumm', 'wiki', '雷霆暴君', 'Korumm', CURRENT_TIMESTAMP, 0),
    ('wiki:Kraken', 'wiki', '北海巨妖', 'Kraken', CURRENT_TIMESTAMP, 0),
    ('wiki:Kulstar', 'wiki', '杀星', 'Kulstar', CURRENT_TIMESTAMP, 0),
    ('wiki:Kunai', 'wiki', '苦无', 'Kunai', CURRENT_TIMESTAMP, 0),
    ('wiki:Kuva Brakk', 'wiki', '赤毒布拉克', 'Kuva Brakk', CURRENT_TIMESTAMP, 0),
    ('wiki:Kuva Bramma', 'wiki', '赤毒布拉玛', 'Kuva Bramma', CURRENT_TIMESTAMP, 0),
    ('wiki:Kuva Hind', 'wiki', '赤毒雌鹿', 'Kuva Hind', CURRENT_TIMESTAMP, 0),
    ('wiki:Kuva Karak', 'wiki', '赤毒卡拉克', 'Kuva Karak', CURRENT_TIMESTAMP, 0),
    ('wiki:Kuva Nukor', 'wiki', '赤毒努寇微波枪', 'Kuva Nukor', CURRENT_TIMESTAMP, 0),
    ('wiki:Kuva Seer', 'wiki', '赤毒预言者', 'Kuva Seer', CURRENT_TIMESTAMP, 0),
    ('wiki:Kuva Sobek', 'wiki', '赤毒鳄神', 'Kuva Sobek', CURRENT_TIMESTAMP, 0),
    ('wiki:Kuva Tonkor', 'wiki', '赤毒征服榴炮', 'Kuva Tonkor', CURRENT_TIMESTAMP, 0),
    ('wiki:Kuva Twin Stubbas', 'wiki', '赤毒双子史度巴', 'Kuva Twin Stubbas', CURRENT_TIMESTAMP, 0),
    ('wiki:Lacera', 'wiki', '悲痛之刃', 'Lacera', CURRENT_TIMESTAMP, 0),
    ('wiki:Lato', 'wiki', '拉托', 'Lato', CURRENT_TIMESTAMP, 0),
    ('wiki:Lato Prime', 'wiki', '拉托Prime', 'Lato Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Lato Vandal', 'wiki', '拉托破坏者', 'Lato Vandal', CURRENT_TIMESTAMP, 0),
    ('wiki:Lesion', 'wiki', '病变', 'Lesion', CURRENT_TIMESTAMP, 0),
    ('wiki:Lex', 'wiki', '雷克斯', 'Lex', CURRENT_TIMESTAMP, 0),
    ('wiki:MK1-Furis', 'wiki', 'MK1-盗贼', 'MK1-Furis', CURRENT_TIMESTAMP, 0),
    ('wiki:MK1-Kunai', 'wiki', 'MK1-苦无', 'MK1-Kunai', CURRENT_TIMESTAMP, 0),
    ('wiki:MK1-盗贼', 'wiki', 'MK1-盗贼', 'MK1-盗贼', CURRENT_TIMESTAMP, 0),
    ('wiki:MK1-苦无', 'wiki', 'MK1-苦无', 'MK1-苦无', CURRENT_TIMESTAMP, 0),
    ('wiki:Machete', 'wiki', '马谢特砍刀', 'Machete', CURRENT_TIMESTAMP, 0),
    ('wiki:Machete Wraith', 'wiki', '马谢特砍刀亡魂', 'Machete Wraith', CURRENT_TIMESTAMP, 0),
    ('wiki:Magnus', 'wiki', '麦格努斯', 'Magnus', CURRENT_TIMESTAMP, 0),
    ('wiki:Magnus Prime', 'wiki', '麦格努斯Prime', 'Magnus Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Mara Detron', 'wiki', '苦痛德特昂', 'Mara Detron', CURRENT_TIMESTAMP, 0),
    ('wiki:Marelok', 'wiki', '玛瑞火枪', 'Marelok', CURRENT_TIMESTAMP, 0),
    ('wiki:Mewan', 'wiki', '密丸', 'Mewan', CURRENT_TIMESTAMP, 0),
    ('wiki:Mire', 'wiki', '米尔', 'Mire', CURRENT_TIMESTAMP, 0),
    ('wiki:Miter', 'wiki', '米特尔', 'Miter', CURRENT_TIMESTAMP, 0),
    ('wiki:Noctua', 'wiki', '夜枭（武器）', 'Noctua', CURRENT_TIMESTAMP, 0),
    ('wiki:Nukor', 'wiki', '努寇微波枪', 'Nukor', CURRENT_TIMESTAMP, 0),
    ('wiki:Obex', 'wiki', '奥比克斯', 'Obex', CURRENT_TIMESTAMP, 0),
    ('wiki:Ocucor', 'wiki', '视使之触', 'Ocucor', CURRENT_TIMESTAMP, 0),
    ('wiki:Okina', 'wiki', '翁', 'Okina', CURRENT_TIMESTAMP, 0),
    ('wiki:Okina Prime', 'wiki', '翁Prime', 'Okina Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Ooltha', 'wiki', '乌尔萨', 'Ooltha', CURRENT_TIMESTAMP, 0),
    ('wiki:Opticor', 'wiki', '奥堤克光子枪', 'Opticor', CURRENT_TIMESTAMP, 0),
    ('wiki:Opticor Vandal', 'wiki', '奥堤克光子枪破坏者', 'Opticor Vandal', CURRENT_TIMESTAMP, 0),
    ('wiki:Orthos', 'wiki', '欧特鲁斯', 'Orthos', CURRENT_TIMESTAMP, 0),
    ('wiki:Orthos Prime', 'wiki', '欧特鲁斯Prime', 'Orthos Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Pandero Prime', 'wiki', '手鼓Prime', 'Pandero Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Pathocyst', 'wiki', '病囊飞刃', 'Pathocyst', CURRENT_TIMESTAMP, 0),
    ('wiki:Plague Keewar', 'wiki', '瘟疫奇沃', 'Plague Keewar', CURRENT_TIMESTAMP, 0),
    ('wiki:Plinx', 'wiki', '漫射者', 'Plinx', CURRENT_TIMESTAMP, 0),
    ('wiki:Pox', 'wiki', '脓痘', 'Pox', CURRENT_TIMESTAMP, 0),
    ('wiki:Prisma Burst Laser', 'wiki', '棱晶激光点发', 'Prisma Burst Laser', CURRENT_TIMESTAMP, 0),
    ('wiki:Prisma Twin Gremlins', 'wiki', '棱晶双子小精灵', 'Prisma Twin Gremlins', CURRENT_TIMESTAMP, 0),
    ('wiki:Proboscis Cernos', 'wiki', '刺吸西诺斯', 'Proboscis Cernos', CURRENT_TIMESTAMP, 0),
    ('wiki:Pyrana', 'wiki', '食人鱼', 'Pyrana', CURRENT_TIMESTAMP, 0),
    ('wiki:Pyrana Prime', 'wiki', '食人鱼Prime', 'Pyrana Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Quassus', 'wiki', '威震武扇', 'Quassus', CURRENT_TIMESTAMP, 0),
    ('wiki:Quassus Prime', 'wiki', '威震武扇Prime', 'Quassus Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Rakta Ballistica', 'wiki', '绯红布里斯提卡', 'Rakta Ballistica', CURRENT_TIMESTAMP, 0),
    ('wiki:Riot-848', 'wiki', '暴乱-848', 'Riot-848', CURRENT_TIMESTAMP, 0),
    ('wiki:Sagek Prime', 'wiki', '杀格Prime', 'Sagek Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Sancti Castanas', 'wiki', '圣洁雷爆信镖', 'Sancti Castanas', CURRENT_TIMESTAMP, 0),
    ('wiki:Scyotid', 'wiki', '镰刃刺', 'Scyotid', CURRENT_TIMESTAMP, 0),
    ('wiki:Secura Dual Cestra', 'wiki', '保障锡斯特双枪', 'Secura Dual Cestra', CURRENT_TIMESTAMP, 0),
    ('wiki:Secura Lecta', 'wiki', '保障勒克塔', 'Secura Lecta', CURRENT_TIMESTAMP, 0),
    ('wiki:Secura Penta', 'wiki', '保障潘塔', 'Secura Penta', CURRENT_TIMESTAMP, 0),
    ('wiki:Sepulcrum', 'wiki', '追击者', 'Sepulcrum', CURRENT_TIMESTAMP, 0),
    ('wiki:Serro', 'wiki', '电能斩锯', 'Serro', CURRENT_TIMESTAMP, 0),
    ('wiki:Sicarus', 'wiki', '暗杀者', 'Sicarus', CURRENT_TIMESTAMP, 0),
    ('wiki:Sicarus Prime', 'wiki', '暗杀者Prime', 'Sicarus Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Slaytra', 'wiki', '屠煞', 'Slaytra', CURRENT_TIMESTAMP, 0),
    ('wiki:Sobek', 'wiki', '鳄神', 'Sobek', CURRENT_TIMESTAMP, 0),
    ('wiki:Sonicor', 'wiki', '超音波冲击枪', 'Sonicor', CURRENT_TIMESTAMP, 0),
    ('wiki:Spectra', 'wiki', '光谱切割器', 'Spectra', CURRENT_TIMESTAMP, 0),
    ('wiki:Spectra Vandal', 'wiki', '光谱切割器破坏者', 'Spectra Vandal', CURRENT_TIMESTAMP, 0),
    ('wiki:Spira', 'wiki', '旋刃飞刀', 'Spira', CURRENT_TIMESTAMP, 0),
    ('wiki:Spira Prime', 'wiki', '旋刃飞刀Prime', 'Spira Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Sporelacer', 'wiki', '孢射', 'Sporelacer', CURRENT_TIMESTAMP, 0),
    ('wiki:Sporothrix', 'wiki', '孢丝感染枪', 'Sporothrix', CURRENT_TIMESTAMP, 0),
    ('wiki:Staticor', 'wiki', '静电能量导引枪', 'Staticor', CURRENT_TIMESTAMP, 0),
    ('wiki:Stug', 'wiki', '史特克', 'Stug', CURRENT_TIMESTAMP, 0),
    ('wiki:Sydon', 'wiki', '恶龙', 'Sydon', CURRENT_TIMESTAMP, 0),
    ('wiki:Synoid Gammacor', 'wiki', '枢议咖玛腕甲枪', 'Synoid Gammacor', CURRENT_TIMESTAMP, 0),
    ('wiki:Talons', 'wiki', '鹰爪', 'Talons', CURRENT_TIMESTAMP, 0),
    ('wiki:Telos Akbolto', 'wiki', '终极螺钉双枪', 'Telos Akbolto', CURRENT_TIMESTAMP, 0),
    ('wiki:Tenet Cycron', 'wiki', '信条循环离子枪', 'Tenet Cycron', CURRENT_TIMESTAMP, 0),
    ('wiki:Tenet Plinx', 'wiki', '信条漫射者', 'Tenet Plinx', CURRENT_TIMESTAMP, 0),
    ('wiki:Tigris', 'wiki', '猛虎', 'Tigris', CURRENT_TIMESTAMP, 0),
    ('wiki:Tigris Prime', 'wiki', '猛虎Prime', 'Tigris Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Tonbo', 'wiki', '蜻蛉薙', 'Tonbo', CURRENT_TIMESTAMP, 0),
    ('wiki:Torid', 'wiki', '托里德', 'Torid', CURRENT_TIMESTAMP, 0),
    ('wiki:Trumna', 'wiki', '灭杀者', 'Trumna', CURRENT_TIMESTAMP, 0),
    ('wiki:Trumna Prime', 'wiki', '灭杀者Prime', 'Trumna Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Twin Grakatas', 'wiki', '双子葛拉卡达', 'Twin Grakatas', CURRENT_TIMESTAMP, 0),
    ('wiki:Twin Gremlins', 'wiki', '双子小精灵', 'Twin Gremlins', CURRENT_TIMESTAMP, 0),
    ('wiki:Twin Kohmak', 'wiki', '双子寇恩霰机枪', 'Twin Kohmak', CURRENT_TIMESTAMP, 0),
    ('wiki:Twin Vipers', 'wiki', '双子蝰蛇', 'Twin Vipers', CURRENT_TIMESTAMP, 0),
    ('wiki:Twin Vipers Wraith', 'wiki', '双子蝰蛇亡魂', 'Twin Vipers Wraith', CURRENT_TIMESTAMP, 0),
    ('wiki:Tysis', 'wiki', '啐沫者', 'Tysis', CURRENT_TIMESTAMP, 0),
    ('wiki:Vadarya Prime', 'wiki', '瓦德雅Prime', 'Vadarya Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Valkyr之爪', 'wiki', 'Valkyr之爪', 'Valkyr之爪', CURRENT_TIMESTAMP, 0),
    ('wiki:Vastilok', 'wiki', '瓦斯提枪刃', 'Vastilok', CURRENT_TIMESTAMP, 0),
    ('wiki:Vasto', 'wiki', '瓦斯托', 'Vasto', CURRENT_TIMESTAMP, 0),
    ('wiki:Vasto Prime', 'wiki', '瓦斯托Prime', 'Vasto Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Vaykor Marelok', 'wiki', '勇气玛瑞火枪', 'Vaykor Marelok', CURRENT_TIMESTAMP, 0),
    ('wiki:Vaykor Sydon', 'wiki', '勇气恶龙', 'Vaykor Sydon', CURRENT_TIMESTAMP, 0),
    ('wiki:Veldt', 'wiki', '草原猎手', 'Veldt', CURRENT_TIMESTAMP, 0),
    ('wiki:Velox', 'wiki', '逐电', 'Velox', CURRENT_TIMESTAMP, 0),
    ('wiki:Velox Prime', 'wiki', '逐电Prime', 'Velox Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Venato', 'wiki', '脉纹', 'Venato', CURRENT_TIMESTAMP, 0),
    ('wiki:Venato Prime', 'wiki', '脉纹Prime', 'Venato Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Verglas', 'wiki', '冰凇', 'Verglas', CURRENT_TIMESTAMP, 0),
    ('wiki:Verglas Prime', 'wiki', '冰凇Prime', 'Verglas Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Vesper 77', 'wiki', '夜语者77', 'Vesper 77', CURRENT_TIMESTAMP, 0),
    ('wiki:Zylok Prime', 'wiki', '席尔火枪Prime', 'Zylok Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Zymos', 'wiki', '邪莫斯', 'Zymos', CURRENT_TIMESTAMP, 0),
    ('wiki:丧钟', 'wiki', '丧钟', '丧钟', CURRENT_TIMESTAMP, 0),
    ('wiki:丧钟Prime', 'wiki', '丧钟Prime', '丧钟Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:乌尔萨', 'wiki', '乌尔萨', '乌尔萨', CURRENT_TIMESTAMP, 0),
    ('wiki:亡魂', 'wiki', '亡魂', '亡魂', CURRENT_TIMESTAMP, 0),
    ('wiki:伯斯顿', 'wiki', '伯斯顿', '伯斯顿', CURRENT_TIMESTAMP, 0),
    ('wiki:伯斯顿Prime', 'wiki', '伯斯顿Prime', '伯斯顿Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:伯斯顿灵化之源', 'wiki', '伯斯顿灵化之源', '伯斯顿灵化之源', CURRENT_TIMESTAMP, 0),
    ('wiki:佩里塔之血', 'wiki', '行动代号：佩里塔之血', '佩里塔之血', CURRENT_TIMESTAMP, 0),
    ('wiki:保障勒克塔', 'wiki', '保障勒克塔', '保障勒克塔', CURRENT_TIMESTAMP, 0),
    ('wiki:保障潘塔', 'wiki', '保障潘塔', '保障潘塔', CURRENT_TIMESTAMP, 0),
    ('wiki:保障锡斯特双枪', 'wiki', '保障锡斯特双枪', '保障锡斯特双枪', CURRENT_TIMESTAMP, 0),
    ('wiki:信条循环离子枪', 'wiki', '信条循环离子枪', '信条循环离子枪', CURRENT_TIMESTAMP, 0),
    ('wiki:信条漫射者', 'wiki', '信条漫射者', '信条漫射者', CURRENT_TIMESTAMP, 0),
    ('wiki:傲魂', 'wiki', '傲魂', '傲魂', CURRENT_TIMESTAMP, 0),
    ('wiki:光谱切割器', 'wiki', '光谱切割器', '光谱切割器', CURRENT_TIMESTAMP, 0),
    ('wiki:光谱切割器破坏者', 'wiki', '光谱切割器破坏者', '光谱切割器破坏者', CURRENT_TIMESTAMP, 0),
    ('wiki:关刀', 'wiki', '关刀', '关刀', CURRENT_TIMESTAMP, 0),
    ('wiki:关刀Prime', 'wiki', '关刀Prime', '关刀Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:冰凇', 'wiki', '冰凇', '冰凇', CURRENT_TIMESTAMP, 0),
    ('wiki:冰凇Prime', 'wiki', '冰凇Prime', '冰凇Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:刺吸西诺斯', 'wiki', '刺吸西诺斯', '刺吸西诺斯', CURRENT_TIMESTAMP, 0),
    ('wiki:努寇微波枪', 'wiki', '努寇微波枪', '努寇微波枪', CURRENT_TIMESTAMP, 0),
    ('wiki:勇气恶龙', 'wiki', '勇气恶龙', '勇气恶龙', CURRENT_TIMESTAMP, 0),
    ('wiki:勇气玛瑞火枪', 'wiki', '勇气玛瑞火枪', '勇气玛瑞火枪', CURRENT_TIMESTAMP, 0),
    ('wiki:北海巨妖', 'wiki', '北海巨妖', '北海巨妖', CURRENT_TIMESTAMP, 0),
    ('wiki:半人马', 'wiki', '半人马', '半人马', CURRENT_TIMESTAMP, 0),
    ('wiki:卡帕压力枪Prime', 'wiki', '卡帕压力枪Prime', '卡帕压力枪Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:双子寇恩霰机枪', 'wiki', '双子寇恩霰机枪', '双子寇恩霰机枪', CURRENT_TIMESTAMP, 0),
    ('wiki:双子小精灵', 'wiki', '双子小精灵', '双子小精灵', CURRENT_TIMESTAMP, 0),
    ('wiki:双子葛拉卡达', 'wiki', '双子葛拉卡达', '双子葛拉卡达', CURRENT_TIMESTAMP, 0),
    ('wiki:双子蝰蛇', 'wiki', '双子蝰蛇', '双子蝰蛇', CURRENT_TIMESTAMP, 0),
    ('wiki:双子蝰蛇亡魂', 'wiki', '双子蝰蛇亡魂', '双子蝰蛇亡魂', CURRENT_TIMESTAMP, 0),
    ('wiki:史提托双枪', 'wiki', '史提托双枪', '史提托双枪', CURRENT_TIMESTAMP, 0),
    ('wiki:史提托双枪Prime', 'wiki', '史提托双枪Prime', '史提托双枪Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:史特克', 'wiki', '史特克', '史特克', CURRENT_TIMESTAMP, 0),
    ('wiki:咖玛腕甲枪', 'wiki', '咖玛腕甲枪', '咖玛腕甲枪', CURRENT_TIMESTAMP, 0),
    ('wiki:啐沫者', 'wiki', '啐沫者', '啐沫者', CURRENT_TIMESTAMP, 0),
    ('wiki:图洛克鱼叉', 'wiki', '图洛克鱼叉', '图洛克鱼叉', CURRENT_TIMESTAMP, 0),
    ('wiki:土石坍方（武器）', 'wiki', '土石坍方（武器）', '土石坍方（武器）', CURRENT_TIMESTAMP, 0),
    ('wiki:圣洁雷爆信镖', 'wiki', '圣洁雷爆信镖', '圣洁雷爆信镖', CURRENT_TIMESTAMP, 0),
    ('wiki:墨痕', 'wiki', '行动代号：墨痕', '墨痕', CURRENT_TIMESTAMP, 0),
    ('wiki:夜枭', 'wiki', '夜枭', '夜枭', CURRENT_TIMESTAMP, 0),
    ('wiki:夜枭（武器）', 'wiki', '夜枭（武器）', '夜枭（武器）', CURRENT_TIMESTAMP, 0),
    ('wiki:夜语者77', 'wiki', '夜语者77', '夜语者77', CURRENT_TIMESTAMP, 0),
    ('wiki:大久和弓', 'wiki', '大久和弓', '大久和弓', CURRENT_TIMESTAMP, 0),
    ('wiki:大久和弓Prime', 'wiki', '大久和弓Prime', '大久和弓Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:天薙刀', 'wiki', '天薙刀', '天薙刀', CURRENT_TIMESTAMP, 0),
    ('wiki:奥努里克斯', 'wiki', '奥努里克斯', '奥努里克斯', CURRENT_TIMESTAMP, 0),
    ('wiki:奥堤克光子枪', 'wiki', '奥堤克光子枪', '奥堤克光子枪', CURRENT_TIMESTAMP, 0),
    ('wiki:奥堤克光子枪破坏者', 'wiki', '奥堤克光子枪破坏者', '奥堤克光子枪破坏者', CURRENT_TIMESTAMP, 0),
    ('wiki:奥比克斯', 'wiki', '奥比克斯', '奥比克斯', CURRENT_TIMESTAMP, 0),
    ('wiki:奥比克斯灵化之源', 'wiki', '奥比克斯灵化之源', '奥比克斯灵化之源', CURRENT_TIMESTAMP, 0),
    ('wiki:威震武扇', 'wiki', '威震武扇', '威震武扇', CURRENT_TIMESTAMP, 0),
    ('wiki:威震武扇Prime', 'wiki', '威震武扇Prime', '威震武扇Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:孢丝感染枪', 'wiki', '孢丝感染枪', '孢丝感染枪', CURRENT_TIMESTAMP, 0),
    ('wiki:孢射', 'wiki', '孢射', '孢射', CURRENT_TIMESTAMP, 0),
    ('wiki:安培克斯', 'wiki', '安培克斯', '安培克斯', CURRENT_TIMESTAMP, 0),
    ('wiki:安柏勒斯', 'wiki', '安柏勒斯', '安柏勒斯', CURRENT_TIMESTAMP, 0),
    ('wiki:安格斯壮', 'wiki', '安格斯壮', '安格斯壮', CURRENT_TIMESTAMP, 0),
    ('wiki:安格斯壮灵化之源', 'wiki', '安格斯壮灵化之源', '安格斯壮灵化之源', CURRENT_TIMESTAMP, 0),
    ('wiki:宝拉', 'wiki', '宝拉', '宝拉', CURRENT_TIMESTAMP, 0),
    ('wiki:密丸', 'wiki', '密丸', '密丸', CURRENT_TIMESTAMP, 0),
    ('wiki:寇恩霰机枪', 'wiki', '寇恩霰机枪', '寇恩霰机枪', CURRENT_TIMESTAMP, 0),
    ('wiki:导热聚焦枪', 'wiki', '导热聚焦枪', '导热聚焦枪', CURRENT_TIMESTAMP, 0),
    ('wiki:屠煞', 'wiki', '屠煞', '屠煞', CURRENT_TIMESTAMP, 0),
    ('wiki:巴什穆', 'wiki', '巴什穆', '巴什穆', CURRENT_TIMESTAMP, 0),
    ('wiki:巴兹火枪', 'wiki', '巴兹火枪', '巴兹火枪', CURRENT_TIMESTAMP, 0),
    ('wiki:巴托腾', 'wiki', '巴托腾', '巴托腾', CURRENT_TIMESTAMP, 0),
    ('wiki:布拉克', 'wiki', '布拉克', '布拉克', CURRENT_TIMESTAMP, 0),
    ('wiki:布莱顿', 'wiki', '布莱顿', '布莱顿', CURRENT_TIMESTAMP, 0),
    ('wiki:布莱顿Prime', 'wiki', '布莱顿Prime', '布莱顿Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:布莱顿灵化之源', 'wiki', '布莱顿灵化之源', '布莱顿灵化之源', CURRENT_TIMESTAMP, 0),
    ('wiki:布莱顿破坏者', 'wiki', '布莱顿破坏者', '布莱顿破坏者', CURRENT_TIMESTAMP, 0),
    ('wiki:布里斯提卡', 'wiki', '布里斯提卡', '布里斯提卡', CURRENT_TIMESTAMP, 0),
    ('wiki:布里斯提卡Prime', 'wiki', '布里斯提卡Prime', '布里斯提卡Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:布里斯提卡灵化之源', 'wiki', '布里斯提卡灵化之源', '布里斯提卡灵化之源', CURRENT_TIMESTAMP, 0),
    ('wiki:席尔火枪Prime', 'wiki', '席尔火枪Prime', '席尔火枪Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:异化者', 'wiki', '异化者', '异化者', CURRENT_TIMESTAMP, 0),
    ('wiki:弯刃鱼叉', 'wiki', '弯刃鱼叉', '弯刃鱼叉', CURRENT_TIMESTAMP, 0),
    ('wiki:循环离子枪', 'wiki', '循环离子枪', '循环离子枪', CURRENT_TIMESTAMP, 0),
    ('wiki:微尘增幅器', 'wiki', '微尘增幅器', '微尘增幅器', CURRENT_TIMESTAMP, 0),
    ('wiki:德拉', 'wiki', '德拉', '德拉', CURRENT_TIMESTAMP, 0),
    ('wiki:德拉破坏者', 'wiki', '德拉破坏者', '德拉破坏者', CURRENT_TIMESTAMP, 0),
    ('wiki:德特昂', 'wiki', '德特昂', '德特昂', CURRENT_TIMESTAMP, 0),
    ('wiki:怯薛', 'wiki', '怯薛', '怯薛', CURRENT_TIMESTAMP, 0),
    ('wiki:恶意合并', 'wiki', '行动代号：恶意合并', '恶意合并', CURRENT_TIMESTAMP, 0),
    ('wiki:恶龙', 'wiki', '恶龙', '恶龙', CURRENT_TIMESTAMP, 0),
    ('wiki:悲痛之刃', 'wiki', '悲痛之刃', '悲痛之刃', CURRENT_TIMESTAMP, 0),
    ('wiki:手鼓Prime', 'wiki', '手鼓Prime', '手鼓Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:托里德', 'wiki', '托里德', '托里德', CURRENT_TIMESTAMP, 0),
    ('wiki:托里德灵化之源', 'wiki', '托里德灵化之源', '托里德灵化之源', CURRENT_TIMESTAMP, 0),
    ('wiki:拉托', 'wiki', '拉托', '拉托', CURRENT_TIMESTAMP, 0),
    ('wiki:拉托Prime', 'wiki', '拉托Prime', '拉托Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:拉托双枪', 'wiki', '拉托双枪', '拉托双枪', CURRENT_TIMESTAMP, 0),
    ('wiki:拉托破坏者', 'wiki', '拉托破坏者', '拉托破坏者', CURRENT_TIMESTAMP, 0),
    ('wiki:方位角', 'wiki', '方位角', '方位角', CURRENT_TIMESTAMP, 0),
    ('wiki:旋刃飞刀', 'wiki', '旋刃飞刀', '旋刃飞刀', CURRENT_TIMESTAMP, 0),
    ('wiki:旋刃飞刀Prime', 'wiki', '旋刃飞刀Prime', '旋刃飞刀Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:晚祷', 'wiki', '晚祷', '晚祷', CURRENT_TIMESTAMP, 0),
    ('wiki:暗杀者', 'wiki', '暗杀者', '暗杀者', CURRENT_TIMESTAMP, 0),
    ('wiki:暗杀者Prime', 'wiki', '暗杀者Prime', '暗杀者Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:暗杀者灵化之源', 'wiki', '暗杀者灵化之源', '暗杀者灵化之源', CURRENT_TIMESTAMP, 0),
    ('wiki:暗黑分合剑', 'wiki', '暗黑分合剑', '暗黑分合剑', CURRENT_TIMESTAMP, 0),
    ('wiki:暗黑匕首', 'wiki', '暗黑匕首', '暗黑匕首', CURRENT_TIMESTAMP, 0),
    ('wiki:暗黑长剑', 'wiki', '暗黑长剑', '暗黑长剑', CURRENT_TIMESTAMP, 0),
    ('wiki:暴乱-848', 'wiki', '暴乱-848', '暴乱-848', CURRENT_TIMESTAMP, 0),
    ('wiki:杀星', 'wiki', '杀星', '杀星', CURRENT_TIMESTAMP, 0),
    ('wiki:杀格Prime', 'wiki', '杀格Prime', '杀格Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:枢议咖玛腕甲枪', 'wiki', '枢议咖玛腕甲枪', '枢议咖玛腕甲枪', CURRENT_TIMESTAMP, 0),
    ('wiki:棱晶双子小精灵', 'wiki', '棱晶双子小精灵', '棱晶双子小精灵', CURRENT_TIMESTAMP, 0),
    ('wiki:棱晶激光点发', 'wiki', '棱晶激光点发', '棱晶激光点发', CURRENT_TIMESTAMP, 0),
    ('wiki:欧特鲁斯', 'wiki', '欧特鲁斯', '欧特鲁斯', CURRENT_TIMESTAMP, 0),
    ('wiki:欧特鲁斯Prime', 'wiki', '欧特鲁斯Prime', '欧特鲁斯Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:武使之力', 'wiki', '武使之力', '武使之力', CURRENT_TIMESTAMP, 0),
    ('wiki:武器', 'wiki', '武器', '武器', CURRENT_TIMESTAMP, 0),
    ('wiki:毒囊双枪', 'wiki', '毒囊双枪', '毒囊双枪', CURRENT_TIMESTAMP, 0),
    ('wiki:氰毒', 'wiki', '氰毒', '氰毒', CURRENT_TIMESTAMP, 0),
    ('wiki:漫射者', 'wiki', '漫射者', '漫射者', CURRENT_TIMESTAMP, 0),
    ('wiki:激光点发', 'wiki', '激光点发', '激光点发', CURRENT_TIMESTAMP, 0),
    ('wiki:灭杀者', 'wiki', '灭杀者', '灭杀者', CURRENT_TIMESTAMP, 0),
    ('wiki:灭杀者Prime', 'wiki', '灭杀者Prime', '灭杀者Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:猛毒', 'wiki', '猛毒', '猛毒', CURRENT_TIMESTAMP, 0),
    ('wiki:猛虎', 'wiki', '猛虎', '猛虎', CURRENT_TIMESTAMP, 0),
    ('wiki:猛虎Prime', 'wiki', '猛虎Prime', '猛虎Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:玛瑞火枪', 'wiki', '玛瑞火枪', '玛瑞火枪', CURRENT_TIMESTAMP, 0),
    ('wiki:玻之武杖', 'wiki', '玻之武杖', '玻之武杖', CURRENT_TIMESTAMP, 0),
    ('wiki:玻之武杖Prime', 'wiki', '玻之武杖Prime', '玻之武杖Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:玻之武杖灵化之源', 'wiki', '玻之武杖灵化之源', '玻之武杖灵化之源', CURRENT_TIMESTAMP, 0),
    ('wiki:瓦德雅Prime', 'wiki', '瓦德雅Prime', '瓦德雅Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:瓦斯托', 'wiki', '瓦斯托', '瓦斯托', CURRENT_TIMESTAMP, 0),
    ('wiki:瓦斯托Prime', 'wiki', '瓦斯托Prime', '瓦斯托Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:瓦斯托双枪', 'wiki', '瓦斯托双枪', '瓦斯托双枪', CURRENT_TIMESTAMP, 0),
    ('wiki:瓦斯托双枪Prime', 'wiki', '瓦斯托双枪Prime', '瓦斯托双枪Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:瓦斯托灵化之源', 'wiki', '瓦斯托灵化之源', '瓦斯托灵化之源', CURRENT_TIMESTAMP, 0),
    ('wiki:瓦斯提枪刃', 'wiki', '瓦斯提枪刃', '瓦斯提枪刃', CURRENT_TIMESTAMP, 0),
    ('wiki:电能斩锯', 'wiki', '电能斩锯', '电能斩锯', CURRENT_TIMESTAMP, 0),
    ('wiki:病变', 'wiki', '病变', '病变', CURRENT_TIMESTAMP, 0),
    ('wiki:病囊飞刃', 'wiki', '病囊飞刃', '病囊飞刃', CURRENT_TIMESTAMP, 0),
    ('wiki:瘟疫之星', 'wiki', '行动代号：瘟疫之星', '瘟疫之星', CURRENT_TIMESTAMP, 0),
    ('wiki:瘟疫奇沃', 'wiki', '瘟疫奇沃', '瘟疫奇沃', CURRENT_TIMESTAMP, 0),
    ('wiki:盗贼', 'wiki', '盗贼', '盗贼', CURRENT_TIMESTAMP, 0),
    ('wiki:盗贼双枪', 'wiki', '盗贼双枪', '盗贼双枪', CURRENT_TIMESTAMP, 0),
    ('wiki:盗贼双枪Prime', 'wiki', '盗贼双枪Prime', '盗贼双枪Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:米尔', 'wiki', '米尔', '米尔', CURRENT_TIMESTAMP, 0),
    ('wiki:米特尔', 'wiki', '米特尔', '米特尔', CURRENT_TIMESTAMP, 0),
    ('wiki:米特尔灵化之源', 'wiki', '米特尔灵化之源', '米特尔灵化之源', CURRENT_TIMESTAMP, 0),
    ('wiki:终幕啐沫者', 'wiki', '终幕啐沫者', '终幕啐沫者', CURRENT_TIMESTAMP, 0),
    ('wiki:终幕孢蚀双枪', 'wiki', '终幕孢蚀双枪', '终幕孢蚀双枪', CURRENT_TIMESTAMP, 0),
    ('wiki:终幕异化者', 'wiki', '终幕异化者', '终幕异化者', CURRENT_TIMESTAMP, 0),
    ('wiki:终幕脓痘', 'wiki', '终幕脓痘', '终幕脓痘', CURRENT_TIMESTAMP, 0),
    ('wiki:终极螺钉双枪', 'wiki', '终极螺钉双枪', '终极螺钉双枪', CURRENT_TIMESTAMP, 0),
    ('wiki:绝望', 'wiki', '绝望', '绝望', CURRENT_TIMESTAMP, 0),
    ('wiki:绯红布里斯提卡', 'wiki', '绯红布里斯提卡', '绯红布里斯提卡', CURRENT_TIMESTAMP, 0),
    ('wiki:翁', 'wiki', '翁', '翁', CURRENT_TIMESTAMP, 0),
    ('wiki:翁Prime', 'wiki', '翁Prime', '翁Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:翁灵化之源', 'wiki', '翁灵化之源', '翁灵化之源', CURRENT_TIMESTAMP, 0),
    ('wiki:脉纹', 'wiki', '脉纹', '脉纹', CURRENT_TIMESTAMP, 0),
    ('wiki:脉纹Prime', 'wiki', '脉纹Prime', '脉纹Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:脓痘', 'wiki', '脓痘', '脓痘', CURRENT_TIMESTAMP, 0),
    ('wiki:艾克萨德支架', 'wiki', '艾克萨德支架', '艾克萨德支架', CURRENT_TIMESTAMP, 0),
    ('wiki:艾弗旺-5木星', 'wiki', '艾弗旺-5木星', '艾弗旺-5木星', CURRENT_TIMESTAMP, 0),
    ('wiki:艾弗旺-8火星', 'wiki', '艾弗旺-8火星', '艾弗旺-8火星', CURRENT_TIMESTAMP, 0),
    ('wiki:苍鹰', 'wiki', '苍鹰', '苍鹰', CURRENT_TIMESTAMP, 0),
    ('wiki:苍鹰Prime', 'wiki', '苍鹰Prime', '苍鹰Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:苦无', 'wiki', '苦无', '苦无', CURRENT_TIMESTAMP, 0),
    ('wiki:苦痛德特昂', 'wiki', '苦痛德特昂', '苦痛德特昂', CURRENT_TIMESTAMP, 0),
    ('wiki:草原猎手', 'wiki', '草原猎手', '草原猎手', CURRENT_TIMESTAMP, 0),
    ('wiki:荒谬双枪', 'wiki', '荒谬双枪', '荒谬双枪', CURRENT_TIMESTAMP, 0),
    ('wiki:葬铭', 'wiki', '葬铭', '葬铭', CURRENT_TIMESTAMP, 0),
    ('wiki:葬铭Prime', 'wiki', '葬铭Prime', '葬铭Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:薇娜丽利爪', 'wiki', '薇娜丽利爪', '薇娜丽利爪', CURRENT_TIMESTAMP, 0),
    ('wiki:蚂蟥', 'wiki', '蚂蟥', '蚂蟥', CURRENT_TIMESTAMP, 0),
    ('wiki:蜻蛉薙', 'wiki', '蜻蛉薙', '蜻蛉薙', CURRENT_TIMESTAMP, 0),
    ('wiki:螺钉双枪', 'wiki', '螺钉双枪', '螺钉双枪', CURRENT_TIMESTAMP, 0),
    ('wiki:螺钉双枪Prime', 'wiki', '螺钉双枪Prime', '螺钉双枪Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:螺钉手枪', 'wiki', '螺钉手枪', '螺钉手枪', CURRENT_TIMESTAMP, 0),
    ('wiki:螺钉拐刃', 'wiki', '螺钉拐刃', '螺钉拐刃', CURRENT_TIMESTAMP, 0),
    ('wiki:螺钉步枪Prime', 'wiki', '螺钉步枪Prime', '螺钉步枪Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:螺钉步枪灵化之源', 'wiki', '螺钉步枪灵化之源', '螺钉步枪灵化之源', CURRENT_TIMESTAMP, 0),
    ('wiki:行动代号：佩里塔之血', 'wiki', '行动代号：佩里塔之血', '行动代号：佩里塔之血', CURRENT_TIMESTAMP, 0),
    ('wiki:行动代号：墨痕', 'wiki', '行动代号：墨痕', '行动代号：墨痕', CURRENT_TIMESTAMP, 0),
    ('wiki:行动代号：恶意合并', 'wiki', '行动代号：恶意合并', '行动代号：恶意合并', CURRENT_TIMESTAMP, 0),
    ('wiki:行动代号：瘟疫之星', 'wiki', '行动代号：瘟疫之星', '行动代号：瘟疫之星', CURRENT_TIMESTAMP, 0),
    ('wiki:行动代号：雪藏的恩怨', 'wiki', '行动代号：雪藏的恩怨', '行动代号：雪藏的恩怨', CURRENT_TIMESTAMP, 0),
    ('wiki:裸鳃刃', 'wiki', '裸鳃刃', '裸鳃刃', CURRENT_TIMESTAMP, 0),
    ('wiki:视使之触', 'wiki', '视使之触', '视使之触', CURRENT_TIMESTAMP, 0),
    ('wiki:觉醒双枪', 'wiki', '觉醒双枪', '觉醒双枪', CURRENT_TIMESTAMP, 0),
    ('wiki:觉醒双枪Prime', 'wiki', '觉醒双枪Prime', '觉醒双枪Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:豪猪', 'wiki', '豪猪', '豪猪', CURRENT_TIMESTAMP, 0),
    ('wiki:豪猪Prime', 'wiki', '豪猪Prime', '豪猪Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:赤毒努克微波', 'wiki', '赤毒努寇微波枪', '赤毒努克微波', CURRENT_TIMESTAMP, 0),
    ('wiki:赤毒努寇微波枪', 'wiki', '赤毒努寇微波枪', '赤毒努寇微波枪', CURRENT_TIMESTAMP, 0),
    ('wiki:赤毒卡拉克', 'wiki', '赤毒卡拉克', '赤毒卡拉克', CURRENT_TIMESTAMP, 0),
    ('wiki:赤毒双子史度巴', 'wiki', '赤毒双子史度巴', '赤毒双子史度巴', CURRENT_TIMESTAMP, 0),
    ('wiki:赤毒布拉克', 'wiki', '赤毒布拉克', '赤毒布拉克', CURRENT_TIMESTAMP, 0),
    ('wiki:赤毒布拉玛', 'wiki', '赤毒布拉玛', '赤毒布拉玛', CURRENT_TIMESTAMP, 0),
    ('wiki:赤毒征服榴炮', 'wiki', '赤毒征服榴炮', '赤毒征服榴炮', CURRENT_TIMESTAMP, 0),
    ('wiki:赤毒雌鹿', 'wiki', '赤毒雌鹿', '赤毒雌鹿', CURRENT_TIMESTAMP, 0),
    ('wiki:赤毒预言者', 'wiki', '赤毒预言者', '赤毒预言者', CURRENT_TIMESTAMP, 0),
    ('wiki:赤毒鳄神', 'wiki', '赤毒鳄神', '赤毒鳄神', CURRENT_TIMESTAMP, 0),
    ('wiki:超音波冲击枪', 'wiki', '超音波冲击枪', '超音波冲击枪', CURRENT_TIMESTAMP, 0),
    ('wiki:轻灵月神双枪', 'wiki', '轻灵月神双枪', '轻灵月神双枪', CURRENT_TIMESTAMP, 0),
    ('wiki:轻灵月神双枪Prime', 'wiki', '轻灵月神双枪Prime', '轻灵月神双枪Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:追击者', 'wiki', '追击者', '追击者', CURRENT_TIMESTAMP, 0),
    ('wiki:逐电', 'wiki', '逐电', '逐电', CURRENT_TIMESTAMP, 0),
    ('wiki:逐电Prime', 'wiki', '逐电Prime', '逐电Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:邪莫斯', 'wiki', '邪莫斯', '邪莫斯', CURRENT_TIMESTAMP, 0),
    ('wiki:野马', 'wiki', '野马', '野马', CURRENT_TIMESTAMP, 0),
    ('wiki:野马Prime', 'wiki', '野马Prime', '野马Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:野马双枪', 'wiki', '野马双枪', '野马双枪', CURRENT_TIMESTAMP, 0),
    ('wiki:野马双枪Prime', 'wiki', '野马双枪Prime', '野马双枪Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:锡斯特', 'wiki', '锡斯特', '锡斯特', CURRENT_TIMESTAMP, 0),
    ('wiki:锡斯特双枪', 'wiki', '锡斯特双枪', '锡斯特双枪', CURRENT_TIMESTAMP, 0),
    ('wiki:镰刃刺', 'wiki', '镰刃刺', '镰刃刺', CURRENT_TIMESTAMP, 0),
    ('wiki:阿克里德', 'wiki', '阿克里德', '阿克里德', CURRENT_TIMESTAMP, 0),
    ('wiki:阿利乌双枪', 'wiki', '阿利乌双枪', '阿利乌双枪', CURRENT_TIMESTAMP, 0),
    ('wiki:阿利乌双枪Prime', 'wiki', '阿利乌双枪Prime', '阿利乌双枪Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:阿卡腾', 'wiki', '阿卡腾', '阿卡腾', CURRENT_TIMESTAMP, 0),
    ('wiki:阿塔克斯', 'wiki', '阿塔克斯', '阿塔克斯', CURRENT_TIMESTAMP, 0),
    ('wiki:阿提卡', 'wiki', '阿提卡', '阿提卡', CURRENT_TIMESTAMP, 0),
    ('wiki:阿特拉克斯', 'wiki', '阿特拉克斯', '阿特拉克斯', CURRENT_TIMESTAMP, 0),
    ('wiki:阿索代', 'wiki', '阿索代', '阿索代', CURRENT_TIMESTAMP, 0),
    ('wiki:阿索代Prime', 'wiki', '阿索代Prime', '阿索代Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:雌鹿', 'wiki', '雌鹿', '雌鹿', CURRENT_TIMESTAMP, 0),
    ('wiki:雪藏的恩怨', 'wiki', '行动代号：雪藏的恩怨', '雪藏的恩怨', CURRENT_TIMESTAMP, 0),
    ('wiki:雷克斯', 'wiki', '雷克斯', '雷克斯', CURRENT_TIMESTAMP, 0),
    ('wiki:雷克斯双枪', 'wiki', '雷克斯双枪', '雷克斯双枪', CURRENT_TIMESTAMP, 0),
    ('wiki:雷爆信镖', 'wiki', '雷爆信镖', '雷爆信镖', CURRENT_TIMESTAMP, 0),
    ('wiki:雷霆暴君', 'wiki', '雷霆暴君', '雷霆暴君', CURRENT_TIMESTAMP, 0),
    ('wiki:静电能量导引枪', 'wiki', '静电能量导引枪', '静电能量导引枪', CURRENT_TIMESTAMP, 0),
    ('wiki:飞扬', 'wiki', '飞扬', '飞扬', CURRENT_TIMESTAMP, 0),
    ('wiki:飞扬Prime', 'wiki', '飞扬Prime', '飞扬Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:食人鱼', 'wiki', '食人鱼', '食人鱼', CURRENT_TIMESTAMP, 0),
    ('wiki:食人鱼Prime', 'wiki', '食人鱼Prime', '食人鱼Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:马谢特砍刀', 'wiki', '马谢特砍刀', '马谢特砍刀', CURRENT_TIMESTAMP, 0),
    ('wiki:马谢特砍刀亡魂', 'wiki', '马谢特砍刀亡魂', '马谢特砍刀亡魂', CURRENT_TIMESTAMP, 0),
    ('wiki:骇敌榴弹', 'wiki', '骇敌榴弹', '骇敌榴弹', CURRENT_TIMESTAMP, 0),
    ('wiki:魔典', 'wiki', '魔典', '魔典', CURRENT_TIMESTAMP, 0),
    ('wiki:鳄神', 'wiki', '鳄神', '鳄神', CURRENT_TIMESTAMP, 0),
    ('wiki:鹤鸵长戟', 'wiki', '鹤鸵长戟', '鹤鸵长戟', CURRENT_TIMESTAMP, 0),
    ('wiki:鹰爪', 'wiki', '鹰爪', '鹰爪', CURRENT_TIMESTAMP, 0),
    ('wiki:麦格努斯', 'wiki', '麦格努斯', '麦格努斯', CURRENT_TIMESTAMP, 0),
    ('wiki:麦格努斯Prime', 'wiki', '麦格努斯Prime', '麦格努斯Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:麦格努斯双枪', 'wiki', '麦格努斯双枪', '麦格努斯双枪', CURRENT_TIMESTAMP, 0),
    ('wiki:麦格努斯双枪Prime', 'wiki', '麦格努斯双枪Prime', '麦格努斯双枪Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:齐射玻刃', 'wiki', '齐射玻刃', '齐射玻刃', CURRENT_TIMESTAMP, 0)
ON CONFLICT (record_key) DO NOTHING;

-- 战甲分类：https://warframe.huijiwiki.com/wiki/分类:战甲。常用中文名来自战甲对比及国服名称对照。
INSERT INTO nnmbot.wf_community_term (record_key, term_group, english_text, chinese_text, updated_at, version) VALUES
    ('wiki:Ash', 'wiki', 'Ash', 'Ash', CURRENT_TIMESTAMP, 0),
    ('wiki:Ash Prime', 'wiki', 'Ash/Prime', 'Ash Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Atlas', 'wiki', 'Atlas', 'Atlas', CURRENT_TIMESTAMP, 0),
    ('wiki:Atlas Prime', 'wiki', 'Atlas/Prime', 'Atlas Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Banshee', 'wiki', 'Banshee', 'Banshee', CURRENT_TIMESTAMP, 0),
    ('wiki:Banshee Prime', 'wiki', 'Banshee/Prime', 'Banshee Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Baruuk', 'wiki', 'Baruuk', 'Baruuk', CURRENT_TIMESTAMP, 0),
    ('wiki:Baruuk Prime', 'wiki', 'Baruuk/Prime', 'Baruuk Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Caliban', 'wiki', 'Caliban', 'Caliban', CURRENT_TIMESTAMP, 0),
    ('wiki:Caliban Prime', 'wiki', 'Caliban/Prime', 'Caliban Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Chroma', 'wiki', 'Chroma', 'Chroma', CURRENT_TIMESTAMP, 0),
    ('wiki:Chroma Prime', 'wiki', 'Chroma/Prime', 'Chroma Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Citrine', 'wiki', 'Citrine', 'Citrine', CURRENT_TIMESTAMP, 0),
    ('wiki:Cyte-09', 'wiki', 'Cyte-09', 'Cyte-09', CURRENT_TIMESTAMP, 0),
    ('wiki:Dagath', 'wiki', 'Dagath', 'Dagath', CURRENT_TIMESTAMP, 0),
    ('wiki:Dante', 'wiki', 'Dante', 'Dante', CURRENT_TIMESTAMP, 0),
    ('wiki:Ember', 'wiki', 'Ember', 'Ember', CURRENT_TIMESTAMP, 0),
    ('wiki:Ember Prime', 'wiki', 'Ember/Prime', 'Ember Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Equinox', 'wiki', 'Equinox', 'Equinox', CURRENT_TIMESTAMP, 0),
    ('wiki:Equinox Prime', 'wiki', 'Equinox/Prime', 'Equinox Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Excalibur', 'wiki', 'Excalibur', 'Excalibur', CURRENT_TIMESTAMP, 0),
    ('wiki:Excalibur Prime', 'wiki', 'Excalibur/Prime', 'Excalibur Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Excalibur Umbra', 'wiki', 'Excalibur/Umbra', 'Excalibur Umbra', CURRENT_TIMESTAMP, 0),
    ('wiki:Follie', 'wiki', 'Follie', 'Follie', CURRENT_TIMESTAMP, 0),
    ('wiki:Frost', 'wiki', 'Frost', 'Frost', CURRENT_TIMESTAMP, 0),
    ('wiki:Frost Prime', 'wiki', 'Frost/Prime', 'Frost Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Gara', 'wiki', 'Gara', 'Gara', CURRENT_TIMESTAMP, 0),
    ('wiki:Gara Prime', 'wiki', 'Gara/Prime', 'Gara Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Garuda', 'wiki', 'Garuda', 'Garuda', CURRENT_TIMESTAMP, 0),
    ('wiki:Garuda Prime', 'wiki', 'Garuda/Prime', 'Garuda Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Gauss', 'wiki', 'Gauss', 'Gauss', CURRENT_TIMESTAMP, 0),
    ('wiki:Gauss Prime', 'wiki', 'Gauss/Prime', 'Gauss Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Grendel', 'wiki', 'Grendel', 'Grendel', CURRENT_TIMESTAMP, 0),
    ('wiki:Grendel Prime', 'wiki', 'Grendel/Prime', 'Grendel Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Gyre', 'wiki', 'Gyre', 'Gyre', CURRENT_TIMESTAMP, 0),
    ('wiki:Gyre Prime', 'wiki', 'Gyre/Prime', 'Gyre Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Harrow', 'wiki', 'Harrow', 'Harrow', CURRENT_TIMESTAMP, 0),
    ('wiki:Harrow Prime', 'wiki', 'Harrow/Prime', 'Harrow Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Hildryn', 'wiki', 'Hildryn', 'Hildryn', CURRENT_TIMESTAMP, 0),
    ('wiki:Hildryn Prime', 'wiki', 'Hildryn/Prime', 'Hildryn Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Hydroid', 'wiki', 'Hydroid', 'Hydroid', CURRENT_TIMESTAMP, 0),
    ('wiki:Hydroid Prime', 'wiki', 'Hydroid/Prime', 'Hydroid Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Inaros', 'wiki', 'Inaros', 'Inaros', CURRENT_TIMESTAMP, 0),
    ('wiki:Inaros Prime', 'wiki', 'Inaros/Prime', 'Inaros Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Ivara', 'wiki', 'Ivara', 'Ivara', CURRENT_TIMESTAMP, 0),
    ('wiki:Ivara Prime', 'wiki', 'Ivara/Prime', 'Ivara Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Jade', 'wiki', 'Jade', 'Jade', CURRENT_TIMESTAMP, 0),
    ('wiki:Khora', 'wiki', 'Khora', 'Khora', CURRENT_TIMESTAMP, 0),
    ('wiki:Khora Prime', 'wiki', 'Khora/Prime', 'Khora Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Koumei', 'wiki', 'Koumei', 'Koumei', CURRENT_TIMESTAMP, 0),
    ('wiki:Kullervo', 'wiki', 'Kullervo', 'Kullervo', CURRENT_TIMESTAMP, 0),
    ('wiki:Lavos', 'wiki', 'Lavos', 'Lavos', CURRENT_TIMESTAMP, 0),
    ('wiki:Lavos Prime', 'wiki', 'Lavos/Prime', 'Lavos Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Limbo', 'wiki', 'Limbo', 'Limbo', CURRENT_TIMESTAMP, 0),
    ('wiki:Limbo Prime', 'wiki', 'Limbo/Prime', 'Limbo Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Loki', 'wiki', 'Loki', 'Loki', CURRENT_TIMESTAMP, 0),
    ('wiki:Loki Prime', 'wiki', 'Loki/Prime', 'Loki Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Mag', 'wiki', 'Mag', 'Mag', CURRENT_TIMESTAMP, 0),
    ('wiki:Mag Prime', 'wiki', 'Mag/Prime', 'Mag Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Mesa', 'wiki', 'Mesa', 'Mesa', CURRENT_TIMESTAMP, 0),
    ('wiki:Mesa Prime', 'wiki', 'Mesa/Prime', 'Mesa Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Mirage', 'wiki', 'Mirage', 'Mirage', CURRENT_TIMESTAMP, 0),
    ('wiki:Mirage Prime', 'wiki', 'Mirage/Prime', 'Mirage Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Nekros', 'wiki', 'Nekros', 'Nekros', CURRENT_TIMESTAMP, 0),
    ('wiki:Nekros Prime', 'wiki', 'Nekros/Prime', 'Nekros Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Nezha', 'wiki', 'Nezha', 'Nezha', CURRENT_TIMESTAMP, 0),
    ('wiki:Nezha Prime', 'wiki', 'Nezha/Prime', 'Nezha Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Nidus', 'wiki', 'Nidus', 'Nidus', CURRENT_TIMESTAMP, 0),
    ('wiki:Nidus Prime', 'wiki', 'Nidus/Prime', 'Nidus Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Nokko', 'wiki', 'Nokko', 'Nokko', CURRENT_TIMESTAMP, 0),
    ('wiki:Nova', 'wiki', 'Nova', 'Nova', CURRENT_TIMESTAMP, 0),
    ('wiki:Nova Prime', 'wiki', 'Nova/Prime', 'Nova Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Nyx', 'wiki', 'Nyx', 'Nyx', CURRENT_TIMESTAMP, 0),
    ('wiki:Nyx Prime', 'wiki', 'Nyx/Prime', 'Nyx Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Oberon', 'wiki', 'Oberon', 'Oberon', CURRENT_TIMESTAMP, 0),
    ('wiki:Oberon Prime', 'wiki', 'Oberon/Prime', 'Oberon Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Octavia', 'wiki', 'Octavia', 'Octavia', CURRENT_TIMESTAMP, 0),
    ('wiki:Octavia Prime', 'wiki', 'Octavia/Prime', 'Octavia Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Oraxia', 'wiki', 'Oraxia', 'Oraxia', CURRENT_TIMESTAMP, 0),
    ('wiki:Protea', 'wiki', 'Protea', 'Protea', CURRENT_TIMESTAMP, 0),
    ('wiki:Protea Prime', 'wiki', 'Protea/Prime', 'Protea Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Qorvex', 'wiki', 'Qorvex', 'Qorvex', CURRENT_TIMESTAMP, 0),
    ('wiki:Revenant', 'wiki', 'Revenant', 'Revenant', CURRENT_TIMESTAMP, 0),
    ('wiki:Revenant Prime', 'wiki', 'Revenant/Prime', 'Revenant Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Rhino', 'wiki', 'Rhino', 'Rhino', CURRENT_TIMESTAMP, 0),
    ('wiki:Rhino Prime', 'wiki', 'Rhino/Prime', 'Rhino Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Saryn', 'wiki', 'Saryn', 'Saryn', CURRENT_TIMESTAMP, 0),
    ('wiki:Saryn Prime', 'wiki', 'Saryn/Prime', 'Saryn Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Sevagoth', 'wiki', 'Sevagoth', 'Sevagoth', CURRENT_TIMESTAMP, 0),
    ('wiki:Sevagoth Prime', 'wiki', 'Sevagoth/Prime', 'Sevagoth Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Styanax', 'wiki', 'Styanax', 'Styanax', CURRENT_TIMESTAMP, 0),
    ('wiki:Temple', 'wiki', 'Temple', 'Temple', CURRENT_TIMESTAMP, 0),
    ('wiki:Titania', 'wiki', 'Titania', 'Titania', CURRENT_TIMESTAMP, 0),
    ('wiki:Titania Prime', 'wiki', 'Titania/Prime', 'Titania Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Trinity', 'wiki', 'Trinity', 'Trinity', CURRENT_TIMESTAMP, 0),
    ('wiki:Trinity Prime', 'wiki', 'Trinity/Prime', 'Trinity Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Uriel', 'wiki', 'Uriel', 'Uriel', CURRENT_TIMESTAMP, 0),
    ('wiki:Valkyr', 'wiki', 'Valkyr', 'Valkyr', CURRENT_TIMESTAMP, 0),
    ('wiki:Valkyr Prime', 'wiki', 'Valkyr/Prime', 'Valkyr Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Vauban', 'wiki', 'Vauban', 'Vauban', CURRENT_TIMESTAMP, 0),
    ('wiki:Vauban Prime', 'wiki', 'Vauban/Prime', 'Vauban Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Volt', 'wiki', 'Volt', 'Volt', CURRENT_TIMESTAMP, 0),
    ('wiki:Volt Prime', 'wiki', 'Volt/Prime', 'Volt Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Voruna', 'wiki', 'Voruna', 'Voruna', CURRENT_TIMESTAMP, 0),
    ('wiki:Voruna Prime', 'wiki', 'Voruna/Prime', 'Voruna Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Wisp', 'wiki', 'Wisp', 'Wisp', CURRENT_TIMESTAMP, 0),
    ('wiki:Wisp Prime', 'wiki', 'Wisp/Prime', 'Wisp Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Wukong', 'wiki', 'Wukong', 'Wukong', CURRENT_TIMESTAMP, 0),
    ('wiki:Wukong Prime', 'wiki', 'Wukong/Prime', 'Wukong Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Xaku', 'wiki', 'Xaku', 'Xaku', CURRENT_TIMESTAMP, 0),
    ('wiki:Xaku Prime', 'wiki', 'Xaku/Prime', 'Xaku Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Yareli', 'wiki', 'Yareli', 'Yareli', CURRENT_TIMESTAMP, 0),
    ('wiki:Yareli Prime', 'wiki', 'Yareli/Prime', 'Yareli Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Zephyr', 'wiki', 'Zephyr', 'Zephyr', CURRENT_TIMESTAMP, 0),
    ('wiki:Zephyr Prime', 'wiki', 'Zephyr/Prime', 'Zephyr Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:三位一体', 'wiki', 'Trinity', '三位一体', CURRENT_TIMESTAMP, 0),
    ('wiki:伏特', 'wiki', 'Volt', '伏特', CURRENT_TIMESTAMP, 0),
    ('wiki:冥河夜神', 'wiki', 'Nyx', '冥河夜神', CURRENT_TIMESTAMP, 0),
    ('wiki:冰雪寒霜', 'wiki', 'Frost', '冰雪寒霜', CURRENT_TIMESTAMP, 0),
    ('wiki:剧毒之触', 'wiki', 'Saryn', '剧毒之触', CURRENT_TIMESTAMP, 0),
    ('wiki:圣剑', 'wiki', 'Excalibur', '圣剑', CURRENT_TIMESTAMP, 0),
    ('wiki:圣拳武僧', 'wiki', 'Baruuk', '圣拳武僧', CURRENT_TIMESTAMP, 0),
    ('wiki:圣装冰雪寒霜', 'wiki', 'Frost/Prime', '圣装冰雪寒霜', CURRENT_TIMESTAMP, 0),
    ('wiki:圣装圣剑', 'wiki', 'Excalibur/Prime', '圣装圣剑', CURRENT_TIMESTAMP, 0),
    ('wiki:圣装怒炎龙骑', 'wiki', 'Chroma/Prime', '圣装怒炎龙骑', CURRENT_TIMESTAMP, 0),
    ('wiki:圣装恸哭女妖', 'wiki', 'Banshee/Prime', '圣装恸哭女妖', CURRENT_TIMESTAMP, 0),
    ('wiki:圣装惊涛骇浪', 'wiki', 'Hydroid/Prime', '圣装惊涛骇浪', CURRENT_TIMESTAMP, 0),
    ('wiki:圣装撼天刑者', 'wiki', 'Atlas/Prime', '圣装撼天刑者', CURRENT_TIMESTAMP, 0),
    ('wiki:圣装永恒烈焰', 'wiki', 'Ember/Prime', '圣装永恒烈焰', CURRENT_TIMESTAMP, 0),
    ('wiki:圣装灰烬之刃', 'wiki', 'Ash/Prime', '圣装灰烬之刃', CURRENT_TIMESTAMP, 0),
    ('wiki:圣装神弓游侠', 'wiki', 'Ivara/Prime', '圣装神弓游侠', CURRENT_TIMESTAMP, 0),
    ('wiki:圣装阴阳双子', 'wiki', 'Equinox/Prime', '圣装阴阳双子', CURRENT_TIMESTAMP, 0),
    ('wiki:异变之巢', 'wiki', 'Nidus', '异变之巢', CURRENT_TIMESTAMP, 0),
    ('wiki:怒炎龙骑', 'wiki', 'Chroma', '怒炎龙骑', CURRENT_TIMESTAMP, 0),
    ('wiki:恸哭女妖', 'wiki', 'Banshee', '恸哭女妖', CURRENT_TIMESTAMP, 0),
    ('wiki:惊涛骇浪', 'wiki', 'Hydroid', '惊涛骇浪', CURRENT_TIMESTAMP, 0),
    ('wiki:战甲列表', 'wiki', '分类:战甲', '战甲列表', CURRENT_TIMESTAMP, 0),
    ('wiki:撼天刑者', 'wiki', 'Atlas', '撼天刑者', CURRENT_TIMESTAMP, 0),
    ('wiki:永恒烈焰', 'wiki', 'Ember', '永恒烈焰', CURRENT_TIMESTAMP, 0),
    ('wiki:沙海怒涛', 'wiki', 'Inaros', '沙海怒涛', CURRENT_TIMESTAMP, 0),
    ('wiki:灰烬之刃', 'wiki', 'Ash', '灰烬之刃', CURRENT_TIMESTAMP, 0),
    ('wiki:狂野犀牛', 'wiki', 'Rhino', '狂野犀牛', CURRENT_TIMESTAMP, 0),
    ('wiki:琉璃仕女', 'wiki', 'Gara', '琉璃仕女', CURRENT_TIMESTAMP, 0),
    ('wiki:磁力', 'wiki', 'Mag', '磁力', CURRENT_TIMESTAMP, 0),
    ('wiki:神弓游侠', 'wiki', 'Ivara', '神弓游侠', CURRENT_TIMESTAMP, 0),
    ('wiki:迦楼罗', 'wiki', 'Garuda', '迦楼罗', CURRENT_TIMESTAMP, 0),
    ('wiki:邪神洛基', 'wiki', 'Loki', '邪神洛基', CURRENT_TIMESTAMP, 0),
    ('wiki:重装武神', 'wiki', 'Hildryn', '重装武神', CURRENT_TIMESTAMP, 0),
    ('wiki:阴阳双子', 'wiki', 'Equinox', '阴阳双子', CURRENT_TIMESTAMP, 0),
    ('wiki:驱魔使者', 'wiki', 'Harrow', '驱魔使者', CURRENT_TIMESTAMP, 0)
ON CONFLICT (record_key) DO NOTHING;

-- 系列任务分类：https://warframe.huijiwiki.com/wiki/分类:系列任务。消歧括号保留在目标页名中。
INSERT INTO nnmbot.wf_community_term (record_key, term_group, english_text, chinese_text, updated_at, version) VALUES
    ('wiki:1999', 'wiki', '1999', '1999', CURRENT_TIMESTAMP, 0),
    ('wiki:Archwing', 'wiki', 'Archwing（系列任务）', 'Archwing', CURRENT_TIMESTAMP, 0),
    ('wiki:Archwing（系列任务）', 'wiki', 'Archwing（系列任务）', 'Archwing（系列任务）', CURRENT_TIMESTAMP, 0),
    ('wiki:Erra', 'wiki', 'Erra（系列任务）', 'Erra', CURRENT_TIMESTAMP, 0),
    ('wiki:Erra（系列任务）', 'wiki', 'Erra（系列任务）', 'Erra（系列任务）', CURRENT_TIMESTAMP, 0),
    ('wiki:Glast的千钧一策', 'wiki', 'Glast的千钧一策', 'Glast的千钧一策', CURRENT_TIMESTAMP, 0),
    ('wiki:Harrow的枷锁', 'wiki', 'Harrow的枷锁', 'Harrow的枷锁', CURRENT_TIMESTAMP, 0),
    ('wiki:Inaros之沙', 'wiki', 'Inaros之沙', 'Inaros之沙', CURRENT_TIMESTAMP, 0),
    ('wiki:Jade之影', 'wiki', 'Jade之影', 'Jade之影', CURRENT_TIMESTAMP, 0),
    ('wiki:Jade之影：众星', 'wiki', 'Jade之影：众星', 'Jade之影：众星', CURRENT_TIMESTAMP, 0),
    ('wiki:Jordas枢律', 'wiki', 'Jordas枢律', 'Jordas枢律', CURRENT_TIMESTAMP, 0),
    ('wiki:Limbo定理', 'wiki', 'Limbo定理', 'Limbo定理', CURRENT_TIMESTAMP, 0),
    ('wiki:Maroo', 'wiki', 'Maroo', 'Maroo', CURRENT_TIMESTAMP, 0),
    ('wiki:Natah', 'wiki', 'Natah（系列任务）', 'Natah', CURRENT_TIMESTAMP, 0),
    ('wiki:Natah（系列任务）', 'wiki', 'Natah（系列任务）', 'Natah（系列任务）', CURRENT_TIMESTAMP, 0),
    ('wiki:Octavia的赞歌', 'wiki', 'Octavia的赞歌', 'Octavia的赞歌', CURRENT_TIMESTAMP, 0),
    ('wiki:Orokin破解器', 'wiki', 'Orokin破解器', 'Orokin破解器', CURRENT_TIMESTAMP, 0),
    ('wiki:Palladino', 'wiki', 'Palladino', 'Palladino', CURRENT_TIMESTAMP, 0),
    ('wiki:Revenant的面具', 'wiki', 'Revenant的面具', 'Revenant的面具', CURRENT_TIMESTAMP, 0),
    ('wiki:僵局协议', 'wiki', '僵局协议', '僵局协议', CURRENT_TIMESTAMP, 0),
    ('wiki:六人组', 'wiki', '六人组（系列任务）', '六人组', CURRENT_TIMESTAMP, 0),
    ('wiki:六人组（系列任务）', 'wiki', '六人组（系列任务）', '六人组（系列任务）', CURRENT_TIMESTAMP, 0),
    ('wiki:内战', 'wiki', '内战', '内战', CURRENT_TIMESTAMP, 0),
    ('wiki:双衍悖论', 'wiki', '双衍悖论', '双衍悖论', CURRENT_TIMESTAMP, 0),
    ('wiki:变节序言', 'wiki', '变节序言', '变节序言', CURRENT_TIMESTAMP, 0),
    ('wiki:古墓捍卫者', 'wiki', '古墓捍卫者', '古墓捍卫者', CURRENT_TIMESTAMP, 0),
    ('wiki:古墓捍卫者雕像', 'wiki', '古墓捍卫者雕像', '古墓捍卫者雕像', CURRENT_TIMESTAMP, 0),
    ('wiki:墙中人', 'wiki', '墙中人', '墙中人', CURRENT_TIMESTAMP, 0),
    ('wiki:墙中低语', 'wiki', '墙中低语', '墙中低语', CURRENT_TIMESTAMP, 0),
    ('wiki:库狛取得任务', 'wiki', '库狛取得任务', '库狛取得任务', CURRENT_TIMESTAMP, 0),
    ('wiki:悲剧的开端', 'wiki', '悲剧的开端', '悲剧的开端', CURRENT_TIMESTAMP, 0),
    ('wiki:惊惧之心', 'wiki', '惊惧之心（系列任务）', '惊惧之心', CURRENT_TIMESTAMP, 0),
    ('wiki:惊惧之心（系列任务）', 'wiki', '惊惧之心（系列任务）', '惊惧之心（系列任务）', CURRENT_TIMESTAMP, 0),
    ('wiki:战争前奏', 'wiki', '战争前奏', '战争前奏', CURRENT_TIMESTAMP, 0),
    ('wiki:战甲特殊功能槽连接器', 'wiki', '战甲特殊功能槽连接器', '战甲特殊功能槽连接器', CURRENT_TIMESTAMP, 0),
    ('wiki:扎里曼的天使', 'wiki', '扎里曼的天使', '扎里曼的天使', CURRENT_TIMESTAMP, 0),
    ('wiki:数学证明片段', 'wiki', '数学证明片段', '数学证明片段', CURRENT_TIMESTAMP, 0),
    ('wiki:新疑谜团', 'wiki', '新疑谜团', '新疑谜团', CURRENT_TIMESTAMP, 0),
    ('wiki:新纪之战', 'wiki', '新纪之战', '新纪之战', CURRENT_TIMESTAMP, 0),
    ('wiki:旧日和平', 'wiki', '旧日和平', '旧日和平', CURRENT_TIMESTAMP, 0),
    ('wiki:沃尔的战利品', 'wiki', '沃尔的战利品', '沃尔的战利品', CURRENT_TIMESTAMP, 0),
    ('wiki:沉默寡言的男人', 'wiki', '沉默寡言的男人', '沉默寡言的男人', CURRENT_TIMESTAMP, 0),
    ('wiki:法典仪器', 'wiki', '法典仪器', '法典仪器', CURRENT_TIMESTAMP, 0),
    ('wiki:澎湃狂潮', 'wiki', '澎湃狂潮', '澎湃狂潮', CURRENT_TIMESTAMP, 0),
    ('wiki:牺牲', 'wiki', '牺牲（系列任务）', '牺牲', CURRENT_TIMESTAMP, 0),
    ('wiki:牺牲（系列任务）', 'wiki', '牺牲（系列任务）', '牺牲（系列任务）', CURRENT_TIMESTAMP, 0),
    ('wiki:破损珽杖', 'wiki', '破损珽杖', '破损珽杖', CURRENT_TIMESTAMP, 0),
    ('wiki:破障者', 'wiki', '破障者', '破障者', CURRENT_TIMESTAMP, 0),
    ('wiki:秘奥法典', 'wiki', '秘奥法典', '秘奥法典', CURRENT_TIMESTAMP, 0),
    ('wiki:第二场梦', 'wiki', '第二场梦', '第二场梦', CURRENT_TIMESTAMP, 0),
    ('wiki:系列任务', 'wiki', '系列任务', '系列任务', CURRENT_TIMESTAMP, 0),
    ('wiki:索拉里斯之声', 'wiki', '索拉里斯之声（系列任务）', '索拉里斯之声', CURRENT_TIMESTAMP, 0),
    ('wiki:索拉里斯之声（系列任务）', 'wiki', '索拉里斯之声（系列任务）', '索拉里斯之声（系列任务）', CURRENT_TIMESTAMP, 0),
    ('wiki:老师', 'wiki', '老师', '老师', CURRENT_TIMESTAMP, 0),
    ('wiki:萨娅的守夜', 'wiki', '萨娅的守夜', '萨娅的守夜', CURRENT_TIMESTAMP, 0),
    ('wiki:落银树庭', 'wiki', '落银树庭', '落银树庭', CURRENT_TIMESTAMP, 0),
    ('wiki:虚妄嵌合序言', 'wiki', '虚妄嵌合序言', '虚妄嵌合序言', CURRENT_TIMESTAMP, 0),
    ('wiki:蛔虫移除装置', 'wiki', '蛔虫移除装置', '蛔虫移除装置', CURRENT_TIMESTAMP, 0),
    ('wiki:被偷走的梦', 'wiki', '被偷走的梦', '被偷走的梦', CURRENT_TIMESTAMP, 0),
    ('wiki:被隐藏的信息', 'wiki', '被隐藏的信息', '被隐藏的信息', CURRENT_TIMESTAMP, 0),
    ('wiki:觉醒', 'wiki', '觉醒', '觉醒', CURRENT_TIMESTAMP, 0),
    ('wiki:零号病患', 'wiki', '零号病患', '零号病患', CURRENT_TIMESTAMP, 0),
    ('wiki:风暴的呼唤', 'wiki', '风暴的呼唤', '风暴的呼唤', CURRENT_TIMESTAMP, 0),
    ('wiki:食莲者', 'wiki', '食莲者', '食莲者', CURRENT_TIMESTAMP, 0),
    ('wiki:驭浪者', 'wiki', '驭浪者', '驭浪者', CURRENT_TIMESTAMP, 0),
    ('wiki:黄金喉兽', 'wiki', '黄金喉兽', '黄金喉兽', CURRENT_TIMESTAMP, 0)
ON CONFLICT (record_key) DO NOTHING;

-- 活动分类：https://warframe.huijiwiki.com/wiki/分类:活动。行动代号保留为目标页名，短称也可检索。
INSERT INTO nnmbot.wf_community_term (record_key, term_group, english_text, chinese_text, updated_at, version) VALUES
    ('wiki:2014年万圣节警报', 'wiki', '2014年万圣节警报', '2014年万圣节警报', CURRENT_TIMESTAMP, 0),
    ('wiki:Ambulas重生', 'wiki', '行动代号：Ambulas重生', 'Ambulas重生', CURRENT_TIMESTAMP, 0),
    ('wiki:Grineer通报者', 'wiki', '行动代号：Grineer通报者', 'Grineer通报者', CURRENT_TIMESTAMP, 0),
    ('wiki:Rathuum', 'wiki', '行动代号：Rathuum', 'Rathuum', CURRENT_TIMESTAMP, 0),
    ('wiki:Regor的实验体', 'wiki', '行动代号：Regor的实验体', 'Regor的实验体', CURRENT_TIMESTAMP, 0),
    ('wiki:八爪', 'wiki', '行动代号：八爪', '八爪', CURRENT_TIMESTAMP, 0),
    ('wiki:兽之腹', 'wiki', '行动代号：兽之腹', '兽之腹', CURRENT_TIMESTAMP, 0),
    ('wiki:变造利益', 'wiki', '行动代号：变造利益', '变造利益', CURRENT_TIMESTAMP, 0),
    ('wiki:合成兽像的悲鸣', 'wiki', '行动代号：合成兽像的悲鸣', '合成兽像的悲鸣', CURRENT_TIMESTAMP, 0),
    ('wiki:和平者之叛', 'wiki', '行动代号：和平者之叛', '和平者之叛', CURRENT_TIMESTAMP, 0),
    ('wiki:奥席金属间谍', 'wiki', '行动代号：奥席金属间谍', '奥席金属间谍', CURRENT_TIMESTAMP, 0),
    ('wiki:奥影之毒', 'wiki', '行动代号：奥影之毒', '奥影之毒', CURRENT_TIMESTAMP, 0),
    ('wiki:异融者入侵', 'wiki', '行动代号：异融者入侵', '异融者入侵', CURRENT_TIMESTAMP, 0),
    ('wiki:影子之债', 'wiki', '行动代号：影子之债', '影子之债', CURRENT_TIMESTAMP, 0),
    ('wiki:战术警报', 'wiki', '战术警报', '战术警报', CURRENT_TIMESTAMP, 0),
    ('wiki:战术警报重现奖励周末', 'wiki', '战术警报重现奖励周末', '战术警报重现奖励周末', CURRENT_TIMESTAMP, 0),
    ('wiki:扎里曼ARG', 'wiki', '扎里曼ARG', '扎里曼ARG', CURRENT_TIMESTAMP, 0),
    ('wiki:摧毁传送门', 'wiki', '行动代号：摧毁传送门', '摧毁传送门', CURRENT_TIMESTAMP, 0),
    ('wiki:机弦', 'wiki', '行动代号：机弦', '机弦', CURRENT_TIMESTAMP, 0),
    ('wiki:毁灭之眼', 'wiki', '行动代号：毁灭之眼', '毁灭之眼', CURRENT_TIMESTAMP, 0),
    ('wiki:永冻晶矿前线', 'wiki', '行动代号：永冻晶矿前线', '永冻晶矿前线', CURRENT_TIMESTAMP, 0),
    ('wiki:沙漠恐惧', 'wiki', '行动代号：沙漠恐惧', '沙漠恐惧', CURRENT_TIMESTAMP, 0),
    ('wiki:泰斯拉末日', 'wiki', '行动代号：泰斯拉末日', '泰斯拉末日', CURRENT_TIMESTAMP, 0),
    ('wiki:活动列表', 'wiki', '分类:活动', '活动列表', CURRENT_TIMESTAMP, 0),
    ('wiki:清巢', 'wiki', '行动代号：清巢', '清巢', CURRENT_TIMESTAMP, 0),
    ('wiki:热美亚裂缝', 'wiki', '热美亚裂缝', '热美亚裂缝', CURRENT_TIMESTAMP, 0),
    ('wiki:熔岩恐鸟', 'wiki', '行动代号：熔岩恐鸟', '熔岩恐鸟', CURRENT_TIMESTAMP, 0),
    ('wiki:猩红之矛', 'wiki', '行动代号：猩红之矛', '猩红之矛', CURRENT_TIMESTAMP, 0),
    ('wiki:生存周末活动', 'wiki', '生存周末活动', '生存周末活动', CURRENT_TIMESTAMP, 0),
    ('wiki:神器防御', 'wiki', '行动代号：神器防御', '神器防御', CURRENT_TIMESTAMP, 0),
    ('wiki:纳贝流士之夜', 'wiki', '纳贝流士之夜', '纳贝流士之夜', CURRENT_TIMESTAMP, 0),
    ('wiki:荧惑', 'wiki', '行动代号：荧惑', '荧惑', CURRENT_TIMESTAMP, 0),
    ('wiki:行动代号：Ambulas重生', 'wiki', '行动代号：Ambulas重生', '行动代号：Ambulas重生', CURRENT_TIMESTAMP, 0),
    ('wiki:行动代号：Grineer通报者', 'wiki', '行动代号：Grineer通报者', '行动代号：Grineer通报者', CURRENT_TIMESTAMP, 0),
    ('wiki:行动代号：Rathuum', 'wiki', '行动代号：Rathuum', '行动代号：Rathuum', CURRENT_TIMESTAMP, 0),
    ('wiki:行动代号：Regor的实验体', 'wiki', '行动代号：Regor的实验体', '行动代号：Regor的实验体', CURRENT_TIMESTAMP, 0),
    ('wiki:行动代号：八爪', 'wiki', '行动代号：八爪', '行动代号：八爪', CURRENT_TIMESTAMP, 0),
    ('wiki:行动代号：兽之腹', 'wiki', '行动代号：兽之腹', '行动代号：兽之腹', CURRENT_TIMESTAMP, 0),
    ('wiki:行动代号：变造利益', 'wiki', '行动代号：变造利益', '行动代号：变造利益', CURRENT_TIMESTAMP, 0),
    ('wiki:行动代号：合成兽像的悲鸣', 'wiki', '行动代号：合成兽像的悲鸣', '行动代号：合成兽像的悲鸣', CURRENT_TIMESTAMP, 0),
    ('wiki:行动代号：和平者之叛', 'wiki', '行动代号：和平者之叛', '行动代号：和平者之叛', CURRENT_TIMESTAMP, 0),
    ('wiki:行动代号：奥席金属间谍', 'wiki', '行动代号：奥席金属间谍', '行动代号：奥席金属间谍', CURRENT_TIMESTAMP, 0),
    ('wiki:行动代号：奥影之毒', 'wiki', '行动代号：奥影之毒', '行动代号：奥影之毒', CURRENT_TIMESTAMP, 0),
    ('wiki:行动代号：异融者入侵', 'wiki', '行动代号：异融者入侵', '行动代号：异融者入侵', CURRENT_TIMESTAMP, 0),
    ('wiki:行动代号：影子之债', 'wiki', '行动代号：影子之债', '行动代号：影子之债', CURRENT_TIMESTAMP, 0),
    ('wiki:行动代号：摧毁传送门', 'wiki', '行动代号：摧毁传送门', '行动代号：摧毁传送门', CURRENT_TIMESTAMP, 0),
    ('wiki:行动代号：机弦', 'wiki', '行动代号：机弦', '行动代号：机弦', CURRENT_TIMESTAMP, 0),
    ('wiki:行动代号：毁灭之眼', 'wiki', '行动代号：毁灭之眼', '行动代号：毁灭之眼', CURRENT_TIMESTAMP, 0),
    ('wiki:行动代号：永冻晶矿前线', 'wiki', '行动代号：永冻晶矿前线', '行动代号：永冻晶矿前线', CURRENT_TIMESTAMP, 0),
    ('wiki:行动代号：沙漠恐惧', 'wiki', '行动代号：沙漠恐惧', '行动代号：沙漠恐惧', CURRENT_TIMESTAMP, 0),
    ('wiki:行动代号：泰斯拉末日', 'wiki', '行动代号：泰斯拉末日', '行动代号：泰斯拉末日', CURRENT_TIMESTAMP, 0),
    ('wiki:行动代号：清巢', 'wiki', '行动代号：清巢', '行动代号：清巢', CURRENT_TIMESTAMP, 0),
    ('wiki:行动代号：熔岩恐鸟', 'wiki', '行动代号：熔岩恐鸟', '行动代号：熔岩恐鸟', CURRENT_TIMESTAMP, 0),
    ('wiki:行动代号：猩红之矛', 'wiki', '行动代号：猩红之矛', '行动代号：猩红之矛', CURRENT_TIMESTAMP, 0),
    ('wiki:行动代号：神器防御', 'wiki', '行动代号：神器防御', '行动代号：神器防御', CURRENT_TIMESTAMP, 0),
    ('wiki:行动代号：荧惑', 'wiki', '行动代号：荧惑', '行动代号：荧惑', CURRENT_TIMESTAMP, 0),
    ('wiki:行动代号：西塞罗危机', 'wiki', '行动代号：西塞罗危机', '行动代号：西塞罗危机', CURRENT_TIMESTAMP, 0),
    ('wiki:行动代号：追击Alad V', 'wiki', '行动代号：追击Alad V', '行动代号：追击Alad V', CURRENT_TIMESTAMP, 0),
    ('wiki:行动代号：雪崩进攻', 'wiki', '行动代号：雪崩进攻', '行动代号：雪崩进攻', CURRENT_TIMESTAMP, 0),
    ('wiki:行动代号：魅影自由之战', 'wiki', '行动代号：魅影自由之战', '行动代号：魅影自由之战', CURRENT_TIMESTAMP, 0),
    ('wiki:西塞罗危机', 'wiki', '行动代号：西塞罗危机', '西塞罗危机', CURRENT_TIMESTAMP, 0),
    ('wiki:追击Alad V', 'wiki', '行动代号：追击Alad V', '追击Alad V', CURRENT_TIMESTAMP, 0),
    ('wiki:雪崩进攻', 'wiki', '行动代号：雪崩进攻', '雪崩进攻', CURRENT_TIMESTAMP, 0),
    ('wiki:魅影自由之战', 'wiki', '行动代号：魅影自由之战', '魅影自由之战', CURRENT_TIMESTAMP, 0)
ON CONFLICT (record_key) DO NOTHING;

-- MOD 分类：https://warframe.huijiwiki.com/wiki/分类:MOD。MOD 和振幅晶体使用 MOD 2.0。
INSERT INTO nnmbot.wf_community_term (record_key, term_group, english_text, chinese_text, updated_at, version) VALUES
    ('wiki:Helminth凶恶终结', 'wiki', 'Helminth凶恶终结', 'Helminth凶恶终结', CURRENT_TIMESTAMP, 0),
    ('wiki:MOD', 'wiki', 'MOD 2.0', 'MOD', CURRENT_TIMESTAMP, 0),
    ('wiki:MOD 2.0', 'wiki', 'MOD 2.0', 'MOD 2.0', CURRENT_TIMESTAMP, 0),
    ('wiki:MOD列表', 'wiki', '分类:MOD', 'MOD列表', CURRENT_TIMESTAMP, 0),
    ('wiki:传说核心', 'wiki', '传说核心', '传说核心', CURRENT_TIMESTAMP, 0),
    ('wiki:光环MOD', 'wiki', '光环MOD', '光环MOD', CURRENT_TIMESTAMP, 0),
    ('wiki:典籍MOD', 'wiki', '典籍MOD', '典籍MOD', CURRENT_TIMESTAMP, 0),
    ('wiki:再起', 'wiki', '再起', '再起', CURRENT_TIMESTAMP, 0),
    ('wiki:国服名称对照', 'wiki', '国服名称对照', '国服名称对照', CURRENT_TIMESTAMP, 0),
    ('wiki:坚忍', 'wiki', '坚忍', '坚忍', CURRENT_TIMESTAMP, 0),
    ('wiki:安魂MOD', 'wiki', '安魂MOD', '安魂MOD', CURRENT_TIMESTAMP, 0),
    ('wiki:快速回复', 'wiki', '快速回复', '快速回复', CURRENT_TIMESTAMP, 0),
    ('wiki:惊惧热浪', 'wiki', '惊惧热浪', '惊惧热浪', CURRENT_TIMESTAMP, 0),
    ('wiki:执刑官MOD', 'wiki', '执刑官MOD', '执刑官MOD', CURRENT_TIMESTAMP, 0),
    ('wiki:扫描生命体', 'wiki', '扫描生命体', '扫描生命体', CURRENT_TIMESTAMP, 0),
    ('wiki:护盾通量', 'wiki', '护盾通量', '护盾通量', CURRENT_TIMESTAMP, 0),
    ('wiki:振幅晶体', 'wiki', 'MOD 2.0', '振幅晶体', CURRENT_TIMESTAMP, 0),
    ('wiki:极性', 'wiki', '极性', '极性', CURRENT_TIMESTAMP, 0),
    ('wiki:架式', 'wiki', '架式', '架式', CURRENT_TIMESTAMP, 0),
    ('wiki:武士之握', 'wiki', '武士之握', '武士之握', CURRENT_TIMESTAMP, 0),
    ('wiki:永动旋涡', 'wiki', '永动旋涡', '永动旋涡', CURRENT_TIMESTAMP, 0),
    ('wiki:烈焰爆震', 'wiki', '烈焰爆震', '烈焰爆震', CURRENT_TIMESTAMP, 0),
    ('wiki:特技', 'wiki', '特技', '特技', CURRENT_TIMESTAMP, 0),
    ('wiki:特斯拉陷阱', 'wiki', '特斯拉陷阱', '特斯拉陷阱', CURRENT_TIMESTAMP, 0),
    ('wiki:瑕疵的MOD', 'wiki', '瑕疵的MOD', '瑕疵的MOD', CURRENT_TIMESTAMP, 0),
    ('wiki:簡繁名稱對照', 'wiki', '簡繁名稱對照', '簡繁名稱對照', CURRENT_TIMESTAMP, 0),
    ('wiki:航道星舰MOD', 'wiki', '航道星舰MOD', '航道星舰MOD', CURRENT_TIMESTAMP, 0),
    ('wiki:裂罅MOD', 'wiki', '裂罅MOD', '裂罅MOD', CURRENT_TIMESTAMP, 0),
    ('wiki:远古融合核心', 'wiki', '远古融合核心', '远古融合核心', CURRENT_TIMESTAMP, 0),
    ('wiki:雷筒Prime', 'wiki', '雷筒Prime', '雷筒Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:马拉松', 'wiki', '马拉松', '马拉松', CURRENT_TIMESTAMP, 0)
ON CONFLICT (record_key) DO NOTHING;

INSERT INTO nnmbot.wf_community_term (record_key, term_group, english_text, chinese_text, updated_at, version) VALUES
    ('wiki:电池', 'wiki', 'Orokin电池', '电池', CURRENT_TIMESTAMP, 0),
    ('wiki:奥罗金电池', 'wiki', 'Orokin电池', '奥罗金电池', CURRENT_TIMESTAMP, 0),
    ('wiki:Orokin电池', 'wiki', 'Orokin电池', 'Orokin电池', CURRENT_TIMESTAMP, 0),
    ('wiki:Orokin Cell', 'wiki', 'Orokin电池', 'Orokin Cell', CURRENT_TIMESTAMP, 0),
    ('wiki:能量电池', 'wiki', '能量电池', '能量电池', CURRENT_TIMESTAMP, 0),
    ('wiki:Powercell', 'wiki', '能量电池', 'Powercell', CURRENT_TIMESTAMP, 0),
    ('wiki:缈子电池', 'wiki', '缈子电池', '缈子电池', CURRENT_TIMESTAMP, 0),
    ('wiki:砖瓦匠缈子电池', 'wiki', '缈子电池', '砖瓦匠缈子电池', CURRENT_TIMESTAMP, 0),
    ('wiki:资源', 'wiki', '资源', '资源', CURRENT_TIMESTAMP, 0),
    ('wiki:稀有资源蓝图', 'wiki', '稀有资源蓝图', '稀有资源蓝图', CURRENT_TIMESTAMP, 0),
    ('wiki:铁氧体', 'wiki', '铁氧体', '铁氧体', CURRENT_TIMESTAMP, 0),
    ('wiki:神经元', 'wiki', '神经元', '神经元', CURRENT_TIMESTAMP, 0),
    ('wiki:镓', 'wiki', '镓', '镓', CURRENT_TIMESTAMP, 0),
    ('wiki:非晶态合金', 'wiki', '非晶态合金', '非晶态合金', CURRENT_TIMESTAMP, 0),
    ('wiki:氩结晶', 'wiki', '氩结晶', '氩结晶', CURRENT_TIMESTAMP, 0),
    ('wiki:红化结晶', 'wiki', '红化结晶', '红化结晶', CURRENT_TIMESTAMP, 0),
    ('wiki:永冻晶矿', 'wiki', '永冻晶矿', '永冻晶矿', CURRENT_TIMESTAMP, 0),
    ('wiki:英择谛硬币', 'wiki', '英择谛硬币', '英择谛硬币', CURRENT_TIMESTAMP, 0),
    ('wiki:控制模块', 'wiki', '控制模块', '控制模块', CURRENT_TIMESTAMP, 0),
    ('wiki:显卡', 'wiki', '控制模块', '显卡', CURRENT_TIMESTAMP, 0)
ON CONFLICT (record_key) DO NOTHING;

SET LOCAL standard_conforming_strings = on;

INSERT INTO nnmbot.wf_community_term (record_key, term_group, english_text, chinese_text, updated_at, version) VALUES
    ('wiki:1999 (网络漫画)', 'wiki', '1999 (网络漫画)', '1999 (网络漫画)', CURRENT_TIMESTAMP, 0),
    ('wiki:1999日历', 'wiki', '1999日历', '1999日历', CURRENT_TIMESTAMP, 0),
    ('wiki:2V2 PVP', 'wiki', '2V2 PVP', '2V2 PVP', CURRENT_TIMESTAMP, 0),
    ('wiki:7号平台', 'wiki', '7号平台', '7号平台', CURRENT_TIMESTAMP, 0),
    ('wiki:Abating Link', 'wiki', 'Abating Link', 'Abating Link', CURRENT_TIMESTAMP, 0),
    ('wiki:Ability Duration', 'wiki', 'Ability Duration', 'Ability Duration', CURRENT_TIMESTAMP, 0),
    ('wiki:Ability Efficiency', 'wiki', 'Ability Efficiency', 'Ability Efficiency', CURRENT_TIMESTAMP, 0),
    ('wiki:Ability Range', 'wiki', 'Ability Range', 'Ability Range', CURRENT_TIMESTAMP, 0),
    ('wiki:Ability Strength', 'wiki', 'Ability Strength', 'Ability Strength', CURRENT_TIMESTAMP, 0),
    ('wiki:Absorb', 'wiki', 'Absorb', 'Absorb', CURRENT_TIMESTAMP, 0),
    ('wiki:Abundant Mutation', 'wiki', 'Abundant Mutation', 'Abundant Mutation', CURRENT_TIMESTAMP, 0),
    ('wiki:Abyssal Zone', 'wiki', 'Abyssal Zone', 'Abyssal Zone', CURRENT_TIMESTAMP, 0),
    ('wiki:Accuracy', 'wiki', 'Accuracy', 'Accuracy', CURRENT_TIMESTAMP, 0),
    ('wiki:Affinity', 'wiki', 'Affinity', 'Affinity', CURRENT_TIMESTAMP, 0),
    ('wiki:Afterburn', 'wiki', 'Afterburn', 'Afterburn', CURRENT_TIMESTAMP, 0),
    ('wiki:Aklex Prime', 'wiki', 'Aklex Prime', 'Aklex Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Alad V', 'wiki', 'Alad V', 'Alad V', CURRENT_TIMESTAMP, 0),
    ('wiki:Alchemy', 'wiki', 'Alchemy', 'Alchemy', CURRENT_TIMESTAMP, 0),
    ('wiki:Alert', 'wiki', 'Alert', 'Alert', CURRENT_TIMESTAMP, 0),
    ('wiki:Alerts', 'wiki', 'Alerts', 'Alerts', CURRENT_TIMESTAMP, 0),
    ('wiki:Alignment', 'wiki', 'Alignment', 'Alignment', CURRENT_TIMESTAMP, 0),
    ('wiki:Ammo', 'wiki', 'Ammo', 'Ammo', CURRENT_TIMESTAMP, 0),
    ('wiki:Amp', 'wiki', 'Amp', 'Amp', CURRENT_TIMESTAMP, 0),
    ('wiki:Ancient Disrupter', 'wiki', 'Ancient Disrupter', 'Ancient Disrupter', CURRENT_TIMESTAMP, 0),
    ('wiki:Ancient Retribution', 'wiki', 'Ancient Retribution', 'Ancient Retribution', CURRENT_TIMESTAMP, 0),
    ('wiki:Ankyros Prime', 'wiki', 'Ankyros Prime', 'Ankyros Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Annihilation', 'wiki', 'Annihilation', 'Annihilation', CURRENT_TIMESTAMP, 0),
    ('wiki:Arbiters of Hexis', 'wiki', 'Arbiters of Hexis', 'Arbiters of Hexis', CURRENT_TIMESTAMP, 0),
    ('wiki:Arbitrations', 'wiki', 'Arbitrations', 'Arbitrations', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Enhancement', 'wiki', 'Arcane Enhancement', 'Arcane Enhancement', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcanes', 'wiki', 'Arcanes', 'Arcanes', CURRENT_TIMESTAMP, 0),
    ('wiki:Arca Plasmor', 'wiki', 'Arca Plasmor', 'Arca Plasmor', CURRENT_TIMESTAMP, 0),
    ('wiki:Archimedea', 'wiki', 'Archimedea', 'Archimedea', CURRENT_TIMESTAMP, 0),
    ('wiki:Archon Hunt', 'wiki', 'Archon Hunt', 'Archon Hunt', CURRENT_TIMESTAMP, 0),
    ('wiki:Archwing（原声带）', 'wiki', 'Archwing（原声带）', 'Archwing（原声带）', CURRENT_TIMESTAMP, 0),
    ('wiki:Archwing属性', 'wiki', 'Archwing属性', 'Archwing属性', CURRENT_TIMESTAMP, 0),
    ('wiki:Archwing操控', 'wiki', 'Archwing操控', 'Archwing操控', CURRENT_TIMESTAMP, 0),
    ('wiki:Archwing枪械', 'wiki', 'Archwing枪械', 'Archwing枪械', CURRENT_TIMESTAMP, 0),
    ('wiki:Arena', 'wiki', 'Arena', 'Arena', CURRENT_TIMESTAMP, 0),
    ('wiki:Argon Crystal', 'wiki', 'Argon Crystal', 'Argon Crystal', CURRENT_TIMESTAMP, 0),
    ('wiki:Armor', 'wiki', 'Armor', 'Armor', CURRENT_TIMESTAMP, 0),
    ('wiki:Armor (Cosmetic)', 'wiki', 'Armor (Cosmetic)', 'Armor (Cosmetic)', CURRENT_TIMESTAMP, 0),
    ('wiki:Arn Etina', 'wiki', 'Arn Etina', 'Arn Etina', CURRENT_TIMESTAMP, 0),
    ('wiki:Arsenal', 'wiki', 'Arsenal', 'Arsenal', CURRENT_TIMESTAMP, 0),
    ('wiki:Ascension', 'wiki', 'Ascension', 'Ascension', CURRENT_TIMESTAMP, 0),
    ('wiki:Ash/Main', 'wiki', 'Ash/Main', 'Ash/Main', CURRENT_TIMESTAMP, 0),
    ('wiki:Assassination', 'wiki', 'Assassination', 'Assassination', CURRENT_TIMESTAMP, 0),
    ('wiki:Assault', 'wiki', 'Assault', 'Assault', CURRENT_TIMESTAMP, 0),
    ('wiki:Astilla Prime', 'wiki', 'Astilla Prime', 'Astilla Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Atlas/Main', 'wiki', 'Atlas/Main', 'Atlas/Main', CURRENT_TIMESTAMP, 0),
    ('wiki:Attack Speed', 'wiki', 'Attack Speed', 'Attack Speed', CURRENT_TIMESTAMP, 0),
    ('wiki:Attributes', 'wiki', 'Attributes', 'Attributes', CURRENT_TIMESTAMP, 0),
    ('wiki:Aura Mods', 'wiki', 'Aura Mods', 'Aura Mods', CURRENT_TIMESTAMP, 0),
    ('wiki:Avia Prime Armor Set', 'wiki', 'Avia Prime Armor Set', 'Avia Prime Armor Set', CURRENT_TIMESTAMP, 0),
    ('wiki:Avia Prime Syandana', 'wiki', 'Avia Prime Syandana', 'Avia Prime Syandana', CURRENT_TIMESTAMP, 0),
    ('wiki:Aya', 'wiki', 'Aya', 'Aya', CURRENT_TIMESTAMP, 0),
    ('wiki:Ayatan Star', 'wiki', 'Ayatan Star', 'Ayatan Star', CURRENT_TIMESTAMP, 0),
    ('wiki:Balefire Surge', 'wiki', 'Balefire Surge', 'Balefire Surge', CURRENT_TIMESTAMP, 0),
    ('wiki:Ballas', 'wiki', 'Ballas', 'Ballas', CURRENT_TIMESTAMP, 0),
    ('wiki:Banshee/Main', 'wiki', 'Banshee/Main', 'Banshee/Main', CURRENT_TIMESTAMP, 0),
    ('wiki:Baro Ki''Teer', 'wiki', 'Baro Ki''Teer', 'Baro Ki''Teer', CURRENT_TIMESTAMP, 0),
    ('wiki:Baro Ki''Teer/Trades', 'wiki', 'Baro Ki''Teer/Trades', 'Baro Ki''Teer/Trades', CURRENT_TIMESTAMP, 0),
    ('wiki:Baro Ki''Teer/商品详情', 'wiki', 'Baro Ki''Teer/商品详情', 'Baro Ki''Teer/商品详情', CURRENT_TIMESTAMP, 0),
    ('wiki:Baruuk Doan Collection', 'wiki', 'Baruuk Doan Collection', 'Baruuk Doan Collection', CURRENT_TIMESTAMP, 0),
    ('wiki:Baruuk Doan Skin', 'wiki', 'Baruuk Doan Skin', 'Baruuk Doan Skin', CURRENT_TIMESTAMP, 0),
    ('wiki:Baruuk/Main', 'wiki', 'Baruuk/Main', 'Baruuk/Main', CURRENT_TIMESTAMP, 0),
    ('wiki:Blade Storm', 'wiki', 'Blade Storm', 'Blade Storm', CURRENT_TIMESTAMP, 0),
    ('wiki:Blazing Pillage', 'wiki', 'Blazing Pillage', 'Blazing Pillage', CURRENT_TIMESTAMP, 0),
    ('wiki:Blinding Reave', 'wiki', 'Blinding Reave', 'Blinding Reave', CURRENT_TIMESTAMP, 0),
    ('wiki:Blite舰长', 'wiki', 'Blite舰长', 'Blite舰长', CURRENT_TIMESTAMP, 0),
    ('wiki:Blood Rush/Crit Calculation', 'wiki', 'Blood Rush/Crit Calculation', 'Blood Rush/Crit Calculation', CURRENT_TIMESTAMP, 0),
    ('wiki:Blueprint', 'wiki', 'Blueprint', 'Blueprint', CURRENT_TIMESTAMP, 0),
    ('wiki:Blueprints', 'wiki', 'Blueprints', 'Blueprints', CURRENT_TIMESTAMP, 0),
    ('wiki:Boar Prime', 'wiki', 'Boar Prime', 'Boar Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Bombard', 'wiki', 'Bombard', 'Bombard', CURRENT_TIMESTAMP, 0),
    ('wiki:Boon', 'wiki', 'Boon', 'Boon', CURRENT_TIMESTAMP, 0),
    ('wiki:Boril', 'wiki', 'Boril', 'Boril', CURRENT_TIMESTAMP, 0),
    ('wiki:Bosses', 'wiki', 'Bosses', 'Bosses', CURRENT_TIMESTAMP, 0),
    ('wiki:Bounty', 'wiki', 'Bounty', 'Bounty', CURRENT_TIMESTAMP, 0),
    ('wiki:Bracket', 'wiki', 'Bracket', 'Bracket', CURRENT_TIMESTAMP, 0),
    ('wiki:Break Narmer', 'wiki', 'Break Narmer', 'Break Narmer', CURRENT_TIMESTAMP, 0),
    ('wiki:Broca Prominence Syandana', 'wiki', 'Broca Prominence Syandana', 'Broca Prominence Syandana', CURRENT_TIMESTAMP, 0),
    ('wiki:Buff & Debuff', 'wiki', 'Buff & Debuff', 'Buff & Debuff', CURRENT_TIMESTAMP, 0),
    ('wiki:Bursa', 'wiki', 'Bursa', 'Bursa', CURRENT_TIMESTAMP, 0),
    ('wiki:Business', 'wiki', 'Business', 'Business', CURRENT_TIMESTAMP, 0),
    ('wiki:Business/语录', 'wiki', 'Business/语录', 'Business/语录', CURRENT_TIMESTAMP, 0),
    ('wiki:Caliban/Main', 'wiki', 'Caliban/Main', 'Caliban/Main', CURRENT_TIMESTAMP, 0),
    ('wiki:Caliber Chicks 2', 'wiki', 'Caliber Chicks 2', 'Caliber Chicks 2', CURRENT_TIMESTAMP, 0),
    ('wiki:Cambion Drift', 'wiki', 'Cambion Drift', 'Cambion Drift', CURRENT_TIMESTAMP, 0),
    ('wiki:Captain Vor', 'wiki', 'Captain Vor', 'Captain Vor', CURRENT_TIMESTAMP, 0),
    ('wiki:Captain Vor (Corrupted)', 'wiki', 'Captain Vor (Corrupted)', 'Captain Vor (Corrupted)', CURRENT_TIMESTAMP, 0),
    ('wiki:Captura', 'wiki', 'Captura', 'Captura', CURRENT_TIMESTAMP, 0),
    ('wiki:Captura摄像棚', 'wiki', 'Captura摄像棚', 'Captura摄像棚', CURRENT_TIMESTAMP, 0),
    ('wiki:Capture', 'wiki', 'Capture', 'Capture', CURRENT_TIMESTAMP, 0),
    ('wiki:Carrier', 'wiki', 'Carrier', 'Carrier', CURRENT_TIMESTAMP, 0),
    ('wiki:Carrier/Media', 'wiki', 'Carrier/Media', 'Carrier/Media', CURRENT_TIMESTAMP, 0),
    ('wiki:Carrier Prime', 'wiki', 'Carrier Prime', 'Carrier Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Cataclysm', 'wiki', 'Cataclysm', 'Cataclysm', CURRENT_TIMESTAMP, 0),
    ('wiki:Cathode Current', 'wiki', 'Cathode Current', 'Cathode Current', CURRENT_TIMESTAMP, 0),
    ('wiki:Cavia', 'wiki', 'Cavia', 'Cavia', CURRENT_TIMESTAMP, 0),
    ('wiki:Centaur', 'wiki', 'Centaur', 'Centaur', CURRENT_TIMESTAMP, 0),
    ('wiki:Cephalon Capture', 'wiki', 'Cephalon Capture', 'Cephalon Capture', CURRENT_TIMESTAMP, 0),
    ('wiki:Cephalon Cordylon', 'wiki', 'Cephalon Cordylon', 'Cephalon Cordylon', CURRENT_TIMESTAMP, 0),
    ('wiki:Cephalon Simaris', 'wiki', 'Cephalon Simaris', 'Cephalon Simaris', CURRENT_TIMESTAMP, 0),
    ('wiki:Cephalon Simaris/Quotes', 'wiki', 'Cephalon Simaris/Quotes', 'Cephalon Simaris/Quotes', CURRENT_TIMESTAMP, 0),
    ('wiki:Cephalon Suda', 'wiki', 'Cephalon Suda', 'Cephalon Suda', CURRENT_TIMESTAMP, 0),
    ('wiki:Ceres', 'wiki', 'Ceres', 'Ceres', CURRENT_TIMESTAMP, 0),
    ('wiki:Cernos', 'wiki', 'Cernos', 'Cernos', CURRENT_TIMESTAMP, 0),
    ('wiki:Cernos Prime', 'wiki', 'Cernos Prime', 'Cernos Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Cetus', 'wiki', 'Cetus', 'Cetus', CURRENT_TIMESTAMP, 0),
    ('wiki:Chains of Harrow', 'wiki', 'Chains of Harrow', 'Chains of Harrow', CURRENT_TIMESTAMP, 0),
    ('wiki:Champion''s Blessing', 'wiki', 'Champion''s Blessing', 'Champion''s Blessing', CURRENT_TIMESTAMP, 0),
    ('wiki:Channeling', 'wiki', 'Channeling', 'Channeling', CURRENT_TIMESTAMP, 0),
    ('wiki:Chaos', 'wiki', 'Chaos', 'Chaos', CURRENT_TIMESTAMP, 0),
    ('wiki:Chat', 'wiki', 'Chat', 'Chat', CURRENT_TIMESTAMP, 0),
    ('wiki:Chroma/Main', 'wiki', 'Chroma/Main', 'Chroma/Main', CURRENT_TIMESTAMP, 0),
    ('wiki:Circuits', 'wiki', 'Circuits', 'Circuits', CURRENT_TIMESTAMP, 0),
    ('wiki:Citrine/Main', 'wiki', 'Citrine/Main', 'Citrine/Main', CURRENT_TIMESTAMP, 0),
    ('wiki:Clan', 'wiki', 'Clan', 'Clan', CURRENT_TIMESTAMP, 0),
    ('wiki:Clan Dojo', 'wiki', 'Clan Dojo', 'Clan Dojo', CURRENT_TIMESTAMP, 0),
    ('wiki:Cobra & Crane', 'wiki', 'Cobra & Crane', 'Cobra & Crane', CURRENT_TIMESTAMP, 0),
    ('wiki:Cobra & Crane Prime', 'wiki', 'Cobra & Crane Prime', 'Cobra & Crane Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Codex', 'wiki', 'Codex', 'Codex', CURRENT_TIMESTAMP, 0),
    ('wiki:Codex/EnemyList', 'wiki', 'Codex/EnemyList', 'Codex/EnemyList', CURRENT_TIMESTAMP, 0),
    ('wiki:Codex/Objects', 'wiki', 'Codex/Objects', 'Codex/Objects', CURRENT_TIMESTAMP, 0),
    ('wiki:Companion', 'wiki', 'Companion', 'Companion', CURRENT_TIMESTAMP, 0),
    ('wiki:Companions', 'wiki', 'Companions', 'Companions', CURRENT_TIMESTAMP, 0),
    ('wiki:Concentrated Arrow', 'wiki', 'Concentrated Arrow', 'Concentrated Arrow', CURRENT_TIMESTAMP, 0),
    ('wiki:Conclave', 'wiki', 'Conclave', 'Conclave', CURRENT_TIMESTAMP, 0),
    ('wiki:Condition''s Perfection', 'wiki', 'Condition''s Perfection', 'Condition''s Perfection', CURRENT_TIMESTAMP, 0),
    ('wiki:Conjunction Survival', 'wiki', 'Conjunction Survival', 'Conjunction Survival', CURRENT_TIMESTAMP, 0),
    ('wiki:Conservation', 'wiki', 'Conservation', 'Conservation', CURRENT_TIMESTAMP, 0),
    ('wiki:Control Module', 'wiki', 'Control Module', 'Control Module', CURRENT_TIMESTAMP, 0),
    ('wiki:Core (Component)', 'wiki', 'Core (Component)', 'Core (Component)', CURRENT_TIMESTAMP, 0),
    ('wiki:Corinth Prime', 'wiki', 'Corinth Prime', 'Corinth Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Corpus', 'wiki', 'Corpus', 'Corpus', CURRENT_TIMESTAMP, 0),
    ('wiki:Corpus Interior Decoration', 'wiki', 'Corpus Interior Decoration', 'Corpus Interior Decoration', CURRENT_TIMESTAMP, 0),
    ('wiki:Corpus冰原星球', 'wiki', 'Corpus冰原星球', 'Corpus冰原星球', CURRENT_TIMESTAMP, 0),
    ('wiki:Corpus 冲锋艇', 'wiki', 'Corpus 冲锋艇', 'Corpus 冲锋艇', CURRENT_TIMESTAMP, 0),
    ('wiki:Corpus哨站', 'wiki', 'Corpus哨站', 'Corpus哨站', CURRENT_TIMESTAMP, 0),
    ('wiki:Corpus指挥官', 'wiki', 'Corpus指挥官', 'Corpus指挥官', CURRENT_TIMESTAMP, 0),
    ('wiki:Corpus搜捕行动警报', 'wiki', 'Corpus搜捕行动警报', 'Corpus搜捕行动警报', CURRENT_TIMESTAMP, 0),
    ('wiki:Corpus数据块', 'wiki', 'Corpus数据块', 'Corpus数据块', CURRENT_TIMESTAMP, 0),
    ('wiki:Corpus暗码', 'wiki', 'Corpus暗码', 'Corpus暗码', CURRENT_TIMESTAMP, 0),
    ('wiki:Corpus的贪婪', 'wiki', 'Corpus的贪婪', 'Corpus的贪婪', CURRENT_TIMESTAMP, 0),
    ('wiki:Corpus董事会', 'wiki', 'Corpus董事会', 'Corpus董事会', CURRENT_TIMESTAMP, 0),
    ('wiki:Corpus虚空钥匙', 'wiki', 'Corpus虚空钥匙', 'Corpus虚空钥匙', CURRENT_TIMESTAMP, 0),
    ('wiki:Corpus/语录', 'wiki', 'Corpus/语录', 'Corpus/语录', CURRENT_TIMESTAMP, 0),
    ('wiki:Corpus阻滞地雷', 'wiki', 'Corpus阻滞地雷', 'Corpus阻滞地雷', CURRENT_TIMESTAMP, 0),
    ('wiki:Corpus集气城市', 'wiki', 'Corpus集气城市', 'Corpus集气城市', CURRENT_TIMESTAMP, 0),
    ('wiki:Corpus飞船', 'wiki', 'Corpus飞船', 'Corpus飞船', CURRENT_TIMESTAMP, 0),
    ('wiki:Corpus飞船(旧)', 'wiki', 'Corpus飞船(旧)', 'Corpus飞船(旧)', CURRENT_TIMESTAMP, 0),
    ('wiki:Corrosive Damage', 'wiki', 'Corrosive Damage', 'Corrosive Damage', CURRENT_TIMESTAMP, 0),
    ('wiki:Corrupted', 'wiki', 'Corrupted', 'Corrupted', CURRENT_TIMESTAMP, 0),
    ('wiki:Corrupted Ancient', 'wiki', 'Corrupted Ancient', 'Corrupted Ancient', CURRENT_TIMESTAMP, 0),
    ('wiki:Corrupted Bombard', 'wiki', 'Corrupted Bombard', 'Corrupted Bombard', CURRENT_TIMESTAMP, 0),
    ('wiki:Corrupted Butcher', 'wiki', 'Corrupted Butcher', 'Corrupted Butcher', CURRENT_TIMESTAMP, 0),
    ('wiki:Corrupted Crewman', 'wiki', 'Corrupted Crewman', 'Corrupted Crewman', CURRENT_TIMESTAMP, 0),
    ('wiki:Corrupted Heavy Gunner', 'wiki', 'Corrupted Heavy Gunner', 'Corrupted Heavy Gunner', CURRENT_TIMESTAMP, 0),
    ('wiki:Corrupted Holokey', 'wiki', 'Corrupted Holokey', 'Corrupted Holokey', CURRENT_TIMESTAMP, 0),
    ('wiki:Corrupted Lancer', 'wiki', 'Corrupted Lancer', 'Corrupted Lancer', CURRENT_TIMESTAMP, 0),
    ('wiki:Corrupted MOA', 'wiki', 'Corrupted MOA', 'Corrupted MOA', CURRENT_TIMESTAMP, 0),
    ('wiki:Corrupted Nullifier', 'wiki', 'Corrupted Nullifier', 'Corrupted Nullifier', CURRENT_TIMESTAMP, 0),
    ('wiki:Corvas Prime', 'wiki', 'Corvas Prime', 'Corvas Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Cosmic Crush', 'wiki', 'Cosmic Crush', 'Cosmic Crush', CURRENT_TIMESTAMP, 0),
    ('wiki:Counter Pulse', 'wiki', 'Counter Pulse', 'Counter Pulse', CURRENT_TIMESTAMP, 0),
    ('wiki:Credit Cache', 'wiki', 'Credit Cache', 'Credit Cache', CURRENT_TIMESTAMP, 0),
    ('wiki:Credits', 'wiki', 'Credits', 'Credits', CURRENT_TIMESTAMP, 0),
    ('wiki:Creeping Terrify', 'wiki', 'Creeping Terrify', 'Creeping Terrify', CURRENT_TIMESTAMP, 0),
    ('wiki:Critical', 'wiki', 'Critical', 'Critical', CURRENT_TIMESTAMP, 0),
    ('wiki:Critical Hit', 'wiki', 'Critical Hit', 'Critical Hit', CURRENT_TIMESTAMP, 0),
    ('wiki:Crossfire', 'wiki', 'Crossfire', 'Crossfire', CURRENT_TIMESTAMP, 0),
    ('wiki:Crowd Control', 'wiki', 'Crowd Control', 'Crowd Control', CURRENT_TIMESTAMP, 0),
    ('wiki:Cyngas', 'wiki', 'Cyngas', 'Cyngas', CURRENT_TIMESTAMP, 0),
    ('wiki:Cyte-09/Main', 'wiki', 'Cyte-09/Main', 'Cyte-09/Main', CURRENT_TIMESTAMP, 0),
    ('wiki:Dagath/Main', 'wiki', 'Dagath/Main', 'Dagath/Main', CURRENT_TIMESTAMP, 0),
    ('wiki:Daily Tribute', 'wiki', 'Daily Tribute', 'Daily Tribute', CURRENT_TIMESTAMP, 0),
    ('wiki:Dakra Prime', 'wiki', 'Dakra Prime', 'Dakra Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Damage', 'wiki', 'Damage', 'Damage', CURRENT_TIMESTAMP, 0),
    ('wiki:Damage 2.0', 'wiki', 'Damage 2.0', 'Damage 2.0', CURRENT_TIMESTAMP, 0),
    ('wiki:Damage 2.0/Flesh', 'wiki', 'Damage 2.0/Flesh', 'Damage 2.0/Flesh', CURRENT_TIMESTAMP, 0),
    ('wiki:Damage/Blast Damage', 'wiki', 'Damage/Blast Damage', 'Damage/Blast Damage', CURRENT_TIMESTAMP, 0),
    ('wiki:Damage/Cold Damage', 'wiki', 'Damage/Cold Damage', 'Damage/Cold Damage', CURRENT_TIMESTAMP, 0),
    ('wiki:Damage/Corrosive Damage', 'wiki', 'Damage/Corrosive Damage', 'Damage/Corrosive Damage', CURRENT_TIMESTAMP, 0),
    ('wiki:Damage/Electricity Damage', 'wiki', 'Damage/Electricity Damage', 'Damage/Electricity Damage', CURRENT_TIMESTAMP, 0),
    ('wiki:Damage Falloff', 'wiki', 'Damage Falloff', 'Damage Falloff', CURRENT_TIMESTAMP, 0),
    ('wiki:Damage/Gas Damage', 'wiki', 'Damage/Gas Damage', 'Damage/Gas Damage', CURRENT_TIMESTAMP, 0),
    ('wiki:Damage/Heat Damage', 'wiki', 'Damage/Heat Damage', 'Damage/Heat Damage', CURRENT_TIMESTAMP, 0),
    ('wiki:Damage/Hit Points', 'wiki', 'Damage/Hit Points', 'Damage/Hit Points', CURRENT_TIMESTAMP, 0),
    ('wiki:Damage/Impact Damage', 'wiki', 'Damage/Impact Damage', 'Damage/Impact Damage', CURRENT_TIMESTAMP, 0),
    ('wiki:Damage/Infested', 'wiki', 'Damage/Infested', 'Damage/Infested', CURRENT_TIMESTAMP, 0),
    ('wiki:Damage/Magnetic Damage', 'wiki', 'Damage/Magnetic Damage', 'Damage/Magnetic Damage', CURRENT_TIMESTAMP, 0),
    ('wiki:Damage/Object', 'wiki', 'Damage/Object', 'Damage/Object', CURRENT_TIMESTAMP, 0),
    ('wiki:Damage/Puncture Damage', 'wiki', 'Damage/Puncture Damage', 'Damage/Puncture Damage', CURRENT_TIMESTAMP, 0),
    ('wiki:Damage Quantization', 'wiki', 'Damage Quantization', 'Damage Quantization', CURRENT_TIMESTAMP, 0),
    ('wiki:Damage/Radiation Damage', 'wiki', 'Damage/Radiation Damage', 'Damage/Radiation Damage', CURRENT_TIMESTAMP, 0),
    ('wiki:Damage Reduction', 'wiki', 'Damage Reduction', 'Damage Reduction', CURRENT_TIMESTAMP, 0),
    ('wiki:Damage/Scaldra', 'wiki', 'Damage/Scaldra', 'Damage/Scaldra', CURRENT_TIMESTAMP, 0),
    ('wiki:Damage/Slash Damage', 'wiki', 'Damage/Slash Damage', 'Damage/Slash Damage', CURRENT_TIMESTAMP, 0),
    ('wiki:Damage/Tau Damage', 'wiki', 'Damage/Tau Damage', 'Damage/Tau Damage', CURRENT_TIMESTAMP, 0),
    ('wiki:Damage/Techrot', 'wiki', 'Damage/Techrot', 'Damage/Techrot', CURRENT_TIMESTAMP, 0),
    ('wiki:Damage/Toxin Damage', 'wiki', 'Damage/Toxin Damage', 'Damage/Toxin Damage', CURRENT_TIMESTAMP, 0),
    ('wiki:Damage/True Damage', 'wiki', 'Damage/True Damage', 'Damage/True Damage', CURRENT_TIMESTAMP, 0),
    ('wiki:Damage Type Modifier', 'wiki', 'Damage Type Modifier', 'Damage Type Modifier', CURRENT_TIMESTAMP, 0),
    ('wiki:Damage/Viral Damage', 'wiki', 'Damage/Viral Damage', 'Damage/Viral Damage', CURRENT_TIMESTAMP, 0),
    ('wiki:Damage/Void Damage', 'wiki', 'Damage/Void Damage', 'Damage/Void Damage', CURRENT_TIMESTAMP, 0),
    ('wiki:Dante/Main', 'wiki', 'Dante/Main', 'Dante/Main', CURRENT_TIMESTAMP, 0),
    ('wiki:Dark Propagation', 'wiki', 'Dark Propagation', 'Dark Propagation', CURRENT_TIMESTAMP, 0),
    ('wiki:Dark Refractory', 'wiki', 'Dark Refractory', 'Dark Refractory', CURRENT_TIMESTAMP, 0),
    ('wiki:Dark Sector Reference', 'wiki', 'Dark Sector Reference', 'Dark Sector Reference', CURRENT_TIMESTAMP, 0),
    ('wiki:Dark Sectors', 'wiki', 'Dark Sectors', 'Dark Sectors', CURRENT_TIMESTAMP, 0),
    ('wiki:Davis', 'wiki', 'Davis', 'Davis', CURRENT_TIMESTAMP, 0),
    ('wiki:Dax', 'wiki', 'Dax', 'Dax', CURRENT_TIMESTAMP, 0),
    ('wiki:Deadly Sequence', 'wiki', 'Deadly Sequence', 'Deadly Sequence', CURRENT_TIMESTAMP, 0),
    ('wiki:Death', 'wiki', 'Death', 'Death', CURRENT_TIMESTAMP, 0),
    ('wiki:Death Mark', 'wiki', 'Death Mark', 'Death Mark', CURRENT_TIMESTAMP, 0),
    ('wiki:Debt Collector', 'wiki', 'Debt Collector', 'Debt Collector', CURRENT_TIMESTAMP, 0),
    ('wiki:Deception', 'wiki', 'Deception', 'Deception', CURRENT_TIMESTAMP, 0),
    ('wiki:Deconstructor', 'wiki', 'Deconstructor', 'Deconstructor', CURRENT_TIMESTAMP, 0),
    ('wiki:Decorations/DojoDecorations/Atmospherics', 'wiki', 'Decorations/DojoDecorations/Atmospherics', 'Decorations/DojoDecorations/Atmospherics', CURRENT_TIMESTAMP, 0),
    ('wiki:Decorations/DojoDecorations/Corpus', 'wiki', 'Decorations/DojoDecorations/Corpus', 'Decorations/DojoDecorations/Corpus', CURRENT_TIMESTAMP, 0),
    ('wiki:Decorations/DojoDecorations/Infested', 'wiki', 'Decorations/DojoDecorations/Infested', 'Decorations/DojoDecorations/Infested', CURRENT_TIMESTAMP, 0),
    ('wiki:Decorations/DojoDecorations/Natural', 'wiki', 'Decorations/DojoDecorations/Natural', 'Decorations/DojoDecorations/Natural', CURRENT_TIMESTAMP, 0),
    ('wiki:Decorations/DojoDecorations/Orokin', 'wiki', 'Decorations/DojoDecorations/Orokin', 'Decorations/DojoDecorations/Orokin', CURRENT_TIMESTAMP, 0),
    ('wiki:Decorations/DojoDecorations/Sentient', 'wiki', 'Decorations/DojoDecorations/Sentient', 'Decorations/DojoDecorations/Sentient', CURRENT_TIMESTAMP, 0),
    ('wiki:Decorations/DojoDecorations/Solaris', 'wiki', 'Decorations/DojoDecorations/Solaris', 'Decorations/DojoDecorations/Solaris', CURRENT_TIMESTAMP, 0),
    ('wiki:Decorations/DojoDecorations/Tenno', 'wiki', 'Decorations/DojoDecorations/Tenno', 'Decorations/DojoDecorations/Tenno', CURRENT_TIMESTAMP, 0),
    ('wiki:Deep Archimedea', 'wiki', 'Deep Archimedea', 'Deep Archimedea', CURRENT_TIMESTAMP, 0),
    ('wiki:Defection', 'wiki', 'Defection', 'Defection', CURRENT_TIMESTAMP, 0),
    ('wiki:Defense', 'wiki', 'Defense', 'Defense', CURRENT_TIMESTAMP, 0),
    ('wiki:Deimos', 'wiki', 'Deimos', 'Deimos', CURRENT_TIMESTAMP, 0),
    ('wiki:Desiccation''s Curse', 'wiki', 'Desiccation''s Curse', 'Desiccation''s Curse', CURRENT_TIMESTAMP, 0),
    ('wiki:Despoil', 'wiki', 'Despoil', 'Despoil', CURRENT_TIMESTAMP, 0),
    ('wiki:Destreza Prime', 'wiki', 'Destreza Prime', 'Destreza Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Dethcube/Media', 'wiki', 'Dethcube/Media', 'Dethcube/Media', CURRENT_TIMESTAMP, 0),
    ('wiki:Dethcube Prime', 'wiki', 'Dethcube Prime', 'Dethcube Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Detonite Ampule', 'wiki', 'Detonite Ampule', 'Detonite Ampule', CURRENT_TIMESTAMP, 0),
    ('wiki:Development Team', 'wiki', 'Development Team', 'Development Team', CURRENT_TIMESTAMP, 0),
    ('wiki:Devstream 09', 'wiki', 'Devstream 09', 'Devstream 09', CURRENT_TIMESTAMP, 0),
    ('wiki:Devstream 11', 'wiki', 'Devstream 11', 'Devstream 11', CURRENT_TIMESTAMP, 0),
    ('wiki:Devstream 12', 'wiki', 'Devstream 12', 'Devstream 12', CURRENT_TIMESTAMP, 0),
    ('wiki:Devstream 13', 'wiki', 'Devstream 13', 'Devstream 13', CURRENT_TIMESTAMP, 0),
    ('wiki:Devstream 131', 'wiki', 'Devstream 131', 'Devstream 131', CURRENT_TIMESTAMP, 0),
    ('wiki:Devstream 153', 'wiki', 'Devstream 153', 'Devstream 153', CURRENT_TIMESTAMP, 0),
    ('wiki:Devstream 82', 'wiki', 'Devstream 82', 'Devstream 82', CURRENT_TIMESTAMP, 0),
    ('wiki:Devstream 85', 'wiki', 'Devstream 85', 'Devstream 85', CURRENT_TIMESTAMP, 0),
    ('wiki:Devstream 92', 'wiki', 'Devstream 92', 'Devstream 92', CURRENT_TIMESTAMP, 0),
    ('wiki:Devstream 98', 'wiki', 'Devstream 98', 'Devstream 98', CURRENT_TIMESTAMP, 0),
    ('wiki:Dex', 'wiki', 'Dex', 'Dex', CURRENT_TIMESTAMP, 0),
    ('wiki:Dex侍刃', 'wiki', 'Dex侍刃', 'Dex侍刃', CURRENT_TIMESTAMP, 0),
    ('wiki:Dex妖精', 'wiki', 'Dex妖精', 'Dex妖精', CURRENT_TIMESTAMP, 0),
    ('wiki:Dex妖精Prime', 'wiki', 'Dex妖精Prime', 'Dex妖精Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Dex达克拉双剑', 'wiki', 'Dex达克拉双剑', 'Dex达克拉双剑', CURRENT_TIMESTAMP, 0),
    ('wiki:Disarm', 'wiki', 'Disarm', 'Disarm', CURRENT_TIMESTAMP, 0),
    ('wiki:Discharge', 'wiki', 'Discharge', 'Discharge', CURRENT_TIMESTAMP, 0),
    ('wiki:Discipline''s Merit', 'wiki', 'Discipline''s Merit', 'Discipline''s Merit', CURRENT_TIMESTAMP, 0),
    ('wiki:Disruption', 'wiki', 'Disruption', 'Disruption', CURRENT_TIMESTAMP, 0),
    ('wiki:Distilling Extractor', 'wiki', 'Distilling Extractor', 'Distilling Extractor', CURRENT_TIMESTAMP, 0),
    ('wiki:Diwata', 'wiki', 'Diwata', 'Diwata', CURRENT_TIMESTAMP, 0),
    ('wiki:Djinn', 'wiki', 'Djinn', 'Djinn', CURRENT_TIMESTAMP, 0),
    ('wiki:DNA稳定剂套装', 'wiki', 'DNA稳定剂套装', 'DNA稳定剂套装', CURRENT_TIMESTAMP, 0),
    ('wiki:Domestik Verv Drone', 'wiki', 'Domestik Verv Drone', 'Domestik Verv Drone', CURRENT_TIMESTAMP, 0),
    ('wiki:Dreamer''s Wrath', 'wiki', 'Dreamer''s Wrath', 'Dreamer''s Wrath', CURRENT_TIMESTAMP, 0),
    ('wiki:Drop Tables', 'wiki', 'Drop Tables', 'Drop Tables', CURRENT_TIMESTAMP, 0),
    ('wiki:Drusus', 'wiki', 'Drusus', 'Drusus', CURRENT_TIMESTAMP, 0),
    ('wiki:Dual Ether', 'wiki', 'Dual Ether', 'Dual Ether', CURRENT_TIMESTAMP, 0),
    ('wiki:Dual Kamas Prime', 'wiki', 'Dual Kamas Prime', 'Dual Kamas Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Dual Keres Prime', 'wiki', 'Dual Keres Prime', 'Dual Keres Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Ducats/Prices', 'wiki', 'Ducats/Prices', 'Ducats/Prices', CURRENT_TIMESTAMP, 0),
    ('wiki:Duel', 'wiki', 'Duel', 'Duel', CURRENT_TIMESTAMP, 0),
    ('wiki:Duviri', 'wiki', 'Duviri', 'Duviri', CURRENT_TIMESTAMP, 0),
    ('wiki:Earth', 'wiki', 'Earth', 'Earth', CURRENT_TIMESTAMP, 0),
    ('wiki:Earth Proxima', 'wiki', 'Earth Proxima', 'Earth Proxima', CURRENT_TIMESTAMP, 0),
    ('wiki:EE.log', 'wiki', 'EE.log', 'EE.log', CURRENT_TIMESTAMP, 0),
    ('wiki:Electric Shield', 'wiki', 'Electric Shield', 'Electric Shield', CURRENT_TIMESTAMP, 0),
    ('wiki:Electrified Barrel', 'wiki', 'Electrified Barrel', 'Electrified Barrel', CURRENT_TIMESTAMP, 0),
    ('wiki:Elemental Sandstorm', 'wiki', 'Elemental Sandstorm', 'Elemental Sandstorm', CURRENT_TIMESTAMP, 0),
    ('wiki:Ember/Main', 'wiki', 'Ember/Main', 'Ember/Main', CURRENT_TIMESTAMP, 0),
    ('wiki:Ember Pyraxis Collection', 'wiki', 'Ember Pyraxis Collection', 'Ember Pyraxis Collection', CURRENT_TIMESTAMP, 0),
    ('wiki:Ember Pyraxis Skin', 'wiki', 'Ember Pyraxis Skin', 'Ember Pyraxis Skin', CURRENT_TIMESTAMP, 0),
    ('wiki:Emerald Archon Shard', 'wiki', 'Emerald Archon Shard', 'Emerald Archon Shard', CURRENT_TIMESTAMP, 0),
    ('wiki:Empowered Quiver', 'wiki', 'Empowered Quiver', 'Empowered Quiver', CURRENT_TIMESTAMP, 0),
    ('wiki:Empyrean', 'wiki', 'Empyrean', 'Empyrean', CURRENT_TIMESTAMP, 0),
    ('wiki:Endo', 'wiki', 'Endo', 'Endo', CURRENT_TIMESTAMP, 0),
    ('wiki:Enemy Behavior', 'wiki', 'Enemy Behavior', 'Enemy Behavior', CURRENT_TIMESTAMP, 0),
    ('wiki:Enemy Body Parts', 'wiki', 'Enemy Body Parts', 'Enemy Body Parts', CURRENT_TIMESTAMP, 0),
    ('wiki:Enemy Level Scaling', 'wiki', 'Enemy Level Scaling', 'Enemy Level Scaling', CURRENT_TIMESTAMP, 0),
    ('wiki:Energy', 'wiki', 'Energy', 'Energy', CURRENT_TIMESTAMP, 0),
    ('wiki:Enraged', 'wiki', 'Enraged', 'Enraged', CURRENT_TIMESTAMP, 0),
    ('wiki:Entrati', 'wiki', 'Entrati', 'Entrati', CURRENT_TIMESTAMP, 0),
    ('wiki:Environmental Hazards', 'wiki', 'Environmental Hazards', 'Environmental Hazards', CURRENT_TIMESTAMP, 0),
    ('wiki:Equinox/Main', 'wiki', 'Equinox/Main', 'Equinox/Main', CURRENT_TIMESTAMP, 0),
    ('wiki:Equinox悖异外观', 'wiki', 'Equinox悖异外观', 'Equinox悖异外观', CURRENT_TIMESTAMP, 0),
    ('wiki:Equinox悖异组合包', 'wiki', 'Equinox悖异组合包', 'Equinox悖异组合包', CURRENT_TIMESTAMP, 0),
    ('wiki:Eris', 'wiki', 'Eris', 'Eris', CURRENT_TIMESTAMP, 0),
    ('wiki:Eternal War', 'wiki', 'Eternal War', 'Eternal War', CURRENT_TIMESTAMP, 0),
    ('wiki:Eudico/语录', 'wiki', 'Eudico/语录', 'Eudico/语录', CURRENT_TIMESTAMP, 0),
    ('wiki:Euphona Prime', 'wiki', 'Euphona Prime', 'Euphona Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Europa', 'wiki', 'Europa', 'Europa', CURRENT_TIMESTAMP, 0),
    ('wiki:Everlasting Ward', 'wiki', 'Everlasting Ward', 'Everlasting Ward', CURRENT_TIMESTAMP, 0),
    ('wiki:Exalted Weapon', 'wiki', 'Exalted Weapon', 'Exalted Weapon', CURRENT_TIMESTAMP, 0),
    ('wiki:Excalibur/Main', 'wiki', 'Excalibur/Main', 'Excalibur/Main', CURRENT_TIMESTAMP, 0),
    ('wiki:Excalibur Prominence Skin', 'wiki', 'Excalibur Prominence Skin', 'Excalibur Prominence Skin', CURRENT_TIMESTAMP, 0),
    ('wiki:Excavation', 'wiki', 'Excavation', 'Excavation', CURRENT_TIMESTAMP, 0),
    ('wiki:Exilus Weapon Adapter', 'wiki', 'Exilus Weapon Adapter', 'Exilus Weapon Adapter', CURRENT_TIMESTAMP, 0),
    ('wiki:Eximus', 'wiki', 'Eximus', 'Eximus', CURRENT_TIMESTAMP, 0),
    ('wiki:Exterminate', 'wiki', 'Exterminate', 'Exterminate', CURRENT_TIMESTAMP, 0),
    ('wiki:Faceoff', 'wiki', 'Faceoff', 'Faceoff', CURRENT_TIMESTAMP, 0),
    ('wiki:Fang Prime', 'wiki', 'Fang Prime', 'Fang Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Fergolyte', 'wiki', 'Fergolyte', 'Fergolyte', CURRENT_TIMESTAMP, 0),
    ('wiki:Ferrite', 'wiki', 'Ferrite', 'Ferrite', CURRENT_TIMESTAMP, 0),
    ('wiki:Filigree Prime Liset Decoration', 'wiki', 'Filigree Prime Liset Decoration', 'Filigree Prime Liset Decoration', CURRENT_TIMESTAMP, 0),
    ('wiki:Fireball', 'wiki', 'Fireball', 'Fireball', CURRENT_TIMESTAMP, 0),
    ('wiki:Fire Baton', 'wiki', 'Fire Baton', 'Fire Baton', CURRENT_TIMESTAMP, 0),
    ('wiki:Fire Blast (Ruk)', 'wiki', 'Fire Blast (Ruk)', 'Fire Blast (Ruk)', CURRENT_TIMESTAMP, 0),
    ('wiki:Fire Rate', 'wiki', 'Fire Rate', 'Fire Rate', CURRENT_TIMESTAMP, 0),
    ('wiki:Fishing', 'wiki', 'Fishing', 'Fishing', CURRENT_TIMESTAMP, 0),
    ('wiki:Flux Rifle', 'wiki', 'Flux Rifle', 'Flux Rifle', CURRENT_TIMESTAMP, 0),
    ('wiki:Focus', 'wiki', 'Focus', 'Focus', CURRENT_TIMESTAMP, 0),
    ('wiki:Focus 3.0', 'wiki', 'Focus 3.0', 'Focus 3.0', CURRENT_TIMESTAMP, 0),
    ('wiki:Focus 3.0/Madurai', 'wiki', 'Focus 3.0/Madurai', 'Focus 3.0/Madurai', CURRENT_TIMESTAMP, 0),
    ('wiki:Focus 3.0/Naramon', 'wiki', 'Focus 3.0/Naramon', 'Focus 3.0/Naramon', CURRENT_TIMESTAMP, 0),
    ('wiki:Focus 3.0/Unairu', 'wiki', 'Focus 3.0/Unairu', 'Focus 3.0/Unairu', CURRENT_TIMESTAMP, 0),
    ('wiki:Focus 3.0/Vazarin', 'wiki', 'Focus 3.0/Vazarin', 'Focus 3.0/Vazarin', CURRENT_TIMESTAMP, 0),
    ('wiki:Focus 3.0/Zenurik', 'wiki', 'Focus 3.0/Zenurik', 'Focus 3.0/Zenurik', CURRENT_TIMESTAMP, 0),
    ('wiki:Follie''s Hunt', 'wiki', 'Follie''s Hunt', 'Follie''s Hunt', CURRENT_TIMESTAMP, 0),
    ('wiki:Follie的狩猎', 'wiki', 'Follie的狩猎', 'Follie的狩猎', CURRENT_TIMESTAMP, 0),
    ('wiki:Forma', 'wiki', 'Forma', 'Forma', CURRENT_TIMESTAMP, 0),
    ('wiki:Fortuna', 'wiki', 'Fortuna', 'Fortuna', CURRENT_TIMESTAMP, 0),
    ('wiki:Founders', 'wiki', 'Founders', 'Founders', CURRENT_TIMESTAMP, 0),
    ('wiki:Foundry', 'wiki', 'Foundry', 'Foundry', CURRENT_TIMESTAMP, 0),
    ('wiki:Fracturing Crush', 'wiki', 'Fracturing Crush', 'Fracturing Crush', CURRENT_TIMESTAMP, 0),
    ('wiki:Fragments', 'wiki', 'Fragments', 'Fragments', CURRENT_TIMESTAMP, 0),
    ('wiki:Fragor Prime', 'wiki', 'Fragor Prime', 'Fragor Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Frame Fighter', 'wiki', 'Frame Fighter', 'Frame Fighter', CURRENT_TIMESTAMP, 0),
    ('wiki:Free Space', 'wiki', 'Free Space', 'Free Space', CURRENT_TIMESTAMP, 0),
    ('wiki:Frohd Bek', 'wiki', 'Frohd Bek', 'Frohd Bek', CURRENT_TIMESTAMP, 0),
    ('wiki:Frost/Main', 'wiki', 'Frost/Main', 'Frost/Main', CURRENT_TIMESTAMP, 0),
    ('wiki:Furax Wraith', 'wiki', 'Furax Wraith', 'Furax Wraith', CURRENT_TIMESTAMP, 0),
    ('wiki:Fusion', 'wiki', 'Fusion', 'Fusion', CURRENT_TIMESTAMP, 0),
    ('wiki:Galatine Prime', 'wiki', 'Galatine Prime', 'Galatine Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Gallium', 'wiki', 'Gallium', 'Gallium', CURRENT_TIMESTAMP, 0),
    ('wiki:Game Modes', 'wiki', 'Game Modes', 'Game Modes', CURRENT_TIMESTAMP, 0),
    ('wiki:Gara/Main', 'wiki', 'Gara/Main', 'Gara/Main', CURRENT_TIMESTAMP, 0),
    ('wiki:Garuda/Main', 'wiki', 'Garuda/Main', 'Garuda/Main', CURRENT_TIMESTAMP, 0),
    ('wiki:Garuda Talons', 'wiki', 'Garuda Talons', 'Garuda Talons', CURRENT_TIMESTAMP, 0),
    ('wiki:Garuda之爪', 'wiki', 'Garuda之爪', 'Garuda之爪', CURRENT_TIMESTAMP, 0),
    ('wiki:Garuda之爪Prime', 'wiki', 'Garuda之爪Prime', 'Garuda之爪Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Gauss/Main', 'wiki', 'Gauss/Main', 'Gauss/Main', CURRENT_TIMESTAMP, 0),
    ('wiki:Genetic Code Template', 'wiki', 'Genetic Code Template', 'Genetic Code Template', CURRENT_TIMESTAMP, 0),
    ('wiki:Gift from the Lotus', 'wiki', 'Gift from the Lotus', 'Gift from the Lotus', CURRENT_TIMESTAMP, 0),
    ('wiki:Glacik指挥官', 'wiki', 'Glacik指挥官', 'Glacik指挥官', CURRENT_TIMESTAMP, 0),
    ('wiki:Glaive Prime', 'wiki', 'Glaive Prime', 'Glaive Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Gram Prime', 'wiki', 'Gram Prime', 'Gram Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Granum Void', 'wiki', 'Granum Void', 'Granum Void', CURRENT_TIMESTAMP, 0),
    ('wiki:Greedy Pull', 'wiki', 'Greedy Pull', 'Greedy Pull', CURRENT_TIMESTAMP, 0),
    ('wiki:Grendel/Main', 'wiki', 'Grendel/Main', 'Grendel/Main', CURRENT_TIMESTAMP, 0),
    ('wiki:Grineer', 'wiki', 'Grineer', 'Grineer', CURRENT_TIMESTAMP, 0),
    ('wiki:Grineer丛林', 'wiki', 'Grineer丛林', 'Grineer丛林', CURRENT_TIMESTAMP, 0),
    ('wiki:Grineer女皇', 'wiki', 'Grineer女皇', 'Grineer女皇', CURRENT_TIMESTAMP, 0),
    ('wiki:Grineer小行星', 'wiki', 'Grineer小行星', 'Grineer小行星', CURRENT_TIMESTAMP, 0),
    ('wiki:Grineer巨舰', 'wiki', 'Grineer巨舰', 'Grineer巨舰', CURRENT_TIMESTAMP, 0),
    ('wiki:Grineer深海研究所', 'wiki', 'Grineer深海研究所', 'Grineer深海研究所', CURRENT_TIMESTAMP, 0),
    ('wiki:Grineer的猛攻', 'wiki', 'Grineer的猛攻', 'Grineer的猛攻', CURRENT_TIMESTAMP, 0),
    ('wiki:Grineer船坞', 'wiki', 'Grineer船坞', 'Grineer船坞', CURRENT_TIMESTAMP, 0),
    ('wiki:Grineer营地', 'wiki', 'Grineer营地', 'Grineer营地', CURRENT_TIMESTAMP, 0),
    ('wiki:Grineer语', 'wiki', 'Grineer语', 'Grineer语', CURRENT_TIMESTAMP, 0),
    ('wiki:Grineer/语录', 'wiki', 'Grineer/语录', 'Grineer/语录', CURRENT_TIMESTAMP, 0),
    ('wiki:Grinlok', 'wiki', 'Grinlok', 'Grinlok', CURRENT_TIMESTAMP, 0),
    ('wiki:Guandao Prime', 'wiki', 'Guandao Prime', 'Guandao Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Guardian Armor', 'wiki', 'Guardian Armor', 'Guardian Armor', CURRENT_TIMESTAMP, 0),
    ('wiki:Guided Effigy', 'wiki', 'Guided Effigy', 'Guided Effigy', CURRENT_TIMESTAMP, 0),
    ('wiki:Gyre/Main', 'wiki', 'Gyre/Main', 'Gyre/Main', CURRENT_TIMESTAMP, 0),
    ('wiki:Gyro', 'wiki', 'Gyro', 'Gyro', CURRENT_TIMESTAMP, 0),
    ('wiki:H-04艾弗旺坦克', 'wiki', 'H-04艾弗旺坦克', 'H-04艾弗旺坦克', CURRENT_TIMESTAMP, 0),
    ('wiki:H-09艾弗旺坦克', 'wiki', 'H-09艾弗旺坦克', 'H-09艾弗旺坦克', CURRENT_TIMESTAMP, 0),
    ('wiki:Hacking', 'wiki', 'Hacking', 'Hacking', CURRENT_TIMESTAMP, 0),
    ('wiki:Happy Zephyr', 'wiki', 'Happy Zephyr', 'Happy Zephyr', CURRENT_TIMESTAMP, 0),
    ('wiki:Heads-Up Display', 'wiki', 'Heads-Up Display', 'Heads-Up Display', CURRENT_TIMESTAMP, 0),
    ('wiki:Health', 'wiki', 'Health', 'Health', CURRENT_TIMESTAMP, 0),
    ('wiki:Heat Damage', 'wiki', 'Heat Damage', 'Heat Damage', CURRENT_TIMESTAMP, 0),
    ('wiki:Heist', 'wiki', 'Heist', 'Heist', CURRENT_TIMESTAMP, 0),
    ('wiki:Helios', 'wiki', 'Helios', 'Helios', CURRENT_TIMESTAMP, 0),
    ('wiki:Helios/Media', 'wiki', 'Helios/Media', 'Helios/Media', CURRENT_TIMESTAMP, 0),
    ('wiki:Helios Prime', 'wiki', 'Helios Prime', 'Helios Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Hell-Scrub', 'wiki', 'Hell-Scrub', 'Hell-Scrub', CURRENT_TIMESTAMP, 0),
    ('wiki:Helminth', 'wiki', 'Helminth', 'Helminth', CURRENT_TIMESTAMP, 0),
    ('wiki:Helminth/Quotes', 'wiki', 'Helminth/Quotes', 'Helminth/Quotes', CURRENT_TIMESTAMP, 0),
    ('wiki:Helminth/Unique Abilities', 'wiki', 'Helminth/Unique Abilities', 'Helminth/Unique Abilities', CURRENT_TIMESTAMP, 0),
    ('wiki:Helminth/Vacuum Abilities', 'wiki', 'Helminth/Vacuum Abilities', 'Helminth/Vacuum Abilities', CURRENT_TIMESTAMP, 0),
    ('wiki:Helminth利爪', 'wiki', 'Helminth利爪', 'Helminth利爪', CURRENT_TIMESTAMP, 0),
    ('wiki:Helminth狩猎', 'wiki', 'Helminth狩猎', 'Helminth狩猎', CURRENT_TIMESTAMP, 0),
    ('wiki:Helminth疾冲者', 'wiki', 'Helminth疾冲者', 'Helminth疾冲者', CURRENT_TIMESTAMP, 0),
    ('wiki:Hijack', 'wiki', 'Hijack', 'Hijack', CURRENT_TIMESTAMP, 0),
    ('wiki:Hildryn阿苏伦头盔', 'wiki', 'Hildryn阿苏伦头盔', 'Hildryn阿苏伦头盔', CURRENT_TIMESTAMP, 0),
    ('wiki:Hits Mechanism', 'wiki', 'Hits Mechanism', 'Hits Mechanism', CURRENT_TIMESTAMP, 0),
    ('wiki:Hive Sabotage', 'wiki', 'Hive Sabotage', 'Hive Sabotage', CURRENT_TIMESTAMP, 0),
    ('wiki:Holdfasts', 'wiki', 'Holdfasts', 'Holdfasts', CURRENT_TIMESTAMP, 0),
    ('wiki:Host Migration', 'wiki', 'Host Migration', 'Host Migration', CURRENT_TIMESTAMP, 0),
    ('wiki:Hound (Companion)', 'wiki', 'Hound (Companion)', 'Hound (Companion)', CURRENT_TIMESTAMP, 0),
    ('wiki:Html:MathJax', 'wiki', 'Html:MathJax', 'Html:MathJax', CURRENT_TIMESTAMP, 0),
    ('wiki:Html:MathJax3', 'wiki', 'Html:MathJax3', 'Html:MathJax3', CURRENT_TIMESTAMP, 0),
    ('wiki:Html:MathJax3/doc', 'wiki', 'Html:MathJax3/doc', 'Html:MathJax3/doc', CURRENT_TIMESTAMP, 0),
    ('wiki:Html:MathJax/doc', 'wiki', 'Html:MathJax/doc', 'Html:MathJax/doc', CURRENT_TIMESTAMP, 0),
    ('wiki:Hunhow', 'wiki', 'Hunhow', 'Hunhow', CURRENT_TIMESTAMP, 0),
    ('wiki:Hunhow（原声带）', 'wiki', 'Hunhow（原声带）', 'Hunhow（原声带）', CURRENT_TIMESTAMP, 0),
    ('wiki:Hysterical Assault', 'wiki', 'Hysterical Assault', 'Hysterical Assault', CURRENT_TIMESTAMP, 0),
    ('wiki:Höllvania', 'wiki', 'Höllvania', 'Höllvania', CURRENT_TIMESTAMP, 0),
    ('wiki:Idle Animations', 'wiki', 'Idle Animations', 'Idle Animations', CURRENT_TIMESTAMP, 0),
    ('wiki:Ignis', 'wiki', 'Ignis', 'Ignis', CURRENT_TIMESTAMP, 0),
    ('wiki:Impair', 'wiki', 'Impair', 'Impair', CURRENT_TIMESTAMP, 0),
    ('wiki:Inactivity Penalty', 'wiki', 'Inactivity Penalty', 'Inactivity Penalty', CURRENT_TIMESTAMP, 0),
    ('wiki:Infestation', 'wiki', 'Infestation', 'Infestation', CURRENT_TIMESTAMP, 0),
    ('wiki:Infested', 'wiki', 'Infested', 'Infested', CURRENT_TIMESTAMP, 0),
    ('wiki:Infested Salvage', 'wiki', 'Infested Salvage', 'Infested Salvage', CURRENT_TIMESTAMP, 0),
    ('wiki:Infested肿瘤', 'wiki', 'Infested肿瘤', 'Infested肿瘤', CURRENT_TIMESTAMP, 0),
    ('wiki:Infested资源回收', 'wiki', 'Infested资源回收', 'Infested资源回收', CURRENT_TIMESTAMP, 0),
    ('wiki:Infested飞船（Archwing）', 'wiki', 'Infested飞船（Archwing）', 'Infested飞船（Archwing）', CURRENT_TIMESTAMP, 0),
    ('wiki:Infiltrate', 'wiki', 'Infiltrate', 'Infiltrate', CURRENT_TIMESTAMP, 0),
    ('wiki:Innodem', 'wiki', 'Innodem', 'Innodem', CURRENT_TIMESTAMP, 0),
    ('wiki:Insatiable', 'wiki', 'Insatiable', 'Insatiable', CURRENT_TIMESTAMP, 0),
    ('wiki:Intehb博士', 'wiki', 'Intehb博士', 'Intehb博士', CURRENT_TIMESTAMP, 0),
    ('wiki:Interception', 'wiki', 'Interception', 'Interception', CURRENT_TIMESTAMP, 0),
    ('wiki:Intrinsics', 'wiki', 'Intrinsics', 'Intrinsics', CURRENT_TIMESTAMP, 0),
    ('wiki:Invasion', 'wiki', 'Invasion', 'Invasion', CURRENT_TIMESTAMP, 0),
    ('wiki:Invisible', 'wiki', 'Invisible', 'Invisible', CURRENT_TIMESTAMP, 0),
    ('wiki:Invulnerability', 'wiki', 'Invulnerability', 'Invulnerability', CURRENT_TIMESTAMP, 0),
    ('wiki:Ironclad Charge', 'wiki', 'Ironclad Charge', 'Ironclad Charge', CURRENT_TIMESTAMP, 0),
    ('wiki:Iron Shrapnel', 'wiki', 'Iron Shrapnel', 'Iron Shrapnel', CURRENT_TIMESTAMP, 0),
    ('wiki:Iron Skin', 'wiki', 'Iron Skin', 'Iron Skin', CURRENT_TIMESTAMP, 0),
    ('wiki:Isaah', 'wiki', 'Isaah', 'Isaah', CURRENT_TIMESTAMP, 0),
    ('wiki:Isleweaver', 'wiki', 'Isleweaver', 'Isleweaver', CURRENT_TIMESTAMP, 0),
    ('wiki:Isolation Vault', 'wiki', 'Isolation Vault', 'Isolation Vault', CURRENT_TIMESTAMP, 0),
    ('wiki:Itzal', 'wiki', 'Itzal', 'Itzal', CURRENT_TIMESTAMP, 0),
    ('wiki:J3-Golem', 'wiki', 'J3-Golem', 'J3-Golem', CURRENT_TIMESTAMP, 0),
    ('wiki:Jordas的审判', 'wiki', 'Jordas的审判', 'Jordas的审判', CURRENT_TIMESTAMP, 0),
    ('wiki:Juggernaut', 'wiki', 'Juggernaut', 'Juggernaut', CURRENT_TIMESTAMP, 0),
    ('wiki:Junction', 'wiki', 'Junction', 'Junction', CURRENT_TIMESTAMP, 0),
    ('wiki:Jupiter', 'wiki', 'Jupiter', 'Jupiter', CURRENT_TIMESTAMP, 0),
    ('wiki:Kahl''s Garrison', 'wiki', 'Kahl''s Garrison', 'Kahl''s Garrison', CURRENT_TIMESTAMP, 0),
    ('wiki:Kaleen', 'wiki', 'Kaleen', 'Kaleen', CURRENT_TIMESTAMP, 0),
    ('wiki:Karyst Prime', 'wiki', 'Karyst Prime', 'Karyst Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Kavasa Prime', 'wiki', 'Kavasa Prime', 'Kavasa Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Kavasa Prime Collar', 'wiki', 'Kavasa Prime Collar', 'Kavasa Prime Collar', CURRENT_TIMESTAMP, 0),
    ('wiki:Kavat', 'wiki', 'Kavat', 'Kavat', CURRENT_TIMESTAMP, 0),
    ('wiki:K-Drive', 'wiki', 'K-Drive', 'K-Drive', CURRENT_TIMESTAMP, 0),
    ('wiki:Kenga', 'wiki', 'Kenga', 'Kenga', CURRENT_TIMESTAMP, 0),
    ('wiki:Kexat', 'wiki', 'Kexat', 'Kexat', CURRENT_TIMESTAMP, 0),
    ('wiki:Key Bindings', 'wiki', 'Key Bindings', 'Key Bindings', CURRENT_TIMESTAMP, 0),
    ('wiki:Keylist', 'wiki', 'Keylist', 'Keylist', CURRENT_TIMESTAMP, 0),
    ('wiki:Khora漆花组合包', 'wiki', 'Khora漆花组合包', 'Khora漆花组合包', CURRENT_TIMESTAMP, 0),
    ('wiki:Kitgun', 'wiki', 'Kitgun', 'Kitgun', CURRENT_TIMESTAMP, 0),
    ('wiki:Knockdown', 'wiki', 'Knockdown', 'Knockdown', CURRENT_TIMESTAMP, 0),
    ('wiki:Kogake', 'wiki', 'Kogake', 'Kogake', CURRENT_TIMESTAMP, 0),
    ('wiki:Kogake Prime', 'wiki', 'Kogake Prime', 'Kogake Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Kronen Prime', 'wiki', 'Kronen Prime', 'Kronen Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Kuaka', 'wiki', 'Kuaka', 'Kuaka', CURRENT_TIMESTAMP, 0),
    ('wiki:Kubrow', 'wiki', 'Kubrow', 'Kubrow', CURRENT_TIMESTAMP, 0),
    ('wiki:Kullervo (Boss)', 'wiki', 'Kullervo (Boss)', 'Kullervo (Boss)', CURRENT_TIMESTAMP, 0),
    ('wiki:Kullervo的灾刃', 'wiki', 'Kullervo的灾刃', 'Kullervo的灾刃', CURRENT_TIMESTAMP, 0),
    ('wiki:Kuva', 'wiki', 'Kuva', 'Kuva', CURRENT_TIMESTAMP, 0),
    ('wiki:Kuva Fortress', 'wiki', 'Kuva Fortress', 'Kuva Fortress', CURRENT_TIMESTAMP, 0),
    ('wiki:Kuva Lich', 'wiki', 'Kuva Lich', 'Kuva Lich', CURRENT_TIMESTAMP, 0),
    ('wiki:Kuva Ogris', 'wiki', 'Kuva Ogris', 'Kuva Ogris', CURRENT_TIMESTAMP, 0),
    ('wiki:Kuva Siphon', 'wiki', 'Kuva Siphon', 'Kuva Siphon', CURRENT_TIMESTAMP, 0),
    ('wiki:K式悬浮板', 'wiki', 'K式悬浮板', 'K式悬浮板', CURRENT_TIMESTAMP, 0),
    ('wiki:Landscape', 'wiki', 'Landscape', 'Landscape', CURRENT_TIMESTAMP, 0),
    ('wiki:Landslide', 'wiki', 'Landslide', 'Landslide', CURRENT_TIMESTAMP, 0),
    ('wiki:Lanka', 'wiki', 'Lanka', 'Lanka', CURRENT_TIMESTAMP, 0),
    ('wiki:Lanx', 'wiki', 'Lanx', 'Lanx', CURRENT_TIMESTAMP, 0),
    ('wiki:Large Team Energy Restore', 'wiki', 'Large Team Energy Restore', 'Large Team Energy Restore', CURRENT_TIMESTAMP, 0),
    ('wiki:Larva', 'wiki', 'Larva', 'Larva', CURRENT_TIMESTAMP, 0),
    ('wiki:Larva Burst', 'wiki', 'Larva Burst', 'Larva Burst', CURRENT_TIMESTAMP, 0),
    ('wiki:Laser Rifle', 'wiki', 'Laser Rifle', 'Laser Rifle', CURRENT_TIMESTAMP, 0),
    ('wiki:Latron Prime', 'wiki', 'Latron Prime', 'Latron Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Lavan学派', 'wiki', 'Lavan学派', 'Lavan学派', CURRENT_TIMESTAMP, 0),
    ('wiki:Lavos/Main', 'wiki', 'Lavos/Main', 'Lavos/Main', CURRENT_TIMESTAMP, 0),
    ('wiki:Lavos明智头盔', 'wiki', 'Lavos明智头盔', 'Lavos明智头盔', CURRENT_TIMESTAMP, 0),
    ('wiki:Lech Kril中尉', 'wiki', 'Lech Kril中尉', 'Lech Kril中尉', CURRENT_TIMESTAMP, 0),
    ('wiki:Legacyte Harvest', 'wiki', 'Legacyte Harvest', 'Legacyte Harvest', CURRENT_TIMESTAMP, 0),
    ('wiki:Legs', 'wiki', 'Legs', 'Legs', CURRENT_TIMESTAMP, 0),
    ('wiki:Lektro指挥官', 'wiki', 'Lektro指挥官', 'Lektro指挥官', CURRENT_TIMESTAMP, 0),
    ('wiki:Leverian', 'wiki', 'Leverian', 'Leverian', CURRENT_TIMESTAMP, 0),
    ('wiki:Lex Prime', 'wiki', 'Lex Prime', 'Lex Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Lifted', 'wiki', 'Lifted', 'Lifted', CURRENT_TIMESTAMP, 0),
    ('wiki:Liset', 'wiki', 'Liset', 'Liset', CURRENT_TIMESTAMP, 0),
    ('wiki:Liset 华丽演出外观', 'wiki', 'Liset 华丽演出外观', 'Liset 华丽演出外观', CURRENT_TIMESTAMP, 0),
    ('wiki:Little Duck', 'wiki', 'Little Duck', 'Little Duck', CURRENT_TIMESTAMP, 0),
    ('wiki:Loid', 'wiki', 'Loid', 'Loid', CURRENT_TIMESTAMP, 0),
    ('wiki:Loki Verv Skin', 'wiki', 'Loki Verv Skin', 'Loki Verv Skin', CURRENT_TIMESTAMP, 0),
    ('wiki:Lotus', 'wiki', 'Lotus', 'Lotus', CURRENT_TIMESTAMP, 0),
    ('wiki:Lotus的向导', 'wiki', 'Lotus的向导', 'Lotus的向导', CURRENT_TIMESTAMP, 0),
    ('wiki:Lua', 'wiki', 'Lua', 'Lua', CURRENT_TIMESTAMP, 0),
    ('wiki:Ludoplex', 'wiki', 'Ludoplex', 'Ludoplex', CURRENT_TIMESTAMP, 0),
    ('wiki:Lunaro', 'wiki', 'Lunaro', 'Lunaro', CURRENT_TIMESTAMP, 0),
    ('wiki:Mach Crash', 'wiki', 'Mach Crash', 'Mach Crash', CURRENT_TIMESTAMP, 0),
    ('wiki:Magnetized Discharge', 'wiki', 'Magnetized Discharge', 'Magnetized Discharge', CURRENT_TIMESTAMP, 0),
    ('wiki:Mainpage', 'wiki', 'Mainpage', 'Mainpage', CURRENT_TIMESTAMP, 0),
    ('wiki:Maneuvers', 'wiki', 'Maneuvers', 'Maneuvers', CURRENT_TIMESTAMP, 0),
    ('wiki:Mantis', 'wiki', 'Mantis', 'Mantis', CURRENT_TIMESTAMP, 0),
    ('wiki:Market', 'wiki', 'Market', 'Market', CURRENT_TIMESTAMP, 0),
    ('wiki:Market/Equipment', 'wiki', 'Market/Equipment', 'Market/Equipment', CURRENT_TIMESTAMP, 0),
    ('wiki:Market/Warframes', 'wiki', 'Market/Warframes', 'Market/Warframes', CURRENT_TIMESTAMP, 0),
    ('wiki:Market/Weapons', 'wiki', 'Market/Weapons', 'Market/Weapons', CURRENT_TIMESTAMP, 0),
    ('wiki:Maroo''s Bazaar', 'wiki', 'Maroo''s Bazaar', 'Maroo''s Bazaar', CURRENT_TIMESTAMP, 0),
    ('wiki:Maroo的市集', 'wiki', 'Maroo的市集', 'Maroo的市集', CURRENT_TIMESTAMP, 0),
    ('wiki:Mars', 'wiki', 'Mars', 'Mars', CURRENT_TIMESTAMP, 0),
    ('wiki:Master''s Edge', 'wiki', 'Master''s Edge', 'Master''s Edge', CURRENT_TIMESTAMP, 0),
    ('wiki:Mastery Rank', 'wiki', 'Mastery Rank', 'Mastery Rank', CURRENT_TIMESTAMP, 0),
    ('wiki:Maximization', 'wiki', 'Maximization', 'Maximization', CURRENT_TIMESTAMP, 0),
    ('wiki:Melee', 'wiki', 'Melee', 'Melee', CURRENT_TIMESTAMP, 0),
    ('wiki:Mentor''s Legacy', 'wiki', 'Mentor''s Legacy', 'Mentor''s Legacy', CURRENT_TIMESTAMP, 0),
    ('wiki:Mercury', 'wiki', 'Mercury', 'Mercury', CURRENT_TIMESTAMP, 0),
    ('wiki:Mesa/Info', 'wiki', 'Mesa/Info', 'Mesa/Info', CURRENT_TIMESTAMP, 0),
    ('wiki:Mesmer Shield', 'wiki', 'Mesmer Shield', 'Mesmer Shield', CURRENT_TIMESTAMP, 0),
    ('wiki:Microwave', 'wiki', 'Microwave', 'Microwave', CURRENT_TIMESTAMP, 0),
    ('wiki:Mind Control', 'wiki', 'Mind Control', 'Mind Control', CURRENT_TIMESTAMP, 0),
    ('wiki:Mining', 'wiki', 'Mining', 'Mining', CURRENT_TIMESTAMP, 0),
    ('wiki:Mirror Defense', 'wiki', 'Mirror Defense', 'Mirror Defense', CURRENT_TIMESTAMP, 0),
    ('wiki:Mission', 'wiki', 'Mission', 'Mission', CURRENT_TIMESTAMP, 0),
    ('wiki:Missions', 'wiki', 'Missions', 'Missions', CURRENT_TIMESTAMP, 0),
    ('wiki:MK1', 'wiki', 'MK1', 'MK1', CURRENT_TIMESTAMP, 0),
    ('wiki:MK1-布莱顿', 'wiki', 'MK1-布莱顿', 'MK1-布莱顿', CURRENT_TIMESTAMP, 0),
    ('wiki:MK1-帕里斯', 'wiki', 'MK1-帕里斯', 'MK1-帕里斯', CURRENT_TIMESTAMP, 0),
    ('wiki:MK1-弗拉克斯', 'wiki', 'MK1-弗拉克斯', 'MK1-弗拉克斯', CURRENT_TIMESTAMP, 0),
    ('wiki:MK1-斯特朗', 'wiki', 'MK1-斯特朗', 'MK1-斯特朗', CURRENT_TIMESTAMP, 0),
    ('wiki:MK1-玻之武杖', 'wiki', 'MK1-玻之武杖', 'MK1-玻之武杖', CURRENT_TIMESTAMP, 0),
    ('wiki:MOA', 'wiki', 'MOA', 'MOA', CURRENT_TIMESTAMP, 0),
    ('wiki:MOA (Companion)', 'wiki', 'MOA (Companion)', 'MOA (Companion)', CURRENT_TIMESTAMP, 0),
    ('wiki:Mobile Defense', 'wiki', 'Mobile Defense', 'Mobile Defense', CURRENT_TIMESTAMP, 0),
    ('wiki:MOD 2.0/mod列表', 'wiki', 'MOD 2.0/mod列表', 'MOD 2.0/mod列表', CURRENT_TIMESTAMP, 0),
    ('wiki:Model', 'wiki', 'Model', 'Model', CURRENT_TIMESTAMP, 0),
    ('wiki:Mods', 'wiki', 'Mods', 'Mods', CURRENT_TIMESTAMP, 0),
    ('wiki:Mods 1.0', 'wiki', 'Mods 1.0', 'Mods 1.0', CURRENT_TIMESTAMP, 0),
    ('wiki:Mods 2.0', 'wiki', 'Mods 2.0', 'Mods 2.0', CURRENT_TIMESTAMP, 0),
    ('wiki:MOD包', 'wiki', 'MOD包', 'MOD包', CURRENT_TIMESTAMP, 0),
    ('wiki:MOD掉落几率加成', 'wiki', 'MOD掉落几率加成', 'MOD掉落几率加成', CURRENT_TIMESTAMP, 0),
    ('wiki:Movement Speed', 'wiki', 'Movement Speed', 'Movement Speed', CURRENT_TIMESTAMP, 0),
    ('wiki:Multishot', 'wiki', 'Multishot', 'Multishot', CURRENT_TIMESTAMP, 0),
    ('wiki:Murum Vull', 'wiki', 'Murum Vull', 'Murum Vull', CURRENT_TIMESTAMP, 0),
    ('wiki:Mutalist Cernos', 'wiki', 'Mutalist Cernos', 'Mutalist Cernos', CURRENT_TIMESTAMP, 0),
    ('wiki:Mutalist Quanta', 'wiki', 'Mutalist Quanta', 'Mutalist Quanta', CURRENT_TIMESTAMP, 0),
    ('wiki:Mycona Colony', 'wiki', 'Mycona Colony', 'Mycona Colony', CURRENT_TIMESTAMP, 0),
    ('wiki:Myrmidon', 'wiki', 'Myrmidon', 'Myrmidon', CURRENT_TIMESTAMP, 0),
    ('wiki:Nagantaka Prime', 'wiki', 'Nagantaka Prime', 'Nagantaka Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Nami Skyla Prime', 'wiki', 'Nami Skyla Prime', 'Nami Skyla Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Naramon', 'wiki', 'Naramon', 'Naramon', CURRENT_TIMESTAMP, 0),
    ('wiki:Necraloid', 'wiki', 'Necraloid', 'Necraloid', CURRENT_TIMESTAMP, 0),
    ('wiki:Necramech', 'wiki', 'Necramech', 'Necramech', CURRENT_TIMESTAMP, 0),
    ('wiki:Neewa', 'wiki', 'Neewa', 'Neewa', CURRENT_TIMESTAMP, 0),
    ('wiki:Negation Armor', 'wiki', 'Negation Armor', 'Negation Armor', CURRENT_TIMESTAMP, 0),
    ('wiki:Neptune', 'wiki', 'Neptune', 'Neptune', CURRENT_TIMESTAMP, 0),
    ('wiki:Neptune Proxima', 'wiki', 'Neptune Proxima', 'Neptune Proxima', CURRENT_TIMESTAMP, 0),
    ('wiki:Netracell', 'wiki', 'Netracell', 'Netracell', CURRENT_TIMESTAMP, 0),
    ('wiki:Neurodes', 'wiki', 'Neurodes', 'Neurodes', CURRENT_TIMESTAMP, 0),
    ('wiki:New Loka', 'wiki', 'New Loka', 'New Loka', CURRENT_TIMESTAMP, 0),
    ('wiki:Nezha/Equip', 'wiki', 'Nezha/Equip', 'Nezha/Equip', CURRENT_TIMESTAMP, 0),
    ('wiki:Nezha九霄组合包', 'wiki', 'Nezha九霄组合包', 'Nezha九霄组合包', CURRENT_TIMESTAMP, 0),
    ('wiki:Nidus/Media', 'wiki', 'Nidus/Media', 'Nidus/Media', CURRENT_TIMESTAMP, 0),
    ('wiki:Nidus恐惧神组合包', 'wiki', 'Nidus恐惧神组合包', 'Nidus恐惧神组合包', CURRENT_TIMESTAMP, 0),
    ('wiki:Nidus盲鳗头盔', 'wiki', 'Nidus盲鳗头盔', 'Nidus盲鳗头盔', CURRENT_TIMESTAMP, 0),
    ('wiki:Nightcap', 'wiki', 'Nightcap', 'Nightcap', CURRENT_TIMESTAMP, 0),
    ('wiki:Nightmare Mode', 'wiki', 'Nightmare Mode', 'Nightmare Mode', CURRENT_TIMESTAMP, 0),
    ('wiki:Nightwave', 'wiki', 'Nightwave', 'Nightwave', CURRENT_TIMESTAMP, 0),
    ('wiki:Nightwave/Series 3', 'wiki', 'Nightwave/Series 3', 'Nightwave/Series 3', CURRENT_TIMESTAMP, 0),
    ('wiki:Nihil', 'wiki', 'Nihil', 'Nihil', CURRENT_TIMESTAMP, 0),
    ('wiki:Nihil/语录', 'wiki', 'Nihil/语录', 'Nihil/语录', CURRENT_TIMESTAMP, 0),
    ('wiki:Nikana Prime', 'wiki', 'Nikana Prime', 'Nikana Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Ninkondi Prime', 'wiki', 'Ninkondi Prime', 'Ninkondi Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Nitain Extract', 'wiki', 'Nitain Extract', 'Nitain Extract', CURRENT_TIMESTAMP, 0),
    ('wiki:Noise Level', 'wiki', 'Noise Level', 'Noise Level', CURRENT_TIMESTAMP, 0),
    ('wiki:Nokko/Equip', 'wiki', 'Nokko/Equip', 'Nokko/Equip', CURRENT_TIMESTAMP, 0),
    ('wiki:Nova阿修罗外观', 'wiki', 'Nova阿修罗外观', 'Nova阿修罗外观', CURRENT_TIMESTAMP, 0),
    ('wiki:Nova阿修罗组合包', 'wiki', 'Nova阿修罗组合包', 'Nova阿修罗组合包', CURRENT_TIMESTAMP, 0),
    ('wiki:Nuptia', 'wiki', 'Nuptia', 'Nuptia', CURRENT_TIMESTAMP, 0),
    ('wiki:Nyx复仇女神外观', 'wiki', 'Nyx复仇女神外观', 'Nyx复仇女神外观', CURRENT_TIMESTAMP, 0),
    ('wiki:Oberon精灵之王组合包', 'wiki', 'Oberon精灵之王组合包', 'Oberon精灵之王组合包', CURRENT_TIMESTAMP, 0),
    ('wiki:Octavia''s Anthem', 'wiki', 'Octavia''s Anthem', 'Octavia''s Anthem', CURRENT_TIMESTAMP, 0),
    ('wiki:Octavia/Main', 'wiki', 'Octavia/Main', 'Octavia/Main', CURRENT_TIMESTAMP, 0),
    ('wiki:Octavia/Media', 'wiki', 'Octavia/Media', 'Octavia/Media', CURRENT_TIMESTAMP, 0),
    ('wiki:Odonata Prime', 'wiki', 'Odonata Prime', 'Odonata Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Odonata/Prime', 'wiki', 'Odonata/Prime', 'Odonata/Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:One-Handed Action', 'wiki', 'One-Handed Action', 'One-Handed Action', CURRENT_TIMESTAMP, 0),
    ('wiki:Onorix', 'wiki', 'Onorix', 'Onorix', CURRENT_TIMESTAMP, 0),
    ('wiki:Operation: Arid Fear', 'wiki', 'Operation: Arid Fear', 'Operation: Arid Fear', CURRENT_TIMESTAMP, 0),
    ('wiki:Operation: Orphix Venom', 'wiki', 'Operation: Orphix Venom', 'Operation: Orphix Venom', CURRENT_TIMESTAMP, 0),
    ('wiki:Operational Supply', 'wiki', 'Operational Supply', 'Operational Supply', CURRENT_TIMESTAMP, 0),
    ('wiki:Operator', 'wiki', 'Operator', 'Operator', CURRENT_TIMESTAMP, 0),
    ('wiki:Opportunity''s Reach', 'wiki', 'Opportunity''s Reach', 'Opportunity''s Reach', CURRENT_TIMESTAMP, 0),
    ('wiki:Orbiter', 'wiki', 'Orbiter', 'Orbiter', CURRENT_TIMESTAMP, 0),
    ('wiki:Ordis/语录', 'wiki', 'Ordis/语录', 'Ordis/语录', CURRENT_TIMESTAMP, 0),
    ('wiki:Origin System', 'wiki', 'Origin System', 'Origin System', CURRENT_TIMESTAMP, 0),
    ('wiki:Orokin', 'wiki', 'Orokin', 'Orokin', CURRENT_TIMESTAMP, 0),
    ('wiki:Orokin Derelict', 'wiki', 'Orokin Derelict', 'Orokin Derelict', CURRENT_TIMESTAMP, 0),
    ('wiki:Orokin Drone', 'wiki', 'Orokin Drone', 'Orokin Drone', CURRENT_TIMESTAMP, 0),
    ('wiki:Orokin Ducats', 'wiki', 'Orokin Ducats', 'Orokin Ducats', CURRENT_TIMESTAMP, 0),
    ('wiki:Orokin Reactor', 'wiki', 'Orokin Reactor', 'Orokin Reactor', CURRENT_TIMESTAMP, 0),
    ('wiki:Orokin Sabotage', 'wiki', 'Orokin Sabotage', 'Orokin Sabotage', CURRENT_TIMESTAMP, 0),
    ('wiki:Orokin Tower', 'wiki', 'Orokin Tower', 'Orokin Tower', CURRENT_TIMESTAMP, 0),
    ('wiki:Orokin之月', 'wiki', 'Orokin之月', 'Orokin之月', CURRENT_TIMESTAMP, 0),
    ('wiki:Orokin催化剂', 'wiki', 'Orokin催化剂', 'Orokin催化剂', CURRENT_TIMESTAMP, 0),
    ('wiki:Orokin反应堆', 'wiki', 'Orokin反应堆', 'Orokin反应堆', CURRENT_TIMESTAMP, 0),
    ('wiki:Orokin堡垒', 'wiki', 'Orokin堡垒', 'Orokin堡垒', CURRENT_TIMESTAMP, 0),
    ('wiki:Orokin定向矩阵装置', 'wiki', 'Orokin定向矩阵装置', 'Orokin定向矩阵装置', CURRENT_TIMESTAMP, 0),
    ('wiki:Orokin弹道矩阵装置', 'wiki', 'Orokin弹道矩阵装置', 'Orokin弹道矩阵装置', CURRENT_TIMESTAMP, 0),
    ('wiki:Orokin战意矩阵装置', 'wiki', 'Orokin战意矩阵装置', 'Orokin战意矩阵装置', CURRENT_TIMESTAMP, 0),
    ('wiki:Orokin矩阵装置', 'wiki', 'Orokin矩阵装置', 'Orokin矩阵装置', CURRENT_TIMESTAMP, 0),
    ('wiki:Orokin竞技场', 'wiki', 'Orokin竞技场', 'Orokin竞技场', CURRENT_TIMESTAMP, 0),
    ('wiki:Orokin能量核心', 'wiki', 'Orokin能量核心', 'Orokin能量核心', CURRENT_TIMESTAMP, 0),
    ('wiki:Orokin 超载周末', 'wiki', 'Orokin 超载周末', 'Orokin 超载周末', CURRENT_TIMESTAMP, 0),
    ('wiki:Orphix (Mission)', 'wiki', 'Orphix (Mission)', 'Orphix (Mission)', CURRENT_TIMESTAMP, 0),
    ('wiki:Orvius', 'wiki', 'Orvius', 'Orvius', CURRENT_TIMESTAMP, 0),
    ('wiki:Ostron', 'wiki', 'Ostron', 'Ostron', CURRENT_TIMESTAMP, 0),
    ('wiki:Ostron语', 'wiki', 'Ostron语', 'Ostron语', CURRENT_TIMESTAMP, 0),
    ('wiki:Overguard', 'wiki', 'Overguard', 'Overguard', CURRENT_TIMESTAMP, 0),
    ('wiki:Oxium Osprey', 'wiki', 'Oxium Osprey', 'Oxium Osprey', CURRENT_TIMESTAMP, 0),
    ('wiki:Oxylus/Media', 'wiki', 'Oxylus/Media', 'Oxylus/Media', CURRENT_TIMESTAMP, 0),
    ('wiki:Pangolin Prime', 'wiki', 'Pangolin Prime', 'Pangolin Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Panthera Prime', 'wiki', 'Panthera Prime', 'Panthera Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Parasitic Vitality', 'wiki', 'Parasitic Vitality', 'Parasitic Vitality', CURRENT_TIMESTAMP, 0),
    ('wiki:Parazon', 'wiki', 'Parazon', 'Parazon', CURRENT_TIMESTAMP, 0),
    ('wiki:Paris Prime', 'wiki', 'Paris Prime', 'Paris Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Parry', 'wiki', 'Parry', 'Parry', CURRENT_TIMESTAMP, 0),
    ('wiki:Passives', 'wiki', 'Passives', 'Passives', CURRENT_TIMESTAMP, 0),
    ('wiki:Peacemaker', 'wiki', 'Peacemaker', 'Peacemaker', CURRENT_TIMESTAMP, 0),
    ('wiki:Phaedra', 'wiki', 'Phaedra', 'Phaedra', CURRENT_TIMESTAMP, 0),
    ('wiki:Phantasma Prime', 'wiki', 'Phantasma Prime', 'Phantasma Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Phobos', 'wiki', 'Phobos', 'Phobos', CURRENT_TIMESTAMP, 0),
    ('wiki:Photon Repeater', 'wiki', 'Photon Repeater', 'Photon Repeater', CURRENT_TIMESTAMP, 0),
    ('wiki:Pickups', 'wiki', 'Pickups', 'Pickups', CURRENT_TIMESTAMP, 0),
    ('wiki:Piercing Navigator', 'wiki', 'Piercing Navigator', 'Piercing Navigator', CURRENT_TIMESTAMP, 0),
    ('wiki:Piercing Roar', 'wiki', 'Piercing Roar', 'Piercing Roar', CURRENT_TIMESTAMP, 0),
    ('wiki:Pillage', 'wiki', '掠夺（技能）', 'Pillage', CURRENT_TIMESTAMP, 0),
    ('wiki:Plains of Eidolon', 'wiki', 'Plains of Eidolon', 'Plains of Eidolon', CURRENT_TIMESTAMP, 0),
    ('wiki:Planets', 'wiki', 'Planets', 'Planets', CURRENT_TIMESTAMP, 0),
    ('wiki:Plastids', 'wiki', 'Plastids', 'Plastids', CURRENT_TIMESTAMP, 0),
    ('wiki:Platinum', 'wiki', 'Platinum', 'Platinum', CURRENT_TIMESTAMP, 0),
    ('wiki:Pluto', 'wiki', 'Pluto', 'Pluto', CURRENT_TIMESTAMP, 0),
    ('wiki:Pluto Proxima', 'wiki', 'Pluto Proxima', 'Pluto Proxima', CURRENT_TIMESTAMP, 0),
    ('wiki:Polarity', 'wiki', 'Polarity', 'Polarity', CURRENT_TIMESTAMP, 0),
    ('wiki:Polarization', 'wiki', 'Polarization', 'Polarization', CURRENT_TIMESTAMP, 0),
    ('wiki:Polymer Bundle', 'wiki', 'Polymer Bundle', 'Polymer Bundle', CURRENT_TIMESTAMP, 0),
    ('wiki:Pool of Life', 'wiki', 'Pool of Life', 'Pool of Life', CURRENT_TIMESTAMP, 0),
    ('wiki:Power Duration', 'wiki', 'Power Duration', 'Power Duration', CURRENT_TIMESTAMP, 0),
    ('wiki:Power Efficiency (Mechanic)', 'wiki', 'Power Efficiency (Mechanic)', 'Power Efficiency (Mechanic)', CURRENT_TIMESTAMP, 0),
    ('wiki:Power Range', 'wiki', 'Power Range', 'Power Range', CURRENT_TIMESTAMP, 0),
    ('wiki:Powers', 'wiki', 'Powers', 'Powers', CURRENT_TIMESTAMP, 0),
    ('wiki:Power Strength', 'wiki', 'Power Strength', 'Power Strength', CURRENT_TIMESTAMP, 0),
    ('wiki:Predasite', 'wiki', 'Predasite', 'Predasite', CURRENT_TIMESTAMP, 0),
    ('wiki:Prime', 'wiki', 'Prime', 'Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Prime Access', 'wiki', 'Prime Access', 'Prime Access', CURRENT_TIMESTAMP, 0),
    ('wiki:Prime Access/往期组合包', 'wiki', 'Prime Access/往期组合包', 'Prime Access/往期组合包', CURRENT_TIMESTAMP, 0),
    ('wiki:Prime Vault', 'wiki', 'Prime Vault', 'Prime Vault', CURRENT_TIMESTAMP, 0),
    ('wiki:Prime宝库', 'wiki', 'Prime宝库', 'Prime宝库', CURRENT_TIMESTAMP, 0),
    ('wiki:Prime重生', 'wiki', 'Prime重生', 'Prime重生', CURRENT_TIMESTAMP, 0),
    ('wiki:Prisma', 'wiki', 'Prisma', 'Prisma', CURRENT_TIMESTAMP, 0),
    ('wiki:Proc', 'wiki', 'Proc', 'Proc', CURRENT_TIMESTAMP, 0),
    ('wiki:Profile Icon Pack', 'wiki', 'Profile Icon Pack', 'Profile Icon Pack', CURRENT_TIMESTAMP, 0),
    ('wiki:Projectile Speed', 'wiki', 'Projectile Speed', 'Projectile Speed', CURRENT_TIMESTAMP, 0),
    ('wiki:Prolonged Paralysis', 'wiki', 'Prolonged Paralysis', 'Prolonged Paralysis', CURRENT_TIMESTAMP, 0),
    ('wiki:Prominence Sigil', 'wiki', 'Prominence Sigil', 'Prominence Sigil', CURRENT_TIMESTAMP, 0),
    ('wiki:Prominence Wisp Totem', 'wiki', 'Prominence Wisp Totem', 'Prominence Wisp Totem', CURRENT_TIMESTAMP, 0),
    ('wiki:Pulmonars', 'wiki', 'Pulmonars', 'Pulmonars', CURRENT_TIMESTAMP, 0),
    ('wiki:Punch Through', 'wiki', 'Punch Through', 'Punch Through', CURRENT_TIMESTAMP, 0),
    ('wiki:Pursuit', 'wiki', 'Pursuit', 'Pursuit', CURRENT_TIMESTAMP, 0),
    ('wiki:PvP', 'wiki', 'PvP', 'PvP', CURRENT_TIMESTAMP, 0),
    ('wiki:Pyr舰长', 'wiki', 'Pyr舰长', 'Pyr舰长', CURRENT_TIMESTAMP, 0),
    ('wiki:Quanta', 'wiki', 'Quanta', 'Quanta', CURRENT_TIMESTAMP, 0),
    ('wiki:Quest', 'wiki', 'Quest', 'Quest', CURRENT_TIMESTAMP, 0),
    ('wiki:Rablit', 'wiki', 'Rablit', 'Rablit', CURRENT_TIMESTAMP, 0),
    ('wiki:Ragdoll', 'wiki', 'Ragdoll', 'Ragdoll', CURRENT_TIMESTAMP, 0),
    ('wiki:Railjack', 'wiki', 'Railjack', 'Railjack', CURRENT_TIMESTAMP, 0),
    ('wiki:Railjack/Armaments', 'wiki', 'Railjack/Armaments', 'Railjack/Armaments', CURRENT_TIMESTAMP, 0),
    ('wiki:Railjack/Components', 'wiki', 'Railjack/Components', 'Railjack/Components', CURRENT_TIMESTAMP, 0),
    ('wiki:Railjack/Crew', 'wiki', 'Railjack/Crew', 'Railjack/Crew', CURRENT_TIMESTAMP, 0),
    ('wiki:Razorwing', 'wiki', 'Razorwing', 'Razorwing', CURRENT_TIMESTAMP, 0),
    ('wiki:Reactor Sabotage', 'wiki', 'Reactor Sabotage', 'Reactor Sabotage', CURRENT_TIMESTAMP, 0),
    ('wiki:Reaper Prime', 'wiki', 'Reaper Prime', 'Reaper Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Recall: Dactolyst', 'wiki', 'Recall: Dactolyst', 'Recall: Dactolyst', CURRENT_TIMESTAMP, 0),
    ('wiki:Recall: Hunhullus', 'wiki', 'Recall: Hunhullus', 'Recall: Hunhullus', CURRENT_TIMESTAMP, 0),
    ('wiki:Recall: Prime Vanguard', 'wiki', 'Recall: Prime Vanguard', 'Recall: Prime Vanguard', CURRENT_TIMESTAMP, 0),
    ('wiki:Recoil', 'wiki', 'Recoil', 'Recoil', CURRENT_TIMESTAMP, 0),
    ('wiki:Recovery', 'wiki', 'Recovery', 'Recovery', CURRENT_TIMESTAMP, 0),
    ('wiki:Redeemer Prime', 'wiki', 'Redeemer Prime', 'Redeemer Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Red Veil', 'wiki', 'Red Veil', 'Red Veil', CURRENT_TIMESTAMP, 0),
    ('wiki:Reinforcing Stomp', 'wiki', 'Reinforcing Stomp', 'Reinforcing Stomp', CURRENT_TIMESTAMP, 0),
    ('wiki:Relay', 'wiki', 'Relay', 'Relay', CURRENT_TIMESTAMP, 0),
    ('wiki:Relic', 'wiki', 'Relic', 'Relic', CURRENT_TIMESTAMP, 0),
    ('wiki:Reload Speed', 'wiki', 'Reload Speed', 'Reload Speed', CURRENT_TIMESTAMP, 0),
    ('wiki:Repair Dispensary', 'wiki', 'Repair Dispensary', 'Repair Dispensary', CURRENT_TIMESTAMP, 0),
    ('wiki:Repelling Bastille', 'wiki', 'Repelling Bastille', 'Repelling Bastille', CURRENT_TIMESTAMP, 0),
    ('wiki:Rescue', 'wiki', 'Rescue', 'Rescue', CURRENT_TIMESTAMP, 0),
    ('wiki:Research', 'wiki', 'Research', 'Research', CURRENT_TIMESTAMP, 0),
    ('wiki:Research/Dagath''s Hollow', 'wiki', 'Research/Dagath''s Hollow', 'Research/Dagath''s Hollow', CURRENT_TIMESTAMP, 0),
    ('wiki:Resonance', 'wiki', 'Resonance', 'Resonance', CURRENT_TIMESTAMP, 0),
    ('wiki:Resonating Quake', 'wiki', 'Resonating Quake', 'Resonating Quake', CURRENT_TIMESTAMP, 0),
    ('wiki:Resource Drop Chance Booster', 'wiki', 'Resource Drop Chance Booster', 'Resource Drop Chance Booster', CURRENT_TIMESTAMP, 0),
    ('wiki:Resources', 'wiki', 'Resources', 'Resources', CURRENT_TIMESTAMP, 0),
    ('wiki:Rippling Shockwave', 'wiki', 'Rippling Shockwave', 'Rippling Shockwave', CURRENT_TIMESTAMP, 0),
    ('wiki:Riven Mods', 'wiki', 'Riven Mods', 'Riven Mods', CURRENT_TIMESTAMP, 0),
    ('wiki:Riven Transmuter', 'wiki', 'Riven Transmuter', 'Riven Transmuter', CURRENT_TIMESTAMP, 0),
    ('wiki:Roky', 'wiki', 'Roky', 'Roky', CURRENT_TIMESTAMP, 0),
    ('wiki:Rotation', 'wiki', 'Rotation', 'Rotation', CURRENT_TIMESTAMP, 0),
    ('wiki:Rubedo', 'wiki', 'Rubedo', 'Rubedo', CURRENT_TIMESTAMP, 0),
    ('wiki:Rubedo-Lined Barrel', 'wiki', 'Rubedo-Lined Barrel', 'Rubedo-Lined Barrel', CURRENT_TIMESTAMP, 0),
    ('wiki:Rubico Prime', 'wiki', 'Rubico Prime', 'Rubico Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Rush (Archwing)', 'wiki', 'Rush (Archwing)', 'Rush (Archwing)', CURRENT_TIMESTAMP, 0),
    ('wiki:Sabotage', 'wiki', 'Sabotage', 'Sabotage', CURRENT_TIMESTAMP, 0),
    ('wiki:Sanctuary Onslaught', 'wiki', 'Sanctuary Onslaught', 'Sanctuary Onslaught', CURRENT_TIMESTAMP, 0),
    ('wiki:Saryn氯毒头盔', 'wiki', 'Saryn氯毒头盔', 'Saryn氯毒头盔', CURRENT_TIMESTAMP, 0),
    ('wiki:Saturn', 'wiki', 'Saturn', 'Saturn', CURRENT_TIMESTAMP, 0),
    ('wiki:Saturn Proxima', 'wiki', 'Saturn Proxima', 'Saturn Proxima', CURRENT_TIMESTAMP, 0),
    ('wiki:Savage Silence', 'wiki', 'Savage Silence', 'Savage Silence', CURRENT_TIMESTAMP, 0),
    ('wiki:Scimitar', 'wiki', 'Scimitar', 'Scimitar', CURRENT_TIMESTAMP, 0),
    ('wiki:Scindo Prime', 'wiki', 'Scindo Prime', 'Scindo Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Scorch', 'wiki', 'Scorch', 'Scorch', CURRENT_TIMESTAMP, 0),
    ('wiki:Scorpion', 'wiki', 'Scorpion', 'Scorpion', CURRENT_TIMESTAMP, 0),
    ('wiki:Scourge Prime', 'wiki', 'Scourge Prime', 'Scourge Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Sealab Sabotage', 'wiki', 'Sealab Sabotage', 'Sealab Sabotage', CURRENT_TIMESTAMP, 0),
    ('wiki:Secura Syandana', 'wiki', 'Secura Syandana', 'Secura Syandana', CURRENT_TIMESTAMP, 0),
    ('wiki:Sedna', 'wiki', 'Sedna', 'Sedna', CURRENT_TIMESTAMP, 0),
    ('wiki:Seismic Shockwave', 'wiki', 'Seismic Shockwave', 'Seismic Shockwave', CURRENT_TIMESTAMP, 0),
    ('wiki:Sentient', 'wiki', 'Sentient', 'Sentient', CURRENT_TIMESTAMP, 0),
    ('wiki:Sentient Anomaly', 'wiki', 'Sentient Anomaly', 'Sentient Anomaly', CURRENT_TIMESTAMP, 0),
    ('wiki:Sentient坚毅抵御', 'wiki', 'Sentient坚毅抵御', 'Sentient坚毅抵御', CURRENT_TIMESTAMP, 0),
    ('wiki:Sentient 研究主管', 'wiki', 'Sentient 研究主管', 'Sentient 研究主管', CURRENT_TIMESTAMP, 0),
    ('wiki:Sentinel', 'wiki', 'Sentinel', 'Sentinel', CURRENT_TIMESTAMP, 0),
    ('wiki:Sentinel Cosmetics', 'wiki', 'Sentinel Cosmetics', 'Sentinel Cosmetics', CURRENT_TIMESTAMP, 0),
    ('wiki:Sentinels', 'wiki', 'Sentinels', 'Sentinels', CURRENT_TIMESTAMP, 0),
    ('wiki:Sequence', 'wiki', 'Sequence', 'Sequence', CURRENT_TIMESTAMP, 0),
    ('wiki:Sequence Burn', 'wiki', 'Sequence Burn', 'Sequence Burn', CURRENT_TIMESTAMP, 0),
    ('wiki:Settings', 'wiki', 'Settings', 'Settings', CURRENT_TIMESTAMP, 0),
    ('wiki:Sevagoth/Abilities', 'wiki', 'Sevagoth/Abilities', 'Sevagoth/Abilities', CURRENT_TIMESTAMP, 0),
    ('wiki:Shadow Haze', 'wiki', 'Shadow Haze', 'Shadow Haze', CURRENT_TIMESTAMP, 0),
    ('wiki:Shadow Stalker', 'wiki', 'Shadow Stalker', 'Shadow Stalker', CURRENT_TIMESTAMP, 0),
    ('wiki:Shattered Lash', 'wiki', 'Shattered Lash', 'Shattered Lash', CURRENT_TIMESTAMP, 0),
    ('wiki:Shield', 'wiki', 'Shield', 'Shield', CURRENT_TIMESTAMP, 0),
    ('wiki:Shield of Shadows', 'wiki', 'Shield of Shadows', 'Shield of Shadows', CURRENT_TIMESTAMP, 0),
    ('wiki:Shields', 'wiki', 'Shields', 'Shields', CURRENT_TIMESTAMP, 0),
    ('wiki:Shrine Defense', 'wiki', 'Shrine Defense', 'Shrine Defense', CURRENT_TIMESTAMP, 0),
    ('wiki:Sigil', 'wiki', 'Sigil', 'Sigil', CURRENT_TIMESTAMP, 0),
    ('wiki:Sigils', 'wiki', 'Sigils', 'Sigils', CURRENT_TIMESTAMP, 0),
    ('wiki:Sigma & Octantis', 'wiki', 'Sigma & Octantis', 'Sigma & Octantis', CURRENT_TIMESTAMP, 0),
    ('wiki:Signature Weapon', 'wiki', 'Signature Weapon', 'Signature Weapon', CURRENT_TIMESTAMP, 0),
    ('wiki:Silva & Aegis Prime', 'wiki', 'Silva & Aegis Prime', 'Silva & Aegis Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Sirius & Orion', 'wiki', 'Sirius & Orion', 'Sirius & Orion', CURRENT_TIMESTAMP, 0),
    ('wiki:Sisters of Parvos', 'wiki', 'Sisters of Parvos', 'Sisters of Parvos', CURRENT_TIMESTAMP, 0),
    ('wiki:Sisters of Parvos/Gameplay', 'wiki', 'Sisters of Parvos/Gameplay', 'Sisters of Parvos/Gameplay', CURRENT_TIMESTAMP, 0),
    ('wiki:Skana', 'wiki', 'Skana', 'Skana', CURRENT_TIMESTAMP, 0),
    ('wiki:Skirmish', 'wiki', 'Skirmish', 'Skirmish', CURRENT_TIMESTAMP, 0),
    ('wiki:Slash Dash', 'wiki', 'Slash Dash', 'Slash Dash', CURRENT_TIMESTAMP, 0),
    ('wiki:Snow Globe', 'wiki', 'Snow Globe', 'Snow Globe', CURRENT_TIMESTAMP, 0),
    ('wiki:Sol', 'wiki', 'Sol', 'Sol', CURRENT_TIMESTAMP, 0),
    ('wiki:Solaris United', 'wiki', 'Solaris United', 'Solaris United', CURRENT_TIMESTAMP, 0),
    ('wiki:Soma', 'wiki', 'Soma', 'Soma', CURRENT_TIMESTAMP, 0),
    ('wiki:Soma Prime', 'wiki', 'Soma Prime', 'Soma Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Sonic Fracture', 'wiki', 'Sonic Fracture', 'Sonic Fracture', CURRENT_TIMESTAMP, 0),
    ('wiki:Sortie', 'wiki', 'Sortie', 'Sortie', CURRENT_TIMESTAMP, 0),
    ('wiki:Soul Survivor', 'wiki', 'Soul Survivor', 'Soul Survivor', CURRENT_TIMESTAMP, 0),
    ('wiki:Specter', 'wiki', 'Specter', 'Specter', CURRENT_TIMESTAMP, 0),
    ('wiki:Spectral Spirit', 'wiki', 'Spectral Spirit', 'Spectral Spirit', CURRENT_TIMESTAMP, 0),
    ('wiki:Spektaka Prime Sugatra', 'wiki', 'Spektaka Prime Sugatra', 'Spektaka Prime Sugatra', CURRENT_TIMESTAMP, 0),
    ('wiki:Spektaka Prime Syandana', 'wiki', 'Spektaka Prime Syandana', 'Spektaka Prime Syandana', CURRENT_TIMESTAMP, 0),
    ('wiki:Spy', 'wiki', 'Spy', 'Spy', CURRENT_TIMESTAMP, 0),
    ('wiki:Spy 1.0', 'wiki', 'Spy 1.0', 'Spy 1.0', CURRENT_TIMESTAMP, 0),
    ('wiki:Squad', 'wiki', 'Squad', 'Squad', CURRENT_TIMESTAMP, 0),
    ('wiki:Stage Defense', 'wiki', 'Stage Defense', 'Stage Defense', CURRENT_TIMESTAMP, 0),
    ('wiki:Stagger', 'wiki', 'Stagger', 'Stagger', CURRENT_TIMESTAMP, 0),
    ('wiki:Stalker', 'wiki', 'Stalker', 'Stalker', CURRENT_TIMESTAMP, 0),
    ('wiki:Stance', 'wiki', 'Stance', 'Stance', CURRENT_TIMESTAMP, 0),
    ('wiki:Standing', 'wiki', 'Standing', 'Standing', CURRENT_TIMESTAMP, 0),
    ('wiki:Star Chart', 'wiki', 'Star Chart', 'Star Chart', CURRENT_TIMESTAMP, 0),
    ('wiki:Static Reactor Prime Sigil', 'wiki', 'Static Reactor Prime Sigil', 'Static Reactor Prime Sigil', CURRENT_TIMESTAMP, 0),
    ('wiki:Status Effect', 'wiki', 'Status Effect', 'Status Effect', CURRENT_TIMESTAMP, 0),
    ('wiki:Stealth', 'wiki', 'Stealth', 'Stealth', CURRENT_TIMESTAMP, 0),
    ('wiki:Steel Meridian', 'wiki', 'Steel Meridian', 'Steel Meridian', CURRENT_TIMESTAMP, 0),
    ('wiki:Stolen Dreams', 'wiki', 'Stolen Dreams', 'Stolen Dreams', CURRENT_TIMESTAMP, 0),
    ('wiki:Storage Container', 'wiki', 'Storage Container', 'Storage Container', CURRENT_TIMESTAMP, 0),
    ('wiki:Stradavar Prime', 'wiki', 'Stradavar Prime', 'Stradavar Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Stress Test', 'wiki', 'Stress Test', 'Stress Test', CURRENT_TIMESTAMP, 0),
    ('wiki:Strun Prime', 'wiki', 'Strun Prime', 'Strun Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Styanax Prime', 'wiki', 'Styanax Prime', 'Styanax Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Styanax/Prime', 'wiki', 'Styanax/Prime', 'Styanax/Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Sugatra', 'wiki', 'Sugatra', 'Sugatra', CURRENT_TIMESTAMP, 0),
    ('wiki:Survival', 'wiki', 'Survival', 'Survival', CURRENT_TIMESTAMP, 0),
    ('wiki:Swing Line', 'wiki', 'Swing Line', 'Swing Line', CURRENT_TIMESTAMP, 0),
    ('wiki:Syandana', 'wiki', 'Syandana', 'Syandana', CURRENT_TIMESTAMP, 0),
    ('wiki:Sybaris Prime', 'wiki', 'Sybaris Prime', 'Sybaris Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Syndicate', 'wiki', 'Syndicate', 'Syndicate', CURRENT_TIMESTAMP, 0),
    ('wiki:Syndicate Medallions', 'wiki', 'Syndicate Medallions', 'Syndicate Medallions', CURRENT_TIMESTAMP, 0),
    ('wiki:Syndicates', 'wiki', 'Syndicates', 'Syndicates', CURRENT_TIMESTAMP, 0),
    ('wiki:Synoid Heliocor', 'wiki', 'Synoid Heliocor', 'Synoid Heliocor', CURRENT_TIMESTAMP, 0),
    ('wiki:Tactical Alert', 'wiki', 'Tactical Alert', 'Tactical Alert', CURRENT_TIMESTAMP, 0),
    ('wiki:Tail Wind', 'wiki', 'Tail Wind', 'Tail Wind', CURRENT_TIMESTAMP, 0),
    ('wiki:Tatsu Prime', 'wiki', 'Tatsu Prime', 'Tatsu Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Team Annihilation', 'wiki', 'Team Annihilation', 'Team Annihilation', CURRENT_TIMESTAMP, 0),
    ('wiki:Teeming Virulence', 'wiki', 'Teeming Virulence', 'Teeming Virulence', CURRENT_TIMESTAMP, 0),
    ('wiki:Tekko Prime', 'wiki', 'Tekko Prime', 'Tekko Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Temporal Archimedea', 'wiki', 'Temporal Archimedea', 'Temporal Archimedea', CURRENT_TIMESTAMP, 0),
    ('wiki:Temporal Artillery', 'wiki', 'Temporal Artillery', 'Temporal Artillery', CURRENT_TIMESTAMP, 0),
    ('wiki:Temporal Erosion', 'wiki', 'Temporal Erosion', 'Temporal Erosion', CURRENT_TIMESTAMP, 0),
    ('wiki:Tenet Agendus', 'wiki', 'Tenet Agendus', 'Tenet Agendus', CURRENT_TIMESTAMP, 0),
    ('wiki:Tenet Exec', 'wiki', 'Tenet Exec', 'Tenet Exec', CURRENT_TIMESTAMP, 0),
    ('wiki:Tenet Ferrox', 'wiki', 'Tenet Ferrox', 'Tenet Ferrox', CURRENT_TIMESTAMP, 0),
    ('wiki:Tenet Grigori', 'wiki', 'Tenet Grigori', 'Tenet Grigori', CURRENT_TIMESTAMP, 0),
    ('wiki:Tenet Livia', 'wiki', 'Tenet Livia', 'Tenet Livia', CURRENT_TIMESTAMP, 0),
    ('wiki:Tenno', 'wiki', 'Tenno', 'Tenno', CURRENT_TIMESTAMP, 0),
    ('wiki:Tenno Armor', 'wiki', 'Tenno Armor', 'Tenno Armor', CURRENT_TIMESTAMP, 0),
    ('wiki:TennoCon', 'wiki', 'TennoCon', 'TennoCon', CURRENT_TIMESTAMP, 0),
    ('wiki:Tenno Flesh', 'wiki', 'Tenno Flesh', 'Tenno Flesh', CURRENT_TIMESTAMP, 0),
    ('wiki:TennoGen', 'wiki', 'TennoGen', 'TennoGen', CURRENT_TIMESTAMP, 0),
    ('wiki:Tenno Shield', 'wiki', 'Tenno Shield', 'Tenno Shield', CURRENT_TIMESTAMP, 0),
    ('wiki:Tenora Prime', 'wiki', 'Tenora Prime', 'Tenora Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Teshin', 'wiki', 'Teshin', 'Teshin', CURRENT_TIMESTAMP, 0),
    ('wiki:Tesla Bank', 'wiki', 'Tesla Bank', 'Tesla Bank', CURRENT_TIMESTAMP, 0),
    ('wiki:Text Icons', 'wiki', 'Text Icons', 'Text Icons', CURRENT_TIMESTAMP, 0),
    ('wiki:The business', 'wiki', 'The business', 'The business', CURRENT_TIMESTAMP, 0),
    ('wiki:The Circuit', 'wiki', 'The Circuit', 'The Circuit', CURRENT_TIMESTAMP, 0),
    ('wiki:The Descendia', 'wiki', 'The Descendia', 'The Descendia', CURRENT_TIMESTAMP, 0),
    ('wiki:The Glast Gambit', 'wiki', 'The Glast Gambit', 'The Glast Gambit', CURRENT_TIMESTAMP, 0),
    ('wiki:The Grustrag Three', 'wiki', 'The Grustrag Three', 'The Grustrag Three', CURRENT_TIMESTAMP, 0),
    ('wiki:The Guilty', 'wiki', 'The Guilty', 'The Guilty', CURRENT_TIMESTAMP, 0),
    ('wiki:The Hex (Syndicate)', 'wiki', 'The Hex (Syndicate)', 'The Hex (Syndicate)', CURRENT_TIMESTAMP, 0),
    ('wiki:The Holdfasts', 'wiki', 'The Holdfasts', 'The Holdfasts', CURRENT_TIMESTAMP, 0),
    ('wiki:The Index', 'wiki', 'The Index', 'The Index', CURRENT_TIMESTAMP, 0),
    ('wiki:The Old War', 'wiki', 'The Old War', 'The Old War', CURRENT_TIMESTAMP, 0),
    ('wiki:The Perita Rebellion', 'wiki', 'The Perita Rebellion', 'The Perita Rebellion', CURRENT_TIMESTAMP, 0),
    ('wiki:The Perrin Sequence', 'wiki', 'The Perrin Sequence', 'The Perrin Sequence', CURRENT_TIMESTAMP, 0),
    ('wiki:The Quills', 'wiki', 'The Quills', 'The Quills', CURRENT_TIMESTAMP, 0),
    ('wiki:Thermal Transfer', 'wiki', 'Thermal Transfer', 'Thermal Transfer', CURRENT_TIMESTAMP, 0),
    ('wiki:The Sacrifice', 'wiki', 'The Sacrifice', 'The Sacrifice', CURRENT_TIMESTAMP, 0),
    ('wiki:The Second Dream', 'wiki', 'The Second Dream', 'The Second Dream', CURRENT_TIMESTAMP, 0),
    ('wiki:The Silver Grove', 'wiki', 'The Silver Grove', 'The Silver Grove', CURRENT_TIMESTAMP, 0),
    ('wiki:The Steel Path', 'wiki', 'The Steel Path', 'The Steel Path', CURRENT_TIMESTAMP, 0),
    ('wiki:The Vast Untime', 'wiki', 'The Vast Untime', 'The Vast Untime', CURRENT_TIMESTAMP, 0),
    ('wiki:The War Within', 'wiki', 'The War Within', 'The War Within', CURRENT_TIMESTAMP, 0),
    ('wiki:Thrall Pact', 'wiki', 'Thrall Pact', 'Thrall Pact', CURRENT_TIMESTAMP, 0),
    ('wiki:Threat Level', 'wiki', 'Threat Level', 'Threat Level', CURRENT_TIMESTAMP, 0),
    ('wiki:Tiberon Prime', 'wiki', 'Tiberon Prime', 'Tiberon Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Tigris Prominence Skin', 'wiki', 'Tigris Prominence Skin', 'Tigris Prominence Skin', CURRENT_TIMESTAMP, 0),
    ('wiki:Tileset', 'wiki', 'Tileset', 'Tileset', CURRENT_TIMESTAMP, 0),
    ('wiki:Tile Sets', 'wiki', 'Tile Sets', 'Tile Sets', CURRENT_TIMESTAMP, 0),
    ('wiki:Tipedo Prime', 'wiki', 'Tipedo Prime', 'Tipedo Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Titan Extractor', 'wiki', 'Titan Extractor', 'Titan Extractor', CURRENT_TIMESTAMP, 0),
    ('wiki:Toxic Sequence', 'wiki', 'Toxic Sequence', 'Toxic Sequence', CURRENT_TIMESTAMP, 0),
    ('wiki:Trading', 'wiki', 'Trading', 'Trading', CURRENT_TIMESTAMP, 0),
    ('wiki:Transference', 'wiki', 'Transference', 'Transference', CURRENT_TIMESTAMP, 0),
    ('wiki:Transmutation', 'wiki', 'Transmutation', 'Transmutation', CURRENT_TIMESTAMP, 0),
    ('wiki:Trial', 'wiki', 'Trial', 'Trial', CURRENT_TIMESTAMP, 0),
    ('wiki:Trigger Type', 'wiki', 'Trigger Type', 'Trigger Type', CURRENT_TIMESTAMP, 0),
    ('wiki:Trinity/Abilities', 'wiki', 'Trinity/Abilities', 'Trinity/Abilities', CURRENT_TIMESTAMP, 0),
    ('wiki:Update 12', 'wiki', 'Update 12', 'Update 12', CURRENT_TIMESTAMP, 0),
    ('wiki:Update 13', 'wiki', 'Update 13', 'Update 13', CURRENT_TIMESTAMP, 0),
    ('wiki:Update 15', 'wiki', 'Update 15', 'Update 15', CURRENT_TIMESTAMP, 0),
    ('wiki:Update 19', 'wiki', 'Update 19', 'Update 19', CURRENT_TIMESTAMP, 0),
    ('wiki:Update 22', 'wiki', 'Update 22', 'Update 22', CURRENT_TIMESTAMP, 0),
    ('wiki:Update 24', 'wiki', 'Update 24', 'Update 24', CURRENT_TIMESTAMP, 0),
    ('wiki:Update 26', 'wiki', 'Update 26', 'Update 26', CURRENT_TIMESTAMP, 0),
    ('wiki:Update 27', 'wiki', 'Update 27', 'Update 27', CURRENT_TIMESTAMP, 0),
    ('wiki:Update 32', 'wiki', 'Update 32', 'Update 32', CURRENT_TIMESTAMP, 0),
    ('wiki:Update 34', 'wiki', 'Update 34', 'Update 34', CURRENT_TIMESTAMP, 0),
    ('wiki:Update 36', 'wiki', 'Update 36', 'Update 36', CURRENT_TIMESTAMP, 0),
    ('wiki:Update 41', 'wiki', 'Update 41', 'Update 41', CURRENT_TIMESTAMP, 0),
    ('wiki:Update 43', 'wiki', 'Update 43', 'Update 43', CURRENT_TIMESTAMP, 0),
    ('wiki:Update 8', 'wiki', 'Update 8', 'Update 8', CURRENT_TIMESTAMP, 0),
    ('wiki:Upgrades', 'wiki', 'Upgrades', 'Upgrades', CURRENT_TIMESTAMP, 0),
    ('wiki:Uranus', 'wiki', 'Uranus', 'Uranus', CURRENT_TIMESTAMP, 0),
    ('wiki:Uranus Proxima', 'wiki', 'Uranus Proxima', 'Uranus Proxima', CURRENT_TIMESTAMP, 0),
    ('wiki:Valkyr/Equip', 'wiki', 'Valkyr/Equip', 'Valkyr/Equip', CURRENT_TIMESTAMP, 0),
    ('wiki:Valkyr之爪Prime', 'wiki', 'Valkyr之爪Prime', 'Valkyr之爪Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Vampire Leech', 'wiki', 'Vampire Leech', 'Vampire Leech', CURRENT_TIMESTAMP, 0),
    ('wiki:Vandal', 'wiki', 'Vandal', 'Vandal', CURRENT_TIMESTAMP, 0),
    ('wiki:Vayas Operator Prime Accessories', 'wiki', 'Vayas Operator Prime Accessories', 'Vayas Operator Prime Accessories', CURRENT_TIMESTAMP, 0),
    ('wiki:Vectis', 'wiki', 'Vectis', 'Vectis', CURRENT_TIMESTAMP, 0),
    ('wiki:Vectis Prime', 'wiki', 'Vectis Prime', 'Vectis Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Veil Proxima', 'wiki', 'Veil Proxima', 'Veil Proxima', CURRENT_TIMESTAMP, 0),
    ('wiki:Venari', 'wiki', 'Venari', 'Venari', CURRENT_TIMESTAMP, 0),
    ('wiki:Venka Prime', 'wiki', 'Venka Prime', 'Venka Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Ventkids', 'wiki', 'Ventkids', 'Ventkids', CURRENT_TIMESTAMP, 0),
    ('wiki:Venus', 'wiki', 'Venus', 'Venus', CURRENT_TIMESTAMP, 0),
    ('wiki:Venus Proxima', 'wiki', 'Venus Proxima', 'Venus Proxima', CURRENT_TIMESTAMP, 0),
    ('wiki:Verv Ephemera', 'wiki', 'Verv Ephemera', 'Verv Ephemera', CURRENT_TIMESTAMP, 0),
    ('wiki:Verv Ifrit Kubrow Armor', 'wiki', 'Verv Ifrit Kubrow Armor', 'Verv Ifrit Kubrow Armor', CURRENT_TIMESTAMP, 0),
    ('wiki:Verv Redeemer Skin', 'wiki', 'Verv Redeemer Skin', 'Verv Redeemer Skin', CURRENT_TIMESTAMP, 0),
    ('wiki:Verv Rubico Skin', 'wiki', 'Verv Rubico Skin', 'Verv Rubico Skin', CURRENT_TIMESTAMP, 0),
    ('wiki:Verv Sigil', 'wiki', 'Verv Sigil', 'Verv Sigil', CURRENT_TIMESTAMP, 0),
    ('wiki:Vexing Retaliation', 'wiki', 'Vexing Retaliation', 'Vexing Retaliation', CURRENT_TIMESTAMP, 0),
    ('wiki:Vistapa Prime Syandana', 'wiki', 'Vistapa Prime Syandana', 'Vistapa Prime Syandana', CURRENT_TIMESTAMP, 0),
    ('wiki:Vitrica', 'wiki', 'Vitrica', 'Vitrica', CURRENT_TIMESTAMP, 0),
    ('wiki:Vitus Essence', 'wiki', 'Vitus Essence', 'Vitus Essence', CURRENT_TIMESTAMP, 0),
    ('wiki:Void', 'wiki', 'Void', 'Void', CURRENT_TIMESTAMP, 0),
    ('wiki:Void Armageddon', 'wiki', 'Void Armageddon', 'Void Armageddon', CURRENT_TIMESTAMP, 0),
    ('wiki:Void Cascade', 'wiki', 'Void Cascade', 'Void Cascade', CURRENT_TIMESTAMP, 0),
    ('wiki:Void Fissure', 'wiki', 'Void Fissure', 'Void Fissure', CURRENT_TIMESTAMP, 0),
    ('wiki:Void Flood', 'wiki', 'Void Flood', 'Void Flood', CURRENT_TIMESTAMP, 0),
    ('wiki:Void Key', 'wiki', 'Void Key', 'Void Key', CURRENT_TIMESTAMP, 0),
    ('wiki:Void Relic', 'wiki', 'Void Relic', 'Void Relic', CURRENT_TIMESTAMP, 0),
    ('wiki:Void Relic/ByRewards', 'wiki', 'Void Relic/ByRewards', 'Void Relic/ByRewards', CURRENT_TIMESTAMP, 0),
    ('wiki:Volatile', 'wiki', 'Volatile', 'Volatile', CURRENT_TIMESTAMP, 0),
    ('wiki:Volnus', 'wiki', 'Volnus', 'Volnus', CURRENT_TIMESTAMP, 0),
    ('wiki:Volnus Prime', 'wiki', 'Volnus Prime', 'Volnus Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Voltage Sequence', 'wiki', 'Voltage Sequence', 'Voltage Sequence', CURRENT_TIMESTAMP, 0),
    ('wiki:Vox Solaris (Syndicate)', 'wiki', 'Vox Solaris (Syndicate)', 'Vox Solaris (Syndicate)', CURRENT_TIMESTAMP, 0),
    ('wiki:Vulpaphyla', 'wiki', 'Vulpaphyla', 'Vulpaphyla', CURRENT_TIMESTAMP, 0),
    ('wiki:Warframe', 'wiki', 'Warframe', 'Warframe', CURRENT_TIMESTAMP, 0),
    ('wiki:Warframe Attributes', 'wiki', 'Warframe Attributes', 'Warframe Attributes', CURRENT_TIMESTAMP, 0),
    ('wiki:Warframe Augment Mod', 'wiki', 'Warframe Augment Mod', 'Warframe Augment Mod', CURRENT_TIMESTAMP, 0),
    ('wiki:Warframe Augment Mods', 'wiki', 'Warframe Augment Mods', 'Warframe Augment Mods', CURRENT_TIMESTAMP, 0),
    ('wiki:Warframe Cosmetics', 'wiki', 'Warframe Cosmetics', 'Warframe Cosmetics', CURRENT_TIMESTAMP, 0),
    ('wiki:Warframes', 'wiki', 'Warframes', 'Warframes', CURRENT_TIMESTAMP, 0),
    ('wiki:Warframes Comparison', 'wiki', 'Warframes Comparison', 'Warframes Comparison', CURRENT_TIMESTAMP, 0),
    ('wiki:Warframe Systems Blueprint', 'wiki', 'Warframe Systems Blueprint', 'Warframe Systems Blueprint', CURRENT_TIMESTAMP, 0),
    ('wiki:Warframe原声带2', 'wiki', 'Warframe原声带2', 'Warframe原声带2', CURRENT_TIMESTAMP, 0),
    ('wiki:Waypoint', 'wiki', 'Waypoint', 'Waypoint', CURRENT_TIMESTAMP, 0),
    ('wiki:Weapon Augments', 'wiki', 'Weapon Augments', 'Weapon Augments', CURRENT_TIMESTAMP, 0),
    ('wiki:Weapon Cosmetics', 'wiki', 'Weapon Cosmetics', 'Weapon Cosmetics', CURRENT_TIMESTAMP, 0),
    ('wiki:Weapons', 'wiki', 'Weapons', 'Weapons', CURRENT_TIMESTAMP, 0),
    ('wiki:Well of Life', 'wiki', 'Well of Life', 'Well of Life', CURRENT_TIMESTAMP, 0),
    ('wiki:Whipclaw', 'wiki', 'Whipclaw', 'Whipclaw', CURRENT_TIMESTAMP, 0),
    ('wiki:Wraith', 'wiki', 'Wraith', 'Wraith', CURRENT_TIMESTAMP, 0),
    ('wiki:Wyrmius', 'wiki', 'Wyrmius', 'Wyrmius', CURRENT_TIMESTAMP, 0),
    ('wiki:Wyrm/Media', 'wiki', 'Wyrm/Media', 'Wyrm/Media', CURRENT_TIMESTAMP, 0),
    ('wiki:Wyrm Prime', 'wiki', 'Wyrm Prime', 'Wyrm Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Xiphos', 'wiki', 'Xiphos', 'Xiphos', CURRENT_TIMESTAMP, 0),
    ('wiki:Xoris', 'wiki', 'Xoris', 'Xoris', CURRENT_TIMESTAMP, 0),
    ('wiki:Yuvan Theater', 'wiki', 'Yuvan Theater', 'Yuvan Theater', CURRENT_TIMESTAMP, 0),
    ('wiki:Zakti Prime', 'wiki', 'Zakti Prime', 'Zakti Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Zariman', 'wiki', 'Zariman', 'Zariman', CURRENT_TIMESTAMP, 0),
    ('wiki:Zariman Ten Zero', 'wiki', 'Zariman Ten Zero', 'Zariman Ten Zero', CURRENT_TIMESTAMP, 0),
    ('wiki:Zaw', 'wiki', 'Zaw', 'Zaw', CURRENT_TIMESTAMP, 0),
    ('wiki:Zhuge Prime', 'wiki', 'Zhuge Prime', 'Zhuge Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:Zoom', 'wiki', 'Zoom', 'Zoom', CURRENT_TIMESTAMP, 0),
    ('wiki:《Dagath 之深渊》登录音乐', 'wiki', '《Dagath 之深渊》登录音乐', '《Dagath 之深渊》登录音乐', CURRENT_TIMESTAMP, 0),
    ('wiki:《Dante 无枷》登录音乐', 'wiki', '《Dante 无枷》登录音乐', '《Dante 无枷》登录音乐', CURRENT_TIMESTAMP, 0),
    ('wiki:《Jade之影》登录音乐', 'wiki', '《Jade之影》登录音乐', '《Jade之影》登录音乐', CURRENT_TIMESTAMP, 0),
    ('wiki:《九重天》登录音乐', 'wiki', '《九重天》登录音乐', '《九重天》登录音乐', CURRENT_TIMESTAMP, 0),
    ('wiki:《墙中低语》登录音乐', 'wiki', '《墙中低语》登录音乐', '《墙中低语》登录音乐', CURRENT_TIMESTAMP, 0),
    ('wiki:《惊惧之心》登录音乐', 'wiki', '《惊惧之心》登录音乐', '《惊惧之心》登录音乐', CURRENT_TIMESTAMP, 0),
    ('wiki:《新纪之战》登录音乐', 'wiki', '《新纪之战》登录音乐', '《新纪之战》登录音乐', CURRENT_TIMESTAMP, 0),
    ('wiki:《破障者》登录音乐', 'wiki', '《破障者》登录音乐', '《破障者》登录音乐', CURRENT_TIMESTAMP, 0),
    ('wiki:《福尔图娜》登录音乐', 'wiki', '《福尔图娜》登录音乐', '《福尔图娜》登录音乐', CURRENT_TIMESTAMP, 0),
    ('wiki:《航道星舰全面改造》登录音乐', 'wiki', '《航道星舰全面改造》登录音乐', '《航道星舰全面改造》登录音乐', CURRENT_TIMESTAMP, 0),
    ('wiki:一击必杀', 'wiki', '一击必杀', '一击必杀', CURRENT_TIMESTAMP, 0),
    ('wiki:三伏天', 'wiki', '三伏天', '三伏天', CURRENT_TIMESTAMP, 0),
    ('wiki:三叶坚韧', 'wiki', '三叶坚韧', '三叶坚韧', CURRENT_TIMESTAMP, 0),
    ('wiki:三宝聚', 'wiki', '三宝聚', '三宝聚', CURRENT_TIMESTAMP, 0),
    ('wiki:三尾额叶鲤', 'wiki', '三尾额叶鲤', '三尾额叶鲤', CURRENT_TIMESTAMP, 0),
    ('wiki:三线琴', 'wiki', '三线琴', '三线琴', CURRENT_TIMESTAMP, 0),
    ('wiki:不朽打击', 'wiki', '不朽打击', '不朽打击', CURRENT_TIMESTAMP, 0),
    ('wiki:丑恶之物', 'wiki', '丑恶之物', '丑恶之物', CURRENT_TIMESTAMP, 0),
    ('wiki:专心致志', 'wiki', '专心致志', '专心致志', CURRENT_TIMESTAMP, 0),
    ('wiki:专精 1.0', 'wiki', '专精 1.0', '专精 1.0', CURRENT_TIMESTAMP, 0),
    ('wiki:专精 2.0', 'wiki', '专精 2.0', '专精 2.0', CURRENT_TIMESTAMP, 0),
    ('wiki:专精 3.0', 'wiki', '专精 3.0', '专精 3.0', CURRENT_TIMESTAMP, 0),
    ('wiki:专精 3.0/Madurai', 'wiki', '专精 3.0/Madurai', '专精 3.0/Madurai', CURRENT_TIMESTAMP, 0),
    ('wiki:专精 3.0/Naramon', 'wiki', '专精 3.0/Naramon', '专精 3.0/Naramon', CURRENT_TIMESTAMP, 0),
    ('wiki:专精 3.0/Unairu', 'wiki', '专精 3.0/Unairu', '专精 3.0/Unairu', CURRENT_TIMESTAMP, 0),
    ('wiki:专精 3.0/Vazarin', 'wiki', '专精 3.0/Vazarin', '专精 3.0/Vazarin', CURRENT_TIMESTAMP, 0),
    ('wiki:专精 3.0/Zenurik', 'wiki', '专精 3.0/Zenurik', '专精 3.0/Zenurik', CURRENT_TIMESTAMP, 0),
    ('wiki:专精晶体', 'wiki', '专精晶体', '专精晶体', CURRENT_TIMESTAMP, 0),
    ('wiki:业珀', 'wiki', '业珀', '业珀', CURRENT_TIMESTAMP, 0),
    ('wiki:丝蛛皇', 'wiki', '丝蛛皇', '丝蛛皇', CURRENT_TIMESTAMP, 0),
    ('wiki:中断', 'wiki', '中断', '中断', CURRENT_TIMESTAMP, 0),
    ('wiki:中枢Simaris', 'wiki', '中枢Simaris', '中枢Simaris', CURRENT_TIMESTAMP, 0),
    ('wiki:中枢Simaris/语录', 'wiki', '中枢Simaris/语录', '中枢Simaris/语录', CURRENT_TIMESTAMP, 0),
    ('wiki:中枢城堡', 'wiki', '中枢城堡', '中枢城堡', CURRENT_TIMESTAMP, 0),
    ('wiki:中枢塔尖', 'wiki', '中枢塔尖', '中枢塔尖', CURRENT_TIMESTAMP, 0),
    ('wiki:中枢赛伊', 'wiki', '中枢赛伊', '中枢赛伊', CURRENT_TIMESTAMP, 0),
    ('wiki:中空子弹', 'wiki', '中空子弹', '中空子弹', CURRENT_TIMESTAMP, 0),
    ('wiki:主要', 'wiki', '分类:主武器', '主要', CURRENT_TIMESTAMP, 0),
    ('wiki:主要武器赋能槽连接器', 'wiki', '主要武器赋能槽连接器', '主要武器赋能槽连接器', CURRENT_TIMESTAMP, 0),
    ('wiki:主要熟练', 'wiki', '主要熟练', '主要熟练', CURRENT_TIMESTAMP, 0),
    ('wiki:主题曲', 'wiki', '主题曲', '主题曲', CURRENT_TIMESTAMP, 0),
    ('wiki:丽兹', 'wiki', '丽兹', '丽兹', CURRENT_TIMESTAMP, 0),
    ('wiki:九重天', 'wiki', '九重天', '九重天', CURRENT_TIMESTAMP, 0),
    ('wiki:云暴山碎', 'wiki', '云暴山碎', '云暴山碎', CURRENT_TIMESTAMP, 0),
    ('wiki:亡灵节外观', 'wiki', '亡灵节外观', '亡灵节外观', CURRENT_TIMESTAMP, 0),
    ('wiki:亡灵节武器外观包', 'wiki', '亡灵节武器外观包', '亡灵节武器外观包', CURRENT_TIMESTAMP, 0),
    ('wiki:亡灵节武器外观包II', 'wiki', '亡灵节武器外观包II', '亡灵节武器外观包II', CURRENT_TIMESTAMP, 0),
    ('wiki:亡灵节武器外观包IV', 'wiki', '亡灵节武器外观包IV', '亡灵节武器外观包IV', CURRENT_TIMESTAMP, 0),
    ('wiki:亡灵节行头', 'wiki', '亡灵节行头', '亡灵节行头', CURRENT_TIMESTAMP, 0),
    ('wiki:亡灵节行头II', 'wiki', '亡灵节行头II', '亡灵节行头II', CURRENT_TIMESTAMP, 0),
    ('wiki:亡灵节骑旅', 'wiki', '亡灵节骑旅', '亡灵节骑旅', CURRENT_TIMESTAMP, 0),
    ('wiki:交易系统', 'wiki', '交易系统', '交易系统', CURRENT_TIMESTAMP, 0),
    ('wiki:交织缠绕，永永远远', 'wiki', '交织缠绕，永永远远', '交织缠绕，永永远远', CURRENT_TIMESTAMP, 0),
    ('wiki:亲眼目睹', 'wiki', '亲眼目睹', '亲眼目睹', CURRENT_TIMESTAMP, 0),
    ('wiki:人格超核', 'wiki', '人格超核', '人格超核', CURRENT_TIMESTAMP, 0),
    ('wiki:什长双枪', 'wiki', '什长双枪', '什长双枪', CURRENT_TIMESTAMP, 0),
    ('wiki:什长双枪/大气层模式', 'wiki', '什长双枪/大气层模式', '什长双枪/大气层模式', CURRENT_TIMESTAMP, 0),
    ('wiki:仙女', 'wiki', '仙女', '仙女', CURRENT_TIMESTAMP, 0),
    ('wiki:仙女Prime', 'wiki', '仙女Prime', '仙女Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:以硬碰硬', 'wiki', '以硬碰硬', '以硬碰硬', CURRENT_TIMESTAMP, 0),
    ('wiki:仲裁', 'wiki', '仲裁警报', '仲裁', CURRENT_TIMESTAMP, 0),
    ('wiki:仲裁警报', 'wiki', '仲裁警报', '仲裁警报', CURRENT_TIMESTAMP, 0),
    ('wiki:任务', 'wiki', '任务', '任务', CURRENT_TIMESTAMP, 0),
    ('wiki:任务奖励', 'wiki', '任务奖励', '任务奖励', CURRENT_TIMESTAMP, 0),
    ('wiki:伊格尼斯', 'wiki', '伊格尼斯', '伊格尼斯', CURRENT_TIMESTAMP, 0),
    ('wiki:伊格尼斯亡魂', 'wiki', '伊格尼斯亡魂', '伊格尼斯亡魂', CURRENT_TIMESTAMP, 0),
    ('wiki:伊舍兄弟之石', 'wiki', '伊舍兄弟之石', '伊舍兄弟之石', CURRENT_TIMESTAMP, 0),
    ('wiki:传承种收割', 'wiki', '传承种收割', '传承种收割', CURRENT_TIMESTAMP, 0),
    ('wiki:伤害', 'wiki', '伤害', '伤害', CURRENT_TIMESTAMP, 0),
    ('wiki:伤害 1.0', 'wiki', '伤害 1.0', '伤害 1.0', CURRENT_TIMESTAMP, 0),
    ('wiki:伤害 1.0/交互机制', 'wiki', '伤害 1.0/交互机制', '伤害 1.0/交互机制', CURRENT_TIMESTAMP, 0),
    ('wiki:伤害 2.0', 'wiki', '伤害 2.0', '伤害 2.0', CURRENT_TIMESTAMP, 0),
    ('wiki:伤害 2.0/Corpus（生命类型）', 'wiki', '伤害 2.0/Corpus（生命类型）', '伤害 2.0/Corpus（生命类型）', CURRENT_TIMESTAMP, 0),
    ('wiki:伤害 2.0/Grineer（生命类型）', 'wiki', '伤害 2.0/Grineer（生命类型）', '伤害 2.0/Grineer（生命类型）', CURRENT_TIMESTAMP, 0),
    ('wiki:伤害 2.0/Infested（生命类型）', 'wiki', '伤害 2.0/Infested（生命类型）', '伤害 2.0/Infested（生命类型）', CURRENT_TIMESTAMP, 0),
    ('wiki:伤害 2.0/Orokin（生命类型）', 'wiki', '伤害 2.0/Orokin（生命类型）', '伤害 2.0/Orokin（生命类型）', CURRENT_TIMESTAMP, 0),
    ('wiki:伤害 2.0/Sentient（生命类型）', 'wiki', '伤害 2.0/Sentient（生命类型）', '伤害 2.0/Sentient（生命类型）', CURRENT_TIMESTAMP, 0),
    ('wiki:伤害 2.0/Tau伤害', 'wiki', '伤害 2.0/Tau伤害', '伤害 2.0/Tau伤害', CURRENT_TIMESTAMP, 0),
    ('wiki:伤害 2.0/低语者（生命类型）', 'wiki', '伤害 2.0/低语者（生命类型）', '伤害 2.0/低语者（生命类型）', CURRENT_TIMESTAMP, 0),
    ('wiki:伤害 2.0/冰冻伤害', 'wiki', '伤害 2.0/冰冻伤害', '伤害 2.0/冰冻伤害', CURRENT_TIMESTAMP, 0),
    ('wiki:伤害 2.0/冲击伤害', 'wiki', '伤害 2.0/冲击伤害', '伤害 2.0/冲击伤害', CURRENT_TIMESTAMP, 0),
    ('wiki:伤害 2.0/切割伤害', 'wiki', '伤害 2.0/切割伤害', '伤害 2.0/切割伤害', CURRENT_TIMESTAMP, 0),
    ('wiki:伤害 2.0/化石', 'wiki', '伤害 2.0/化石', '伤害 2.0/化石', CURRENT_TIMESTAMP, 0),
    ('wiki:伤害 2.0/原型护盾', 'wiki', '伤害 2.0/原型护盾', '伤害 2.0/原型护盾', CURRENT_TIMESTAMP, 0),
    ('wiki:伤害 2.0/合一众（生命类型）', 'wiki', '伤害 2.0/合一众（生命类型）', '伤害 2.0/合一众（生命类型）', CURRENT_TIMESTAMP, 0),
    ('wiki:伤害 2.0/合金装甲', 'wiki', '伤害 2.0/合金装甲', '伤害 2.0/合金装甲', CURRENT_TIMESTAMP, 0),
    ('wiki:伤害 2.0/处决伤害', 'wiki', '伤害 2.0/处决伤害', '伤害 2.0/处决伤害', CURRENT_TIMESTAMP, 0),
    ('wiki:伤害 2.0/复制肉体', 'wiki', '伤害 2.0/复制肉体', '伤害 2.0/复制肉体', CURRENT_TIMESTAMP, 0),
    ('wiki:伤害 2.0/并合Corpus（生命类型）', 'wiki', '伤害 2.0/并合Corpus（生命类型）', '伤害 2.0/并合Corpus（生命类型）', CURRENT_TIMESTAMP, 0),
    ('wiki:伤害 2.0/感染肉体', 'wiki', '伤害 2.0/感染肉体', '伤害 2.0/感染肉体', CURRENT_TIMESTAMP, 0),
    ('wiki:伤害 2.0/感染肌腱', 'wiki', '伤害 2.0/感染肌腱', '伤害 2.0/感染肌腱', CURRENT_TIMESTAMP, 0),
    ('wiki:伤害 2.0/扎里曼（生命类型）', 'wiki', '伤害 2.0/扎里曼（生命类型）', '伤害 2.0/扎里曼（生命类型）', CURRENT_TIMESTAMP, 0),
    ('wiki:伤害 2.0/护盾', 'wiki', '伤害 2.0/护盾', '伤害 2.0/护盾', CURRENT_TIMESTAMP, 0),
    ('wiki:伤害 2.0/无情表面', 'wiki', '伤害 2.0/无情表面', '伤害 2.0/无情表面', CURRENT_TIMESTAMP, 0),
    ('wiki:伤害 2.0/机械', 'wiki', '伤害 2.0/机械', '伤害 2.0/机械', CURRENT_TIMESTAMP, 0),
    ('wiki:伤害 2.0/毒气伤害', 'wiki', '伤害 2.0/毒气伤害', '伤害 2.0/毒气伤害', CURRENT_TIMESTAMP, 0),
    ('wiki:伤害 2.0/毒素伤害', 'wiki', '伤害 2.0/毒素伤害', '伤害 2.0/毒素伤害', CURRENT_TIMESTAMP, 0),
    ('wiki:伤害 2.0/火卫二Infested（生命类型）', 'wiki', '伤害 2.0/火卫二Infested（生命类型）', '伤害 2.0/火卫二Infested（生命类型）', CURRENT_TIMESTAMP, 0),
    ('wiki:伤害 2.0/火焰伤害', 'wiki', '伤害 2.0/火焰伤害', '伤害 2.0/火焰伤害', CURRENT_TIMESTAMP, 0),
    ('wiki:伤害2.0/炽蛇军', 'wiki', '伤害2.0/炽蛇军', '伤害2.0/炽蛇军', CURRENT_TIMESTAMP, 0),
    ('wiki:伤害 2.0/炽蛇军（生命类型）', 'wiki', '伤害 2.0/炽蛇军（生命类型）', '伤害 2.0/炽蛇军（生命类型）', CURRENT_TIMESTAMP, 0),
    ('wiki:伤害 2.0/爆炸伤害', 'wiki', '伤害 2.0/爆炸伤害', '伤害 2.0/爆炸伤害', CURRENT_TIMESTAMP, 0),
    ('wiki:伤害 2.0/物件', 'wiki', '伤害 2.0/物件', '伤害 2.0/物件', CURRENT_TIMESTAMP, 0),
    ('wiki:伤害 2.0/电击伤害', 'wiki', '伤害 2.0/电击伤害', '伤害 2.0/电击伤害', CURRENT_TIMESTAMP, 0),
    ('wiki:伤害 2.0/病毒伤害', 'wiki', '伤害 2.0/病毒伤害', '伤害 2.0/病毒伤害', CURRENT_TIMESTAMP, 0),
    ('wiki:伤害 2.0/真实伤害', 'wiki', '伤害 2.0/真实伤害', '伤害 2.0/真实伤害', CURRENT_TIMESTAMP, 0),
    ('wiki:伤害 2.0/磁力伤害', 'wiki', '伤害 2.0/磁力伤害', '伤害 2.0/磁力伤害', CURRENT_TIMESTAMP, 0),
    ('wiki:伤害 2.0/科腐者（生命类型）', 'wiki', '伤害 2.0/科腐者（生命类型）', '伤害 2.0/科腐者（生命类型）', CURRENT_TIMESTAMP, 0),
    ('wiki:伤害 2.0/穿刺伤害', 'wiki', '伤害 2.0/穿刺伤害', '伤害 2.0/穿刺伤害', CURRENT_TIMESTAMP, 0),
    ('wiki:伤害 2.0/肉体', 'wiki', '伤害 2.0/肉体', '伤害 2.0/肉体', CURRENT_TIMESTAMP, 0),
    ('wiki:伤害 2.0/腐蚀伤害', 'wiki', '伤害 2.0/腐蚀伤害', '伤害 2.0/腐蚀伤害', CURRENT_TIMESTAMP, 0),
    ('wiki:伤害 2.0/虚空伤害', 'wiki', '伤害 2.0/虚空伤害', '伤害 2.0/虚空伤害', CURRENT_TIMESTAMP, 0),
    ('wiki:伤害 2.0/赤毒Grineer（生命类型）', 'wiki', '伤害 2.0/赤毒Grineer（生命类型）', '伤害 2.0/赤毒Grineer（生命类型）', CURRENT_TIMESTAMP, 0),
    ('wiki:伤害 2.0/辐射伤害', 'wiki', '伤害 2.0/辐射伤害', '伤害 2.0/辐射伤害', CURRENT_TIMESTAMP, 0),
    ('wiki:伤害 2.0/铁制装甲', 'wiki', '伤害 2.0/铁制装甲', '伤害 2.0/铁制装甲', CURRENT_TIMESTAMP, 0),
    ('wiki:伤害/Tenno护甲', 'wiki', '伤害/Tenno护甲', '伤害/Tenno护甲', CURRENT_TIMESTAMP, 0),
    ('wiki:伤害/Tenno护盾', 'wiki', '伤害/Tenno护盾', '伤害/Tenno护盾', CURRENT_TIMESTAMP, 0),
    ('wiki:伤害/Tenno肉体', 'wiki', '伤害/Tenno肉体', '伤害/Tenno肉体', CURRENT_TIMESTAMP, 0),
    ('wiki:伤害减免', 'wiki', '伤害减免', '伤害减免', CURRENT_TIMESTAMP, 0),
    ('wiki:伤害衰减', 'wiki', '伤害衰减', '伤害衰减', CURRENT_TIMESTAMP, 0),
    ('wiki:佐伦双斧', 'wiki', '佐伦双斧', '佐伦双斧', CURRENT_TIMESTAMP, 0),
    ('wiki:佐伦双斧Prime', 'wiki', '佐伦双斧Prime', '佐伦双斧Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:何为吾命', 'wiki', '何为吾命', '何为吾命', CURRENT_TIMESTAMP, 0),
    ('wiki:你的本质', 'wiki', '你的本质', '你的本质', CURRENT_TIMESTAMP, 0),
    ('wiki:佩兰数列', 'wiki', '佩兰数列', '佩兰数列', CURRENT_TIMESTAMP, 0),
    ('wiki:佩兰数列竞技场', 'wiki', '佩兰数列竞技场', '佩兰数列竞技场', CURRENT_TIMESTAMP, 0),
    ('wiki:佩兰数列/语录', 'wiki', '佩兰数列/语录', '佩兰数列/语录', CURRENT_TIMESTAMP, 0),
    ('wiki:佩拉姆鱼叉', 'wiki', '佩拉姆鱼叉', '佩拉姆鱼叉', CURRENT_TIMESTAMP, 0),
    ('wiki:佩莱臻抗原', 'wiki', '佩莱臻抗原', '佩莱臻抗原', CURRENT_TIMESTAMP, 0),
    ('wiki:佩里塔叛乱', 'wiki', '佩里塔叛乱', '佩里塔叛乱', CURRENT_TIMESTAMP, 0),
    ('wiki:使节', 'wiki', '使节', '使节', CURRENT_TIMESTAMP, 0),
    ('wiki:侍刃', 'wiki', '侍刃', '侍刃', CURRENT_TIMESTAMP, 0),
    ('wiki:侍刃Prime', 'wiki', '侍刃Prime', '侍刃Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:侦察兵', 'wiki', '侦察兵', '侦察兵', CURRENT_TIMESTAMP, 0),
    ('wiki:侦察者', 'wiki', '侦察者', '侦察者', CURRENT_TIMESTAMP, 0),
    ('wiki:侦查员护甲组合包', 'wiki', '侦查员护甲组合包', '侦查员护甲组合包', CURRENT_TIMESTAMP, 0),
    ('wiki:侵袭', 'wiki', '侵袭', '侵袭', CURRENT_TIMESTAMP, 0),
    ('wiki:保卫者赋能', 'wiki', '保卫者赋能', '保卫者赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:保育活动', 'wiki', '保育活动', '保育活动', CURRENT_TIMESTAMP, 0),
    ('wiki:保障披饰', 'wiki', '保障披饰', '保障披饰', CURRENT_TIMESTAMP, 0),
    ('wiki:保障鱼鹰', 'wiki', '保障鱼鹰', '保障鱼鹰', CURRENT_TIMESTAMP, 0),
    ('wiki:信条', 'wiki', '信条', '信条', CURRENT_TIMESTAMP, 0),
    ('wiki:信条典客', 'wiki', '信条典客', '信条典客', CURRENT_TIMESTAMP, 0),
    ('wiki:信条冷冻光束步枪', 'wiki', '信条冷冻光束步枪', '信条冷冻光束步枪', CURRENT_TIMESTAMP, 0),
    ('wiki:信条弧电离子枪', 'wiki', '信条弧电离子枪', '信条弧电离子枪', CURRENT_TIMESTAMP, 0),
    ('wiki:信条德特昂', 'wiki', '信条德特昂', '信条德特昂', CURRENT_TIMESTAMP, 0),
    ('wiki:信条斯派克斯', 'wiki', '信条斯派克斯', '信条斯派克斯', CURRENT_TIMESTAMP, 0),
    ('wiki:信条枢密', 'wiki', '信条枢密', '信条枢密', CURRENT_TIMESTAMP, 0),
    ('wiki:信条格里高利', 'wiki', '信条格里高利', '信条格里高利', CURRENT_TIMESTAMP, 0),
    ('wiki:信条特拉', 'wiki', '信条特拉', '信条特拉', CURRENT_TIMESTAMP, 0),
    ('wiki:信条纵横双枪', 'wiki', '信条纵横双枪', '信条纵横双枪', CURRENT_TIMESTAMP, 0),
    ('wiki:信条莉薇娅', 'wiki', '信条莉薇娅', '信条莉薇娅', CURRENT_TIMESTAMP, 0),
    ('wiki:信条通量步枪', 'wiki', '信条通量步枪', '信条通量步枪', CURRENT_TIMESTAMP, 0),
    ('wiki:信条量子切割器', 'wiki', '信条量子切割器', '信条量子切割器', CURRENT_TIMESTAMP, 0),
    ('wiki:信条铁晶磁轨炮', 'wiki', '信条铁晶磁轨炮', '信条铁晶磁轨炮', CURRENT_TIMESTAMP, 0),
    ('wiki:信条集议', 'wiki', '信条集议', '信条集议', CURRENT_TIMESTAMP, 0),
    ('wiki:俯冲轰炸', 'wiki', '俯冲轰炸', '俯冲轰炸', CURRENT_TIMESTAMP, 0),
    ('wiki:候选者', 'wiki', '候选者', '候选者', CURRENT_TIMESTAMP, 0),
    ('wiki:债务债券', 'wiki', '债务债券', '债务债券', CURRENT_TIMESTAMP, 0),
    ('wiki:停靠间', 'wiki', '停靠间', '停靠间', CURRENT_TIMESTAMP, 0),
    ('wiki:偷袭', 'wiki', '偷袭', '偷袭', CURRENT_TIMESTAMP, 0),
    ('wiki:储存容器', 'wiki', '储存容器', '储存容器', CURRENT_TIMESTAMP, 0),
    ('wiki:储存容器资源掉落表', 'wiki', '储存容器资源掉落表', '储存容器资源掉落表', CURRENT_TIMESTAMP, 0),
    ('wiki:傲金光化者', 'wiki', '傲金光化者', '傲金光化者', CURRENT_TIMESTAMP, 0),
    ('wiki:傲金杖兵', 'wiki', '傲金杖兵', '傲金杖兵', CURRENT_TIMESTAMP, 0),
    ('wiki:傲金极冻恐鸟', 'wiki', '傲金极冻恐鸟', '傲金极冻恐鸟', CURRENT_TIMESTAMP, 0),
    ('wiki:傲金终极者', 'wiki', '傲金终极者', '傲金终极者', CURRENT_TIMESTAMP, 0),
    ('wiki:傲金重火恐鸟', 'wiki', '傲金重火恐鸟', '傲金重火恐鸟', CURRENT_TIMESTAMP, 0),
    ('wiki:傲金锁战蛛形机', 'wiki', '傲金锁战蛛形机', '傲金锁战蛛形机', CURRENT_TIMESTAMP, 0),
    ('wiki:元核双爪外观', 'wiki', '元核双爪外观', '元核双爪外观', CURRENT_TIMESTAMP, 0),
    ('wiki:元素恶癖', 'wiki', '元素恶癖', '元素恶癖', CURRENT_TIMESTAMP, 0),
    ('wiki:元素转换', 'wiki', '元素转换', '元素转换', CURRENT_TIMESTAMP, 0),
    ('wiki:兄弟之石', 'wiki', '兄弟之石', '兄弟之石', CURRENT_TIMESTAMP, 0),
    ('wiki:兄弟死了，只剩卡尔', 'wiki', '兄弟死了，只剩卡尔', '兄弟死了，只剩卡尔', CURRENT_TIMESTAMP, 0),
    ('wiki:光环Forma', 'wiki', '光环Forma', '光环Forma', CURRENT_TIMESTAMP, 0),
    ('wiki:光辉的夜灵碎片', 'wiki', '光辉的夜灵碎片', '光辉的夜灵碎片', CURRENT_TIMESTAMP, 0),
    ('wiki:克洛诺斯', 'wiki', '克洛诺斯', '克洛诺斯', CURRENT_TIMESTAMP, 0),
    ('wiki:克纳克斯', 'wiki', '克纳克斯', '克纳克斯', CURRENT_TIMESTAMP, 0),
    ('wiki:克鲁古尔', 'wiki', '克鲁古尔', '克鲁古尔', CURRENT_TIMESTAMP, 0),
    ('wiki:全能Forma', 'wiki', '全能Forma', '全能Forma', CURRENT_TIMESTAMP, 0),
    ('wiki:六人组（集团）', 'wiki', '六人组（集团）', '六人组（集团）', CURRENT_TIMESTAMP, 0),
    ('wiki:六醇燃剂', 'wiki', '六醇燃剂', '六醇燃剂', CURRENT_TIMESTAMP, 0),
    ('wiki:兰卡', 'wiki', '兰卡', '兰卡', CURRENT_TIMESTAMP, 0),
    ('wiki:内务无人机', 'wiki', '内务无人机', '内务无人机', CURRENT_TIMESTAMP, 0),
    ('wiki:内源之力', 'wiki', '内源之力', '内源之力', CURRENT_TIMESTAMP, 0),
    ('wiki:内源之力/命令', 'wiki', '内源之力/命令', '内源之力/命令', CURRENT_TIMESTAMP, 0),
    ('wiki:内源之力/工程', 'wiki', '内源之力/工程', '内源之力/工程', CURRENT_TIMESTAMP, 0),
    ('wiki:内源之力/战术', 'wiki', '内源之力/战术', '内源之力/战术', CURRENT_TIMESTAMP, 0),
    ('wiki:内源之力/操纵', 'wiki', '内源之力/操纵', '内源之力/操纵', CURRENT_TIMESTAMP, 0),
    ('wiki:内源之力/枪炮', 'wiki', '内源之力/枪炮', '内源之力/枪炮', CURRENT_TIMESTAMP, 0),
    ('wiki:内源之力/漂泊者/战斗', 'wiki', '内源之力/漂泊者/战斗', '内源之力/漂泊者/战斗', CURRENT_TIMESTAMP, 0),
    ('wiki:内源之力/漂泊者/机遇', 'wiki', '内源之力/漂泊者/机遇', '内源之力/漂泊者/机遇', CURRENT_TIMESTAMP, 0),
    ('wiki:内源之力/漂泊者/韧性', 'wiki', '内源之力/漂泊者/韧性', '内源之力/漂泊者/韧性', CURRENT_TIMESTAMP, 0),
    ('wiki:内源之力/漂泊者/骑术', 'wiki', '内源之力/漂泊者/骑术', '内源之力/漂泊者/骑术', CURRENT_TIMESTAMP, 0),
    ('wiki:内融核心', 'wiki', '内融核心', '内融核心', CURRENT_TIMESTAMP, 0),
    ('wiki:军备主管', 'wiki', '军备主管', '军备主管', CURRENT_TIMESTAMP, 0),
    ('wiki:军扇', 'wiki', '军扇', '军扇', CURRENT_TIMESTAMP, 0),
    ('wiki:军扇Prime', 'wiki', '军扇Prime', '军扇Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:军械库', 'wiki', '军械库', '军械库', CURRENT_TIMESTAMP, 0),
    ('wiki:军械库（原声带）', 'wiki', '军械库（原声带）', '军械库（原声带）', CURRENT_TIMESTAMP, 0),
    ('wiki:冥王星', 'wiki', '冥王星', '冥王星', CURRENT_TIMESTAMP, 0),
    ('wiki:冥王星比邻星域', 'wiki', '冥王星比邻星域', '冥王星比邻星域', CURRENT_TIMESTAMP, 0),
    ('wiki:冬日组合包', 'wiki', '冬日组合包', '冬日组合包', CURRENT_TIMESTAMP, 0),
    ('wiki:冰冷刃缘', 'wiki', '冰冷刃缘', '冰冷刃缘', CURRENT_TIMESTAMP, 0),
    ('wiki:冰翎御盾', 'wiki', '冰翎御盾', '冰翎御盾', CURRENT_TIMESTAMP, 0),
    ('wiki:冲刺', 'wiki', '冲刺', '冲刺', CURRENT_TIMESTAMP, 0),
    ('wiki:冲破天际', 'wiki', '冲破天际', '冲破天际', CURRENT_TIMESTAMP, 0),
    ('wiki:冲锋艇', 'wiki', '冲锋艇', '冲锋艇', CURRENT_TIMESTAMP, 0),
    ('wiki:冷冻光束步枪', 'wiki', '冷冻光束步枪', '冷冻光束步枪', CURRENT_TIMESTAMP, 0),
    ('wiki:冷冻光束步枪破坏者', 'wiki', '冷冻光束步枪破坏者', '冷冻光束步枪破坏者', CURRENT_TIMESTAMP, 0),
    ('wiki:冷面狂怒', 'wiki', '冷面狂怒', '冷面狂怒', CURRENT_TIMESTAMP, 0),
    ('wiki:净化者1', 'wiki', '净化者1', '净化者1', CURRENT_TIMESTAMP, 0),
    ('wiki:准确射手', 'wiki', '准确射手', '准确射手', CURRENT_TIMESTAMP, 0),
    ('wiki:凝目', 'wiki', '凝目', '凝目', CURRENT_TIMESTAMP, 0),
    ('wiki:凤殁', 'wiki', '凤殁', '凤殁', CURRENT_TIMESTAMP, 0),
    ('wiki:凯旋之爪', 'wiki', '凯旋之爪', '凯旋之爪', CURRENT_TIMESTAMP, 0),
    ('wiki:凯旋之爪Prime', 'wiki', '凯旋之爪Prime', '凯旋之爪Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:凯旋将军', 'wiki', '凯旋将军', '凯旋将军', CURRENT_TIMESTAMP, 0),
    ('wiki:凯旋将军破坏者', 'wiki', '凯旋将军破坏者', '凯旋将军破坏者', CURRENT_TIMESTAMP, 0),
    ('wiki:凯洛斯特', 'wiki', '凯洛斯特', '凯洛斯特', CURRENT_TIMESTAMP, 0),
    ('wiki:凯洛斯特Prime', 'wiki', '凯洛斯特Prime', '凯洛斯特Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:凯瑞斯双刀', 'wiki', '凯瑞斯双刀', '凯瑞斯双刀', CURRENT_TIMESTAMP, 0),
    ('wiki:凯瑞斯双刀Prime', 'wiki', '凯瑞斯双刀Prime', '凯瑞斯双刀Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:击倒', 'wiki', '击倒', '击倒', CURRENT_TIMESTAMP, 0),
    ('wiki:击溃合一众', 'wiki', '击溃合一众', '击溃合一众', CURRENT_TIMESTAMP, 0),
    ('wiki:刀锋弹舞', 'wiki', '刀锋弹舞', '刀锋弹舞', CURRENT_TIMESTAMP, 0),
    ('wiki:分离', 'wiki', '分离', '分离', CURRENT_TIMESTAMP, 0),
    ('wiki:分离Prime', 'wiki', '分离Prime', '分离Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:分类:Archwing枪械', 'wiki', '分类:Archwing枪械', '分类:Archwing枪械', CURRENT_TIMESTAMP, 0),
    ('wiki:分类:MOD', 'wiki', '分类:MOD', '分类:MOD', CURRENT_TIMESTAMP, 0),
    ('wiki:分类:Polearm', 'wiki', '分类:长柄武器', '分类:Polearm', CURRENT_TIMESTAMP, 0),
    ('wiki:分类:Prime版MOD', 'wiki', '分类:Prime版MOD', '分类:Prime版MOD', CURRENT_TIMESTAMP, 0),
    ('wiki:分类:Syndicate Offerings', 'wiki', '分类:Syndicate Offerings', '分类:Syndicate Offerings', CURRENT_TIMESTAMP, 0),
    ('wiki:分类:主武器', 'wiki', '分类:主武器', '分类:主武器', CURRENT_TIMESTAMP, 0),
    ('wiki:分类:侍刃', 'wiki', '分类:侍刃', '分类:侍刃', CURRENT_TIMESTAMP, 0),
    ('wiki:分类:光环MOD', 'wiki', '分类:光环MOD', '分类:光环MOD', CURRENT_TIMESTAMP, 0),
    ('wiki:分类:剑', 'wiki', '分类:剑', '分类:剑', CURRENT_TIMESTAMP, 0),
    ('wiki:分类:剑盾', 'wiki', '分类:剑盾', '分类:剑盾', CURRENT_TIMESTAMP, 0),
    ('wiki:分类:剑鞭', 'wiki', '分类:剑鞭', '分类:剑鞭', CURRENT_TIMESTAMP, 0),
    ('wiki:分类:副武器', 'wiki', '分类:副武器', '分类:副武器', CURRENT_TIMESTAMP, 0),
    ('wiki:分类:匕首', 'wiki', '分类:匕首', '分类:匕首', CURRENT_TIMESTAMP, 0),
    ('wiki:分类:华丽外观', 'wiki', '分类:华丽外观', '分类:华丽外观', CURRENT_TIMESTAMP, 0),
    ('wiki:分类:双侍刃', 'wiki', '分类:双侍刃', '分类:双侍刃', CURRENT_TIMESTAMP, 0),
    ('wiki:分类:双剑', 'wiki', '分类:双剑', '分类:双剑', CURRENT_TIMESTAMP, 0),
    ('wiki:分类:双匕首', 'wiki', '分类:双匕首', '分类:双匕首', CURRENT_TIMESTAMP, 0),
    ('wiki:分类:双截棍', 'wiki', '分类:双截棍', '分类:双截棍', CURRENT_TIMESTAMP, 0),
    ('wiki:分类:双手侍刃', 'wiki', '分类:双手侍刃', '分类:双手侍刃', CURRENT_TIMESTAMP, 0),
    ('wiki:分类:双爪', 'wiki', '分类:双爪', '分类:双爪', CURRENT_TIMESTAMP, 0),
    ('wiki:分类:噩梦MOD', 'wiki', '分类:噩梦MOD', '分类:噩梦MOD', CURRENT_TIMESTAMP, 0),
    ('wiki:分类:大砍刀', 'wiki', '分类:大砍刀', '分类:大砍刀', CURRENT_TIMESTAMP, 0),
    ('wiki:分类:头盔', 'wiki', '分类:头盔', '分类:头盔', CURRENT_TIMESTAMP, 0),
    ('wiki:分类:巨刃', 'wiki', '分类:巨刃', '分类:巨刃', CURRENT_TIMESTAMP, 0),
    ('wiki:分类:战刃', 'wiki', '分类:战刃', '分类:战刃', CURRENT_TIMESTAMP, 0),
    ('wiki:分类:战甲', 'wiki', '分类:战甲', '分类:战甲', CURRENT_TIMESTAMP, 0),
    ('wiki:分类:拐刃', 'wiki', '分类:拐刃', '分类:拐刃', CURRENT_TIMESTAMP, 0),
    ('wiki:分类:拳套', 'wiki', '分类:拳套', '分类:拳套', CURRENT_TIMESTAMP, 0),
    ('wiki:分类:搏击', 'wiki', '分类:搏击', '分类:搏击', CURRENT_TIMESTAMP, 0),
    ('wiki:分类:更新记录', 'wiki', '分类:更新记录', '分类:更新记录', CURRENT_TIMESTAMP, 0),
    ('wiki:分类:机制研究', 'wiki', '分类:机制研究', '分类:机制研究', CURRENT_TIMESTAMP, 0),
    ('wiki:分类:枪刃', 'wiki', '分类:枪刃', '分类:枪刃', CURRENT_TIMESTAMP, 0),
    ('wiki:分类:架式MOD', 'wiki', '分类:架式MOD', '分类:架式MOD', CURRENT_TIMESTAMP, 0),
    ('wiki:分类:武器', 'wiki', '分类:武器', '分类:武器', CURRENT_TIMESTAMP, 0),
    ('wiki:分类:武器特殊功能MOD', 'wiki', '分类:武器特殊功能MOD', '分类:武器特殊功能MOD', CURRENT_TIMESTAMP, 0),
    ('wiki:分类:武扇', 'wiki', '分类:武扇', '分类:武扇', CURRENT_TIMESTAMP, 0),
    ('wiki:分类:气解MOD', 'wiki', '分类:气解MOD', '分类:气解MOD', CURRENT_TIMESTAMP, 0),
    ('wiki:分类:活动', 'wiki', '分类:活动', '分类:活动', CURRENT_TIMESTAMP, 0),
    ('wiki:分类:游戏机制', 'wiki', '分类:游戏机制', '分类:游戏机制', CURRENT_TIMESTAMP, 0),
    ('wiki:分类:电池弹药', 'wiki', '分类:电池弹药', '分类:电池弹药', CURRENT_TIMESTAMP, 0),
    ('wiki:分类:突击锯', 'wiki', '分类:突击锯', '分类:突击锯', CURRENT_TIMESTAMP, 0),
    ('wiki:分类:系列任务', 'wiki', '分类:系列任务', '分类:系列任务', CURRENT_TIMESTAMP, 0),
    ('wiki:分类:细剑', 'wiki', '分类:细剑', '分类:细剑', CURRENT_TIMESTAMP, 0),
    ('wiki:分类:赋能', 'wiki', '分类:赋能', '分类:赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:分类:近战MOD', 'wiki', '分类:近战MOD', '分类:近战MOD', CURRENT_TIMESTAMP, 0),
    ('wiki:分类:近战武器', 'wiki', '分类:近战武器', '分类:近战武器', CURRENT_TIMESTAMP, 0),
    ('wiki:分类:重型镰刀', 'wiki', '分类:重型镰刀', '分类:重型镰刀', CURRENT_TIMESTAMP, 0),
    ('wiki:分类:锤', 'wiki', '分类:锤', '分类:锤', CURRENT_TIMESTAMP, 0),
    ('wiki:分类:镰刀', 'wiki', '分类:镰刀', '分类:镰刀', CURRENT_TIMESTAMP, 0),
    ('wiki:分类:长柄武器', 'wiki', '分类:长柄武器', '分类:长柄武器', CURRENT_TIMESTAMP, 0),
    ('wiki:分类:长棍', 'wiki', '分类:长棍', '分类:长棍', CURRENT_TIMESTAMP, 0),
    ('wiki:分类:鞭', 'wiki', '分类:鞭', '分类:鞭', CURRENT_TIMESTAMP, 0),
    ('wiki:分裂斩斧', 'wiki', '分裂斩斧', '分裂斩斧', CURRENT_TIMESTAMP, 0),
    ('wiki:分裂斩斧Prime', 'wiki', '分裂斩斧Prime', '分裂斩斧Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:切割伤害', 'wiki', '伤害 2.0/切割伤害', '切割伤害', CURRENT_TIMESTAMP, 0),
    ('wiki:切割战机', 'wiki', '切割战机', '切割战机', CURRENT_TIMESTAMP, 0),
    ('wiki:切片哥', 'wiki', '切片哥', '切片哥', CURRENT_TIMESTAMP, 0),
    ('wiki:创伤', 'wiki', '创伤', '创伤', CURRENT_TIMESTAMP, 0),
    ('wiki:创伤Prime', 'wiki', '创伤Prime', '创伤Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:创口溃烂/状态计算', 'wiki', '创口溃烂/状态计算', '创口溃烂/状态计算', CURRENT_TIMESTAMP, 0),
    ('wiki:创始人', 'wiki', '创始人', '创始人', CURRENT_TIMESTAMP, 0),
    ('wiki:利刃豺狼', 'wiki', '利刃豺狼', '利刃豺狼', CURRENT_TIMESTAMP, 0),
    ('wiki:利润收割者圆蛛', 'wiki', '利润收割者圆蛛', '利润收割者圆蛛', CURRENT_TIMESTAMP, 0),
    ('wiki:利爪Mod', 'wiki', '利爪Mod', '利爪Mod', CURRENT_TIMESTAMP, 0),
    ('wiki:利益', 'wiki', '利益', '利益', CURRENT_TIMESTAMP, 0),
    ('wiki:制胜者', 'wiki', '制胜者', '制胜者', CURRENT_TIMESTAMP, 0),
    ('wiki:制胜者（主要）', 'wiki', '制胜者（主要）', '制胜者（主要）', CURRENT_TIMESTAMP, 0),
    ('wiki:制胜者（近战）', 'wiki', '制胜者（近战）', '制胜者（近战）', CURRENT_TIMESTAMP, 0),
    ('wiki:刺杀', 'wiki', '刺杀', '刺杀', CURRENT_TIMESTAMP, 0),
    ('wiki:剃刀之翼', 'wiki', '剃刀之翼', '剃刀之翼', CURRENT_TIMESTAMP, 0),
    ('wiki:前哨战', 'wiki', '前哨战', '前哨战', CURRENT_TIMESTAMP, 0),
    ('wiki:前哨站', 'wiki', '前哨站', '前哨站', CURRENT_TIMESTAMP, 0),
    ('wiki:前装光能炮(武器)', 'wiki', '前装光能炮(武器)', '前装光能炮(武器)', CURRENT_TIMESTAMP, 0),
    ('wiki:剑盾斑蝶外观', 'wiki', '剑盾斑蝶外观', '剑盾斑蝶外观', CURRENT_TIMESTAMP, 0),
    ('wiki:剑风', 'wiki', '剑风', '剑风', CURRENT_TIMESTAMP, 0),
    ('wiki:剥削者圆蛛', 'wiki', '剥削者圆蛛', '剥削者圆蛛', CURRENT_TIMESTAMP, 0),
    ('wiki:副武器', 'wiki', '分类:副武器', '副武器', CURRENT_TIMESTAMP, 0),
    ('wiki:加成与减益效果', 'wiki', '加成与减益效果', '加成与减益效果', CURRENT_TIMESTAMP, 0),
    ('wiki:加扎勒反曲刀', 'wiki', '加扎勒反曲刀', '加扎勒反曲刀', CURRENT_TIMESTAMP, 0),
    ('wiki:加拉亚Prime', 'wiki', '加拉亚Prime', '加拉亚Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:动物本能', 'wiki', '动物本能', '动物本能', CURRENT_TIMESTAMP, 0),
    ('wiki:助燃', 'wiki', '助燃', '助燃', CURRENT_TIMESTAMP, 0),
    ('wiki:勇气披饰', 'wiki', '勇气披饰', '勇气披饰', CURRENT_TIMESTAMP, 0),
    ('wiki:勇气海克', 'wiki', '勇气海克', '勇气海克', CURRENT_TIMESTAMP, 0),
    ('wiki:勒克塔', 'wiki', '勒克塔', '勒克塔', CURRENT_TIMESTAMP, 0),
    ('wiki:北风', 'wiki', '北风', '北风', CURRENT_TIMESTAMP, 0),
    ('wiki:匿踪利爪', 'wiki', '匿踪利爪', '匿踪利爪', CURRENT_TIMESTAMP, 0),
    ('wiki:匿踪型库狛', 'wiki', '匿踪型库狛', '匿踪型库狛', CURRENT_TIMESTAMP, 0),
    ('wiki:午夜电波', 'wiki', '午夜电波', '午夜电波', CURRENT_TIMESTAMP, 0),
    ('wiki:午夜电波/往期系列', 'wiki', '午夜电波/往期系列', '午夜电波/往期系列', CURRENT_TIMESTAMP, 0),
    ('wiki:协议覆盖', 'wiki', '协议覆盖', '协议覆盖', CURRENT_TIMESTAMP, 0),
    ('wiki:协议长剑外观', 'wiki', '协议长剑外观', '协议长剑外观', CURRENT_TIMESTAMP, 0),
    ('wiki:卓越者1.0', 'wiki', '卓越者1.0', '卓越者1.0', CURRENT_TIMESTAMP, 0),
    ('wiki:卓越防御', 'wiki', '卓越防御', '卓越防御', CURRENT_TIMESTAMP, 0),
    ('wiki:单手动作', 'wiki', '单手动作', '单手动作', CURRENT_TIMESTAMP, 0),
    ('wiki:卡其那触须', 'wiki', '卡其那触须', '卡其那触须', CURRENT_TIMESTAMP, 0),
    ('wiki:卡利莫斯', 'wiki', '卡利莫斯', '卡利莫斯', CURRENT_TIMESTAMP, 0),
    ('wiki:卡娅', 'wiki', '卡娅', '卡娅', CURRENT_TIMESTAMP, 0),
    ('wiki:卡帕压力枪', 'wiki', '卡帕压力枪', '卡帕压力枪', CURRENT_TIMESTAMP, 0),
    ('wiki:卡德斯', 'wiki', '卡德斯', '卡德斯', CURRENT_TIMESTAMP, 0),
    ('wiki:卡拉克', 'wiki', '卡拉克', '卡拉克', CURRENT_TIMESTAMP, 0),
    ('wiki:卡拉克亡魂', 'wiki', '卡拉克亡魂', '卡拉克亡魂', CURRENT_TIMESTAMP, 0),
    ('wiki:卡提努之爪', 'wiki', '卡提努之爪', '卡提努之爪', CURRENT_TIMESTAMP, 0),
    ('wiki:卡瓦莱罗', 'wiki', '卡瓦莱罗', '卡瓦莱罗', CURRENT_TIMESTAMP, 0),
    ('wiki:卡瓦莱罗/语录', 'wiki', '卡瓦莱罗/语录', '卡瓦莱罗/语录', CURRENT_TIMESTAMP, 0),
    ('wiki:压制者', 'wiki', '压制者', '压制者', CURRENT_TIMESTAMP, 0),
    ('wiki:压迫点', 'wiki', '压迫点', '压迫点', CURRENT_TIMESTAMP, 0),
    ('wiki:原型战甲', 'wiki', '原型战甲', '原型战甲', CURRENT_TIMESTAMP, 0),
    ('wiki:原子矿融炮', 'wiki', '原子矿融炮', '原子矿融炮', CURRENT_TIMESTAMP, 0),
    ('wiki:原子矿融炮灵化之源', 'wiki', '原子矿融炮灵化之源', '原子矿融炮灵化之源', CURRENT_TIMESTAMP, 0),
    ('wiki:双头蛇', 'wiki', '双头蛇', '双头蛇', CURRENT_TIMESTAMP, 0),
    ('wiki:双子克鲁古尔', 'wiki', '双子克鲁古尔', '双子克鲁古尔', CURRENT_TIMESTAMP, 0),
    ('wiki:双子巴萨克', 'wiki', '双子巴萨克', '双子巴萨克', CURRENT_TIMESTAMP, 0),
    ('wiki:双子恶行', 'wiki', '双子恶行', '双子恶行', CURRENT_TIMESTAMP, 0),
    ('wiki:双子罗格', 'wiki', '双子罗格', '双子罗格', CURRENT_TIMESTAMP, 0),
    ('wiki:双短柄战镰', 'wiki', '双短柄战镰', '双短柄战镰', CURRENT_TIMESTAMP, 0),
    ('wiki:双短柄战镰Prime', 'wiki', '双短柄战镰Prime', '双短柄战镰Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:双簧管', 'wiki', '双簧管', '双簧管', CURRENT_TIMESTAMP, 0),
    ('wiki:双簧管Prime', 'wiki', '双簧管Prime', '双簧管Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:双节尺棍', 'wiki', '双节尺棍', '双节尺棍', CURRENT_TIMESTAMP, 0),
    ('wiki:双衍王境', 'wiki', '双衍王境', '双衍王境', CURRENT_TIMESTAMP, 0),
    ('wiki:双重弹头', 'wiki', '双重弹头', '双重弹头', CURRENT_TIMESTAMP, 0),
    ('wiki:双雄', 'wiki', '双雄', '双雄', CURRENT_TIMESTAMP, 0),
    ('wiki:反物质燃料棒', 'wiki', '反物质燃料棒', '反物质燃料棒', CURRENT_TIMESTAMP, 0),
    ('wiki:反重力榴弹', 'wiki', '反重力榴弹', '反重力榴弹', CURRENT_TIMESTAMP, 0),
    ('wiki:受损', 'wiki', '受损', '受损', CURRENT_TIMESTAMP, 0),
    ('wiki:叛逃', 'wiki', '叛逃', '叛逃', CURRENT_TIMESTAMP, 0),
    ('wiki:古声', 'wiki', '古声', '古声', CURRENT_TIMESTAMP, 0),
    ('wiki:古羽鸟', 'wiki', '古羽鸟', '古羽鸟', CURRENT_TIMESTAMP, 0),
    ('wiki:只为众生', 'wiki', '只为众生', '只为众生', CURRENT_TIMESTAMP, 0),
    ('wiki:只为众生得救赎', 'wiki', '只为众生得救赎', '只为众生得救赎', CURRENT_TIMESTAMP, 0),
    ('wiki:召唤', 'wiki', '召唤', '召唤', CURRENT_TIMESTAMP, 0),
    ('wiki:可拾取物', 'wiki', '可拾取物', '可拾取物', CURRENT_TIMESTAMP, 0),
    ('wiki:可用于铸造的武器', 'wiki', '可用于铸造的武器', '可用于铸造的武器', CURRENT_TIMESTAMP, 0),
    ('wiki:可疑的货物', 'wiki', '可疑的货物', '可疑的货物', CURRENT_TIMESTAMP, 0),
    ('wiki:史度巴', 'wiki', '史度巴', '史度巴', CURRENT_TIMESTAMP, 0),
    ('wiki:史特克灵化之源', 'wiki', '史特克灵化之源', '史特克灵化之源', CURRENT_TIMESTAMP, 0),
    ('wiki:合一众', 'wiki', '合一众', '合一众', CURRENT_TIMESTAMP, 0),
    ('wiki:合一众德拉恐鸟', 'wiki', '合一众德拉恐鸟', '合一众德拉恐鸟', CURRENT_TIMESTAMP, 0),
    ('wiki:合一众狙击手船员', 'wiki', '合一众狙击手船员', '合一众狙击手船员', CURRENT_TIMESTAMP, 0),
    ('wiki:合一众虚能船员', 'wiki', '合一众虚能船员', '合一众虚能船员', CURRENT_TIMESTAMP, 0),
    ('wiki:合一众面障', 'wiki', '合一众面障', '合一众面障', CURRENT_TIMESTAMP, 0),
    ('wiki:合成燃气炮', 'wiki', '合成燃气炮', '合成燃气炮', CURRENT_TIMESTAMP, 0),
    ('wiki:合成燃气炮/大气层模式', 'wiki', '合成燃气炮/大气层模式', '合成燃气炮/大气层模式', CURRENT_TIMESTAMP, 0),
    ('wiki:同伴', 'wiki', '同伴', '同伴', CURRENT_TIMESTAMP, 0),
    ('wiki:后坐力', 'wiki', '后坐力', '后坐力', CURRENT_TIMESTAMP, 0),
    ('wiki:吞噬者', 'wiki', '吞噬者', '吞噬者', CURRENT_TIMESTAMP, 0),
    ('wiki:吸取', 'wiki', '吸取', '吸取', CURRENT_TIMESTAMP, 0),
    ('wiki:命运之珠', 'wiki', '命运之珠', '命运之珠', CURRENT_TIMESTAMP, 0),
    ('wiki:咀嚼金杖', 'wiki', '咀嚼金杖', '咀嚼金杖', CURRENT_TIMESTAMP, 0),
    ('wiki:咀嚼金杖Prime', 'wiki', '咀嚼金杖Prime', '咀嚼金杖Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:咀嚼金棒', 'wiki', '咀嚼金棒', '咀嚼金棒', CURRENT_TIMESTAMP, 0),
    ('wiki:咀嚼金棒Prime', 'wiki', '咀嚼金棒Prime', '咀嚼金棒Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:和谐', 'wiki', '和谐', '和谐', CURRENT_TIMESTAMP, 0),
    ('wiki:哈利卡', 'wiki', '哈利卡', '哈利卡', CURRENT_TIMESTAMP, 0),
    ('wiki:哈利卡亡魂', 'wiki', '哈利卡亡魂', '哈利卡亡魂', CURRENT_TIMESTAMP, 0),
    ('wiki:哈帕克', 'wiki', '哈帕克', '哈帕克', CURRENT_TIMESTAMP, 0),
    ('wiki:响胆', 'wiki', '响胆', '响胆', CURRENT_TIMESTAMP, 0),
    ('wiki:哥白尼能量单元', 'wiki', '哥白尼能量单元', '哥白尼能量单元', CURRENT_TIMESTAMP, 0),
    ('wiki:哲士伊赞', 'wiki', '哲士伊赞', '哲士伊赞', CURRENT_TIMESTAMP, 0),
    ('wiki:商店', 'wiki', '商店', '商店', CURRENT_TIMESTAMP, 0),
    ('wiki:商店/组合包', 'wiki', '商店/组合包', '商店/组合包', CURRENT_TIMESTAMP, 0),
    ('wiki:喀婆萨Prime项圈', 'wiki', '喀婆萨Prime项圈', '喀婆萨Prime项圈', CURRENT_TIMESTAMP, 0),
    ('wiki:喉鱼骨骼', 'wiki', '喉鱼骨骼', '喉鱼骨骼', CURRENT_TIMESTAMP, 0),
    ('wiki:喷射战锤', 'wiki', '喷射战锤', '喷射战锤', CURRENT_TIMESTAMP, 0),
    ('wiki:喷射锁镰', 'wiki', '喷射锁镰', '喷射锁镰', CURRENT_TIMESTAMP, 0),
    ('wiki:嘲讽低语', 'wiki', '嘲讽低语', '嘲讽低语', CURRENT_TIMESTAMP, 0),
    ('wiki:噩梦模式', 'wiki', '噩梦模式', '噩梦模式', CURRENT_TIMESTAMP, 0),
    ('wiki:噬菌者', 'wiki', '噬菌者', '噬菌者', CURRENT_TIMESTAMP, 0),
    ('wiki:噬蛇弩', 'wiki', '噬蛇弩', '噬蛇弩', CURRENT_TIMESTAMP, 0),
    ('wiki:噬蛇弩Prime', 'wiki', '噬蛇弩Prime', '噬蛇弩Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:噬血利爪', 'wiki', '噬血利爪', '噬血利爪', CURRENT_TIMESTAMP, 0),
    ('wiki:噬血型库娃', 'wiki', '噬血型库娃', '噬血型库娃', CURRENT_TIMESTAMP, 0),
    ('wiki:团队能量补给', 'wiki', '团队能量补给', '团队能量补给', CURRENT_TIMESTAMP, 0),
    ('wiki:围场', 'wiki', '围场', '围场', CURRENT_TIMESTAMP, 0),
    ('wiki:圆盘恐鸟', 'wiki', '圆盘恐鸟', '圆盘恐鸟', CURRENT_TIMESTAMP, 0),
    ('wiki:土星', 'wiki', '土星', '土星', CURRENT_TIMESTAMP, 0),
    ('wiki:土星六号之狼', 'wiki', '土星六号之狼', '土星六号之狼', CURRENT_TIMESTAMP, 0),
    ('wiki:土星六号逃犯', 'wiki', '土星六号逃犯', '土星六号逃犯', CURRENT_TIMESTAMP, 0),
    ('wiki:土石坍方', 'wiki', '土石坍方', '土石坍方', CURRENT_TIMESTAMP, 0),
    ('wiki:土石坍方Prime', 'wiki', '土石坍方Prime', '土石坍方Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:圣殿', 'wiki', '圣殿', '圣殿', CURRENT_TIMESTAMP, 0),
    ('wiki:圣殿突袭', 'wiki', '圣殿突袭', '圣殿突袭', CURRENT_TIMESTAMP, 0),
    ('wiki:圣洁执法者', 'wiki', '圣洁执法者', '圣洁执法者', CURRENT_TIMESTAMP, 0),
    ('wiki:圣洁猛虎', 'wiki', '圣洁猛虎', '圣洁猛虎', CURRENT_TIMESTAMP, 0),
    ('wiki:圣甲虫护壳', 'wiki', '圣甲虫护壳', '圣甲虫护壳', CURRENT_TIMESTAMP, 0),
    ('wiki:圣英', 'wiki', '圣英', '圣英', CURRENT_TIMESTAMP, 0),
    ('wiki:圣英Prime', 'wiki', '圣英Prime', '圣英Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:地图板块', 'wiki', '地图板块', '地图板块', CURRENT_TIMESTAMP, 0),
    ('wiki:地堡', 'wiki', '地堡', '地堡', CURRENT_TIMESTAMP, 0),
    ('wiki:地构搏击外观', 'wiki', '地构搏击外观', '地构搏击外观', CURRENT_TIMESTAMP, 0),
    ('wiki:地狱弹膛', 'wiki', '地狱弹膛', '地狱弹膛', CURRENT_TIMESTAMP, 0),
    ('wiki:地球', 'wiki', '地球', '地球', CURRENT_TIMESTAMP, 0),
    ('wiki:均衡仲裁者', 'wiki', '均衡仲裁者', '均衡仲裁者', CURRENT_TIMESTAMP, 0),
    ('wiki:均衡仲裁者竞技场', 'wiki', '均衡仲裁者竞技场', '均衡仲裁者竞技场', CURRENT_TIMESTAMP, 0),
    ('wiki:均衡点', 'wiki', '均衡点', '均衡点', CURRENT_TIMESTAMP, 0),
    ('wiki:坚壁不摧', 'wiki', '坚壁不摧', '坚壁不摧', CURRENT_TIMESTAMP, 0),
    ('wiki:坚守者', 'wiki', '坚守者', '坚守者', CURRENT_TIMESTAMP, 0),
    ('wiki:型号', 'wiki', '型号', '型号', CURRENT_TIMESTAMP, 0),
    ('wiki:基底二倍体', 'wiki', '基底二倍体', '基底二倍体', CURRENT_TIMESTAMP, 0),
    ('wiki:堕落屠夫', 'wiki', '堕落屠夫', '堕落屠夫', CURRENT_TIMESTAMP, 0),
    ('wiki:堕落的Vor', 'wiki', '堕落的Vor', '堕落的Vor', CURRENT_TIMESTAMP, 0),
    ('wiki:塔克&卢格', 'wiki', '塔克&卢格', '塔克&卢格', CURRENT_TIMESTAMP, 0),
    ('wiki:塔克桑', 'wiki', '塔克桑', '塔克桑', CURRENT_TIMESTAMP, 0),
    ('wiki:塔洛鱼眼', 'wiki', '塔洛鱼眼', '塔洛鱼眼', CURRENT_TIMESTAMP, 0),
    ('wiki:塞多', 'wiki', '塞多', '塞多', CURRENT_TIMESTAMP, 0),
    ('wiki:塞多Prime', 'wiki', '塞多Prime', '塞多Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:墓指', 'wiki', '墓指', '墓指', CURRENT_TIMESTAMP, 0),
    ('wiki:增幅器', 'wiki', '增幅器', '增幅器', CURRENT_TIMESTAMP, 0),
    ('wiki:增幅器赋能槽连接器', 'wiki', '增幅器赋能槽连接器', '增幅器赋能槽连接器', CURRENT_TIMESTAMP, 0),
    ('wiki:增幅线圈', 'wiki', '增幅线圈', '增幅线圈', CURRENT_TIMESTAMP, 0),
    ('wiki:声望', 'wiki', '声望', '声望', CURRENT_TIMESTAMP, 0),
    ('wiki:处决', 'wiki', '处决', '处决', CURRENT_TIMESTAMP, 0),
    ('wiki:处决/处决伤害一览', 'wiki', '处决/处决伤害一览', '处决/处决伤害一览', CURRENT_TIMESTAMP, 0),
    ('wiki:复仇法则', 'wiki', '复仇法则', '复仇法则', CURRENT_TIMESTAMP, 0),
    ('wiki:外太空', 'wiki', '外太空', '外太空', CURRENT_TIMESTAMP, 0),
    ('wiki:多克拉姆', 'wiki', '多克拉姆', '多克拉姆', CURRENT_TIMESTAMP, 0),
    ('wiki:多连穿甲枪', 'wiki', '多连穿甲枪', '多连穿甲枪', CURRENT_TIMESTAMP, 0),
    ('wiki:多重射击', 'wiki', '多重射击', '多重射击', CURRENT_TIMESTAMP, 0),
    ('wiki:夜帽', 'wiki', '夜帽', '夜帽', CURRENT_TIMESTAMP, 0),
    ('wiki:夜灵之息', 'wiki', '夜灵之息', '夜灵之息', CURRENT_TIMESTAMP, 0),
    ('wiki:夜灵兆力使', 'wiki', '夜灵兆力使', '夜灵兆力使', CURRENT_TIMESTAMP, 0),
    ('wiki:夜灵巨力使', 'wiki', '夜灵巨力使', '夜灵巨力使', CURRENT_TIMESTAMP, 0),
    ('wiki:夜灵平野', 'wiki', '夜灵平野', '夜灵平野', CURRENT_TIMESTAMP, 0),
    ('wiki:夜灵抗体', 'wiki', '夜灵抗体', '夜灵抗体', CURRENT_TIMESTAMP, 0),
    ('wiki:夜灵水力使', 'wiki', '夜灵水力使', '夜灵水力使', CURRENT_TIMESTAMP, 0),
    ('wiki:夜羽', 'wiki', '夜羽', '夜羽', CURRENT_TIMESTAMP, 0),
    ('wiki:大力士', 'wiki', '大力士', '大力士', CURRENT_TIMESTAMP, 0),
    ('wiki:大地布阵恐鸟', 'wiki', '大地布阵恐鸟', '大地布阵恐鸟', CURRENT_TIMESTAMP, 0),
    ('wiki:大地掷弹者', 'wiki', '大地掷弹者', '大地掷弹者', CURRENT_TIMESTAMP, 0),
    ('wiki:大地残害者', 'wiki', '大地残害者', '大地残害者', CURRENT_TIMESTAMP, 0),
    ('wiki:大地火箭炮台', 'wiki', '大地火箭炮台', '大地火箭炮台', CURRENT_TIMESTAMP, 0),
    ('wiki:大地炮台', 'wiki', '大地炮台', '大地炮台', CURRENT_TIMESTAMP, 0),
    ('wiki:大地采办者', 'wiki', '大地采办者', '大地采办者', CURRENT_TIMESTAMP, 0),
    ('wiki:大奥侍刃外观', 'wiki', '大奥侍刃外观', '大奥侍刃外观', CURRENT_TIMESTAMP, 0),
    ('wiki:大师回归', 'wiki', '大师回归', '大师回归', CURRENT_TIMESTAMP, 0),
    ('wiki:大帝金币', 'wiki', '大帝金币', '大帝金币', CURRENT_TIMESTAMP, 0),
    ('wiki:大教堂', 'wiki', '大教堂', '大教堂', CURRENT_TIMESTAMP, 0),
    ('wiki:天仓悲痛之刃', 'wiki', '天仓悲痛之刃', '天仓悲痛之刃', CURRENT_TIMESTAMP, 0),
    ('wiki:天王星', 'wiki', '天王星', '天王星', CURRENT_TIMESTAMP, 0),
    ('wiki:天穹之顶', 'wiki', '天穹之顶', '天穹之顶', CURRENT_TIMESTAMP, 0),
    ('wiki:天赋', 'wiki', '天赋', '天赋', CURRENT_TIMESTAMP, 0),
    ('wiki:天顶之星', 'wiki', '天顶之星', '天顶之星', CURRENT_TIMESTAMP, 0),
    ('wiki:太始弓', 'wiki', '太始弓', '太始弓', CURRENT_TIMESTAMP, 0),
    ('wiki:太阳风导航仪', 'wiki', '太阳风导航仪', '太阳风导航仪', CURRENT_TIMESTAMP, 0),
    ('wiki:失衡', 'wiki', '失衡', '失衡', CURRENT_TIMESTAMP, 0),
    ('wiki:头目', 'wiki', '头目', '头目', CURRENT_TIMESTAMP, 0),
    ('wiki:头部神经光元（部件）', 'wiki', '头部神经光元（部件）', '头部神经光元（部件）', CURRENT_TIMESTAMP, 0),
    ('wiki:夸兹', 'wiki', '夸兹', '夸兹', CURRENT_TIMESTAMP, 0),
    ('wiki:夸塔克', 'wiki', '夸塔克', '夸塔克', CURRENT_TIMESTAMP, 0),
    ('wiki:夺魂死神', 'wiki', '夺魂死神', '夺魂死神', CURRENT_TIMESTAMP, 0),
    ('wiki:夺魂死神灵化之源', 'wiki', '夺魂死神灵化之源', '夺魂死神灵化之源', CURRENT_TIMESTAMP, 0),
    ('wiki:奎因', 'wiki', '奎因', '奎因', CURRENT_TIMESTAMP, 0),
    ('wiki:奎因/语录', 'wiki', '奎因/语录', '奎因/语录', CURRENT_TIMESTAMP, 0),
    ('wiki:奏凯', 'wiki', '奏凯', '奏凯', CURRENT_TIMESTAMP, 0),
    ('wiki:奥克斯电容器', 'wiki', '奥克斯电容器', '奥克斯电容器', CURRENT_TIMESTAMP, 0),
    ('wiki:奥克绪罗斯', 'wiki', '奥克绪罗斯', '奥克绪罗斯', CURRENT_TIMESTAMP, 0),
    ('wiki:奥布山谷生存组合包', 'wiki', '奥布山谷生存组合包', '奥布山谷生存组合包', CURRENT_TIMESTAMP, 0),
    ('wiki:奥影（任务）', 'wiki', '奥影（任务）', '奥影（任务）', CURRENT_TIMESTAMP, 0),
    ('wiki:奥影母艇', 'wiki', '奥影母艇', '奥影母艇', CURRENT_TIMESTAMP, 0),
    ('wiki:奥理刻珠', 'wiki', '奥理刻珠', '奥理刻珠', CURRENT_TIMESTAMP, 0),
    ('wiki:女侯爵翠萤石', 'wiki', '女侯爵翠萤石', '女侯爵翠萤石', CURRENT_TIMESTAMP, 0),
    ('wiki:女巫之巢', 'wiki', '女巫之巢', '女巫之巢', CURRENT_TIMESTAMP, 0),
    ('wiki:如杭 II', 'wiki', '如杭 II', '如杭 II', CURRENT_TIMESTAMP, 0),
    ('wiki:威击者', 'wiki', '威击者', '威击者', CURRENT_TIMESTAMP, 0),
    ('wiki:威胁等级', 'wiki', '威胁等级', '威胁等级', CURRENT_TIMESTAMP, 0),
    ('wiki:嫣红潘塔', 'wiki', '嫣红潘塔', '嫣红潘塔', CURRENT_TIMESTAMP, 0),
    ('wiki:存亡之战', 'wiki', '存亡之战', '存亡之战', CURRENT_TIMESTAMP, 0),
    ('wiki:孢卵菌', 'wiki', '孢卵菌', '孢卵菌', CURRENT_TIMESTAMP, 0),
    ('wiki:守卫利爪', 'wiki', '守卫利爪', '守卫利爪', CURRENT_TIMESTAMP, 0),
    ('wiki:守卫扑猎达赛', 'wiki', '守卫扑猎达赛', '守卫扑猎达赛', CURRENT_TIMESTAMP, 0),
    ('wiki:守护', 'wiki', '守护', '守护', CURRENT_TIMESTAMP, 0),
    ('wiki:守望者', 'wiki', '守望者', '守望者', CURRENT_TIMESTAMP, 0),
    ('wiki:守望者Prime', 'wiki', '守望者Prime', '守望者Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:守望者灵化之源', 'wiki', '守望者灵化之源', '守望者灵化之源', CURRENT_TIMESTAMP, 0),
    ('wiki:安努劫持使', 'wiki', '安努劫持使', '安努劫持使', CURRENT_TIMESTAMP, 0),
    ('wiki:安努烈焰使', 'wiki', '安努烈焰使', '安努烈焰使', CURRENT_TIMESTAMP, 0),
    ('wiki:安魂遗物', 'wiki', '安魂遗物', '安魂遗物', CURRENT_TIMESTAMP, 0),
    ('wiki:宗师锐势', 'wiki', '宗师锐势', '宗师锐势', CURRENT_TIMESTAMP, 0),
    ('wiki:定海神针', 'wiki', '定海神针', '定海神针', CURRENT_TIMESTAMP, 0),
    ('wiki:定海神针Prime', 'wiki', '定海神针Prime', '定海神针Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:客隆什', 'wiki', '客隆什', '客隆什', CURRENT_TIMESTAMP, 0),
    ('wiki:宰相利爪', 'wiki', '宰相利爪', '宰相利爪', CURRENT_TIMESTAMP, 0),
    ('wiki:宰相扑猎达赛', 'wiki', '宰相扑猎达赛', '宰相扑猎达赛', CURRENT_TIMESTAMP, 0),
    ('wiki:寄生脓疱', 'wiki', '寄生脓疱', '寄生脓疱', CURRENT_TIMESTAMP, 0),
    ('wiki:寄生链接', 'wiki', '寄生链接', '寄生链接', CURRENT_TIMESTAMP, 0),
    ('wiki:密印髓质', 'wiki', '密印髓质', '密印髓质', CURRENT_TIMESTAMP, 0),
    ('wiki:寇恩热能枪', 'wiki', '寇恩热能枪', '寇恩热能枪', CURRENT_TIMESTAMP, 0),
    ('wiki:寒怨刺', 'wiki', '寒怨刺', '寒怨刺', CURRENT_TIMESTAMP, 0),
    ('wiki:寒霜疾剑', 'wiki', '寒霜疾剑', '寒霜疾剑', CURRENT_TIMESTAMP, 0),
    ('wiki:寓言与边疆', 'wiki', '寓言与边疆', '寓言与边疆', CURRENT_TIMESTAMP, 0),
    ('wiki:寻猎利爪', 'wiki', '寻猎利爪', '寻猎利爪', CURRENT_TIMESTAMP, 0),
    ('wiki:寻猎型库狛', 'wiki', '寻猎型库狛', '寻猎型库狛', CURRENT_TIMESTAMP, 0),
    ('wiki:导航模块', 'wiki', '导航模块', '导航模块', CURRENT_TIMESTAMP, 0),
    ('wiki:导航阵列', 'wiki', '导航阵列', '导航阵列', CURRENT_TIMESTAMP, 0),
    ('wiki:射击类型', 'wiki', '射击类型', '射击类型', CURRENT_TIMESTAMP, 0),
    ('wiki:射速', 'wiki', '射速', '射速', CURRENT_TIMESTAMP, 0),
    ('wiki:小队', 'wiki', '小队', '小队', CURRENT_TIMESTAMP, 0),
    ('wiki:尖刻低语', 'wiki', '尖刻低语', '尖刻低语', CURRENT_TIMESTAMP, 0),
    ('wiki:尖幡', 'wiki', '尖幡', '尖幡', CURRENT_TIMESTAMP, 0),
    ('wiki:尸鬼电锯', 'wiki', '尸鬼电锯', '尸鬼电锯', CURRENT_TIMESTAMP, 0),
    ('wiki:尼蒐荚', 'wiki', '尼蒐荚', '尼蒐荚', CURRENT_TIMESTAMP, 0),
    ('wiki:居住舱', 'wiki', '居住舱', '居住舱', CURRENT_TIMESTAMP, 0),
    ('wiki:展翼强御', 'wiki', '展翼强御', '展翼强御', CURRENT_TIMESTAMP, 0),
    ('wiki:展翼猛攻', 'wiki', '展翼猛攻', '展翼猛攻', CURRENT_TIMESTAMP, 0),
    ('wiki:展翼锋刃', 'wiki', '展翼锋刃', '展翼锋刃', CURRENT_TIMESTAMP, 0),
    ('wiki:展翼飓速', 'wiki', '展翼飓速', '展翼飓速', CURRENT_TIMESTAMP, 0),
    ('wiki:屠夫', 'wiki', '屠夫', '屠夫', CURRENT_TIMESTAMP, 0),
    ('wiki:峡谷殖民地', 'wiki', '峡谷殖民地', '峡谷殖民地', CURRENT_TIMESTAMP, 0),
    ('wiki:工匠使文物', 'wiki', '工匠使文物', '工匠使文物', CURRENT_TIMESTAMP, 0),
    ('wiki:工程师', 'wiki', '工程师', '工程师', CURRENT_TIMESTAMP, 0),
    ('wiki:巨浪', 'wiki', '巨浪', '巨浪', CURRENT_TIMESTAMP, 0),
    ('wiki:巨浪/大气层模式', 'wiki', '巨浪/大气层模式', '巨浪/大气层模式', CURRENT_TIMESTAMP, 0),
    ('wiki:巨牙博寇', 'wiki', '巨牙博寇', '巨牙博寇', CURRENT_TIMESTAMP, 0),
    ('wiki:巨牙博格', 'wiki', '巨牙博格', '巨牙博格', CURRENT_TIMESTAMP, 0),
    ('wiki:巨牙弩炮', 'wiki', '巨牙弩炮', '巨牙弩炮', CURRENT_TIMESTAMP, 0),
    ('wiki:巨牙指挥轻型艇', 'wiki', '巨牙指挥轻型艇', '巨牙指挥轻型艇', CURRENT_TIMESTAMP, 0),
    ('wiki:巨牙轻型艇', 'wiki', '巨牙轻型艇', '巨牙轻型艇', CURRENT_TIMESTAMP, 0),
    ('wiki:巨牙追踪者无人机', 'wiki', '巨牙追踪者无人机', '巨牙追踪者无人机', CURRENT_TIMESTAMP, 0),
    ('wiki:布娃娃', 'wiki', '布娃娃', '布娃娃', CURRENT_TIMESTAMP, 0),
    ('wiki:师传秘技', 'wiki', '师传秘技', '师传秘技', CURRENT_TIMESTAMP, 0),
    ('wiki:希图斯', 'wiki', '希图斯', '希图斯', CURRENT_TIMESTAMP, 0),
    ('wiki:希芙', 'wiki', '希芙', '希芙', CURRENT_TIMESTAMP, 0),
    ('wiki:帕尔沃斯的姐妹们', 'wiki', '帕尔沃斯的姐妹们', '帕尔沃斯的姐妹们', CURRENT_TIMESTAMP, 0),
    ('wiki:帕祖/语录', 'wiki', '帕祖/语录', '帕祖/语录', CURRENT_TIMESTAMP, 0),
    ('wiki:帕里斯', 'wiki', '帕里斯', '帕里斯', CURRENT_TIMESTAMP, 0),
    ('wiki:帕里斯Prime', 'wiki', '帕里斯Prime', '帕里斯Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:席尔火枪', 'wiki', '席尔火枪', '席尔火枪', CURRENT_TIMESTAMP, 0),
    ('wiki:席尔火枪灵化之源', 'wiki', '席尔火枪灵化之源', '席尔火枪灵化之源', CURRENT_TIMESTAMP, 0),
    ('wiki:席瓦&神盾', 'wiki', '席瓦&神盾', '席瓦&神盾', CURRENT_TIMESTAMP, 0),
    ('wiki:席瓦&神盾Prime', 'wiki', '席瓦&神盾Prime', '席瓦&神盾Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:席芭莉丝', 'wiki', '席芭莉丝', '席芭莉丝', CURRENT_TIMESTAMP, 0),
    ('wiki:席芭莉丝Prime', 'wiki', '席芭莉丝Prime', '席芭莉丝Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:席芭莉丝灵化之源', 'wiki', '席芭莉丝灵化之源', '席芭莉丝灵化之源', CURRENT_TIMESTAMP, 0),
    ('wiki:常用奖励列表', 'wiki', '常用奖励列表', '常用奖励列表', CURRENT_TIMESTAMP, 0),
    ('wiki:常见问题', 'wiki', '常见问题', '常见问题', CURRENT_TIMESTAMP, 0),
    ('wiki:并合体', 'wiki', '并合体', '并合体', CURRENT_TIMESTAMP, 0),
    ('wiki:并合弧电灵蛙', 'wiki', '并合弧电灵蛙', '并合弧电灵蛙', CURRENT_TIMESTAMP, 0),
    ('wiki:并合弧电羽蛇', 'wiki', '并合弧电羽蛇', '并合弧电羽蛇', CURRENT_TIMESTAMP, 0),
    ('wiki:并合恐鸟', 'wiki', '并合恐鸟', '并合恐鸟', CURRENT_TIMESTAMP, 0),
    ('wiki:并合机械师', 'wiki', '并合机械师', '并合机械师', CURRENT_TIMESTAMP, 0),
    ('wiki:并合熔渣机械师', 'wiki', '并合熔渣机械师', '并合熔渣机械师', CURRENT_TIMESTAMP, 0),
    ('wiki:并合相位恐鸟', 'wiki', '并合相位恐鸟', '并合相位恐鸟', CURRENT_TIMESTAMP, 0),
    ('wiki:并合群集半羊兽', 'wiki', '并合群集半羊兽', '并合群集半羊兽', CURRENT_TIMESTAMP, 0),
    ('wiki:并合肢解', 'wiki', '并合肢解', '并合肢解', CURRENT_TIMESTAMP, 0),
    ('wiki:并合鱼鹰', 'wiki', '并合鱼鹰', '并合鱼鹰', CURRENT_TIMESTAMP, 0),
    ('wiki:幻影装置', 'wiki', '幻影装置', '幻影装置', CURRENT_TIMESTAMP, 0),
    ('wiki:幻离子', 'wiki', '幻离子', '幻离子', CURRENT_TIMESTAMP, 0),
    ('wiki:幻离子Prime', 'wiki', '幻离子Prime', '幻离子Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:幽影之爪', 'wiki', '幽影之爪', '幽影之爪', CURRENT_TIMESTAMP, 0),
    ('wiki:幽影之爪Prime', 'wiki', '幽影之爪Prime', '幽影之爪Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:库娃', 'wiki', '库娃', '库娃', CURRENT_TIMESTAMP, 0),
    ('wiki:库娃遗传密码', 'wiki', '库娃遗传密码', '库娃遗传密码', CURRENT_TIMESTAMP, 0),
    ('wiki:库特-库特毒囊', 'wiki', '库特-库特毒囊', '库特-库特毒囊', CURRENT_TIMESTAMP, 0),
    ('wiki:库狛', 'wiki', '库狛', '库狛', CURRENT_TIMESTAMP, 0),
    ('wiki:库狛外观', 'wiki', '库狛外观', '库狛外观', CURRENT_TIMESTAMP, 0),
    ('wiki:库阿卡脊爪', 'wiki', '库阿卡脊爪', '库阿卡脊爪', CURRENT_TIMESTAMP, 0),
    ('wiki:库鲁多', 'wiki', '库鲁多', '库鲁多', CURRENT_TIMESTAMP, 0),
    ('wiki:延续仪式', 'wiki', '延续仪式', '延续仪式', CURRENT_TIMESTAMP, 0),
    ('wiki:开放地形', 'wiki', '开放地形', '开放地形', CURRENT_TIMESTAMP, 0),
    ('wiki:异常状态', 'wiki', '异常状态', '异常状态', CURRENT_TIMESTAMP, 0),
    ('wiki:异常碎片', 'wiki', '异常碎片', '异常碎片', CURRENT_TIMESTAMP, 0),
    ('wiki:异融剧毒运送者', 'wiki', '异融剧毒运送者', '异融剧毒运送者', CURRENT_TIMESTAMP, 0),
    ('wiki:异融电击运送者', 'wiki', '异融电击运送者', '异融电击运送者', CURRENT_TIMESTAMP, 0),
    ('wiki:异融西诺斯', 'wiki', '异融西诺斯', '异融西诺斯', CURRENT_TIMESTAMP, 0),
    ('wiki:异融量子枪', 'wiki', '异融量子枪', '异融量子枪', CURRENT_TIMESTAMP, 0),
    ('wiki:弑日者', 'wiki', '弑日者', '弑日者', CURRENT_TIMESTAMP, 0),
    ('wiki:引灵', 'wiki', '引灵', '引灵', CURRENT_TIMESTAMP, 0),
    ('wiki:弗拉克斯', 'wiki', '弗拉克斯', '弗拉克斯', CURRENT_TIMESTAMP, 0),
    ('wiki:弗拉克斯亡魂', 'wiki', '弗拉克斯亡魂', '弗拉克斯亡魂', CURRENT_TIMESTAMP, 0),
    ('wiki:弗拉克斯灵化之源', 'wiki', '弗拉克斯灵化之源', '弗拉克斯灵化之源', CURRENT_TIMESTAMP, 0),
    ('wiki:弧刃回天', 'wiki', '弧刃回天', '弧刃回天', CURRENT_TIMESTAMP, 0),
    ('wiki:弧度心智晶核', 'wiki', '弧度心智晶核', '弧度心智晶核', CURRENT_TIMESTAMP, 0),
    ('wiki:弧电振子锤', 'wiki', '弧电振子锤', '弧电振子锤', CURRENT_TIMESTAMP, 0),
    ('wiki:弧电探知者', 'wiki', '弧电探知者', '弧电探知者', CURRENT_TIMESTAMP, 0),
    ('wiki:弧电离子枪', 'wiki', '弧电离子枪', '弧电离子枪', CURRENT_TIMESTAMP, 0),
    ('wiki:弱点专精', 'wiki', '弱点专精', '弱点专精', CURRENT_TIMESTAMP, 0),
    ('wiki:弱点感应', 'wiki', '弱点感应', '弱点感应', CURRENT_TIMESTAMP, 0),
    ('wiki:弹匣增幅', 'wiki', '弹匣增幅', '弹匣增幅', CURRENT_TIMESTAMP, 0),
    ('wiki:弹能过继', 'wiki', '弹能过继', '弹能过继', CURRENT_TIMESTAMP, 0),
    ('wiki:弹药', 'wiki', '弹药', '弹药', CURRENT_TIMESTAMP, 0),
    ('wiki:弹药储转箱', 'wiki', '弹药储转箱', '弹药储转箱', CURRENT_TIMESTAMP, 0),
    ('wiki:弹药改良', 'wiki', '弹药改良', '弹药改良', CURRENT_TIMESTAMP, 0),
    ('wiki:弹跳平台', 'wiki', '弹跳平台', '弹跳平台', CURRENT_TIMESTAMP, 0),
    ('wiki:强化MOD', 'wiki', '强化MOD', '强化MOD', CURRENT_TIMESTAMP, 0),
    ('wiki:强化刀锋', 'wiki', '强化刀锋', '强化刀锋', CURRENT_TIMESTAMP, 0),
    ('wiki:强化玻璃', 'wiki', '强化玻璃', '强化玻璃', CURRENT_TIMESTAMP, 0),
    ('wiki:强袭开膛者', 'wiki', '强袭开膛者', '强袭开膛者', CURRENT_TIMESTAMP, 0),
    ('wiki:强袭者', 'wiki', '强袭者', '强袭者', CURRENT_TIMESTAMP, 0),
    ('wiki:影分身', 'wiki', '影分身', '影分身', CURRENT_TIMESTAMP, 0),
    ('wiki:影分身Prime', 'wiki', '影分身Prime', '影分身Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:影生', 'wiki', '影生', '影生', CURRENT_TIMESTAMP, 0),
    ('wiki:影音资料的制作和获取', 'wiki', '影音资料的制作和获取', '影音资料的制作和获取', CURRENT_TIMESTAMP, 0),
    ('wiki:征服榴炮', 'wiki', '征服榴炮', '征服榴炮', CURRENT_TIMESTAMP, 0),
    ('wiki:御品阿耶精华', 'wiki', '御品阿耶精华', '御品阿耶精华', CURRENT_TIMESTAMP, 0),
    ('wiki:微光利爪', 'wiki', '微光利爪', '微光利爪', CURRENT_TIMESTAMP, 0),
    ('wiki:德塔特', 'wiki', '德塔特', '德塔特', CURRENT_TIMESTAMP, 0),
    ('wiki:德拉灵化之源', 'wiki', '德拉灵化之源', '德拉灵化之源', CURRENT_TIMESTAMP, 0),
    ('wiki:德莫斯爪外观', 'wiki', '德莫斯爪外观', '德莫斯爪外观', CURRENT_TIMESTAMP, 0),
    ('wiki:心形灵息石', 'wiki', '心形灵息石', '心形灵息石', CURRENT_TIMESTAMP, 0),
    ('wiki:心智之殁', 'wiki', '心智之殁', '心智之殁', CURRENT_TIMESTAMP, 0),
    ('wiki:心智晶核', 'wiki', '心智晶核', '心智晶核', CURRENT_TIMESTAMP, 0),
    ('wiki:忠诚寻回者', 'wiki', '忠诚寻回者', '忠诚寻回者', CURRENT_TIMESTAMP, 0),
    ('wiki:快速充能', 'wiki', '快速充能', '快速充能', CURRENT_TIMESTAMP, 0),
    ('wiki:怒斩', 'wiki', '怒斩', '怒斩', CURRENT_TIMESTAMP, 0),
    ('wiki:怒火核', 'wiki', '怒火核', '怒火核', CURRENT_TIMESTAMP, 0),
    ('wiki:怒焚镇压者', 'wiki', '怒焚镇压者', '怒焚镇压者', CURRENT_TIMESTAMP, 0),
    ('wiki:急冻喷枪', 'wiki', '急冻喷枪', '急冻喷枪', CURRENT_TIMESTAMP, 0),
    ('wiki:怨怒护甲', 'wiki', '怨怒护甲', '怨怒护甲', CURRENT_TIMESTAMP, 0),
    ('wiki:怪异碎片', 'wiki', '怪异碎片', '怪异碎片', CURRENT_TIMESTAMP, 0),
    ('wiki:恐惧', 'wiki', '恐惧', '恐惧', CURRENT_TIMESTAMP, 0),
    ('wiki:恐鸟（同伴）', 'wiki', '恐鸟（同伴）', '恐鸟（同伴）', CURRENT_TIMESTAMP, 0),
    ('wiki:恐鸟进军', 'wiki', '恐鸟进军', '恐鸟进军', CURRENT_TIMESTAMP, 0),
    ('wiki:恶徒轻型艇', 'wiki', '恶徒轻型艇', '恶徒轻型艇', CURRENT_TIMESTAMP, 0),
    ('wiki:恶毒弹匣', 'wiki', '恶毒弹匣', '恶毒弹匣', CURRENT_TIMESTAMP, 0),
    ('wiki:恶狼战锤', 'wiki', '恶狼战锤', '恶狼战锤', CURRENT_TIMESTAMP, 0),
    ('wiki:恶脓双斧', 'wiki', '恶脓双斧', '恶脓双斧', CURRENT_TIMESTAMP, 0),
    ('wiki:恶脓双斧灵化之源', 'wiki', '恶脓双斧灵化之源', '恶脓双斧灵化之源', CURRENT_TIMESTAMP, 0),
    ('wiki:悦音Prime', 'wiki', '悦音Prime', '悦音Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:惊惧之心（物件）', 'wiki', '惊惧之心（物件）', '惊惧之心（物件）', CURRENT_TIMESTAMP, 0),
    ('wiki:惊惧卷须无人机', 'wiki', '惊惧卷须无人机', '惊惧卷须无人机', CURRENT_TIMESTAMP, 0),
    ('wiki:惊惧古壳蛛', 'wiki', '惊惧古壳蛛', '惊惧古壳蛛', CURRENT_TIMESTAMP, 0),
    ('wiki:惊惧喉骨刃者', 'wiki', '惊惧喉骨刃者', '惊惧喉骨刃者', CURRENT_TIMESTAMP, 0),
    ('wiki:惊惧母艇', 'wiki', '惊惧母艇', '惊惧母艇', CURRENT_TIMESTAMP, 0),
    ('wiki:惊惧肉碾虫', 'wiki', '惊惧肉碾虫', '惊惧肉碾虫', CURRENT_TIMESTAMP, 0),
    ('wiki:惊惧重岩者', 'wiki', '惊惧重岩者', '惊惧重岩者', CURRENT_TIMESTAMP, 0),
    ('wiki:惩戒者', 'wiki', '惩戒者', '惩戒者', CURRENT_TIMESTAMP, 0),
    ('wiki:感应喉管', 'wiki', '感应喉管', '感应喉管', CURRENT_TIMESTAMP, 0),
    ('wiki:感应条', 'wiki', '感应条', '感应条', CURRENT_TIMESTAMP, 0),
    ('wiki:感应调整者', 'wiki', '感应调整者', '感应调整者', CURRENT_TIMESTAMP, 0),
    ('wiki:感染（原声带）', 'wiki', '感染（原声带）', '感染（原声带）', CURRENT_TIMESTAMP, 0),
    ('wiki:感染连枷', 'wiki', '感染连枷', '感染连枷', CURRENT_TIMESTAMP, 0),
    ('wiki:愤怒', 'wiki', '愤怒', '愤怒', CURRENT_TIMESTAMP, 0),
    ('wiki:憎恨', 'wiki', '憎恨', '憎恨', CURRENT_TIMESTAMP, 0),
    ('wiki:憎恨灵化之源', 'wiki', '憎恨灵化之源', '憎恨灵化之源', CURRENT_TIMESTAMP, 0),
    ('wiki:戏法增幅', 'wiki', '戏法增幅', '戏法增幅', CURRENT_TIMESTAMP, 0),
    ('wiki:我们的疾病', 'wiki', '我们的疾病', '我们的疾病', CURRENT_TIMESTAMP, 0),
    ('wiki:战争之剑', 'wiki', '战争之剑', '战争之剑', CURRENT_TIMESTAMP, 0),
    ('wiki:战争之剑Prime', 'wiki', '战争之剑Prime', '战争之剑Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:战争之翼', 'wiki', '战争之翼', '战争之翼', CURRENT_TIMESTAMP, 0),
    ('wiki:战刃', 'wiki', '战刃', '战刃', CURRENT_TIMESTAMP, 0),
    ('wiki:战刃Prime', 'wiki', '战刃Prime', '战刃Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:战利品探测器', 'wiki', '战利品探测器', '战利品探测器', CURRENT_TIMESTAMP, 0),
    ('wiki:战力', 'wiki', '战力', '战力', CURRENT_TIMESTAMP, 0),
    ('wiki:战术战机', 'wiki', '战术战机', '战术战机', CURRENT_TIMESTAMP, 0),
    ('wiki:战甲', 'wiki', '战甲', '战甲', CURRENT_TIMESTAMP, 0),
    ('wiki:战甲外观', 'wiki', '战甲外观', '战甲外观', CURRENT_TIMESTAMP, 0),
    ('wiki:战甲头部神经光元', 'wiki', '战甲头部神经光元', '战甲头部神经光元', CURRENT_TIMESTAMP, 0),
    ('wiki:战甲对比/发布日期', 'wiki', '战甲对比/发布日期', '战甲对比/发布日期', CURRENT_TIMESTAMP, 0),
    ('wiki:战甲对比/属性', 'wiki', '战甲对比/属性', '战甲对比/属性', CURRENT_TIMESTAMP, 0),
    ('wiki:战甲对比/获取方式', 'wiki', '战甲对比/获取方式', '战甲对比/获取方式', CURRENT_TIMESTAMP, 0),
    ('wiki:战甲强化MOD', 'wiki', '战甲强化MOD', '战甲强化MOD', CURRENT_TIMESTAMP, 0),
    ('wiki:战甲机体', 'wiki', '战甲机体', '战甲机体', CURRENT_TIMESTAMP, 0),
    ('wiki:战甲系统', 'wiki', '战甲系统', '战甲系统', CURRENT_TIMESTAMP, 0),
    ('wiki:战甲蓝图', 'wiki', '战甲蓝图', '战甲蓝图', CURRENT_TIMESTAMP, 0),
    ('wiki:战舰', 'wiki', '战舰', '战舰', CURRENT_TIMESTAMP, 0),
    ('wiki:手鼓', 'wiki', '手鼓', '手鼓', CURRENT_TIMESTAMP, 0),
    ('wiki:扎里曼', 'wiki', '扎里曼', '扎里曼', CURRENT_TIMESTAMP, 0),
    ('wiki:扑猎达赛', 'wiki', '扑猎达赛', '扑猎达赛', CURRENT_TIMESTAMP, 0),
    ('wiki:执刑官', 'wiki', '执刑官', '执刑官', CURRENT_TIMESTAMP, 0),
    ('wiki:执刑官源力石', 'wiki', '执刑官源力石', '执刑官源力石', CURRENT_TIMESTAMP, 0),
    ('wiki:执法者', 'wiki', '执法者', '执法者', CURRENT_TIMESTAMP, 0),
    ('wiki:执法者灵化之源', 'wiki', '执法者灵化之源', '执法者灵化之源', CURRENT_TIMESTAMP, 0),
    ('wiki:扩充弹匣', 'wiki', '扩充弹匣', '扩充弹匣', CURRENT_TIMESTAMP, 0),
    ('wiki:扫描器', 'wiki', '扫描器', '扫描器', CURRENT_TIMESTAMP, 0),
    ('wiki:扫除者', 'wiki', '扫除者', '扫除者', CURRENT_TIMESTAMP, 0),
    ('wiki:扫除者Prime', 'wiki', '扫除者Prime', '扫除者Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:扬升', 'wiki', '扬升', '扬升', CURRENT_TIMESTAMP, 0),
    ('wiki:技工', 'wiki', '技工', '技工', CURRENT_TIMESTAMP, 0),
    ('wiki:技巧之剑', 'wiki', '技巧之剑', '技巧之剑', CURRENT_TIMESTAMP, 0),
    ('wiki:技巧之剑Prime', 'wiki', '技巧之剑Prime', '技巧之剑Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:技巧之剑灵化之源', 'wiki', '技巧之剑灵化之源', '技巧之剑灵化之源', CURRENT_TIMESTAMP, 0),
    ('wiki:技能', 'wiki', '技能', '技能', CURRENT_TIMESTAMP, 0),
    ('wiki:技能对比/护甲削减', 'wiki', '技能对比/护甲削减', '技能对比/护甲削减', CURRENT_TIMESTAMP, 0),
    ('wiki:技能持续时间', 'wiki', '技能持续时间', '技能持续时间', CURRENT_TIMESTAMP, 0),
    ('wiki:技能效率', 'wiki', '技能效率', '技能效率', CURRENT_TIMESTAMP, 0),
    ('wiki:投射物速度', 'wiki', '投射物速度', '投射物速度', CURRENT_TIMESTAMP, 0),
    ('wiki:投石断肢', 'wiki', '投石断肢', '投石断肢', CURRENT_TIMESTAMP, 0),
    ('wiki:抗血清注射器', 'wiki', '抗血清注射器', '抗血清注射器', CURRENT_TIMESTAMP, 0),
    ('wiki:护甲', 'wiki', '护甲', '护甲', CURRENT_TIMESTAMP, 0),
    ('wiki:护甲（装饰）', 'wiki', '护甲（装饰）', '护甲（装饰）', CURRENT_TIMESTAMP, 0),
    ('wiki:护盾', 'wiki', '护盾', '护盾', CURRENT_TIMESTAMP, 0),
    ('wiki:护盾恶徒轻型艇', 'wiki', '护盾恶徒轻型艇', '护盾恶徒轻型艇', CURRENT_TIMESTAMP, 0),
    ('wiki:披饰', 'wiki', '披饰', '披饰', CURRENT_TIMESTAMP, 0),
    ('wiki:抬头显示界面', 'wiki', '抬头显示界面', '抬头显示界面', CURRENT_TIMESTAMP, 0),
    ('wiki:拉斯波恩', 'wiki', '拉斯波恩', '拉斯波恩', CURRENT_TIMESTAMP, 0),
    ('wiki:拉比威', 'wiki', '拉比威', '拉比威', CURRENT_TIMESTAMP, 0),
    ('wiki:拉特昂', 'wiki', '拉特昂', '拉特昂', CURRENT_TIMESTAMP, 0),
    ('wiki:拉特昂Prime', 'wiki', '拉特昂Prime', '拉特昂Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:拉特昂亡魂', 'wiki', '拉特昂亡魂', '拉特昂亡魂', CURRENT_TIMESTAMP, 0),
    ('wiki:拍针', 'wiki', '拍针', '拍针', CURRENT_TIMESTAMP, 0),
    ('wiki:拟态者', 'wiki', '拟态者', '拟态者', CURRENT_TIMESTAMP, 0),
    ('wiki:拥护者', 'wiki', '拥护者', '拥护者', CURRENT_TIMESTAMP, 0),
    ('wiki:拦截', 'wiki', '拦截', '拦截', CURRENT_TIMESTAMP, 0),
    ('wiki:持续伤害', 'wiki', '持续伤害', '持续伤害', CURRENT_TIMESTAMP, 0),
    ('wiki:指挥官', 'wiki', '指挥官', '指挥官', CURRENT_TIMESTAMP, 0),
    ('wiki:指挥官（敌人）', 'wiki', '指挥官（敌人）', '指挥官（敌人）', CURRENT_TIMESTAMP, 0),
    ('wiki:指挥官/外观', 'wiki', '指挥官/外观', '指挥官/外观', CURRENT_TIMESTAMP, 0),
    ('wiki:指挥官库伯顿组合包', 'wiki', '指挥官库伯顿组合包', '指挥官库伯顿组合包', CURRENT_TIMESTAMP, 0),
    ('wiki:指挥官通风泡博组合包', 'wiki', '指挥官通风泡博组合包', '指挥官通风泡博组合包', CURRENT_TIMESTAMP, 0),
    ('wiki:指节使', 'wiki', '指节使', '指节使', CURRENT_TIMESTAMP, 0),
    ('wiki:按键绑定', 'wiki', '按键绑定', '按键绑定', CURRENT_TIMESTAMP, 0),
    ('wiki:挑战奖励', 'wiki', '挑战奖励', '挑战奖励', CURRENT_TIMESTAMP, 0),
    ('wiki:挖掘', 'wiki', '挖掘', '挖掘', CURRENT_TIMESTAMP, 0),
    ('wiki:挖掘机', 'wiki', '挖掘机', '挖掘机', CURRENT_TIMESTAMP, 0),
    ('wiki:捕月', 'wiki', '捕月', '捕月', CURRENT_TIMESTAMP, 0),
    ('wiki:捕获', 'wiki', '捕获', '捕获', CURRENT_TIMESTAMP, 0),
    ('wiki:捕鱼', 'wiki', '捕鱼', '捕鱼', CURRENT_TIMESTAMP, 0),
    ('wiki:掉落表', 'wiki', '掉落表', '掉落表', CURRENT_TIMESTAMP, 0),
    ('wiki:掌击', 'wiki', '掌击', '掌击', CURRENT_TIMESTAMP, 0),
    ('wiki:排版：使用模板', 'wiki', '排版：使用模板', '排版：使用模板', CURRENT_TIMESTAMP, 0),
    ('wiki:掠夺', 'wiki', '掠夺', '掠夺', CURRENT_TIMESTAMP, 0),
    ('wiki:掠夺（MOD）', 'wiki', '掠夺（MOD）', '掠夺（MOD）', CURRENT_TIMESTAMP, 0),
    ('wiki:掠夺（技能）', 'wiki', '掠夺（技能）', '掠夺（技能）', CURRENT_TIMESTAMP, 0),
    ('wiki:接合点', 'wiki', '接合点', '接合点', CURRENT_TIMESTAMP, 0),
    ('wiki:接肢怪', 'wiki', '接肢怪', '接肢怪', CURRENT_TIMESTAMP, 0),
    ('wiki:提佩多', 'wiki', '提佩多', '提佩多', CURRENT_TIMESTAMP, 0),
    ('wiki:提佩多Prime', 'wiki', '提佩多Prime', '提佩多Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:搜集', 'wiki', '搜集', '搜集', CURRENT_TIMESTAMP, 0),
    ('wiki:搬运者', 'wiki', '搬运者', '搬运者', CURRENT_TIMESTAMP, 0),
    ('wiki:搬运者Prime', 'wiki', '搬运者Prime', '搬运者Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:摇头娃娃', 'wiki', '摇头娃娃', '摇头娃娃', CURRENT_TIMESTAMP, 0),
    ('wiki:摩图斯角', 'wiki', '摩图斯角', '摩图斯角', CURRENT_TIMESTAMP, 0),
    ('wiki:撕裂', 'wiki', '撕裂', '撕裂', CURRENT_TIMESTAMP, 0),
    ('wiki:撕裂者', 'wiki', '撕裂者', '撕裂者', CURRENT_TIMESTAMP, 0),
    ('wiki:操控', 'wiki', '操控', '操控', CURRENT_TIMESTAMP, 0),
    ('wiki:收割者Prime', 'wiki', '收割者Prime', '收割者Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:攻击型异融体', 'wiki', '攻击型异融体', '攻击型异融体', CURRENT_TIMESTAMP, 0),
    ('wiki:攻击速度', 'wiki', '攻击速度', '攻击速度', CURRENT_TIMESTAMP, 0),
    ('wiki:效价融合', 'wiki', '效价融合', '效价融合', CURRENT_TIMESTAMP, 0),
    ('wiki:敌人-伤害类型倍率', 'wiki', '敌人-伤害类型倍率', '敌人-伤害类型倍率', CURRENT_TIMESTAMP, 0),
    ('wiki:敌人弱点', 'wiki', '敌人弱点', '敌人弱点', CURRENT_TIMESTAMP, 0),
    ('wiki:敌人弱点/如何应用', 'wiki', '敌人弱点/如何应用', '敌人弱点/如何应用', CURRENT_TIMESTAMP, 0),
    ('wiki:敌人弱点/应用实例', 'wiki', '敌人弱点/应用实例', '敌人弱点/应用实例', CURRENT_TIMESTAMP, 0),
    ('wiki:敌人弱点/弱点一览', 'wiki', '敌人弱点/弱点一览', '敌人弱点/弱点一览', CURRENT_TIMESTAMP, 0),
    ('wiki:敌人身体部位', 'wiki', '敌人身体部位', '敌人身体部位', CURRENT_TIMESTAMP, 0),
    ('wiki:敌方等级变化规律', 'wiki', '敌方等级变化规律', '敌方等级变化规律', CURRENT_TIMESTAMP, 0),
    ('wiki:敌方行为', 'wiki', '敌方行为', '敌方行为', CURRENT_TIMESTAMP, 0),
    ('wiki:救赎者', 'wiki', '救赎者', '救赎者', CURRENT_TIMESTAMP, 0),
    ('wiki:救赎者Prime', 'wiki', '救赎者Prime', '救赎者Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:散热装置', 'wiki', '散热装置', '散热装置', CURRENT_TIMESTAMP, 0),
    ('wiki:数列', 'wiki', '数列', '数列', CURRENT_TIMESTAMP, 0),
    ('wiki:文本图标', 'wiki', '文本图标', '文本图标', CURRENT_TIMESTAMP, 0),
    ('wiki:斩肉双刀', 'wiki', '斩肉双刀', '斩肉双刀', CURRENT_TIMESTAMP, 0),
    ('wiki:斩铁', 'wiki', '斩铁', '斩铁', CURRENT_TIMESTAMP, 0),
    ('wiki:断肢看守', 'wiki', '断肢看守', '断肢看守', CURRENT_TIMESTAMP, 0),
    ('wiki:断肢解构者', 'wiki', '断肢解构者', '断肢解构者', CURRENT_TIMESTAMP, 0),
    ('wiki:斯特拉迪瓦', 'wiki', '斯特拉迪瓦', '斯特拉迪瓦', CURRENT_TIMESTAMP, 0),
    ('wiki:斯特拉迪瓦Prime', 'wiki', '斯特拉迪瓦Prime', '斯特拉迪瓦Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:斯特朗', 'wiki', '斯特朗', '斯特朗', CURRENT_TIMESTAMP, 0),
    ('wiki:斯特朗Prime', 'wiki', '斯特朗Prime', '斯特朗Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:斯特朗亡魂', 'wiki', '斯特朗亡魂', '斯特朗亡魂', CURRENT_TIMESTAMP, 0),
    ('wiki:斯考尔德战舰', 'wiki', '斯考尔德战舰', '斯考尔德战舰', CURRENT_TIMESTAMP, 0),
    ('wiki:新世间', 'wiki', '新世间', '新世间', CURRENT_TIMESTAMP, 0),
    ('wiki:新玩家体验', 'wiki', '新玩家体验', '新玩家体验', CURRENT_TIMESTAMP, 0),
    ('wiki:施拉克孙支架', 'wiki', '施拉克孙支架', '施拉克孙支架', CURRENT_TIMESTAMP, 0),
    ('wiki:施瓦克棱镜', 'wiki', '施瓦克棱镜', '施瓦克棱镜', CURRENT_TIMESTAMP, 0),
    ('wiki:旋涡', 'wiki', '旋涡', '旋涡', CURRENT_TIMESTAMP, 0),
    ('wiki:旋织战机', 'wiki', '旋织战机', '旋织战机', CURRENT_TIMESTAMP, 0),
    ('wiki:无人机', 'wiki', '无人机', '无人机', CURRENT_TIMESTAMP, 0),
    ('wiki:无尽回廊', 'wiki', '无尽回廊', '无尽回廊', CURRENT_TIMESTAMP, 0),
    ('wiki:无敌', 'wiki', '无敌', '无敌', CURRENT_TIMESTAMP, 0),
    ('wiki:日精灵瘦果', 'wiki', '日精灵瘦果', '日精灵瘦果', CURRENT_TIMESTAMP, 0),
    ('wiki:时间理论', 'wiki', '时间理论', '时间理论', CURRENT_TIMESTAMP, 0),
    ('wiki:星图', 'wiki', '星图', '星图', CURRENT_TIMESTAMP, 0),
    ('wiki:星形绯红石', 'wiki', '星形绯红石', '星形绯红石', CURRENT_TIMESTAMP, 0),
    ('wiki:星界微光', 'wiki', '星界微光', '星界微光', CURRENT_TIMESTAMP, 0),
    ('wiki:星舟&帆', 'wiki', '星舟&帆', '星舟&帆', CURRENT_TIMESTAMP, 0),
    ('wiki:星辰剑盾外观', 'wiki', '星辰剑盾外观', '星辰剑盾外观', CURRENT_TIMESTAMP, 0),
    ('wiki:星际航道', 'wiki', '星际航道', '星际航道', CURRENT_TIMESTAMP, 0),
    ('wiki:映声战锤', 'wiki', '映声战锤', '映声战锤', CURRENT_TIMESTAMP, 0),
    ('wiki:显赫刀剑', 'wiki', '显赫刀剑', '显赫刀剑', CURRENT_TIMESTAMP, 0),
    ('wiki:显赫刀剑（武器）', 'wiki', '显赫刀剑（武器）', '显赫刀剑（武器）', CURRENT_TIMESTAMP, 0),
    ('wiki:显赫刀剑Prime', 'wiki', '显赫刀剑Prime', '显赫刀剑Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:显赫刀剑Umbra', 'wiki', '显赫刀剑Umbra', '显赫刀剑Umbra', CURRENT_TIMESTAMP, 0),
    ('wiki:显赫武器', 'wiki', '显赫武器', '显赫武器', CURRENT_TIMESTAMP, 0),
    ('wiki:普拉咖曲柄', 'wiki', '普拉咖曲柄', '普拉咖曲柄', CURRENT_TIMESTAMP, 0),
    ('wiki:普洛帕支架', 'wiki', '普洛帕支架', '普洛帕支架', CURRENT_TIMESTAMP, 0),
    ('wiki:普罗沃', 'wiki', '普罗沃', '普罗沃', CURRENT_TIMESTAMP, 0),
    ('wiki:普罗沃破坏者', 'wiki', '普罗沃破坏者', '普罗沃破坏者', CURRENT_TIMESTAMP, 0),
    ('wiki:晴日伞', 'wiki', '晴日伞', '晴日伞', CURRENT_TIMESTAMP, 0),
    ('wiki:晶状彗星碎片', 'wiki', '晶状彗星碎片', '晶状彗星碎片', CURRENT_TIMESTAMP, 0),
    ('wiki:晶能放射器', 'wiki', '晶能放射器', '晶能放射器', CURRENT_TIMESTAMP, 0),
    ('wiki:暗影与召唤', 'wiki', '暗影与召唤', '暗影与召唤', CURRENT_TIMESTAMP, 0),
    ('wiki:暮斩', 'wiki', '暮斩', '暮斩', CURRENT_TIMESTAMP, 0),
    ('wiki:暴击', 'wiki', '暴击', '暴击', CURRENT_TIMESTAMP, 0),
    ('wiki:暴戾虚空锐将', 'wiki', '暴戾虚空锐将', '暴戾虚空锐将', CURRENT_TIMESTAMP, 0),
    ('wiki:暴戾重型炮兵', 'wiki', '暴戾重型炮兵', '暴戾重型炮兵', CURRENT_TIMESTAMP, 0),
    ('wiki:暴戾骨骸寡妇', 'wiki', '暴戾骨骸寡妇', '暴戾骨骸寡妇', CURRENT_TIMESTAMP, 0),
    ('wiki:曲翼', 'wiki', '曲翼', '曲翼', CURRENT_TIMESTAMP, 0),
    ('wiki:曲翼枪械赋能槽连接器', 'wiki', '曲翼枪械赋能槽连接器', '曲翼枪械赋能槽连接器', CURRENT_TIMESTAMP, 0),
    ('wiki:更新1', 'wiki', '更新1', '更新1', CURRENT_TIMESTAMP, 0),
    ('wiki:更新10', 'wiki', '更新10', '更新10', CURRENT_TIMESTAMP, 0),
    ('wiki:更新11', 'wiki', '更新11', '更新11', CURRENT_TIMESTAMP, 0),
    ('wiki:更新12', 'wiki', '更新12', '更新12', CURRENT_TIMESTAMP, 0),
    ('wiki:更新13', 'wiki', '更新13', '更新13', CURRENT_TIMESTAMP, 0),
    ('wiki:更新14', 'wiki', '更新14', '更新14', CURRENT_TIMESTAMP, 0),
    ('wiki:更新15', 'wiki', '更新15', '更新15', CURRENT_TIMESTAMP, 0),
    ('wiki:更新16', 'wiki', '更新16', '更新16', CURRENT_TIMESTAMP, 0),
    ('wiki:更新17', 'wiki', '更新17', '更新17', CURRENT_TIMESTAMP, 0),
    ('wiki:更新18', 'wiki', '更新18', '更新18', CURRENT_TIMESTAMP, 0),
    ('wiki:更新19', 'wiki', '更新19', '更新19', CURRENT_TIMESTAMP, 0),
    ('wiki:更新2', 'wiki', '更新2', '更新2', CURRENT_TIMESTAMP, 0),
    ('wiki:更新20', 'wiki', '更新20', '更新20', CURRENT_TIMESTAMP, 0),
    ('wiki:更新21', 'wiki', '更新21', '更新21', CURRENT_TIMESTAMP, 0),
    ('wiki:更新22', 'wiki', '更新22', '更新22', CURRENT_TIMESTAMP, 0),
    ('wiki:更新23', 'wiki', '更新23', '更新23', CURRENT_TIMESTAMP, 0),
    ('wiki:更新24', 'wiki', '更新24', '更新24', CURRENT_TIMESTAMP, 0),
    ('wiki:更新25', 'wiki', '更新25', '更新25', CURRENT_TIMESTAMP, 0),
    ('wiki:更新26', 'wiki', '更新26', '更新26', CURRENT_TIMESTAMP, 0),
    ('wiki:更新27', 'wiki', '更新27', '更新27', CURRENT_TIMESTAMP, 0),
    ('wiki:更新28', 'wiki', '更新28', '更新28', CURRENT_TIMESTAMP, 0),
    ('wiki:更新29', 'wiki', '更新29', '更新29', CURRENT_TIMESTAMP, 0),
    ('wiki:更新3', 'wiki', '更新3', '更新3', CURRENT_TIMESTAMP, 0),
    ('wiki:更新30', 'wiki', '更新30', '更新30', CURRENT_TIMESTAMP, 0),
    ('wiki:更新38', 'wiki', '更新38', '更新38', CURRENT_TIMESTAMP, 0),
    ('wiki:更新4', 'wiki', '更新4', '更新4', CURRENT_TIMESTAMP, 0),
    ('wiki:更新5', 'wiki', '更新5', '更新5', CURRENT_TIMESTAMP, 0),
    ('wiki:更新7', 'wiki', '更新7', '更新7', CURRENT_TIMESTAMP, 0),
    ('wiki:更新8', 'wiki', '更新8', '更新8', CURRENT_TIMESTAMP, 0),
    ('wiki:更新9', 'wiki', '更新9', '更新9', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:Atlas Prime：更新25.8.0', 'wiki', '更新记录:Atlas Prime：更新25.8.0', '更新记录:Atlas Prime：更新25.8.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:Banshee Prime：热修19.11.5', 'wiki', '更新记录:Banshee Prime：热修19.11.5', '更新记录:Banshee Prime：热修19.11.5', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:Banshee Prime：热修19.11.6', 'wiki', '更新记录:Banshee Prime：热修19.11.6', '更新记录:Banshee Prime：热修19.11.6', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:Caliban Prime：热修 39.1.1', 'wiki', '更新记录:Caliban Prime：热修 39.1.1', '更新记录:Caliban Prime：热修 39.1.1', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:Corpus 比邻星域和新航道星舰：热修 29.10.1', 'wiki', '更新记录:Corpus 比邻星域和新航道星舰：热修 29.10.1', '更新记录:Corpus 比邻星域和新航道星舰：热修 29.10.1', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:Corpus 比邻星域和新航道星舰：热修 29.10.10', 'wiki', '更新记录:Corpus 比邻星域和新航道星舰：热修 29.10.10', '更新记录:Corpus 比邻星域和新航道星舰：热修 29.10.10', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:Corpus 比邻星域和新航道星舰：热修 29.10.2', 'wiki', '更新记录:Corpus 比邻星域和新航道星舰：热修 29.10.2', '更新记录:Corpus 比邻星域和新航道星舰：热修 29.10.2', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:Corpus 比邻星域和新航道星舰：热修 29.10.3', 'wiki', '更新记录:Corpus 比邻星域和新航道星舰：热修 29.10.3', '更新记录:Corpus 比邻星域和新航道星舰：热修 29.10.3', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:Corpus 比邻星域和新航道星舰：热修 29.10.4', 'wiki', '更新记录:Corpus 比邻星域和新航道星舰：热修 29.10.4', '更新记录:Corpus 比邻星域和新航道星舰：热修 29.10.4', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:Corpus 比邻星域和新航道星舰：热修 29.10.5', 'wiki', '更新记录:Corpus 比邻星域和新航道星舰：热修 29.10.5', '更新记录:Corpus 比邻星域和新航道星舰：热修 29.10.5', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:Corpus 比邻星域和新航道星舰：热修 29.10.6', 'wiki', '更新记录:Corpus 比邻星域和新航道星舰：热修 29.10.6', '更新记录:Corpus 比邻星域和新航道星舰：热修 29.10.6', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:Corpus 比邻星域和新航道星舰：热修 29.10.7', 'wiki', '更新记录:Corpus 比邻星域和新航道星舰：热修 29.10.7', '更新记录:Corpus 比邻星域和新航道星舰：热修 29.10.7', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:Corpus 比邻星域和新航道星舰：热修 29.10.8', 'wiki', '更新记录:Corpus 比邻星域和新航道星舰：热修 29.10.8', '更新记录:Corpus 比邻星域和新航道星舰：热修 29.10.8', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:Corpus 比邻星域和新航道星舰：热修 29.10.9', 'wiki', '更新记录:Corpus 比邻星域和新航道星舰：热修 29.10.9', '更新记录:Corpus 比邻星域和新航道星舰：热修 29.10.9', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:Equinox Prime：热修 24.5.8 + 24.5.8.1', 'wiki', '更新记录:Equinox Prime：热修 24.5.8 + 24.5.8.1', '更新记录:Equinox Prime：热修 24.5.8 + 24.5.8.1', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:Gara Prime：更新 30.3.0', 'wiki', '更新记录:Gara Prime：更新 30.3.0', '更新记录:Gara Prime：更新 30.3.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:Gara Prime：热修 30.3.1', 'wiki', '更新记录:Gara Prime：热修 30.3.1', '更新记录:Gara Prime：热修 30.3.1', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:Gara Prime：热修 30.3.2', 'wiki', '更新记录:Gara Prime：热修 30.3.2', '更新记录:Gara Prime：热修 30.3.2', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:Gara Prime：热修 30.3.3', 'wiki', '更新记录:Gara Prime：热修 30.3.3', '更新记录:Gara Prime：热修 30.3.3', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:Gara Prime：热修 30.3.4', 'wiki', '更新记录:Gara Prime：热修 30.3.4', '更新记录:Gara Prime：热修 30.3.4', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:Gara Prime：热修 30.3.5', 'wiki', '更新记录:Gara Prime：热修 30.3.5', '更新记录:Gara Prime：热修 30.3.5', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:Garuda Prime：更新 31.3.0', 'wiki', '更新记录:Garuda Prime：更新 31.3.0', '更新记录:Garuda Prime：更新 31.3.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:Garuda Prime：热修 31.3.1', 'wiki', '更新记录:Garuda Prime：热修 31.3.1', '更新记录:Garuda Prime：热修 31.3.1', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:Glast的千钧一策：更新19.11.0', 'wiki', '更新记录:Glast的千钧一策：更新19.11.0', '更新记录:Glast的千钧一策：更新19.11.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:Glast的千钧一策：更新19.11.2', 'wiki', '更新记录:Glast的千钧一策：更新19.11.2', '更新记录:Glast的千钧一策：更新19.11.2', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:Glast的千钧一策：更新19.8.0', 'wiki', '更新记录:Glast的千钧一策：更新19.8.0', '更新记录:Glast的千钧一策：更新19.8.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:Glast的千钧一策：热修19.10.1', 'wiki', '更新记录:Glast的千钧一策：热修19.10.1', '更新记录:Glast的千钧一策：热修19.10.1', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:Glast的千钧一策：热修19.5.6', 'wiki', '更新记录:Glast的千钧一策：热修19.5.6', '更新记录:Glast的千钧一策：热修19.5.6', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:Glast的千钧一策：热修19.5.7', 'wiki', '更新记录:Glast的千钧一策：热修19.5.7', '更新记录:Glast的千钧一策：热修19.5.7', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:Glast的千钧一策：热修19.7.2', 'wiki', '更新记录:Glast的千钧一策：热修19.7.2', '更新记录:Glast的千钧一策：热修19.7.2', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:Glast的千钧一策：热修19.9.3', 'wiki', '更新记录:Glast的千钧一策：热修19.9.3', '更新记录:Glast的千钧一策：热修19.9.3', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:Harrow的枷锁：更新21.2.0', 'wiki', '更新记录:Harrow的枷锁：更新21.2.0', '更新记录:Harrow的枷锁：更新21.2.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:Harrow的枷锁：更新21.4.0', 'wiki', '更新记录:Harrow的枷锁：更新21.4.0', '更新记录:Harrow的枷锁：更新21.4.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:Harrow的枷锁：热修21.0.2', 'wiki', '更新记录:Harrow的枷锁：热修21.0.2', '更新记录:Harrow的枷锁：热修21.0.2', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:Harrow的枷锁：热修21.0.4', 'wiki', '更新记录:Harrow的枷锁：热修21.0.4', '更新记录:Harrow的枷锁：热修21.0.4', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:Harrow的枷锁：热修21.0.7', 'wiki', '更新记录:Harrow的枷锁：热修21.0.7', '更新记录:Harrow的枷锁：热修21.0.7', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:Harrow的枷锁：热修21.0.9', 'wiki', '更新记录:Harrow的枷锁：热修21.0.9', '更新记录:Harrow的枷锁：热修21.0.9', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:Harrow的枷锁：热修21.1.1', 'wiki', '更新记录:Harrow的枷锁：热修21.1.1', '更新记录:Harrow的枷锁：热修21.1.1', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:Harrow的枷锁：热修21.2.1', 'wiki', '更新记录:Harrow的枷锁：热修21.2.1', '更新记录:Harrow的枷锁：热修21.2.1', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:Hydroid Prime：更新21.7.0', 'wiki', '更新记录:Hydroid Prime：更新21.7.0', '更新记录:Hydroid Prime：更新21.7.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:Khora Prime：热修 31.7.2', 'wiki', '更新记录:Khora Prime：热修 31.7.2', '更新记录:Khora Prime：热修 31.7.2', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:Nidus Prime 和《瘟疫之星》：热修 30.7.2', 'wiki', '更新记录:Nidus Prime 和《瘟疫之星》：热修 30.7.2', '更新记录:Nidus Prime 和《瘟疫之星》：热修 30.7.2', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:Octavia的赞歌：更新20.1.0', 'wiki', '更新记录:Octavia的赞歌：更新20.1.0', '更新记录:Octavia的赞歌：更新20.1.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:Octavia的赞歌：更新20.2.0', 'wiki', '更新记录:Octavia的赞歌：更新20.2.0', '更新记录:Octavia的赞歌：更新20.2.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:Octavia的赞歌：更新20.4.0', 'wiki', '更新记录:Octavia的赞歌：更新20.4.0', '更新记录:Octavia的赞歌：更新20.4.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:Octavia的赞歌：更新20.6.0', 'wiki', '更新记录:Octavia的赞歌：更新20.6.0', '更新记录:Octavia的赞歌：更新20.6.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:Octavia的赞歌：热修20.4.2', 'wiki', '更新记录:Octavia的赞歌：热修20.4.2', '更新记录:Octavia的赞歌：热修20.4.2', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:Prime Vault：热修 27.5.6 + 27.5.6.1', 'wiki', '更新记录:Prime Vault：热修 27.5.6 + 27.5.6.1', '更新记录:Prime Vault：热修 27.5.6 + 27.5.6.1', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:Rhino 传家宝：热修 38.0.8', 'wiki', '更新记录:Rhino 传家宝：热修 38.0.8', '更新记录:Rhino 传家宝：热修 38.0.8', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:Warframe：1999：热修 38.0.3', 'wiki', '更新记录:Warframe：1999：热修 38.0.3', '更新记录:Warframe：1999：热修 38.0.3', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:Warframe 修订：更新 27.2.0', 'wiki', '更新记录:Warframe 修订：更新 27.2.0', '更新记录:Warframe 修订：更新 27.2.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:《Citrine 的遗愿》：热修 32.3.1', 'wiki', '更新记录:《Citrine 的遗愿》：热修 32.3.1', '更新记录:《Citrine 的遗愿》：热修 32.3.1', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:《Citrine 的遗愿》：热修 32.3.2', 'wiki', '更新记录:《Citrine 的遗愿》：热修 32.3.2', '更新记录:《Citrine 的遗愿》：热修 32.3.2', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:《Citrine 的遗愿》：热修 32.3.3', 'wiki', '更新记录:《Citrine 的遗愿》：热修 32.3.3', '更新记录:《Citrine 的遗愿》：热修 32.3.3', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:《Citrine 的遗愿》：热修 32.3.4', 'wiki', '更新记录:《Citrine 的遗愿》：热修 32.3.4', '更新记录:《Citrine 的遗愿》：热修 32.3.4', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:《Citrine 的遗愿》：热修 32.3.5', 'wiki', '更新记录:《Citrine 的遗愿》：热修 32.3.5', '更新记录:《Citrine 的遗愿》：热修 32.3.5', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:《Dagath 之深渊》：热修 34.0.1', 'wiki', '更新记录:《Dagath 之深渊》：热修 34.0.1', '更新记录:《Dagath 之深渊》：热修 34.0.1', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:《Dagath 之深渊》：热修 34.0.2', 'wiki', '更新记录:《Dagath 之深渊》：热修 34.0.2', '更新记录:《Dagath 之深渊》：热修 34.0.2', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:《Dagath 之深渊》：热修 34.0.3', 'wiki', '更新记录:《Dagath 之深渊》：热修 34.0.3', '更新记录:《Dagath 之深渊》：热修 34.0.3', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:《Dagath 之深渊》：热修 34.0.4', 'wiki', '更新记录:《Dagath 之深渊》：热修 34.0.4', '更新记录:《Dagath 之深渊》：热修 34.0.4', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:《Dagath 之深渊》：热修 34.0.5', 'wiki', '更新记录:《Dagath 之深渊》：热修 34.0.5', '更新记录:《Dagath 之深渊》：热修 34.0.5', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:《Dagath 之深渊》：热修 34.0.6', 'wiki', '更新记录:《Dagath 之深渊》：热修 34.0.6', '更新记录:《Dagath 之深渊》：热修 34.0.6', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:《Dagath 之深渊》：热修 34.0.7', 'wiki', '更新记录:《Dagath 之深渊》：热修 34.0.7', '更新记录:《Dagath 之深渊》：热修 34.0.7', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:《Dagath 之深渊》：热修 34.0.8 + 34.0.8.1', 'wiki', '更新记录:《Dagath 之深渊》：热修 34.0.8 + 34.0.8.1', '更新记录:《Dagath 之深渊》：热修 34.0.8 + 34.0.8.1', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:《Dante 无枷》：Protea Prime：热修 35.5.9', 'wiki', '更新记录:《Dante 无枷》：Protea Prime：热修 35.5.9', '更新记录:《Dante 无枷》：Protea Prime：热修 35.5.9', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:《Dante 无枷》：热修 35.5.1', 'wiki', '更新记录:《Dante 无枷》：热修 35.5.1', '更新记录:《Dante 无枷》：热修 35.5.1', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:《Dante 无枷》：热修 35.5.10', 'wiki', '更新记录:《Dante 无枷》：热修 35.5.10', '更新记录:《Dante 无枷》：热修 35.5.10', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:《Dante 无枷》：热修 35.5.11', 'wiki', '更新记录:《Dante 无枷》：热修 35.5.11', '更新记录:《Dante 无枷》：热修 35.5.11', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:《Dante 无枷》：热修 35.5.2', 'wiki', '更新记录:《Dante 无枷》：热修 35.5.2', '更新记录:《Dante 无枷》：热修 35.5.2', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:《Dante 无枷》：热修 35.5.3', 'wiki', '更新记录:《Dante 无枷》：热修 35.5.3', '更新记录:《Dante 无枷》：热修 35.5.3', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:《Dante 无枷》：热修 35.5.4', 'wiki', '更新记录:《Dante 无枷》：热修 35.5.4', '更新记录:《Dante 无枷》：热修 35.5.4', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:《Dante 无枷》：热修 35.5.5', 'wiki', '更新记录:《Dante 无枷》：热修 35.5.5', '更新记录:《Dante 无枷》：热修 35.5.5', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:《Dante 无枷》：热修 35.5.6', 'wiki', '更新记录:《Dante 无枷》：热修 35.5.6', '更新记录:《Dante 无枷》：热修 35.5.6', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:《Dante 无枷》：热修 35.5.7', 'wiki', '更新记录:《Dante 无枷》：热修 35.5.7', '更新记录:《Dante 无枷》：热修 35.5.7', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:《Dante 无枷》：热修 35.5.8', 'wiki', '更新记录:《Dante 无枷》：热修 35.5.8', '更新记录:《Dante 无枷》：热修 35.5.8', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:《Jade 之影》：热修 36.0.5', 'wiki', '更新记录:《Jade 之影》：热修 36.0.5', '更新记录:《Jade 之影》：热修 36.0.5', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:《Koumei 与五运》：热修 37.0.1', 'wiki', '更新记录:《Koumei 与五运》：热修 37.0.1', '更新记录:《Koumei 与五运》：热修 37.0.1', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:《Koumei 与五运》：热修 37.0.4', 'wiki', '更新记录:《Koumei 与五运》：热修 37.0.4', '更新记录:《Koumei 与五运》：热修 37.0.4', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:《双衍回响》：热修 33.6.1', 'wiki', '更新记录:《双衍回响》：热修 33.6.1', '更新记录:《双衍回响》：热修 33.6.1', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:《双衍悖论》：热修 33.0.11 + 33.0.12', 'wiki', '更新记录:《双衍悖论》：热修 33.0.11 + 33.0.12', '更新记录:《双衍悖论》：热修 33.0.11 + 33.0.12', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:《墙中低语》：更新 35.1.0', 'wiki', '更新记录:《墙中低语》：更新 35.1.0', '更新记录:《墙中低语》：更新 35.1.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:《墙中低语》：热修 35.0.2', 'wiki', '更新记录:《墙中低语》：热修 35.0.2', '更新记录:《墙中低语》：热修 35.0.2', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:《墙中低语》：热修 35.0.4', 'wiki', '更新记录:《墙中低语》：热修 35.0.4', '更新记录:《墙中低语》：热修 35.0.4', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:《月之猎物》：Baruuk Prime：热修 32.2.9', 'wiki', '更新记录:《月之猎物》：Baruuk Prime：热修 32.2.9', '更新记录:《月之猎物》：Baruuk Prime：热修 32.2.9', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:《破障者》：更新 32', 'wiki', '更新记录:《破障者》：更新 32', '更新记录:《破障者》：更新 32', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:《食莲者》：更新 36.1.0', 'wiki', '更新记录:《食莲者》：更新 36.1.0', '更新记录:《食莲者》：更新 36.1.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:九重天：Ivara Prime 27.0.10', 'wiki', '更新记录:九重天：Ivara Prime 27.0.10', '更新记录:九重天：Ivara Prime 27.0.10', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:九重天：Ivara Prime 27.0.11', 'wiki', '更新记录:九重天：Ivara Prime 27.0.11', '更新记录:九重天：Ivara Prime 27.0.11', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:九重天：Ivara Prime 27.0.12', 'wiki', '更新记录:九重天：Ivara Prime 27.0.12', '更新记录:九重天：Ivara Prime 27.0.12', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:九重天：Ivara Prime 27.0.9', 'wiki', '更新记录:九重天：Ivara Prime 27.0.9', '更新记录:九重天：Ivara Prime 27.0.9', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:九重天：赤毒玄骸改动 27.1.0 + 27.1.0.1', 'wiki', '更新记录:九重天：赤毒玄骸改动 27.1.0 + 27.1.0.1', '更新记录:九重天：赤毒玄骸改动 27.1.0 + 27.1.0.1', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:僵局协议：热修 28.0.2', 'wiki', '更新记录:僵局协议：热修 28.0.2', '更新记录:僵局协议：热修 28.0.2', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:僵局协议：热修 28.0.3+28.0.4', 'wiki', '更新记录:僵局协议：热修 28.0.3+28.0.4', '更新记录:僵局协议：热修 28.0.3+28.0.4', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:僵局协议：热修 28.0.5', 'wiki', '更新记录:僵局协议：热修 28.0.5', '更新记录:僵局协议：热修 28.0.5', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:内战：更新19.4.2', 'wiki', '更新记录:内战：更新19.4.2', '更新记录:内战：更新19.4.2', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:内战：热修19.0.1', 'wiki', '更新记录:内战：热修19.0.1', '更新记录:内战：热修19.0.1', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:午夜电波3：热修 27.5.5', 'wiki', '更新记录:午夜电波3：热修 27.5.5', '更新记录:午夜电波3：热修 27.5.5', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:和平者之叛：更新19.12.0', 'wiki', '更新记录:和平者之叛：更新19.12.0', '更新记录:和平者之叛：更新19.12.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:和平者之叛：热修19.12.1.1', 'wiki', '更新记录:和平者之叛：热修19.12.1.1', '更新记录:和平者之叛：热修19.12.1.1', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:噩梦重现', 'wiki', '更新记录:噩梦重现', '更新记录:噩梦重现', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:噩梦重现：热修1', 'wiki', '更新记录:噩梦重现：热修1', '更新记录:噩梦重现：热修1', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:噩梦重现：热修1.1', 'wiki', '更新记录:噩梦重现：热修1.1', '更新记录:噩梦重现：热修1.1', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:噩梦重现：热修2', 'wiki', '更新记录:噩梦重现：热修2', '更新记录:噩梦重现：热修2', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:夜灵圣所：热修22.13.3', 'wiki', '更新记录:夜灵圣所：热修22.13.3', '更新记录:夜灵圣所：热修22.13.3', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:夜灵平野：更新22.6.0', 'wiki', '更新记录:夜灵平野：更新22.6.0', '更新记录:夜灵平野：更新22.6.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:夜灵平野：更新24.3.0', 'wiki', '更新记录:夜灵平野：更新24.3.0', '更新记录:夜灵平野：更新24.3.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:夜灵平野：热修22.0.6', 'wiki', '更新记录:夜灵平野：热修22.0.6', '更新记录:夜灵平野：热修22.0.6', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:夜灵平野：热修22.3.5', 'wiki', '更新记录:夜灵平野：热修22.3.5', '更新记录:夜灵平野：热修22.3.5', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:夜灵平野：热修22.8.3', 'wiki', '更新记录:夜灵平野：热修22.8.3', '更新记录:夜灵平野：热修22.8.3', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:夜灵平野重制：更新24.6.0', 'wiki', '更新记录:夜灵平野重制：更新24.6.0', '更新记录:夜灵平野重制：更新24.6.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:夜灵平野重制：更新24.6.2', 'wiki', '更新记录:夜灵平野重制：更新24.6.2', '更新记录:夜灵平野重制：更新24.6.2', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:奇美拉：更新23.10.0', 'wiki', '更新记录:奇美拉：更新23.10.0', '更新记录:奇美拉：更新23.10.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:奇美拉：热修23.10.3', 'wiki', '更新记录:奇美拉：热修23.10.3', '更新记录:奇美拉：热修23.10.3', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:奥影之毒：更新 29.6.0', 'wiki', '更新记录:奥影之毒：更新 29.6.0', '更新记录:奥影之毒：更新 29.6.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:奥影之毒：热修 29.6.1', 'wiki', '更新记录:奥影之毒：热修 29.6.1', '更新记录:奥影之毒：热修 29.6.1', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:奥影之毒：热修 29.6.2', 'wiki', '更新记录:奥影之毒：热修 29.6.2', '更新记录:奥影之毒：热修 29.6.2', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:奥影之毒：热修 29.6.3', 'wiki', '更新记录:奥影之毒：热修 29.6.3', '更新记录:奥影之毒：热修 29.6.3', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:奥影之毒：热修 29.6.4', 'wiki', '更新记录:奥影之毒：热修 29.6.4', '更新记录:奥影之毒：热修 29.6.4', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:奥影之毒：热修 29.6.5', 'wiki', '更新记录:奥影之毒：热修 29.6.5', '更新记录:奥影之毒：热修 29.6.5', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:奥影之毒：热修 29.6.6', 'wiki', '更新记录:奥影之毒：热修 29.6.6', '更新记录:奥影之毒：热修 29.6.6', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:奥影之毒：热修 29.6.7 + 29.6.7.1', 'wiki', '更新记录:奥影之毒：热修 29.6.7 + 29.6.7.1', '更新记录:奥影之毒：热修 29.6.7 + 29.6.7.1', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:奥影之毒：热修 29.6.8 + 29.6.8.1', 'wiki', '更新记录:奥影之毒：热修 29.6.8 + 29.6.8.1', '更新记录:奥影之毒：热修 29.6.8 + 29.6.8.1', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:奥影之毒：热修 29.6.9', 'wiki', '更新记录:奥影之毒：热修 29.6.9', '更新记录:奥影之毒：热修 29.6.9', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:帕尔沃斯的姐妹们：更新30.5.0', 'wiki', '更新记录:帕尔沃斯的姐妹们：更新30.5.0', '更新记录:帕尔沃斯的姐妹们：更新30.5.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:帕尔沃斯的姐妹们：热修 30.5.4', 'wiki', '更新记录:帕尔沃斯的姐妹们：热修 30.5.4', '更新记录:帕尔沃斯的姐妹们：热修 30.5.4', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:惊惧之心: Nezha Prime: 29.3.0 + 29.3.0.1', 'wiki', '更新记录:惊惧之心: Nezha Prime: 29.3.0 + 29.3.0.1', '更新记录:惊惧之心: Nezha Prime: 29.3.0 + 29.3.0.1', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:惊惧之心: Prime Vault：29.2.0', 'wiki', '更新记录:惊惧之心: Prime Vault：29.2.0', '更新记录:惊惧之心: Prime Vault：29.2.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:惊惧之心: 更新 29.1.0', 'wiki', '更新记录:惊惧之心: 更新 29.1.0', '更新记录:惊惧之心: 更新 29.1.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:惊惧之心: 热修 29.0.1', 'wiki', '更新记录:惊惧之心: 热修 29.0.1', '更新记录:惊惧之心: 热修 29.0.1', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:惊惧之心: 热修 29.0.4', 'wiki', '更新记录:惊惧之心: 热修 29.0.4', '更新记录:惊惧之心: 热修 29.0.4', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:惊惧之心：热修29.0.6', 'wiki', '更新记录:惊惧之心：热修29.0.6', '更新记录:惊惧之心：热修29.0.6', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:惊惧之心：热修 29.0.8 + 29.0.8.1', 'wiki', '更新记录:惊惧之心：热修 29.0.8 + 29.0.8.1', '更新记录:惊惧之心：热修 29.0.8 + 29.0.8.1', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:惊惧之心: 热修 29.1.1', 'wiki', '更新记录:惊惧之心: 热修 29.1.1', '更新记录:惊惧之心: 热修 29.1.1', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:惊惧之心: 热修 29.2.2', 'wiki', '更新记录:惊惧之心: 热修 29.2.2', '更新记录:惊惧之心: 热修 29.2.2', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:扎里曼的余音：热修 31.6.2', 'wiki', '更新记录:扎里曼的余音：热修 31.6.2', '更新记录:扎里曼的余音：热修 31.6.2', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:新纪之战：热修 31.0.1', 'wiki', '更新记录:新纪之战：热修 31.0.1', '更新记录:新纪之战：热修 31.0.1', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:新纪之战：热修 31.0.10', 'wiki', '更新记录:新纪之战：热修 31.0.10', '更新记录:新纪之战：热修 31.0.10', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:星日：热修 29.8.1', 'wiki', '更新记录:星日：热修 29.8.1', '更新记录:星日：热修 29.8.1', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新10.0.0：亡者幽影', 'wiki', '更新记录:更新10.0.0：亡者幽影', '更新记录:更新10.0.0：亡者幽影', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新10.0.4+热修', 'wiki', '更新记录:更新10.0.4+热修', '更新记录:更新10.0.4+热修', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新10.1.0', 'wiki', '更新记录:更新10.1.0', '更新记录:更新10.1.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新10.2.0', 'wiki', '更新记录:更新10.2.0', '更新记录:更新10.2.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新10.3.0：驼峰日', 'wiki', '更新记录:更新10.3.0：驼峰日', '更新记录:更新10.3.0：驼峰日', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新10.4.0', 'wiki', '更新记录:更新10.4.0', '更新记录:更新10.4.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新10.5.0：荧惑行动', 'wiki', '更新记录:更新10.5.0：荧惑行动', '更新记录:更新10.5.0：荧惑行动', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新10.6.0：守望者', 'wiki', '更新记录:更新10.6.0：守望者', '更新记录:更新10.6.0：守望者', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新10.7.0：奥比克斯', 'wiki', '更新记录:更新10.7.0：奥比克斯', '更新记录:更新10.7.0：奥比克斯', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新11.0.0：解放女武神', 'wiki', '更新记录:更新11.0.0：解放女武神', '更新记录:更新11.0.0：解放女武神', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新11.0热修', 'wiki', '更新记录:更新11.0热修', '更新记录:更新11.0热修', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新11.1.0', 'wiki', '更新记录:更新11.1.0', '更新记录:更新11.1.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新11.2.0', 'wiki', '更新记录:更新11.2.0', '更新记录:更新11.2.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新11.3.0', 'wiki', '更新记录:更新11.3.0', '更新记录:更新11.3.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新11.5.0：西塞罗危机', 'wiki', '更新记录:更新11.5.0：西塞罗危机', '更新记录:更新11.5.0：西塞罗危机', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新11.6.0', 'wiki', '更新记录:更新11.6.0', '更新记录:更新11.6.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新 14.10.0', 'wiki', '更新记录:更新 14.10.0', '更新记录:更新 14.10.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新 15.10.0', 'wiki', '更新记录:更新 15.10.0', '更新记录:更新 15.10.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新 16.10.0', 'wiki', '更新记录:更新 16.10.0', '更新记录:更新 16.10.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新 16.11：Ash Prime + 热修 16.11.1', 'wiki', '更新记录:更新 16.11：Ash Prime + 热修 16.11.1', '更新记录:更新 16.11：Ash Prime + 热修 16.11.1', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新 17.12.0', 'wiki', '更新记录:更新 17.12.0', '更新记录:更新 17.12.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新 17.5：Jordas 箴言 + 热修 17.5.1', 'wiki', '更新记录:更新 17.5：Jordas 箴言 + 热修 17.5.1', '更新记录:更新 17.5：Jordas 箴言 + 热修 17.5.1', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新 17.9.1', 'wiki', '更新记录:更新 17.9.1', '更新记录:更新 17.9.1', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新 17：Sentient 的回音', 'wiki', '更新记录:更新 17：Sentient 的回音', '更新记录:更新 17：Sentient 的回音', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新18.11.0+热修', 'wiki', '更新记录:更新18.11.0+热修', '更新记录:更新18.11.0+热修', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新 18.12.0：Vauban Prime & 18.12.1', 'wiki', '更新记录:更新 18.12.0：Vauban Prime & 18.12.1', '更新记录:更新 18.12.0：Vauban Prime & 18.12.1', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新18.2+热修', 'wiki', '更新记录:更新18.2+热修', '更新记录:更新18.2+热修', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新18.3+热修', 'wiki', '更新记录:更新18.3+热修', '更新记录:更新18.3+热修', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新18.4.0', 'wiki', '更新记录:更新18.4.0', '更新记录:更新18.4.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新18.4.7', 'wiki', '更新记录:更新18.4.7', '更新记录:更新18.4.7', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新18.6.0+热修', 'wiki', '更新记录:更新18.6.0+热修', '更新记录:更新18.6.0+热修', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新18.7.0+18.7.1', 'wiki', '更新记录:更新18.7.0+18.7.1', '更新记录:更新18.7.0+18.7.1', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新18.8.0', 'wiki', '更新记录:更新18.8.0', '更新记录:更新18.8.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新18.9.0', 'wiki', '更新记录:更新18.9.0', '更新记录:更新18.9.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新19.13.0', 'wiki', '更新记录:更新19.13.0', '更新记录:更新19.13.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新19：内战', 'wiki', '更新记录:更新19：内战', '更新记录:更新19：内战', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新21：Harrow的枷锁', 'wiki', '更新记录:更新21：Harrow的枷锁', '更新记录:更新21：Harrow的枷锁', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新22：夜灵平野', 'wiki', '更新记录:更新22：夜灵平野', '更新记录:更新22：夜灵平野', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新23：牺牲', 'wiki', '更新记录:更新23：牺牲', '更新记录:更新23：牺牲', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新24：福尔图娜', 'wiki', '更新记录:更新24：福尔图娜', '更新记录:更新24：福尔图娜', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新 25.4.0', 'wiki', '更新记录:更新 25.4.0', '更新记录:更新 25.4.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新26：远古之血', 'wiki', '更新记录:更新26：远古之血', '更新记录:更新26：远古之血', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新 28：《僵局协议》', 'wiki', '更新记录:更新 28：《僵局协议》', '更新记录:更新 28：《僵局协议》', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新 29.10.0：Corpus 比邻星域和新航道星舰', 'wiki', '更新记录:更新 29.10.0：Corpus 比邻星域和新航道星舰', '更新记录:更新 29.10.0：Corpus 比邻星域和新航道星舰', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新 30.7：Nidus Prime 和《瘟疫之星》', 'wiki', '更新记录:更新 30.7：Nidus Prime 和《瘟疫之星》', '更新记录:更新 30.7：Nidus Prime 和《瘟疫之星》', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新 30.9：Prime 重生', 'wiki', '更新记录:更新 30.9：Prime 重生', '更新记录:更新 30.9：Prime 重生', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新 31.1.0：战争回响', 'wiki', '更新记录:更新 31.1.0：战争回响', '更新记录:更新 31.1.0：战争回响', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新 31：《新纪之战》', 'wiki', '更新记录:更新 31：《新纪之战》', '更新记录:更新 31：《新纪之战》', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新 32.2.0：《月之猎物》', 'wiki', '更新记录:更新 32.2.0：《月之猎物》', '更新记录:更新 32.2.0：《月之猎物》', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新 32.3：《CITRINE 的遗愿》', 'wiki', '更新记录:更新 32.3：《CITRINE 的遗愿》', '更新记录:更新 32.3：《CITRINE 的遗愿》', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新 33.5：《Kullervo 之七宗罪》', 'wiki', '更新记录:更新 33.5：《Kullervo 之七宗罪》', '更新记录:更新 33.5：《Kullervo 之七宗罪》', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新 33：《双衍悖论》', 'wiki', '更新记录:更新 33：《双衍悖论》', '更新记录:更新 33：《双衍悖论》', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新 34：《Dagath 之深渊》', 'wiki', '更新记录:更新 34：《Dagath 之深渊》', '更新记录:更新 34：《Dagath 之深渊》', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新 37：《Koumei 与五运》', 'wiki', '更新记录:更新 37：《Koumei 与五运》', '更新记录:更新 37：《Koumei 与五运》', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新39：《织屿人》', 'wiki', '更新记录:更新39：《织屿人》', '更新记录:更新39：《织屿人》', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新5.3.0：炽热余烬', 'wiki', '更新记录:更新5.3.0：炽热余烬', '更新记录:更新5.3.0：炽热余烬', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新6.0', 'wiki', '更新记录:更新6.0', '更新记录:更新6.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新6.2', 'wiki', '更新记录:更新6.2', '更新记录:更新6.2', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新6.3', 'wiki', '更新记录:更新6.3', '更新记录:更新6.3', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新6.3.1+热修', 'wiki', '更新记录:更新6.3.1+热修', '更新记录:更新6.3.1+热修', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新6.4.0+热修', 'wiki', '更新记录:更新6.4.0+热修', '更新记录:更新6.4.0+热修', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新6.5.0+热修', 'wiki', '更新记录:更新6.5.0+热修', '更新记录:更新6.5.0+热修', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新7.0.0：风暴使者', 'wiki', '更新记录:更新7.0.0：风暴使者', '更新记录:更新7.0.0：风暴使者', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新7.10：周末行动', 'wiki', '更新记录:更新7.10：周末行动', '更新记录:更新7.10：周末行动', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新7.11：Vauban登场', 'wiki', '更新记录:更新7.11：Vauban登场', '更新记录:更新7.11：Vauban登场', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新7.5+7.6', 'wiki', '更新记录:更新7.5+7.6', '更新记录:更新7.5+7.6', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新7.7.2', 'wiki', '更新记录:更新7.7.2', '更新记录:更新7.7.2', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新7.7.3+7.7.4', 'wiki', '更新记录:更新7.7.3+7.7.4', '更新记录:更新7.7.3+7.7.4', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新7.8+7.8.1', 'wiki', '更新记录:更新7.8+7.8.1', '更新记录:更新7.8+7.8.1', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新7.9：战刃', 'wiki', '更新记录:更新7.9：战刃', '更新记录:更新7.9：战刃', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新8.0.0：军阀崛起', 'wiki', '更新记录:更新8.0.0：军阀崛起', '更新记录:更新8.0.0：军阀崛起', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新8.1.0', 'wiki', '更新记录:更新8.1.0', '更新记录:更新8.1.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新8.2.0', 'wiki', '更新记录:更新8.2.0', '更新记录:更新8.2.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新8.3.0', 'wiki', '更新记录:更新8.3.0', '更新记录:更新8.3.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新8.3.1', 'wiki', '更新记录:更新8.3.1', '更新记录:更新8.3.1', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新9.0.0：Vor的复仇', 'wiki', '更新记录:更新9.0.0：Vor的复仇', '更新记录:更新9.0.0：Vor的复仇', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新9.1.0+热修', 'wiki', '更新记录:更新9.1.0+热修', '更新记录:更新9.1.0+热修', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新9.2.0+热修', 'wiki', '更新记录:更新9.2.0+热修', '更新记录:更新9.2.0+热修', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新9.3.0', 'wiki', '更新记录:更新9.3.0', '更新记录:更新9.3.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新9.4.0', 'wiki', '更新记录:更新9.4.0', '更新记录:更新9.4.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新9.5.0：沙漠恐惧', 'wiki', '更新记录:更新9.5.0：沙漠恐惧', '更新记录:更新9.5.0：沙漠恐惧', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新9.6.0', 'wiki', '更新记录:更新9.6.0', '更新记录:更新9.6.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新9.7.0', 'wiki', '更新记录:更新9.7.0', '更新记录:更新9.7.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:更新9.8.0', 'wiki', '更新记录:更新9.8.0', '更新记录:更新9.8.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:木星协定：更新25.1.0', 'wiki', '更新记录:木星协定：更新25.1.0', '更新记录:木星协定：更新25.1.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:木星协定：更新25.2.0', 'wiki', '更新记录:木星协定：更新25.2.0', '更新记录:木星协定：更新25.2.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:木星协定：热修25.0.4', 'wiki', '更新记录:木星协定：热修25.0.4', '更新记录:木星协定：热修25.0.4', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:木星协定：热修25.0.6', 'wiki', '更新记录:木星协定：热修25.0.6', '更新记录:木星协定：热修25.0.6', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:澎湃狂潮：更新26.1.0', 'wiki', '更新记录:澎湃狂潮：更新26.1.0', '更新记录:澎湃狂潮：更新26.1.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:澎湃狂潮：热修26.1.2', 'wiki', '更新记录:澎湃狂潮：热修26.1.2', '更新记录:澎湃狂潮：热修26.1.2', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:澎湃狂潮：热修26.1.3', 'wiki', '更新记录:澎湃狂潮：热修26.1.3', '更新记录:澎湃狂潮：热修26.1.3', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:火卫二：奥秘：更新 29.5', 'wiki', '更新记录:火卫二：奥秘：更新 29.5', '更新记录:火卫二：奥秘：更新 29.5', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:热修19.0.4', 'wiki', '更新记录:热修19.0.4', '更新记录:热修19.0.4', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:热修19.3.2.1', 'wiki', '更新记录:热修19.3.2.1', '更新记录:热修19.3.2.1', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:福尔图娜：Mesa Prime - 热修 24.2.2', 'wiki', '更新记录:福尔图娜：Mesa Prime - 热修 24.2.2', '更新记录:福尔图娜：Mesa Prime - 热修 24.2.2', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:福尔图娜：更新 24.1.0 - TennoGen 第14轮', 'wiki', '更新记录:福尔图娜：更新 24.1.0 - TennoGen 第14轮', '更新记录:福尔图娜：更新 24.1.0 - TennoGen 第14轮', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:福尔图娜：更新24.2.0', 'wiki', '更新记录:福尔图娜：更新24.2.0', '更新记录:福尔图娜：更新24.2.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:福尔图娜：更新 24.3.0 - 午夜电波', 'wiki', '更新记录:福尔图娜：更新 24.3.0 - 午夜电波', '更新记录:福尔图娜：更新 24.3.0 - 午夜电波', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:福尔图娜：热修24.2.10', 'wiki', '更新记录:福尔图娜：热修24.2.10', '更新记录:福尔图娜：热修24.2.10', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:福尔图娜：热修24.2.11', 'wiki', '更新记录:福尔图娜：热修24.2.11', '更新记录:福尔图娜：热修24.2.11', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:福尔图娜：热修24.2.5', 'wiki', '更新记录:福尔图娜：热修24.2.5', '更新记录:福尔图娜：热修24.2.5', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:第二场梦：Prime Vault：18.0.4', 'wiki', '更新记录:第二场梦：Prime Vault：18.0.4', '更新记录:第二场梦：Prime Vault：18.0.4', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:第二场梦：更新18+热修', 'wiki', '更新记录:第二场梦：更新18+热修', '更新记录:第二场梦：更新18+热修', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:行动代号：猩红之矛：27.3.0', 'wiki', '更新记录:行动代号：猩红之矛：27.3.0', '更新记录:行动代号：猩红之矛：27.3.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:远古之血：热修 26.0.4.1', 'wiki', '更新记录:远古之血：热修 26.0.4.1', '更新记录:远古之血：热修 26.0.4.1', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:重温旧梦', 'wiki', '更新记录:重温旧梦', '更新记录:重温旧梦', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:重温旧梦：热修1', 'wiki', '更新记录:重温旧梦：热修1', '更新记录:重温旧梦：热修1', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:重温旧梦：热修2', 'wiki', '更新记录:重温旧梦：热修2', '更新记录:重温旧梦：热修2', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:重温旧梦：热修3', 'wiki', '更新记录:重温旧梦：热修3', '更新记录:重温旧梦：热修3', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:钢铁之路：Inaros Prime 28.2.0 + 28.2.0.1', 'wiki', '更新记录:钢铁之路：Inaros Prime 28.2.0 + 28.2.0.1', '更新记录:钢铁之路：Inaros Prime 28.2.0 + 28.2.0.1', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:钢铁之路：Inaros Prime 热修 28.2.1', 'wiki', '更新记录:钢铁之路：Inaros Prime 热修 28.2.1', '更新记录:钢铁之路：Inaros Prime 热修 28.2.1', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:钢铁之路：更新 28.1.0', 'wiki', '更新记录:钢铁之路：更新 28.1.0', '更新记录:钢铁之路：更新 28.1.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:钢铁之路：热修 28.1.1', 'wiki', '更新记录:钢铁之路：热修 28.1.1', '更新记录:钢铁之路：热修 28.1.1', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:阿尔特拉的圣者：更新25.7.0', 'wiki', '更新记录:阿尔特拉的圣者：更新25.7.0', '更新记录:阿尔特拉的圣者：更新25.7.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:阿尔特拉的圣者：更新25.7.5', 'wiki', '更新记录:阿尔特拉的圣者：更新25.7.5', '更新记录:阿尔特拉的圣者：更新25.7.5', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:阿米尔的冲击电波：热修43.5.1', 'wiki', '更新记录:阿米尔的冲击电波：热修43.5.1', '更新记录:阿米尔的冲击电波：热修43.5.1', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:阿米尔的冲击电波：热修43.5.2', 'wiki', '更新记录:阿米尔的冲击电波：热修43.5.2', '更新记录:阿米尔的冲击电波：热修43.5.2', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:风暴的呼唤：TennoGen：更新 30.1.0', 'wiki', '更新记录:风暴的呼唤：TennoGen：更新 30.1.0', '更新记录:风暴的呼唤：TennoGen：更新 30.1.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:风暴的呼唤：TennoGen：更新 30.2.0', 'wiki', '更新记录:风暴的呼唤：TennoGen：更新 30.2.0', '更新记录:风暴的呼唤：TennoGen：更新 30.2.0', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:风暴的呼唤：TennoGen：热修 30.1.1', 'wiki', '更新记录:风暴的呼唤：TennoGen：热修 30.1.1', '更新记录:风暴的呼唤：TennoGen：热修 30.1.1', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:风暴的呼唤：TennoGen：热修 30.2.1', 'wiki', '更新记录:风暴的呼唤：TennoGen：热修 30.2.1', '更新记录:风暴的呼唤：TennoGen：热修 30.2.1', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:风暴的呼唤：TennoGen：热修 30.2.2', 'wiki', '更新记录:风暴的呼唤：TennoGen：热修 30.2.2', '更新记录:风暴的呼唤：TennoGen：热修 30.2.2', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:风暴的呼唤：更新30', 'wiki', '更新记录:风暴的呼唤：更新30', '更新记录:风暴的呼唤：更新30', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:风暴的呼唤：热修 30.0.1', 'wiki', '更新记录:风暴的呼唤：热修 30.0.1', '更新记录:风暴的呼唤：热修 30.0.1', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:风暴的呼唤：热修 30.0.2', 'wiki', '更新记录:风暴的呼唤：热修 30.0.2', '更新记录:风暴的呼唤：热修 30.0.2', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:风暴的呼唤：热修 30.0.3', 'wiki', '更新记录:风暴的呼唤：热修 30.0.3', '更新记录:风暴的呼唤：热修 30.0.3', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:风暴的呼唤：热修 30.0.4', 'wiki', '更新记录:风暴的呼唤：热修 30.0.4', '更新记录:风暴的呼唤：热修 30.0.4', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:风暴的呼唤：热修 30.0.5', 'wiki', '更新记录:风暴的呼唤：热修 30.0.5', '更新记录:风暴的呼唤：热修 30.0.5', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:风暴的呼唤：热修 30.0.6', 'wiki', '更新记录:风暴的呼唤：热修 30.0.6', '更新记录:风暴的呼唤：热修 30.0.6', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:风暴的呼唤：热修 30.0.7', 'wiki', '更新记录:风暴的呼唤：热修 30.0.7', '更新记录:风暴的呼唤：热修 30.0.7', CURRENT_TIMESTAMP, 0),
    ('wiki:更新记录:风暴的呼唤：热修 30.0.8 + 30.0.8.1', 'wiki', '更新记录:风暴的呼唤：热修 30.0.8 + 30.0.8.1', '更新记录:风暴的呼唤：热修 30.0.8 + 30.0.8.1', CURRENT_TIMESTAMP, 0),
    ('wiki:更新预告明细', 'wiki', '更新预告明细', '更新预告明细', CURRENT_TIMESTAMP, 0),
    ('wiki:曼达和弦琴', 'wiki', '曼达和弦琴', '曼达和弦琴', CURRENT_TIMESTAMP, 0),
    ('wiki:最大化', 'wiki', '最大化', '最大化', CURRENT_TIMESTAMP, 0),
    ('wiki:最终先驱', 'wiki', '最终先驱', '最终先驱', CURRENT_TIMESTAMP, 0),
    ('wiki:最终征途', 'wiki', '最终征途', '最终征途', CURRENT_TIMESTAMP, 0),
    ('wiki:月刃利爪', 'wiki', '月刃利爪', '月刃利爪', CURRENT_TIMESTAMP, 0),
    ('wiki:月刃狐帕菲拉', 'wiki', '月刃狐帕菲拉', '月刃狐帕菲拉', CURRENT_TIMESTAMP, 0),
    ('wiki:月球', 'wiki', '月球', '月球', CURRENT_TIMESTAMP, 0),
    ('wiki:月神', 'wiki', '月神', '月神', CURRENT_TIMESTAMP, 0),
    ('wiki:月神Prime', 'wiki', '月神Prime', '月神Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:月神灵化之源', 'wiki', '月神灵化之源', '月神灵化之源', CURRENT_TIMESTAMP, 0),
    ('wiki:月神狩弓', 'wiki', '月神狩弓', '月神狩弓', CURRENT_TIMESTAMP, 0),
    ('wiki:月神狩弓（武器）', 'wiki', '月神狩弓（武器）', '月神狩弓（武器）', CURRENT_TIMESTAMP, 0),
    ('wiki:月神狩弓Prime', 'wiki', '月神狩弓Prime', '月神狩弓Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:月面狂风', 'wiki', '月面狂风', '月面狂风', CURRENT_TIMESTAMP, 0),
    ('wiki:月面狂风Prime', 'wiki', '月面狂风Prime', '月面狂风Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:有去无回', 'wiki', '有去无回', '有去无回', CURRENT_TIMESTAMP, 0),
    ('wiki:木星', 'wiki', '木星', '木星', CURRENT_TIMESTAMP, 0),
    ('wiki:未命名圆蛛', 'wiki', '未命名圆蛛', '未命名圆蛛', CURRENT_TIMESTAMP, 0),
    ('wiki:朱红暴风', 'wiki', '朱红暴风', '朱红暴风', CURRENT_TIMESTAMP, 0),
    ('wiki:朱诺冷冻光束步枪恐鸟', 'wiki', '朱诺冷冻光束步枪恐鸟', '朱诺冷冻光束步枪恐鸟', CURRENT_TIMESTAMP, 0),
    ('wiki:朱诺双子炮恐鸟', 'wiki', '朱诺双子炮恐鸟', '朱诺双子炮恐鸟', CURRENT_TIMESTAMP, 0),
    ('wiki:朱诺延爆鱼鹰', 'wiki', '朱诺延爆鱼鹰', '朱诺延爆鱼鹰', CURRENT_TIMESTAMP, 0),
    ('wiki:朱诺德拉恐鸟', 'wiki', '朱诺德拉恐鸟', '朱诺德拉恐鸟', CURRENT_TIMESTAMP, 0),
    ('wiki:机体（部件）', 'wiki', '机体（部件）', '机体（部件）', CURRENT_TIMESTAMP, 0),
    ('wiki:机器', 'wiki', '机器', '机器', CURRENT_TIMESTAMP, 0),
    ('wiki:机器复仇奖励周末', 'wiki', '机器复仇奖励周末', '机器复仇奖励周末', CURRENT_TIMESTAMP, 0),
    ('wiki:机械师', 'wiki', '机械师', '机械师', CURRENT_TIMESTAMP, 0),
    ('wiki:机遇所至', 'wiki', '机遇所至', '机遇所至', CURRENT_TIMESTAMP, 0),
    ('wiki:杀伤计数', 'wiki', '杀伤计数', '杀伤计数', CURRENT_TIMESTAMP, 0),
    ('wiki:杜卡德金币', 'wiki', '杜卡德金币', '杜卡德金币', CURRENT_TIMESTAMP, 0),
    ('wiki:极化', 'wiki', '极化', '极化', CURRENT_TIMESTAMP, 0),
    ('wiki:极性线圈', 'wiki', '极性线圈', '极性线圈', CURRENT_TIMESTAMP, 0),
    ('wiki:极恶之物', 'wiki', '极恶之物', '极恶之物', CURRENT_TIMESTAMP, 0),
    ('wiki:极致境地', 'wiki', '极致境地', '极致境地', CURRENT_TIMESTAMP, 0),
    ('wiki:极速电磁步枪', 'wiki', '极速电磁步枪', '极速电磁步枪', CURRENT_TIMESTAMP, 0),
    ('wiki:极限护盾', 'wiki', '极限护盾', '极限护盾', CURRENT_TIMESTAMP, 0),
    ('wiki:枢议赫利俄光锤', 'wiki', '枢议赫利俄光锤', '枢议赫利俄光锤', CURRENT_TIMESTAMP, 0),
    ('wiki:枢议重力奇点拟成枪', 'wiki', '枢议重力奇点拟成枪', '枢议重力奇点拟成枪', CURRENT_TIMESTAMP, 0),
    ('wiki:架势', 'wiki', '架势', '架势', CURRENT_TIMESTAMP, 0),
    ('wiki:架构', 'wiki', '架构', '架构', CURRENT_TIMESTAMP, 0),
    ('wiki:标志性武器', 'wiki', '标志性武器', '标志性武器', CURRENT_TIMESTAMP, 0),
    ('wiki:标记射击', 'wiki', '标记射击', '标记射击', CURRENT_TIMESTAMP, 0),
    ('wiki:树状胚细胞瘤', 'wiki', '树状胚细胞瘤', '树状胚细胞瘤', CURRENT_TIMESTAMP, 0),
    ('wiki:树突枪刃外观', 'wiki', '树突枪刃外观', '树突枪刃外观', CURRENT_TIMESTAMP, 0),
    ('wiki:样本突变原', 'wiki', '样本突变原', '样本突变原', CURRENT_TIMESTAMP, 0),
    ('wiki:核心（零件）', 'wiki', '核心（零件）', '核心（零件）', CURRENT_TIMESTAMP, 0),
    ('wiki:核心破坏', 'wiki', '核心破坏', '核心破坏', CURRENT_TIMESTAMP, 0),
    ('wiki:核心禁锢', 'wiki', '核心禁锢', '核心禁锢', CURRENT_TIMESTAMP, 0),
    ('wiki:格兰姆棱镜', 'wiki', '格兰姆棱镜', '格兰姆棱镜', CURRENT_TIMESTAMP, 0),
    ('wiki:格拉努硬币', 'wiki', '格拉努硬币', '格拉努硬币', CURRENT_TIMESTAMP, 0),
    ('wiki:格拉努虚空', 'wiki', '格拉努虚空', '格拉努虚空', CURRENT_TIMESTAMP, 0),
    ('wiki:格拉努虚空（原声带）', 'wiki', '格拉努虚空（原声带）', '格拉努虚空（原声带）', CURRENT_TIMESTAMP, 0),
    ('wiki:格拉姆', 'wiki', '格拉姆', '格拉姆', CURRENT_TIMESTAMP, 0),
    ('wiki:格拉姆Prime', 'wiki', '格拉姆Prime', '格拉姆Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:梦者之怒', 'wiki', '梦者之怒', '梦者之怒', CURRENT_TIMESTAMP, 0),
    ('wiki:棘背', 'wiki', '棘背', '棘背', CURRENT_TIMESTAMP, 0),
    ('wiki:棱晶', 'wiki', '棱晶', '棱晶', CURRENT_TIMESTAMP, 0),
    ('wiki:棱晶什长双枪', 'wiki', '棱晶什长双枪', '棱晶什长双枪', CURRENT_TIMESTAMP, 0),
    ('wiki:棱晶奥比克斯', 'wiki', '棱晶奥比克斯', '棱晶奥比克斯', CURRENT_TIMESTAMP, 0),
    ('wiki:棱晶安格斯壮', 'wiki', '棱晶安格斯壮', '棱晶安格斯壮', CURRENT_TIMESTAMP, 0),
    ('wiki:棱晶巨浪', 'wiki', '棱晶巨浪', '棱晶巨浪', CURRENT_TIMESTAMP, 0),
    ('wiki:棱晶斩肉双刀', 'wiki', '棱晶斩肉双刀', '棱晶斩肉双刀', CURRENT_TIMESTAMP, 0),
    ('wiki:棱晶楞次弓', 'wiki', '棱晶楞次弓', '棱晶楞次弓', CURRENT_TIMESTAMP, 0),
    ('wiki:棱晶欧玛', 'wiki', '棱晶欧玛', '棱晶欧玛', CURRENT_TIMESTAMP, 0),
    ('wiki:棱晶特拉', 'wiki', '棱晶特拉', '棱晶特拉', CURRENT_TIMESTAMP, 0),
    ('wiki:棱晶真理巨剑', 'wiki', '棱晶真理巨剑', '棱晶真理巨剑', CURRENT_TIMESTAMP, 0),
    ('wiki:棱晶空刃', 'wiki', '棱晶空刃', '棱晶空刃', CURRENT_TIMESTAMP, 0),
    ('wiki:棱晶葛恩火枪', 'wiki', '棱晶葛恩火枪', '棱晶葛恩火枪', CURRENT_TIMESTAMP, 0),
    ('wiki:棱晶葛拉卡达', 'wiki', '棱晶葛拉卡达', '棱晶葛拉卡达', CURRENT_TIMESTAMP, 0),
    ('wiki:棱晶蛇发女妖', 'wiki', '棱晶蛇发女妖', '棱晶蛇发女妖', CURRENT_TIMESTAMP, 0),
    ('wiki:棱晶马谢特砍刀', 'wiki', '棱晶马谢特砍刀', '棱晶马谢特砍刀', CURRENT_TIMESTAMP, 0),
    ('wiki:楞次弓', 'wiki', '楞次弓', '楞次弓', CURRENT_TIMESTAMP, 0),
    ('wiki:横痃重炮', 'wiki', '横痃重炮', '横痃重炮', CURRENT_TIMESTAMP, 0),
    ('wiki:次要 Tab', 'wiki', '次要 Tab', '次要 Tab', CURRENT_TIMESTAMP, 0),
    ('wiki:次要武器赋能槽连接器', 'wiki', '次要武器赋能槽连接器', '次要武器赋能槽连接器', CURRENT_TIMESTAMP, 0),
    ('wiki:次要熟练', 'wiki', '次要熟练', '次要熟练', CURRENT_TIMESTAMP, 0),
    ('wiki:欧玛', 'wiki', '欧玛', '欧玛', CURRENT_TIMESTAMP, 0),
    ('wiki:欧罗巴', 'wiki', '欧罗巴', '欧罗巴', CURRENT_TIMESTAMP, 0),
    ('wiki:歌颂', 'wiki', '歌颂', '歌颂', CURRENT_TIMESTAMP, 0),
    ('wiki:步枪弹药转换', 'wiki', '步枪弹药转换', '步枪弹药转换', CURRENT_TIMESTAMP, 0),
    ('wiki:步枪弹药转换Prime', 'wiki', '步枪弹药转换Prime', '步枪弹药转换Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:步枪才能', 'wiki', '步枪才能', '步枪才能', CURRENT_TIMESTAMP, 0),
    ('wiki:武器对比', 'wiki', '武器对比', '武器对比', CURRENT_TIMESTAMP, 0),
    ('wiki:武器强化MOD', 'wiki', '武器强化MOD', '武器强化MOD', CURRENT_TIMESTAMP, 0),
    ('wiki:武器/改版模板', 'wiki', '武器/改版模板', '武器/改版模板', CURRENT_TIMESTAMP, 0),
    ('wiki:武器段位限制', 'wiki', '武器段位限制', '武器段位限制', CURRENT_TIMESTAMP, 0),
    ('wiki:武器特殊功能槽连接器', 'wiki', '武器特殊功能槽连接器', '武器特殊功能槽连接器', CURRENT_TIMESTAMP, 0),
    ('wiki:武形秘仪', 'wiki', '武形秘仪', '武形秘仪', CURRENT_TIMESTAMP, 0),
    ('wiki:武形秘仪武器比较', 'wiki', '武形秘仪武器比较', '武形秘仪武器比较', CURRENT_TIMESTAMP, 0),
    ('wiki:死亡', 'wiki', '死亡', '死亡', CURRENT_TIMESTAMP, 0),
    ('wiki:死亡使徒', 'wiki', '死亡使徒', '死亡使徒', CURRENT_TIMESTAMP, 0),
    ('wiki:死亡机枪', 'wiki', '死亡机枪', '死亡机枪', CURRENT_TIMESTAMP, 0),
    ('wiki:死亡机枪Prime', 'wiki', '死亡机枪Prime', '死亡机枪Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:死亡标记', 'wiki', '死亡标记', '死亡标记', CURRENT_TIMESTAMP, 0),
    ('wiki:死亡魔方', 'wiki', '死亡魔方', '死亡魔方', CURRENT_TIMESTAMP, 0),
    ('wiki:死亡魔方Prime', 'wiki', '死亡魔方Prime', '死亡魔方Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:歼灭', 'wiki', '歼灭', '歼灭', CURRENT_TIMESTAMP, 0),
    ('wiki:殁世幽都', 'wiki', '殁世幽都', '殁世幽都', CURRENT_TIMESTAMP, 0),
    ('wiki:殁世微灵', 'wiki', '殁世微灵', '殁世微灵', CURRENT_TIMESTAMP, 0),
    ('wiki:殁世机甲修复', 'wiki', '殁世机甲修复', '殁世机甲修复', CURRENT_TIMESTAMP, 0),
    ('wiki:殁世机甲充能', 'wiki', '殁世机甲充能', '殁世机甲充能', CURRENT_TIMESTAMP, 0),
    ('wiki:殁世机甲敌人感应', 'wiki', '殁世机甲敌人感应', '殁世机甲敌人感应', CURRENT_TIMESTAMP, 0),
    ('wiki:殁世机甲/敌方', 'wiki', '殁世机甲/敌方', '殁世机甲/敌方', CURRENT_TIMESTAMP, 0),
    ('wiki:殁世机甲训戒', 'wiki', '殁世机甲训戒', '殁世机甲训戒', CURRENT_TIMESTAMP, 0),
    ('wiki:殁世机甲飞行员', 'wiki', '殁世机甲飞行员', '殁世机甲飞行员', CURRENT_TIMESTAMP, 0),
    ('wiki:殁世械灵', 'wiki', '殁世械灵', '殁世械灵', CURRENT_TIMESTAMP, 0),
    ('wiki:殁世械灵组合包', 'wiki', '殁世械灵组合包', '殁世械灵组合包', CURRENT_TIMESTAMP, 0),
    ('wiki:殁世烯', 'wiki', '殁世烯', '殁世烯', CURRENT_TIMESTAMP, 0),
    ('wiki:殁世线圈', 'wiki', '殁世线圈', '殁世线圈', CURRENT_TIMESTAMP, 0),
    ('wiki:残酷组合', 'wiki', '残酷组合', '残酷组合', CURRENT_TIMESTAMP, 0),
    ('wiki:段位', 'wiki', '段位', '段位', CURRENT_TIMESTAMP, 0),
    ('wiki:段位考试', 'wiki', '段位考试', '段位考试', CURRENT_TIMESTAMP, 0),
    ('wiki:段位/装备解锁', 'wiki', '段位/装备解锁', '段位/装备解锁', CURRENT_TIMESTAMP, 0),
    ('wiki:毁坏', 'wiki', '毁坏', '毁坏', CURRENT_TIMESTAMP, 0),
    ('wiki:毁灭线圈', 'wiki', '毁灭线圈', '毁灭线圈', CURRENT_TIMESTAMP, 0),
    ('wiki:母神悲歌', 'wiki', '母神悲歌', '母神悲歌', CURRENT_TIMESTAMP, 0),
    ('wiki:每日献礼', 'wiki', '每日献礼', '每日献礼', CURRENT_TIMESTAMP, 0),
    ('wiki:毒刺', 'wiki', '毒刺', '毒刺', CURRENT_TIMESTAMP, 0),
    ('wiki:毒囊双枪灵化之源', 'wiki', '毒囊双枪灵化之源', '毒囊双枪灵化之源', CURRENT_TIMESTAMP, 0),
    ('wiki:毒囊骨茧', 'wiki', '毒囊骨茧', '毒囊骨茧', CURRENT_TIMESTAMP, 0),
    ('wiki:毒芽', 'wiki', '毒芽', '毒芽', CURRENT_TIMESTAMP, 0),
    ('wiki:毒芽Prime', 'wiki', '毒芽Prime', '毒芽Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:氏族', 'wiki', '氏族', '氏族', CURRENT_TIMESTAMP, 0),
    ('wiki:氏族钥匙', 'wiki', '氏族钥匙', '氏族钥匙', CURRENT_TIMESTAMP, 0),
    ('wiki:气体工厂', 'wiki', '气体工厂', '气体工厂', CURRENT_TIMESTAMP, 0),
    ('wiki:氩晶装甲', 'wiki', '氩晶装甲', '氩晶装甲', CURRENT_TIMESTAMP, 0),
    ('wiki:氩格纳克', 'wiki', '氩格纳克', '氩格纳克', CURRENT_TIMESTAMP, 0),
    ('wiki:水星', 'wiki', '水星', '水星', CURRENT_TIMESTAMP, 0),
    ('wiki:水晶碎片', 'wiki', '水晶碎片', '水晶碎片', CURRENT_TIMESTAMP, 0),
    ('wiki:水漩涡', 'wiki', '水漩涡', '水漩涡', CURRENT_TIMESTAMP, 0),
    ('wiki:沉没之爪', 'wiki', '沉没之爪', '沉没之爪', CURRENT_TIMESTAMP, 0),
    ('wiki:沉沦之地', 'wiki', '沉沦之地', '沉沦之地', CURRENT_TIMESTAMP, 0),
    ('wiki:沙涡之祭', 'wiki', '沙涡之祭', '沙涡之祭', CURRENT_TIMESTAMP, 0),
    ('wiki:沙漠之风', 'wiki', '沙漠之风', '沙漠之风', CURRENT_TIMESTAMP, 0),
    ('wiki:沙漠之风Prime', 'wiki', '沙漠之风Prime', '沙漠之风Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:沙皇', 'wiki', '沙皇', '沙皇', CURRENT_TIMESTAMP, 0),
    ('wiki:沙罗之牙', 'wiki', '沙罗之牙', '沙罗之牙', CURRENT_TIMESTAMP, 0),
    ('wiki:沙罗之牙Prime', 'wiki', '沙罗之牙Prime', '沙罗之牙Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:治愈归复', 'wiki', '治愈归复', '治愈归复', CURRENT_TIMESTAMP, 0),
    ('wiki:法得支架', 'wiki', '法得支架', '法得支架', CURRENT_TIMESTAMP, 0),
    ('wiki:法老利爪', 'wiki', '法老利爪', '法老利爪', CURRENT_TIMESTAMP, 0),
    ('wiki:法老扑猎达赛', 'wiki', '法老扑猎达赛', '法老扑猎达赛', CURRENT_TIMESTAMP, 0),
    ('wiki:波希抗原', 'wiki', '波希抗原', '波希抗原', CURRENT_TIMESTAMP, 0),
    ('wiki:泪滴形石青', 'wiki', '泪滴形石青', '泪滴形石青', CURRENT_TIMESTAMP, 0),
    ('wiki:泰斯拉护盾破解器', 'wiki', '泰斯拉护盾破解器', '泰斯拉护盾破解器', CURRENT_TIMESTAMP, 0),
    ('wiki:泰斯拉数据碎片', 'wiki', '泰斯拉数据碎片', '泰斯拉数据碎片', CURRENT_TIMESTAMP, 0),
    ('wiki:泰斯拉破解器', 'wiki', '泰斯拉破解器', '泰斯拉破解器', CURRENT_TIMESTAMP, 0),
    ('wiki:泰瑟步枪', 'wiki', '泰瑟步枪', '泰瑟步枪', CURRENT_TIMESTAMP, 0),
    ('wiki:活体解剖主管', 'wiki', '活体解剖主管', '活体解剖主管', CURRENT_TIMESTAMP, 0),
    ('wiki:活动徽章', 'wiki', '活动徽章', '活动徽章', CURRENT_TIMESTAMP, 0),
    ('wiki:派系', 'wiki', '派系', '派系', CURRENT_TIMESTAMP, 0),
    ('wiki:流浪者', 'wiki', '流浪者', '流浪者', CURRENT_TIMESTAMP, 0),
    ('wiki:测试恐鸟', 'wiki', '测试恐鸟', '测试恐鸟', CURRENT_TIMESTAMP, 0),
    ('wiki:浮华荆棘', 'wiki', '浮华荆棘', '浮华荆棘', CURRENT_TIMESTAMP, 0),
    ('wiki:浮印', 'wiki', '浮印', '浮印', CURRENT_TIMESTAMP, 0),
    ('wiki:浮空', 'wiki', '浮空', '浮空', CURRENT_TIMESTAMP, 0),
    ('wiki:海克', 'wiki', '海克', '海克', CURRENT_TIMESTAMP, 0),
    ('wiki:海波单剑', 'wiki', '海波单剑', '海波单剑', CURRENT_TIMESTAMP, 0),
    ('wiki:海波斯库拉对剑', 'wiki', '海波斯库拉对剑', '海波斯库拉对剑', CURRENT_TIMESTAMP, 0),
    ('wiki:海波斯库拉对剑Prime', 'wiki', '海波斯库拉对剑Prime', '海波斯库拉对剑Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:海王星', 'wiki', '海王星', '海王星', CURRENT_TIMESTAMP, 0),
    ('wiki:海王星比邻星域', 'wiki', '海王星比邻星域', '海王星比邻星域', CURRENT_TIMESTAMP, 0),
    ('wiki:消极惩罚', 'wiki', '消极惩罚', '消极惩罚', CURRENT_TIMESTAMP, 0),
    ('wiki:液压枪膛', 'wiki', '液压枪膛', '液压枪膛', CURRENT_TIMESTAMP, 0),
    ('wiki:深层冷冻', 'wiki', '深层冷冻', '深层冷冻', CURRENT_TIMESTAMP, 0),
    ('wiki:深度容纳', 'wiki', '深度容纳', '深度容纳', CURRENT_TIMESTAMP, 0),
    ('wiki:深息', 'wiki', '深息', '深息', CURRENT_TIMESTAMP, 0),
    ('wiki:深控', 'wiki', '深控', '深控', CURRENT_TIMESTAMP, 0),
    ('wiki:深渊信标', 'wiki', '深渊信标', '深渊信标', CURRENT_TIMESTAMP, 0),
    ('wiki:深溯池', 'wiki', '深溯池', '深溯池', CURRENT_TIMESTAMP, 0),
    ('wiki:清刚', 'wiki', '清刚', '清刚', CURRENT_TIMESTAMP, 0),
    ('wiki:清道夫无人机', 'wiki', '清道夫无人机', '清道夫无人机', CURRENT_TIMESTAMP, 0),
    ('wiki:渔神鱼叉', 'wiki', '渔神鱼叉', '渔神鱼叉', CURRENT_TIMESTAMP, 0),
    ('wiki:温度控制', 'wiki', '温度控制', '温度控制', CURRENT_TIMESTAMP, 0),
    ('wiki:游戏人物', 'wiki', '游戏人物', '游戏人物', CURRENT_TIMESTAMP, 0),
    ('wiki:游戏模式', 'wiki', '游戏模式', '游戏模式', CURRENT_TIMESTAMP, 0),
    ('wiki:游荡魅影', 'wiki', '游荡魅影', '游荡魅影', CURRENT_TIMESTAMP, 0),
    ('wiki:湿创(武器)', 'wiki', '湿创(武器)', '湿创(武器)', CURRENT_TIMESTAMP, 0),
    ('wiki:溅击', 'wiki', '溅击', '溅击', CURRENT_TIMESTAMP, 0),
    ('wiki:溶灵尊', 'wiki', '溶灵尊', '溶灵尊', CURRENT_TIMESTAMP, 0),
    ('wiki:滚子哨兵', 'wiki', '滚子哨兵', '滚子哨兵', CURRENT_TIMESTAMP, 0),
    ('wiki:漂泊者', 'wiki', '漂泊者', '漂泊者', CURRENT_TIMESTAMP, 0),
    ('wiki:漂泊者小憩', 'wiki', '漂泊者小憩', '漂泊者小憩', CURRENT_TIMESTAMP, 0),
    ('wiki:漂移接触', 'wiki', '漂移接触', '漂移接触', CURRENT_TIMESTAMP, 0),
    ('wiki:漫游', 'wiki', '漫游', '漫游', CURRENT_TIMESTAMP, 0),
    ('wiki:潘塔', 'wiki', '潘塔', '潘塔', CURRENT_TIMESTAMP, 0),
    ('wiki:潘塔突击队员', 'wiki', '潘塔突击队员', '潘塔突击队员', CURRENT_TIMESTAMP, 0),
    ('wiki:潘查支架', 'wiki', '潘查支架', '潘查支架', CURRENT_TIMESTAMP, 0),
    ('wiki:激光折射', 'wiki', '激光折射', '激光折射', CURRENT_TIMESTAMP, 0),
    ('wiki:激光步枪', 'wiki', '激光步枪', '激光步枪', CURRENT_TIMESTAMP, 0),
    ('wiki:激光步枪Prime', 'wiki', '激光步枪Prime', '激光步枪Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:激光点发Prime', 'wiki', '激光点发Prime', '激光点发Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:激火', 'wiki', '激火', '激火', CURRENT_TIMESTAMP, 0),
    ('wiki:火卫一', 'wiki', '火卫一', '火卫一', CURRENT_TIMESTAMP, 0),
    ('wiki:火卫二', 'wiki', '火卫二', '火卫二', CURRENT_TIMESTAMP, 0),
    ('wiki:火星', 'wiki', '火星', '火星', CURRENT_TIMESTAMP, 0),
    ('wiki:火海', 'wiki', '火海', '火海', CURRENT_TIMESTAMP, 0),
    ('wiki:火焰伤害', 'wiki', '伤害 2.0/火焰伤害', '火焰伤害', CURRENT_TIMESTAMP, 0),
    ('wiki:火焰抗性', 'wiki', '火焰抗性', '火焰抗性', CURRENT_TIMESTAMP, 0),
    ('wiki:火花', 'wiki', '火花', '火花', CURRENT_TIMESTAMP, 0),
    ('wiki:灭骸之刃', 'wiki', '灭骸之刃', '灭骸之刃', CURRENT_TIMESTAMP, 0),
    ('wiki:灵化', 'wiki', '灵化', '灵化', CURRENT_TIMESTAMP, 0),
    ('wiki:灵息石', 'wiki', '灵息石', '灵息石', CURRENT_TIMESTAMP, 0),
    ('wiki:灵敏扳机', 'wiki', '灵敏扳机', '灵敏扳机', CURRENT_TIMESTAMP, 0),
    ('wiki:灵枢', 'wiki', '灵枢', '灵枢', CURRENT_TIMESTAMP, 0),
    ('wiki:灼热的眼睛', 'wiki', '灼热的眼睛', '灼热的眼睛', CURRENT_TIMESTAMP, 0),
    ('wiki:灼蚀之弓外观', 'wiki', '灼蚀之弓外观', '灼蚀之弓外观', CURRENT_TIMESTAMP, 0),
    ('wiki:灼蚀变体镰', 'wiki', '灼蚀变体镰', '灼蚀变体镰', CURRENT_TIMESTAMP, 0),
    ('wiki:炙热黄蜂', 'wiki', '炙热黄蜂', '炙热黄蜂', CURRENT_TIMESTAMP, 0),
    ('wiki:炮塔', 'wiki', '炮塔', '炮塔', CURRENT_TIMESTAMP, 0),
    ('wiki:炮座壁垒', 'wiki', '炮座壁垒', '炮座壁垒', CURRENT_TIMESTAMP, 0),
    ('wiki:炸药桶', 'wiki', '炸药桶', '炸药桶', CURRENT_TIMESTAMP, 0),
    ('wiki:烈焰匕首', 'wiki', '烈焰匕首', '烈焰匕首', CURRENT_TIMESTAMP, 0),
    ('wiki:烈焰双剑', 'wiki', '烈焰双剑', '烈焰双剑', CURRENT_TIMESTAMP, 0),
    ('wiki:烈焰计划', 'wiki', '烈焰计划', '烈焰计划', CURRENT_TIMESTAMP, 0),
    ('wiki:烈焰长剑', 'wiki', '烈焰长剑', '烈焰长剑', CURRENT_TIMESTAMP, 0),
    ('wiki:烈焰风暴Prime', 'wiki', '烈焰风暴Prime', '烈焰风暴Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:热火核', 'wiki', '热火核', '热火核', CURRENT_TIMESTAMP, 0),
    ('wiki:热熔火箭炮', 'wiki', '热熔火箭炮', '热熔火箭炮', CURRENT_TIMESTAMP, 0),
    ('wiki:熵数', 'wiki', '熵数', '熵数', CURRENT_TIMESTAMP, 0),
    ('wiki:燃烧弹头', 'wiki', '燃烧弹头', '燃烧弹头', CURRENT_TIMESTAMP, 0),
    ('wiki:燃焰标枪', 'wiki', '燃焰标枪', '燃焰标枪', CURRENT_TIMESTAMP, 0),
    ('wiki:爆发', 'wiki', '爆发', '爆发', CURRENT_TIMESTAMP, 0),
    ('wiki:爆破使', 'wiki', '爆破使', '爆破使', CURRENT_TIMESTAMP, 0),
    ('wiki:爆破护盾', 'wiki', '爆破护盾', '爆破护盾', CURRENT_TIMESTAMP, 0),
    ('wiki:爆裂断肢', 'wiki', '爆裂断肢', '爆裂断肢', CURRENT_TIMESTAMP, 0),
    ('wiki:爪喀', 'wiki', '爪喀', '爪喀', CURRENT_TIMESTAMP, 0),
    ('wiki:爱击', 'wiki', '爱击', '爱击', CURRENT_TIMESTAMP, 0),
    ('wiki:牡狮神', 'wiki', '牡狮神', '牡狮神', CURRENT_TIMESTAMP, 0),
    ('wiki:物件', 'wiki', '物件', '物件', CURRENT_TIMESTAMP, 0),
    ('wiki:牵引光束', 'wiki', '牵引光束', '牵引光束', CURRENT_TIMESTAMP, 0),
    ('wiki:牵绳机雷', 'wiki', '牵绳机雷', '牵绳机雷', CURRENT_TIMESTAMP, 0),
    ('wiki:特拉', 'wiki', '特拉', '特拉', CURRENT_TIMESTAMP, 0),
    ('wiki:特斯拉手榴弹', 'wiki', '特斯拉手榴弹', '特斯拉手榴弹', CURRENT_TIMESTAMP, 0),
    ('wiki:狂化爆发', 'wiki', '狂化爆发', '狂化爆发', CURRENT_TIMESTAMP, 0),
    ('wiki:狂怒', 'wiki', '狂怒', '狂怒', CURRENT_TIMESTAMP, 0),
    ('wiki:狂战使', 'wiki', '狂战使', '狂战使', CURRENT_TIMESTAMP, 0),
    ('wiki:狂暴', 'wiki', '狂暴', '狂暴', CURRENT_TIMESTAMP, 0),
    ('wiki:狂暴化', 'wiki', '狂暴化', '狂暴化', CURRENT_TIMESTAMP, 0),
    ('wiki:狂暴者', 'wiki', '狂暴者', '狂暴者', CURRENT_TIMESTAMP, 0),
    ('wiki:狂热施洗者', 'wiki', '狂热施洗者', '狂热施洗者', CURRENT_TIMESTAMP, 0),
    ('wiki:狂热者遗迹密码', 'wiki', '狂热者遗迹密码', '狂热者遗迹密码', CURRENT_TIMESTAMP, 0),
    ('wiki:狂虐', 'wiki', '狂虐', '狂虐', CURRENT_TIMESTAMP, 0),
    ('wiki:狂鲨', 'wiki', '狂鲨', '狂鲨', CURRENT_TIMESTAMP, 0),
    ('wiki:狂鲨Prime', 'wiki', '狂鲨Prime', '狂鲨Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:狄拉克核心', 'wiki', '狄拉克核心', '狄拉克核心', CURRENT_TIMESTAMP, 0),
    ('wiki:狐帕菲拉', 'wiki', '狐帕菲拉', '狐帕菲拉', CURRENT_TIMESTAMP, 0),
    ('wiki:狙击手船员', 'wiki', '狙击手船员', '狙击手船员', CURRENT_TIMESTAMP, 0),
    ('wiki:狙击枪', 'wiki', '狙击枪', '狙击枪', CURRENT_TIMESTAMP, 0),
    ('wiki:狙击枪弹药转换', 'wiki', '狙击枪弹药转换', '狙击枪弹药转换', CURRENT_TIMESTAMP, 0),
    ('wiki:狙击枪弹药转换Prime', 'wiki', '狙击枪弹药转换Prime', '狙击枪弹药转换Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:狙击特昂', 'wiki', '狙击特昂', '狙击特昂', CURRENT_TIMESTAMP, 0),
    ('wiki:狙击特昂破坏者', 'wiki', '狙击特昂破坏者', '狙击特昂破坏者', CURRENT_TIMESTAMP, 0),
    ('wiki:狡黠利爪', 'wiki', '狡黠利爪', '狡黠利爪', CURRENT_TIMESTAMP, 0),
    ('wiki:狡黠狐帕菲拉', 'wiki', '狡黠狐帕菲拉', '狡黠狐帕菲拉', CURRENT_TIMESTAMP, 0),
    ('wiki:狼牙', 'wiki', '狼牙', '狼牙', CURRENT_TIMESTAMP, 0),
    ('wiki:狼牙Prime', 'wiki', '狼牙Prime', '狼牙Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:狼鱼咬咬', 'wiki', '狼鱼咬咬', '狼鱼咬咬', CURRENT_TIMESTAMP, 0),
    ('wiki:猎杀利爪', 'wiki', '猎杀利爪', '猎杀利爪', CURRENT_TIMESTAMP, 0),
    ('wiki:猎杀型库狛', 'wiki', '猎杀型库狛', '猎杀型库狛', CURRENT_TIMESTAMP, 0),
    ('wiki:猎犬', 'wiki', '猎犬', '猎犬', CURRENT_TIMESTAMP, 0),
    ('wiki:猎犬（同伴）', 'wiki', '猎犬（同伴）', '猎犬（同伴）', CURRENT_TIMESTAMP, 0),
    ('wiki:猎豹', 'wiki', '猎豹', '猎豹', CURRENT_TIMESTAMP, 0),
    ('wiki:猎豹Prime', 'wiki', '猎豹Prime', '猎豹Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:猎鹰俯击', 'wiki', '猎鹰俯击', '猎鹰俯击', CURRENT_TIMESTAMP, 0),
    ('wiki:猎鹰轮', 'wiki', '猎鹰轮', '猎鹰轮', CURRENT_TIMESTAMP, 0),
    ('wiki:猛光', 'wiki', '猛光', '猛光', CURRENT_TIMESTAMP, 0),
    ('wiki:猩红天赋', 'wiki', '猩红天赋', '猩红天赋', CURRENT_TIMESTAMP, 0),
    ('wiki:献祭', 'wiki', '献祭', '献祭', CURRENT_TIMESTAMP, 0),
    ('wiki:王令', 'wiki', '王令', '王令', CURRENT_TIMESTAMP, 0),
    ('wiki:玛丽', 'wiki', '玛丽', '玛丽', CURRENT_TIMESTAMP, 0),
    ('wiki:玛蒂拉', 'wiki', '玛蒂拉', '玛蒂拉', CURRENT_TIMESTAMP, 0),
    ('wiki:玩家间对抗', 'wiki', '玩家间对抗', '玩家间对抗', CURRENT_TIMESTAMP, 0),
    ('wiki:现实世界参考', 'wiki', '现实世界参考', '现实世界参考', CURRENT_TIMESTAMP, 0),
    ('wiki:现金', 'wiki', '现金', '现金', CURRENT_TIMESTAMP, 0),
    ('wiki:现金加成', 'wiki', '现金加成', '现金加成', CURRENT_TIMESTAMP, 0),
    ('wiki:琉璃碎击', 'wiki', '琉璃碎击', '琉璃碎击', CURRENT_TIMESTAMP, 0),
    ('wiki:琉璃碎击（武器）', 'wiki', '琉璃碎击（武器）', '琉璃碎击（武器）', CURRENT_TIMESTAMP, 0),
    ('wiki:琉璃碎击Prime', 'wiki', '琉璃碎击Prime', '琉璃碎击Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:瑟普梵', 'wiki', '瑟普梵', '瑟普梵', CURRENT_TIMESTAMP, 0),
    ('wiki:瓦奇娅', 'wiki', '瓦奇娅', '瓦奇娅', CURRENT_TIMESTAMP, 0),
    ('wiki:生命', 'wiki', '生命', '生命', CURRENT_TIMESTAMP, 0),
    ('wiki:生命值', 'wiki', '生命值', '生命值', CURRENT_TIMESTAMP, 0),
    ('wiki:生命力', 'wiki', '生命力', '生命力', CURRENT_TIMESTAMP, 0),
    ('wiki:生命打击', 'wiki', '生命打击', '生命打击', CURRENT_TIMESTAMP, 0),
    ('wiki:生命转换', 'wiki', '生命转换', '生命转换', CURRENT_TIMESTAMP, 0),
    ('wiki:生存', 'wiki', '生存', '生存', CURRENT_TIMESTAMP, 0),
    ('wiki:生息精华', 'wiki', '生息精华', '生息精华', CURRENT_TIMESTAMP, 0),
    ('wiki:生物质', 'wiki', '生物质', '生物质', CURRENT_TIMESTAMP, 0),
    ('wiki:甲龙双拳', 'wiki', '甲龙双拳', '甲龙双拳', CURRENT_TIMESTAMP, 0),
    ('wiki:甲龙双拳Prime', 'wiki', '甲龙双拳Prime', '甲龙双拳Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:电冲刺鱼叉', 'wiki', '电冲刺鱼叉', '电冲刺鱼叉', CURRENT_TIMESTAMP, 0),
    ('wiki:电击棒', 'wiki', '电击棒', '电击棒', CURRENT_TIMESTAMP, 0),
    ('wiki:电击触点', 'wiki', '电击触点', '电击触点', CURRENT_TIMESTAMP, 0),
    ('wiki:电匕怪杰', 'wiki', '电匕怪杰', '电匕怪杰', CURRENT_TIMESTAMP, 0),
    ('wiki:电幻步枪', 'wiki', '电幻步枪', '电幻步枪', CURRENT_TIMESTAMP, 0),
    ('wiki:电幻步枪Prime', 'wiki', '电幻步枪Prime', '电幻步枪Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:电气浮囊', 'wiki', '电气浮囊', '电气浮囊', CURRENT_TIMESTAMP, 0),
    ('wiki:电流刺索', 'wiki', '电流刺索', '电流刺索', CURRENT_TIMESTAMP, 0),
    ('wiki:电震波鱼叉', 'wiki', '电震波鱼叉', '电震波鱼叉', CURRENT_TIMESTAMP, 0),
    ('wiki:界影', 'wiki', '界影', '界影', CURRENT_TIMESTAMP, 0),
    ('wiki:疆南星刺', 'wiki', '疆南星刺', '疆南星刺', CURRENT_TIMESTAMP, 0),
    ('wiki:疗愈漩涡', 'wiki', '疗愈漩涡', '疗愈漩涡', CURRENT_TIMESTAMP, 0),
    ('wiki:瘟疫克里帕丝', 'wiki', '瘟疫克里帕丝', '瘟疫克里帕丝', CURRENT_TIMESTAMP, 0),
    ('wiki:瘟疫手枪', 'wiki', '瘟疫手枪', '瘟疫手枪', CURRENT_TIMESTAMP, 0),
    ('wiki:瘟疫柏克文', 'wiki', '瘟疫柏克文', '瘟疫柏克文', CURRENT_TIMESTAMP, 0),
    ('wiki:瘟疫艾克文', 'wiki', '瘟疫艾克文', '瘟疫艾克文', CURRENT_TIMESTAMP, 0),
    ('wiki:登录奖励', 'wiki', '登录奖励', '登录奖励', CURRENT_TIMESTAMP, 0),
    ('wiki:皇家拐刃', 'wiki', '皇家拐刃', '皇家拐刃', CURRENT_TIMESTAMP, 0),
    ('wiki:皇家拐刃Prime', 'wiki', '皇家拐刃Prime', '皇家拐刃Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:监察者双枪', 'wiki', '监察者双枪', '监察者双枪', CURRENT_TIMESTAMP, 0),
    ('wiki:监察者双枪Prime', 'wiki', '监察者双枪Prime', '监察者双枪Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:盗贼大师', 'wiki', '盗贼大师', '盗贼大师', CURRENT_TIMESTAMP, 0),
    ('wiki:盗贼天赋', 'wiki', '盗贼天赋', '盗贼天赋', CURRENT_TIMESTAMP, 0),
    ('wiki:盗贼灵化之源', 'wiki', '盗贼灵化之源', '盗贼灵化之源', CURRENT_TIMESTAMP, 0),
    ('wiki:盲视使者', 'wiki', '盲视使者', '盲视使者', CURRENT_TIMESTAMP, 0),
    ('wiki:直镐', 'wiki', '直镐', '直镐', CURRENT_TIMESTAMP, 0),
    ('wiki:相位编织', 'wiki', '相位编织', '相位编织', CURRENT_TIMESTAMP, 0),
    ('wiki:真月武扇', 'wiki', '真月武扇', '真月武扇', CURRENT_TIMESTAMP, 0),
    ('wiki:真理巨剑', 'wiki', '真理巨剑', '真理巨剑', CURRENT_TIMESTAMP, 0),
    ('wiki:真相之刃', 'wiki', '真相之刃', '真相之刃', CURRENT_TIMESTAMP, 0),
    ('wiki:真相之焰', 'wiki', '真相之焰', '真相之焰', CURRENT_TIMESTAMP, 0),
    ('wiki:眼镜蛇&鹤', 'wiki', '眼镜蛇&鹤', '眼镜蛇&鹤', CURRENT_TIMESTAMP, 0),
    ('wiki:眼镜蛇&鹤Prime', 'wiki', '眼镜蛇&鹤Prime', '眼镜蛇&鹤Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:瞄准', 'wiki', '瞄准', '瞄准', CURRENT_TIMESTAMP, 0),
    ('wiki:瞬移', 'wiki', '瞬移', '瞬移', CURRENT_TIMESTAMP, 0),
    ('wiki:知识之上无上帝', 'wiki', '知识之上无上帝', '知识之上无上帝', CURRENT_TIMESTAMP, 0),
    ('wiki:短柄战镰', 'wiki', '短柄战镰', '短柄战镰', CURRENT_TIMESTAMP, 0),
    ('wiki:石晶之花', 'wiki', '石晶之花', '石晶之花', CURRENT_TIMESTAMP, 0),
    ('wiki:石青', 'wiki', '石青', '石青', CURRENT_TIMESTAMP, 0),
    ('wiki:研究', 'wiki', '研究', '研究', CURRENT_TIMESTAMP, 0),
    ('wiki:研究/能源实验室分页', 'wiki', '研究/能源实验室分页', '研究/能源实验室分页', CURRENT_TIMESTAMP, 0),
    ('wiki:破坏', 'wiki', '破坏', '破坏', CURRENT_TIMESTAMP, 0),
    ('wiki:破坏巨人战舰', 'wiki', '破坏巨人战舰', '破坏巨人战舰', CURRENT_TIMESTAMP, 0),
    ('wiki:破碎之风', 'wiki', '破碎之风', '破碎之风', CURRENT_TIMESTAMP, 0),
    ('wiki:破碎声波', 'wiki', '破碎声波', '破碎声波', CURRENT_TIMESTAMP, 0),
    ('wiki:破碎的战争之剑', 'wiki', '破碎的战争之剑', '破碎的战争之剑', CURRENT_TIMESTAMP, 0),
    ('wiki:硬质封填', 'wiki', '硬质封填', '硬质封填', CURRENT_TIMESTAMP, 0),
    ('wiki:碎片', 'wiki', '碎片', '碎片', CURRENT_TIMESTAMP, 0),
    ('wiki:碎片/千年灵鱼碎片', 'wiki', '碎片/千年灵鱼碎片', '碎片/千年灵鱼碎片', CURRENT_TIMESTAMP, 0),
    ('wiki:碎裂者', 'wiki', '碎裂者', '碎裂者', CURRENT_TIMESTAMP, 0),
    ('wiki:碎裂者Prime', 'wiki', '碎裂者Prime', '碎裂者Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:碎语', 'wiki', '碎语', '碎语', CURRENT_TIMESTAMP, 0),
    ('wiki:磁力伤害', 'wiki', '伤害 2.0/磁力伤害', '磁力伤害', CURRENT_TIMESTAMP, 0),
    ('wiki:磁轨炮恐鸟', 'wiki', '磁轨炮恐鸟', '磁轨炮恐鸟', CURRENT_TIMESTAMP, 0),
    ('wiki:祈运坛防御', 'wiki', '祈运坛防御', '祈运坛防御', CURRENT_TIMESTAMP, 0),
    ('wiki:神器MOD', 'wiki', '神器MOD', '神器MOD', CURRENT_TIMESTAMP, 0),
    ('wiki:神殿', 'wiki', '神殿', '神殿', CURRENT_TIMESTAMP, 0),
    ('wiki:神针突刺', 'wiki', '神针突刺', '神针突刺', CURRENT_TIMESTAMP, 0),
    ('wiki:祸根', 'wiki', '祸根', '祸根', CURRENT_TIMESTAMP, 0),
    ('wiki:祸根Prime', 'wiki', '祸根Prime', '祸根Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:禁卫使徒', 'wiki', '禁卫使徒', '禁卫使徒', CURRENT_TIMESTAMP, 0),
    ('wiki:禁卫军', 'wiki', '禁卫军', '禁卫军', CURRENT_TIMESTAMP, 0),
    ('wiki:禁卫剑士', 'wiki', '禁卫剑士', '禁卫剑士', CURRENT_TIMESTAMP, 0),
    ('wiki:禁卫弓箭手', 'wiki', '禁卫弓箭手', '禁卫弓箭手', CURRENT_TIMESTAMP, 0),
    ('wiki:禁卫重锤者', 'wiki', '禁卫重锤者', '禁卫重锤者', CURRENT_TIMESTAMP, 0),
    ('wiki:禁卫随从', 'wiki', '禁卫随从', '禁卫随从', CURRENT_TIMESTAMP, 0),
    ('wiki:福尔图娜', 'wiki', '福尔图娜', '福尔图娜', CURRENT_TIMESTAMP, 0),
    ('wiki:福尔图娜豪华组合包', 'wiki', '福尔图娜豪华组合包', '福尔图娜豪华组合包', CURRENT_TIMESTAMP, 0),
    ('wiki:福烁草', 'wiki', '福烁草', '福烁草', CURRENT_TIMESTAMP, 0),
    ('wiki:离子榴弹', 'wiki', '离子榴弹', '离子榴弹', CURRENT_TIMESTAMP, 0),
    ('wiki:秃鹫空投艇', 'wiki', '秃鹫空投艇', '秃鹫空投艇', CURRENT_TIMESTAMP, 0),
    ('wiki:秃鹰翅膀', 'wiki', '秃鹰翅膀', '秃鹰翅膀', CURRENT_TIMESTAMP, 0),
    ('wiki:科加基', 'wiki', '科加基', '科加基', CURRENT_TIMESTAMP, 0),
    ('wiki:科加基Prime', 'wiki', '科加基Prime', '科加基Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:科姆斯通讯仪', 'wiki', '科姆斯通讯仪', '科姆斯通讯仪', CURRENT_TIMESTAMP, 0),
    ('wiki:科技细胞终幕者', 'wiki', '科技细胞终幕者', '科技细胞终幕者', CURRENT_TIMESTAMP, 0),
    ('wiki:科林斯', 'wiki', '科林斯', '科林斯', CURRENT_TIMESTAMP, 0),
    ('wiki:科林斯Prime', 'wiki', '科林斯Prime', '科林斯Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:科研', 'wiki', '科研', '科研', CURRENT_TIMESTAMP, 0),
    ('wiki:科腐者恐形兽', 'wiki', '科腐者恐形兽', '科腐者恐形兽', CURRENT_TIMESTAMP, 0),
    ('wiki:秘奥头盔', 'wiki', '秘奥头盔', '秘奥头盔', CURRENT_TIMESTAMP, 0),
    ('wiki:积秽骁龙', 'wiki', '积秽骁龙', '积秽骁龙', CURRENT_TIMESTAMP, 0),
    ('wiki:移动防御', 'wiki', '移动防御', '移动防御', CURRENT_TIMESTAMP, 0),
    ('wiki:稀释的热美亚', 'wiki', '稀释的热美亚', '稀释的热美亚', CURRENT_TIMESTAMP, 0),
    ('wiki:空中指挥官', 'wiki', '空中指挥官', '空中指挥官', CURRENT_TIMESTAMP, 0),
    ('wiki:空刃', 'wiki', '空刃', '空刃', CURRENT_TIMESTAMP, 0),
    ('wiki:空刃Prime', 'wiki', '空刃Prime', '空刃Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:空刃双刀', 'wiki', '空刃双刀', '空刃双刀', CURRENT_TIMESTAMP, 0),
    ('wiki:空手', 'wiki', '空手', '空手', CURRENT_TIMESTAMP, 0),
    ('wiki:空爆', 'wiki', '空爆', '空爆', CURRENT_TIMESTAMP, 0),
    ('wiki:穿纫', 'wiki', '穿纫', '穿纫', CURRENT_TIMESTAMP, 0),
    ('wiki:穿透', 'wiki', '穿透', '穿透', CURRENT_TIMESTAMP, 0),
    ('wiki:突击利爪', 'wiki', '突击利爪', '突击利爪', CURRENT_TIMESTAMP, 0),
    ('wiki:突击型库狛', 'wiki', '突击型库狛', '突击型库狛', CURRENT_TIMESTAMP, 0),
    ('wiki:突击船员', 'wiki', '突击船员', '突击船员', CURRENT_TIMESTAMP, 0),
    ('wiki:突袭', 'wiki', '突袭', '突袭', CURRENT_TIMESTAMP, 0),
    ('wiki:突袭（Raid）', 'wiki', '突袭（Raid）', '突袭（Raid）', CURRENT_TIMESTAMP, 0),
    ('wiki:突触生化枪', 'wiki', '突触生化枪', '突触生化枪', CURRENT_TIMESTAMP, 0),
    ('wiki:立方二极管', 'wiki', '立方二极管', '立方二极管', CURRENT_TIMESTAMP, 0),
    ('wiki:站姿', 'wiki', '站姿', '站姿', CURRENT_TIMESTAMP, 0),
    ('wiki:笑面利爪', 'wiki', '笑面利爪', '笑面利爪', CURRENT_TIMESTAMP, 0),
    ('wiki:笑面型库娃', 'wiki', '笑面型库娃', '笑面型库娃', CURRENT_TIMESTAMP, 0),
    ('wiki:第三方合作和奖励', 'wiki', '第三方合作和奖励', '第三方合作和奖励', CURRENT_TIMESTAMP, 0),
    ('wiki:等待之人', 'wiki', '等待之人', '等待之人', CURRENT_TIMESTAMP, 0),
    ('wiki:等离子长剑', 'wiki', '等离子长剑', '等离子长剑', CURRENT_TIMESTAMP, 0),
    ('wiki:精准度', 'wiki', '精准度', '精准度', CURRENT_TIMESTAMP, 0),
    ('wiki:精英先驱战机', 'wiki', '精英先驱战机', '精英先驱战机', CURRENT_TIMESTAMP, 0),
    ('wiki:精英切割战机', 'wiki', '精英切割战机', '精英切割战机', CURRENT_TIMESTAMP, 0),
    ('wiki:精英战术战机', 'wiki', '精英战术战机', '精英战术战机', CURRENT_TIMESTAMP, 0),
    ('wiki:精英旋织战机', 'wiki', '精英旋织战机', '精英旋织战机', CURRENT_TIMESTAMP, 0),
    ('wiki:精英蛇妖战机', 'wiki', '精英蛇妖战机', '精英蛇妖战机', CURRENT_TIMESTAMP, 0),
    ('wiki:精英高克斯塔战舰', 'wiki', '精英高克斯塔战舰', '精英高克斯塔战舰', CURRENT_TIMESTAMP, 0),
    ('wiki:精英高炮战机', 'wiki', '精英高炮战机', '精英高炮战机', CURRENT_TIMESTAMP, 0),
    ('wiki:精英鹰掠战机', 'wiki', '精英鹰掠战机', '精英鹰掠战机', CURRENT_TIMESTAMP, 0),
    ('wiki:糜烂生活', 'wiki', '糜烂生活', '糜烂生活', CURRENT_TIMESTAMP, 0),
    ('wiki:系统（部件）', 'wiki', '系统（部件）', '系统（部件）', CURRENT_TIMESTAMP, 0),
    ('wiki:索拉里斯之声（集团）', 'wiki', '索拉里斯之声（集团）', '索拉里斯之声（集团）', CURRENT_TIMESTAMP, 0),
    ('wiki:索拉里斯联盟', 'wiki', '索拉里斯联盟', '索拉里斯联盟', CURRENT_TIMESTAMP, 0),
    ('wiki:索拉里斯语', 'wiki', '索拉里斯语', '索拉里斯语', CURRENT_TIMESTAMP, 0),
    ('wiki:红隼', 'wiki', '红隼', '红隼', CURRENT_TIMESTAMP, 0),
    ('wiki:红隼Prime', 'wiki', '红隼Prime', '红隼Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:约格温鱼胃', 'wiki', '约格温鱼胃', '约格温鱼胃', CURRENT_TIMESTAMP, 0),
    ('wiki:纪律之功', 'wiki', '纪律之功', '纪律之功', CURRENT_TIMESTAMP, 0),
    ('wiki:纯净', 'wiki', '纯净', '纯净', CURRENT_TIMESTAMP, 0),
    ('wiki:纹章', 'wiki', '纹章', '纹章', CURRENT_TIMESTAMP, 0),
    ('wiki:线上时代', 'wiki', '线上时代', '线上时代', CURRENT_TIMESTAMP, 0),
    ('wiki:线圈滚轮', 'wiki', '线圈滚轮', '线圈滚轮', CURRENT_TIMESTAMP, 0),
    ('wiki:组合枪', 'wiki', '组合枪', '组合枪', CURRENT_TIMESTAMP, 0),
    ('wiki:织屿人', 'wiki', '织屿人', '织屿人', CURRENT_TIMESTAMP, 0),
    ('wiki:终幕低音爆囊', 'wiki', '终幕低音爆囊', '终幕低音爆囊', CURRENT_TIMESTAMP, 0),
    ('wiki:终幕噬轮', 'wiki', '终幕噬轮', '终幕噬轮', CURRENT_TIMESTAMP, 0),
    ('wiki:终幕孢丝感染枪', 'wiki', '终幕孢丝感染枪', '终幕孢丝感染枪', CURRENT_TIMESTAMP, 0),
    ('wiki:终幕横痃重炮', 'wiki', '终幕横痃重炮', '终幕横痃重炮', CURRENT_TIMESTAMP, 0),
    ('wiki:终幕灼蚀变体镰', 'wiki', '终幕灼蚀变体镰', '终幕灼蚀变体镰', CURRENT_TIMESTAMP, 0),
    ('wiki:终幕病囊飞刃', 'wiki', '终幕病囊飞刃', '终幕病囊飞刃', CURRENT_TIMESTAMP, 0),
    ('wiki:终幕突触生化枪', 'wiki', '终幕突触生化枪', '终幕突触生化枪', CURRENT_TIMESTAMP, 0),
    ('wiki:终幕米尔', 'wiki', '终幕米尔', '终幕米尔', CURRENT_TIMESTAMP, 0),
    ('wiki:终幕蚂蟥', 'wiki', '终幕蚂蟥', '终幕蚂蟥', CURRENT_TIMESTAMP, 0),
    ('wiki:终幕血肢', 'wiki', '终幕血肢', '终幕血肢', CURRENT_TIMESTAMP, 0),
    ('wiki:终极之战（原声带）', 'wiki', '终极之战（原声带）', '终极之战（原声带）', CURRENT_TIMESTAMP, 0),
    ('wiki:终极螺钉拐刃', 'wiki', '终极螺钉拐刃', '终极螺钉拐刃', CURRENT_TIMESTAMP, 0),
    ('wiki:终极螺钉步枪', 'wiki', '终极螺钉步枪', '终极螺钉步枪', CURRENT_TIMESTAMP, 0),
    ('wiki:终焉风暴', 'wiki', '终焉风暴', '终焉风暴', CURRENT_TIMESTAMP, 0),
    ('wiki:终身难忘的派对', 'wiki', '终身难忘的派对', '终身难忘的派对', CURRENT_TIMESTAMP, 0),
    ('wiki:经验值', 'wiki', '经验值', '经验值', CURRENT_TIMESTAMP, 0),
    ('wiki:经验值加成', 'wiki', '经验值加成', '经验值加成', CURRENT_TIMESTAMP, 0),
    ('wiki:结合仪式', 'wiki', '结合仪式', '结合仪式', CURRENT_TIMESTAMP, 0),
    ('wiki:结合扫描器', 'wiki', '结合扫描器', '结合扫描器', CURRENT_TIMESTAMP, 0),
    ('wiki:结束这一切', 'wiki', '结束这一切', '结束这一切', CURRENT_TIMESTAMP, 0),
    ('wiki:绘墨', 'wiki', '绘墨', '绘墨', CURRENT_TIMESTAMP, 0),
    ('wiki:绝望灵化之源', 'wiki', '绝望灵化之源', '绝望灵化之源', CURRENT_TIMESTAMP, 0),
    ('wiki:绝望至极', 'wiki', '绝望至极', '绝望至极', CURRENT_TIMESTAMP, 0),
    ('wiki:绝灵骥', 'wiki', '绝灵骥', '绝灵骥', CURRENT_TIMESTAMP, 0),
    ('wiki:绝路', 'wiki', '绝路', '绝路', CURRENT_TIMESTAMP, 0),
    ('wiki:绝路Prime', 'wiki', '绝路Prime', '绝路Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:绞杀穹顶', 'wiki', '绞杀穹顶', '绞杀穹顶', CURRENT_TIMESTAMP, 0),
    ('wiki:绯红暗黑匕首', 'wiki', '绯红暗黑匕首', '绯红暗黑匕首', CURRENT_TIMESTAMP, 0),
    ('wiki:绯红石', 'wiki', '绯红石', '绯红石', CURRENT_TIMESTAMP, 0),
    ('wiki:绯红西诺斯', 'wiki', '绯红西诺斯', '绯红西诺斯', CURRENT_TIMESTAMP, 0),
    ('wiki:缓行断肢', 'wiki', '缓行断肢', '缓行断肢', CURRENT_TIMESTAMP, 0),
    ('wiki:缠旋风切', 'wiki', '缠旋风切', '缠旋风切', CURRENT_TIMESTAMP, 0),
    ('wiki:缴械', 'wiki', '缴械', '缴械', CURRENT_TIMESTAMP, 0),
    ('wiki:罗刹长柄武器外观', 'wiki', '罗刹长柄武器外观', '罗刹长柄武器外观', CURRENT_TIMESTAMP, 0),
    ('wiki:罗瑟', 'wiki', '罗瑟', '罗瑟', CURRENT_TIMESTAMP, 0),
    ('wiki:置灵者', 'wiki', '置灵者', '置灵者', CURRENT_TIMESTAMP, 0),
    ('wiki:翟 II', 'wiki', '翟 II', '翟 II', CURRENT_TIMESTAMP, 0),
    ('wiki:翠玉之光', 'wiki', '翠玉之光', '翠玉之光', CURRENT_TIMESTAMP, 0),
    ('wiki:翠萤石', 'wiki', '翠萤石', '翠萤石', CURRENT_TIMESTAMP, 0),
    ('wiki:翠雀', 'wiki', '翠雀', '翠雀', CURRENT_TIMESTAMP, 0),
    ('wiki:翠雀Prime', 'wiki', '翠雀Prime', '翠雀Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:老者Suumbaat', 'wiki', '老者Suumbaat', '老者Suumbaat', CURRENT_TIMESTAMP, 0),
    ('wiki:耐力', 'wiki', '耐力', '耐力', CURRENT_TIMESTAMP, 0),
    ('wiki:聊天频道', 'wiki', '聊天频道', '聊天频道', CURRENT_TIMESTAMP, 0),
    ('wiki:聚焦能量', 'wiki', '聚焦能量', '聚焦能量', CURRENT_TIMESTAMP, 0),
    ('wiki:肃清者', 'wiki', '肃清者', '肃清者', CURRENT_TIMESTAMP, 0),
    ('wiki:背景故事', 'wiki', '背景故事', '背景故事', CURRENT_TIMESTAMP, 0),
    ('wiki:能量', 'wiki', '能量', '能量', CURRENT_TIMESTAMP, 0),
    ('wiki:能量上限', 'wiki', '能量上限', '能量上限', CURRENT_TIMESTAMP, 0),
    ('wiki:能量转化', 'wiki', '能量转化', '能量转化', CURRENT_TIMESTAMP, 0),
    ('wiki:脊椎节鞭', 'wiki', '脊椎节鞭', '脊椎节鞭', CURRENT_TIMESTAMP, 0),
    ('wiki:腐坏者', 'wiki', '腐坏者', '腐坏者', CURRENT_TIMESTAMP, 0),
    ('wiki:膛线', 'wiki', '膛线', '膛线', CURRENT_TIMESTAMP, 0),
    ('wiki:自动扳机', 'wiki', '自动扳机', '自动扳机', CURRENT_TIMESTAMP, 0),
    ('wiki:致命一击', 'wiki', '致命一击', '致命一击', CURRENT_TIMESTAMP, 0),
    ('wiki:致命匿杀', 'wiki', '致命匿杀', '致命匿杀', CURRENT_TIMESTAMP, 0),
    ('wiki:致病力', 'wiki', '致病力', '致病力', CURRENT_TIMESTAMP, 0),
    ('wiki:致瞋狙击枪外观', 'wiki', '致瞋狙击枪外观', '致瞋狙击枪外观', CURRENT_TIMESTAMP, 0),
    ('wiki:舍杜', 'wiki', '舍杜', '舍杜', CURRENT_TIMESTAMP, 0),
    ('wiki:航电设备 1.0', 'wiki', '航电设备 1.0', '航电设备 1.0', CURRENT_TIMESTAMP, 0),
    ('wiki:航道星舰', 'wiki', '航道星舰', '航道星舰', CURRENT_TIMESTAMP, 0),
    ('wiki:航道星舰/主界面', 'wiki', '航道星舰/主界面', '航道星舰/主界面', CURRENT_TIMESTAMP, 0),
    ('wiki:航道星舰/影音资料', 'wiki', '航道星舰/影音资料', '航道星舰/影音资料', CURRENT_TIMESTAMP, 0),
    ('wiki:航道星舰/操控', 'wiki', '航道星舰/操控', '航道星舰/操控', CURRENT_TIMESTAMP, 0),
    ('wiki:航道星舰/舰员', 'wiki', '航道星舰/舰员', '航道星舰/舰员', CURRENT_TIMESTAMP, 0),
    ('wiki:航道星舰/载荷', 'wiki', '航道星舰/载荷', '航道星舰/载荷', CURRENT_TIMESTAMP, 0),
    ('wiki:航道星舰/部件', 'wiki', '航道星舰/部件', '航道星舰/部件', CURRENT_TIMESTAMP, 0),
    ('wiki:舰体编铸', 'wiki', '舰体编铸', '舰体编铸', CURRENT_TIMESTAMP, 0),
    ('wiki:舰船核心', 'wiki', '舰船核心', '舰船核心', CURRENT_TIMESTAMP, 0),
    ('wiki:船坞', 'wiki', '船坞', '船坞', CURRENT_TIMESTAMP, 0),
    ('wiki:芒刺冲锋艇', 'wiki', '芒刺冲锋艇', '芒刺冲锋艇', CURRENT_TIMESTAMP, 0),
    ('wiki:花火', 'wiki', '花火', '花火', CURRENT_TIMESTAMP, 0),
    ('wiki:苍灰库阿卡', 'wiki', '苍灰库阿卡', '苍灰库阿卡', CURRENT_TIMESTAMP, 0),
    ('wiki:苍穹之剑', 'wiki', '苍穹之剑', '苍穹之剑', CURRENT_TIMESTAMP, 0),
    ('wiki:苍穹匕首', 'wiki', '苍穹匕首', '苍穹匕首', CURRENT_TIMESTAMP, 0),
    ('wiki:苍穹双剑', 'wiki', '苍穹双剑', '苍穹双剑', CURRENT_TIMESTAMP, 0),
    ('wiki:苍穹死神', 'wiki', '苍穹死神', '苍穹死神', CURRENT_TIMESTAMP, 0),
    ('wiki:苏普拉', 'wiki', '苏普拉', '苏普拉', CURRENT_TIMESTAMP, 0),
    ('wiki:苏普拉破坏者', 'wiki', '苏普拉破坏者', '苏普拉破坏者', CURRENT_TIMESTAMP, 0),
    ('wiki:苦栓', 'wiki', '苦栓', '苦栓', CURRENT_TIMESTAMP, 0),
    ('wiki:英择谛', 'wiki', '英择谛', '英择谛', CURRENT_TIMESTAMP, 0),
    ('wiki:英择谛银币', 'wiki', '英择谛银币', '英择谛银币', CURRENT_TIMESTAMP, 0),
    ('wiki:英魂统使', 'wiki', '英魂统使', '英魂统使', CURRENT_TIMESTAMP, 0),
    ('wiki:荣耀', 'wiki', '荣耀', '荣耀', CURRENT_TIMESTAMP, 0),
    ('wiki:荧尘', 'wiki', '荧尘', '荧尘', CURRENT_TIMESTAMP, 0),
    ('wiki:莱弗博物馆', 'wiki', '莱弗博物馆', '莱弗博物馆', CURRENT_TIMESTAMP, 0),
    ('wiki:莱斯腾', 'wiki', '莱斯腾', '莱斯腾', CURRENT_TIMESTAMP, 0),
    ('wiki:莱蒂西娅', 'wiki', '莱蒂西娅', '莱蒂西娅', CURRENT_TIMESTAMP, 0),
    ('wiki:菲德菈', 'wiki', '菲德菈', '菲德菈', CURRENT_TIMESTAMP, 0),
    ('wiki:菲德菈/大气层模式', 'wiki', '菲德菈/大气层模式', '菲德菈/大气层模式', CURRENT_TIMESTAMP, 0),
    ('wiki:菲涅耳', 'wiki', '菲涅耳', '菲涅耳', CURRENT_TIMESTAMP, 0),
    ('wiki:萨莫感染石', 'wiki', '萨莫感染石', '萨莫感染石', CURRENT_TIMESTAMP, 0),
    ('wiki:著作权', 'wiki', '著作权', '著作权', CURRENT_TIMESTAMP, 0),
    ('wiki:葛克度', 'wiki', '葛克度', '葛克度', CURRENT_TIMESTAMP, 0),
    ('wiki:葛恩火枪', 'wiki', '葛恩火枪', '葛恩火枪', CURRENT_TIMESTAMP, 0),
    ('wiki:葛拉卡达', 'wiki', '葛拉卡达', '葛拉卡达', CURRENT_TIMESTAMP, 0),
    ('wiki:葛拉卡达（原声带）', 'wiki', '葛拉卡达（原声带）', '葛拉卡达（原声带）', CURRENT_TIMESTAMP, 0),
    ('wiki:葛拉特勒', 'wiki', '葛拉特勒', '葛拉特勒', CURRENT_TIMESTAMP, 0),
    ('wiki:蓝图', 'wiki', '蓝图', '蓝图', CURRENT_TIMESTAMP, 0),
    ('wiki:蕈菇', 'wiki', '蕈菇', '蕈菇', CURRENT_TIMESTAMP, 0),
    ('wiki:薇娜丽（同伴）', 'wiki', '薇娜丽（同伴）', '薇娜丽（同伴）', CURRENT_TIMESTAMP, 0),
    ('wiki:薇娜丽利爪Prime', 'wiki', '薇娜丽利爪Prime', '薇娜丽利爪Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:薇娜丽的护卫', 'wiki', '薇娜丽的护卫', '薇娜丽的护卫', CURRENT_TIMESTAMP, 0),
    ('wiki:薇拉·格拉里斯', 'wiki', '薇拉·格拉里斯', '薇拉·格拉里斯', CURRENT_TIMESTAMP, 0),
    ('wiki:虚幻竞技场组合包', 'wiki', '虚幻竞技场组合包', '虚幻竞技场组合包', CURRENT_TIMESTAMP, 0),
    ('wiki:虚空', 'wiki', '虚空', '虚空', CURRENT_TIMESTAMP, 0),
    ('wiki:虚空之壳', 'wiki', '虚空之壳', '虚空之壳', CURRENT_TIMESTAMP, 0),
    ('wiki:虚空/以任务划分', 'wiki', '虚空/以任务划分', '虚空/以任务划分', CURRENT_TIMESTAMP, 0),
    ('wiki:虚空/以任务划分/遗迹', 'wiki', '虚空/以任务划分/遗迹', '虚空/以任务划分/遗迹', CURRENT_TIMESTAMP, 0),
    ('wiki:虚空/以奖励划分', 'wiki', '虚空/以奖励划分', '虚空/以奖励划分', CURRENT_TIMESTAMP, 0),
    ('wiki:虚空/以奖励划分/PC', 'wiki', '虚空/以奖励划分/PC', '虚空/以奖励划分/PC', CURRENT_TIMESTAMP, 0),
    ('wiki:虚空/以奖励划分/PS4', 'wiki', '虚空/以奖励划分/PS4', '虚空/以奖励划分/PS4', CURRENT_TIMESTAMP, 0),
    ('wiki:虚空/以奖励划分/XB1', 'wiki', '虚空/以奖励划分/XB1', '虚空/以奖励划分/XB1', CURRENT_TIMESTAMP, 0),
    ('wiki:虚空光体', 'wiki', '虚空光体', '虚空光体', CURRENT_TIMESTAMP, 0),
    ('wiki:虚空光体组合包', 'wiki', '虚空光体组合包', '虚空光体组合包', CURRENT_TIMESTAMP, 0),
    ('wiki:虚空冲刺', 'wiki', '虚空冲刺', '虚空冲刺', CURRENT_TIMESTAMP, 0),
    ('wiki:虚空决战', 'wiki', '虚空决战', '虚空决战', CURRENT_TIMESTAMP, 0),
    ('wiki:虚空/奖励/PC', 'wiki', '虚空/奖励/PC', '虚空/奖励/PC', CURRENT_TIMESTAMP, 0),
    ('wiki:虚空/奖励/歼灭', 'wiki', '虚空/奖励/歼灭', '虚空/奖励/歼灭', CURRENT_TIMESTAMP, 0),
    ('wiki:虚空弹射', 'wiki', '虚空弹射', '虚空弹射', CURRENT_TIMESTAMP, 0),
    ('wiki:虚空洪流', 'wiki', '虚空洪流', '虚空洪流', CURRENT_TIMESTAMP, 0),
    ('wiki:虚空爆裂', 'wiki', '虚空爆裂', '虚空爆裂', CURRENT_TIMESTAMP, 0),
    ('wiki:虚空石块', 'wiki', '虚空石块', '虚空石块', CURRENT_TIMESTAMP, 0),
    ('wiki:虚空裂缝', 'wiki', '虚空裂缝', '虚空裂缝', CURRENT_TIMESTAMP, 0),
    ('wiki:虚空覆涌', 'wiki', '虚空覆涌', '虚空覆涌', CURRENT_TIMESTAMP, 0),
    ('wiki:虚空遗物', 'wiki', '虚空遗物', '虚空遗物', CURRENT_TIMESTAMP, 0),
    ('wiki:虚空遗物/以遗物划分', 'wiki', '虚空遗物/以遗物划分', '虚空遗物/以遗物划分', CURRENT_TIMESTAMP, 0),
    ('wiki:虚空遗物/奖励表/以奖励划分', 'wiki', '虚空遗物/奖励表/以奖励划分', '虚空遗物/奖励表/以奖励划分', CURRENT_TIMESTAMP, 0),
    ('wiki:虚空遗物/奖励表/以遗物划分', 'wiki', '虚空遗物/奖励表/以遗物划分', '虚空遗物/奖励表/以遗物划分', CURRENT_TIMESTAMP, 0),
    ('wiki:虚空遗物/来源表', 'wiki', '虚空遗物/来源表', '虚空遗物/来源表', CURRENT_TIMESTAMP, 0),
    ('wiki:虚空钥匙', 'wiki', '虚空钥匙', '虚空钥匙', CURRENT_TIMESTAMP, 0),
    ('wiki:虚空钥匙/以任务划分', 'wiki', '虚空钥匙/以任务划分', '虚空钥匙/以任务划分', CURRENT_TIMESTAMP, 0),
    ('wiki:虚空钥匙/以任务划分/太阳系', 'wiki', '虚空钥匙/以任务划分/太阳系', '虚空钥匙/以任务划分/太阳系', CURRENT_TIMESTAMP, 0),
    ('wiki:虚空钥匙/以任务划分/太阳系/冥王星', 'wiki', '虚空钥匙/以任务划分/太阳系/冥王星', '虚空钥匙/以任务划分/太阳系/冥王星', CURRENT_TIMESTAMP, 0),
    ('wiki:虚空钥匙/以任务划分/太阳系/土星', 'wiki', '虚空钥匙/以任务划分/太阳系/土星', '虚空钥匙/以任务划分/太阳系/土星', CURRENT_TIMESTAMP, 0),
    ('wiki:虚空钥匙/以任务划分/太阳系/地球', 'wiki', '虚空钥匙/以任务划分/太阳系/地球', '虚空钥匙/以任务划分/太阳系/地球', CURRENT_TIMESTAMP, 0),
    ('wiki:虚空钥匙/以任务划分/太阳系/天王星', 'wiki', '虚空钥匙/以任务划分/太阳系/天王星', '虚空钥匙/以任务划分/太阳系/天王星', CURRENT_TIMESTAMP, 0),
    ('wiki:虚空钥匙/以任务划分/太阳系/木星', 'wiki', '虚空钥匙/以任务划分/太阳系/木星', '虚空钥匙/以任务划分/太阳系/木星', CURRENT_TIMESTAMP, 0),
    ('wiki:虚空钥匙/以任务划分/太阳系/欧罗巴', 'wiki', '虚空钥匙/以任务划分/太阳系/欧罗巴', '虚空钥匙/以任务划分/太阳系/欧罗巴', CURRENT_TIMESTAMP, 0),
    ('wiki:虚空钥匙/以任务划分/太阳系/水星', 'wiki', '虚空钥匙/以任务划分/太阳系/水星', '虚空钥匙/以任务划分/太阳系/水星', CURRENT_TIMESTAMP, 0),
    ('wiki:虚空钥匙/以任务划分/太阳系/海王星', 'wiki', '虚空钥匙/以任务划分/太阳系/海王星', '虚空钥匙/以任务划分/太阳系/海王星', CURRENT_TIMESTAMP, 0),
    ('wiki:虚空钥匙/以任务划分/太阳系/火卫一', 'wiki', '虚空钥匙/以任务划分/太阳系/火卫一', '虚空钥匙/以任务划分/太阳系/火卫一', CURRENT_TIMESTAMP, 0),
    ('wiki:虚空钥匙/以任务划分/太阳系/火星', 'wiki', '虚空钥匙/以任务划分/太阳系/火星', '虚空钥匙/以任务划分/太阳系/火星', CURRENT_TIMESTAMP, 0),
    ('wiki:虚空钥匙/以任务划分/太阳系/谷神星', 'wiki', '虚空钥匙/以任务划分/太阳系/谷神星', '虚空钥匙/以任务划分/太阳系/谷神星', CURRENT_TIMESTAMP, 0),
    ('wiki:虚空钥匙/以任务划分/太阳系/赛德娜', 'wiki', '虚空钥匙/以任务划分/太阳系/赛德娜', '虚空钥匙/以任务划分/太阳系/赛德娜', CURRENT_TIMESTAMP, 0),
    ('wiki:虚空钥匙/以任务划分/太阳系/金星', 'wiki', '虚空钥匙/以任务划分/太阳系/金星', '虚空钥匙/以任务划分/太阳系/金星', CURRENT_TIMESTAMP, 0),
    ('wiki:虚空钥匙/以任务划分/太阳系/阋神星', 'wiki', '虚空钥匙/以任务划分/太阳系/阋神星', '虚空钥匙/以任务划分/太阳系/阋神星', CURRENT_TIMESTAMP, 0),
    ('wiki:虚空钥匙/以任务划分/虚空', 'wiki', '虚空钥匙/以任务划分/虚空', '虚空钥匙/以任务划分/虚空', CURRENT_TIMESTAMP, 0),
    ('wiki:虚空钥匙/以任务划分/虚空/堡垒 I', 'wiki', '虚空钥匙/以任务划分/虚空/堡垒 I', '虚空钥匙/以任务划分/虚空/堡垒 I', CURRENT_TIMESTAMP, 0),
    ('wiki:虚空钥匙/以任务划分/虚空/堡垒 II', 'wiki', '虚空钥匙/以任务划分/虚空/堡垒 II', '虚空钥匙/以任务划分/虚空/堡垒 II', CURRENT_TIMESTAMP, 0),
    ('wiki:虚空钥匙/以任务划分/虚空/堡垒 III', 'wiki', '虚空钥匙/以任务划分/虚空/堡垒 III', '虚空钥匙/以任务划分/虚空/堡垒 III', CURRENT_TIMESTAMP, 0),
    ('wiki:虚空钥匙/以任务划分/虚空/堡垒 IV', 'wiki', '虚空钥匙/以任务划分/虚空/堡垒 IV', '虚空钥匙/以任务划分/虚空/堡垒 IV', CURRENT_TIMESTAMP, 0),
    ('wiki:虚空钥匙/以钥匙划分', 'wiki', '虚空钥匙/以钥匙划分', '虚空钥匙/以钥匙划分', CURRENT_TIMESTAMP, 0),
    ('wiki:虚空钥匙/以钥匙划分/堡垒 I', 'wiki', '虚空钥匙/以钥匙划分/堡垒 I', '虚空钥匙/以钥匙划分/堡垒 I', CURRENT_TIMESTAMP, 0),
    ('wiki:虚空钥匙/以钥匙划分/堡垒 II', 'wiki', '虚空钥匙/以钥匙划分/堡垒 II', '虚空钥匙/以钥匙划分/堡垒 II', CURRENT_TIMESTAMP, 0),
    ('wiki:虚空钥匙/以钥匙划分/堡垒 III', 'wiki', '虚空钥匙/以钥匙划分/堡垒 III', '虚空钥匙/以钥匙划分/堡垒 III', CURRENT_TIMESTAMP, 0),
    ('wiki:虚空钥匙/以钥匙划分/堡垒 IV', 'wiki', '虚空钥匙/以钥匙划分/堡垒 IV', '虚空钥匙/以钥匙划分/堡垒 IV', CURRENT_TIMESTAMP, 0),
    ('wiki:虚空风暴', 'wiki', '虚空风暴', '虚空风暴', CURRENT_TIMESTAMP, 0),
    ('wiki:虚空鬼魅', 'wiki', '虚空鬼魅', '虚空鬼魅', CURRENT_TIMESTAMP, 0),
    ('wiki:虫置', 'wiki', '虫置', '虫置', CURRENT_TIMESTAMP, 0),
    ('wiki:蛇刃', 'wiki', '蛇刃', '蛇刃', CURRENT_TIMESTAMP, 0),
    ('wiki:蛇发女妖', 'wiki', '蛇发女妖', '蛇发女妖', CURRENT_TIMESTAMP, 0),
    ('wiki:蛇发女妖亡魂', 'wiki', '蛇发女妖亡魂', '蛇发女妖亡魂', CURRENT_TIMESTAMP, 0),
    ('wiki:蛇发女妖灵化之源', 'wiki', '蛇发女妖灵化之源', '蛇发女妖灵化之源', CURRENT_TIMESTAMP, 0),
    ('wiki:蛇妖战机', 'wiki', '蛇妖战机', '蛇妖战机', CURRENT_TIMESTAMP, 0),
    ('wiki:蛇毒异融体', 'wiki', '蛇毒异融体', '蛇毒异融体', CURRENT_TIMESTAMP, 0),
    ('wiki:蛇颚刀', 'wiki', '蛇颚刀', '蛇颚刀', CURRENT_TIMESTAMP, 0),
    ('wiki:蛟龙', 'wiki', '蛟龙', '蛟龙', CURRENT_TIMESTAMP, 0),
    ('wiki:蛟龙 Prime', 'wiki', '蛟龙 Prime', '蛟龙 Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:蛟龙Prime', 'wiki', '蛟龙Prime', '蛟龙Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:蜂群德特昂', 'wiki', '蜂群德特昂', '蜂群德特昂', CURRENT_TIMESTAMP, 0),
    ('wiki:蝰蛇', 'wiki', '蝰蛇', '蝰蛇', CURRENT_TIMESTAMP, 0),
    ('wiki:蝰蛇亡魂', 'wiki', '蝰蛇亡魂', '蝰蛇亡魂', CURRENT_TIMESTAMP, 0),
    ('wiki:蝰首骨妖', 'wiki', '蝰首骨妖', '蝰首骨妖', CURRENT_TIMESTAMP, 0),
    ('wiki:融合核心', 'wiki', '融合核心', '融合核心', CURRENT_TIMESTAMP, 0),
    ('wiki:融蚀护壳', 'wiki', '融蚀护壳', '融蚀护壳', CURRENT_TIMESTAMP, 0),
    ('wiki:螺钉步枪', 'wiki', '螺钉步枪', '螺钉步枪', CURRENT_TIMESTAMP, 0),
    ('wiki:血肢', 'wiki', '血肢', '血肢', CURRENT_TIMESTAMP, 0),
    ('wiki:血色刃缘', 'wiki', '血色刃缘', '血色刃缘', CURRENT_TIMESTAMP, 0),
    ('wiki:行刑者', 'wiki', '行刑者', '行刑者', CURRENT_TIMESTAMP, 0),
    ('wiki:行刑者/Dhurnam', 'wiki', '行刑者/Dhurnam', '行刑者/Dhurnam', CURRENT_TIMESTAMP, 0),
    ('wiki:行刑者/Dok Thul', 'wiki', '行刑者/Dok Thul', '行刑者/Dok Thul', CURRENT_TIMESTAMP, 0),
    ('wiki:行刑者/Garesh', 'wiki', '行刑者/Garesh', '行刑者/Garesh', CURRENT_TIMESTAMP, 0),
    ('wiki:行刑者/Gorth', 'wiki', '行刑者/Gorth', '行刑者/Gorth', CURRENT_TIMESTAMP, 0),
    ('wiki:行刑者/Harkonar', 'wiki', '行刑者/Harkonar', '行刑者/Harkonar', CURRENT_TIMESTAMP, 0),
    ('wiki:行刑者/Nok', 'wiki', '行刑者/Nok', '行刑者/Nok', CURRENT_TIMESTAMP, 0),
    ('wiki:行刑者/Reth', 'wiki', '行刑者/Reth', '行刑者/Reth', CURRENT_TIMESTAMP, 0),
    ('wiki:行刑者/Vay Molta', 'wiki', '行刑者/Vay Molta', '行刑者/Vay Molta', CURRENT_TIMESTAMP, 0),
    ('wiki:行刑者/Zura', 'wiki', '行刑者/Zura', '行刑者/Zura', CURRENT_TIMESTAMP, 0),
    ('wiki:行动补给', 'wiki', '行动补给', '行动补给', CURRENT_TIMESTAMP, 0),
    ('wiki:表情动作', 'wiki', '表情动作', '表情动作', CURRENT_TIMESTAMP, 0),
    ('wiki:被动效果', 'wiki', '被动效果', '被动效果', CURRENT_TIMESTAMP, 0),
    ('wiki:被控制的Prime战甲', 'wiki', '被控制的Prime战甲', '被控制的Prime战甲', CURRENT_TIMESTAMP, 0),
    ('wiki:被遗弃的Orokin船只', 'wiki', '被遗弃的Orokin船只', '被遗弃的Orokin船只', CURRENT_TIMESTAMP, 0),
    ('wiki:被遗弃的Orokin船只（星球）', 'wiki', '被遗弃的Orokin船只（星球）', '被遗弃的Orokin船只（星球）', CURRENT_TIMESTAMP, 0),
    ('wiki:裂嘴尸鬼', 'wiki', '裂嘴尸鬼', '裂嘴尸鬼', CURRENT_TIMESTAMP, 0),
    ('wiki:裂罅破解器', 'wiki', '裂罅破解器', '裂罅破解器', CURRENT_TIMESTAMP, 0),
    ('wiki:裂罅碎块', 'wiki', '裂罅碎块', '裂罅碎块', CURRENT_TIMESTAMP, 0),
    ('wiki:裂隙位面', 'wiki', '裂隙位面', '裂隙位面', CURRENT_TIMESTAMP, 0),
    ('wiki:装饰/轨道飞行器装饰', 'wiki', '装饰/轨道飞行器装饰', '装饰/轨道飞行器装饰', CURRENT_TIMESTAMP, 0),
    ('wiki:装饰/道场装饰', 'wiki', '装饰/道场装饰', '装饰/道场装饰', CURRENT_TIMESTAMP, 0),
    ('wiki:西亚什', 'wiki', '西亚什', '西亚什', CURRENT_TIMESTAMP, 0),
    ('wiki:西伯利亚冰锤', 'wiki', '西伯利亚冰锤', '西伯利亚冰锤', CURRENT_TIMESTAMP, 0),
    ('wiki:西伯利亚冰锤灵化之源', 'wiki', '西伯利亚冰锤灵化之源', '西伯利亚冰锤灵化之源', CURRENT_TIMESTAMP, 0),
    ('wiki:西格玛&南极座', 'wiki', '西格玛&南极座', '西格玛&南极座', CURRENT_TIMESTAMP, 0),
    ('wiki:西诺斯', 'wiki', '西诺斯', '西诺斯', CURRENT_TIMESTAMP, 0),
    ('wiki:西诺斯Prime', 'wiki', '西诺斯Prime', '西诺斯Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:见习仲裁者左巴', 'wiki', '见习仲裁者左巴', '见习仲裁者左巴', CURRENT_TIMESTAMP, 0),
    ('wiki:视差瞄具', 'wiki', '视差瞄具', '视差瞄具', CURRENT_TIMESTAMP, 0),
    ('wiki:角力拳套', 'wiki', '角力拳套', '角力拳套', CURRENT_TIMESTAMP, 0),
    ('wiki:角斗士猛突', 'wiki', '角斗士猛突', '角斗士猛突', CURRENT_TIMESTAMP, 0),
    ('wiki:解剖圣所（原声带）', 'wiki', '解剖圣所（原声带）', '解剖圣所（原声带）', CURRENT_TIMESTAMP, 0),
    ('wiki:解开束缚', 'wiki', '解开束缚', '解开束缚', CURRENT_TIMESTAMP, 0),
    ('wiki:言录使', 'wiki', '言录使', '言录使', CURRENT_TIMESTAMP, 0),
    ('wiki:言录使/语录', 'wiki', '言录使/语录', '言录使/语录', CURRENT_TIMESTAMP, 0),
    ('wiki:警报', 'wiki', '警报', '警报', CURRENT_TIMESTAMP, 0),
    ('wiki:认知&冲击', 'wiki', '认知&冲击', '认知&冲击', CURRENT_TIMESTAMP, 0),
    ('wiki:试炼', 'wiki', '试炼', '试炼', CURRENT_TIMESTAMP, 0),
    ('wiki:诡异之暗', 'wiki', '诡异之暗', '诡异之暗', CURRENT_TIMESTAMP, 0),
    ('wiki:诡文枭主', 'wiki', '诡文枭主', '诡文枭主', CURRENT_TIMESTAMP, 0),
    ('wiki:诡计之刃', 'wiki', '诡计之刃', '诡计之刃', CURRENT_TIMESTAMP, 0),
    ('wiki:诡计之刃船员', 'wiki', '诡计之刃船员', '诡计之刃船员', CURRENT_TIMESTAMP, 0),
    ('wiki:诸葛连弩', 'wiki', '诸葛连弩', '诸葛连弩', CURRENT_TIMESTAMP, 0),
    ('wiki:诸葛连弩Prime', 'wiki', '诸葛连弩Prime', '诸葛连弩Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:谍影登陆舰', 'wiki', '谍影登陆舰', '谍影登陆舰', CURRENT_TIMESTAMP, 0),
    ('wiki:谷神星', 'wiki', '谷神星', '谷神星', CURRENT_TIMESTAMP, 0),
    ('wiki:货运线', 'wiki', '货运线', '货运线', CURRENT_TIMESTAMP, 0),
    ('wiki:贴纸芯片', 'wiki', '贴纸芯片', '贴纸芯片', CURRENT_TIMESTAMP, 0),
    ('wiki:资料库', 'wiki', '资料库', '资料库', CURRENT_TIMESTAMP, 0),
    ('wiki:资源储藏舱', 'wiki', '资源储藏舱', '资源储藏舱', CURRENT_TIMESTAMP, 0),
    ('wiki:资源掉落几率加成', 'wiki', '资源掉落几率加成', '资源掉落几率加成', CURRENT_TIMESTAMP, 0),
    ('wiki:资源数量加成', 'wiki', '资源数量加成', '资源数量加成', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能', 'wiki', '赋能', '赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能萃聚器', 'wiki', '赋能萃聚器', '赋能萃聚器', CURRENT_TIMESTAMP, 0),
    ('wiki:赏金', 'wiki', '赏金', '赏金', CURRENT_TIMESTAMP, 0),
    ('wiki:赘骨', 'wiki', '赘骨', '赘骨', CURRENT_TIMESTAMP, 0),
    ('wiki:赛德娜', 'wiki', '赛德娜', '赛德娜', CURRENT_TIMESTAMP, 0),
    ('wiki:赤之汤', 'wiki', '赤之汤', '赤之汤', CURRENT_TIMESTAMP, 0),
    ('wiki:赤毒（变体）', 'wiki', '赤毒（变体）', '赤毒（变体）', CURRENT_TIMESTAMP, 0),
    ('wiki:赤毒北海巨妖', 'wiki', '赤毒北海巨妖', '赤毒北海巨妖', CURRENT_TIMESTAMP, 0),
    ('wiki:赤毒夸塔克', 'wiki', '赤毒夸塔克', '赤毒夸塔克', CURRENT_TIMESTAMP, 0),
    ('wiki:赤毒寇恩热能枪', 'wiki', '赤毒寇恩热能枪', '赤毒寇恩热能枪', CURRENT_TIMESTAMP, 0),
    ('wiki:赤毒小丑', 'wiki', '赤毒小丑', '赤毒小丑', CURRENT_TIMESTAMP, 0),
    ('wiki:赤毒尸鬼电锯', 'wiki', '赤毒尸鬼电锯', '赤毒尸鬼电锯', CURRENT_TIMESTAMP, 0),
    ('wiki:赤毒希尔德', 'wiki', '赤毒希尔德', '赤毒希尔德', CURRENT_TIMESTAMP, 0),
    ('wiki:赤毒幼体', 'wiki', '赤毒幼体', '赤毒幼体', CURRENT_TIMESTAMP, 0),
    ('wiki:赤毒怒雷', 'wiki', '赤毒怒雷', '赤毒怒雷', CURRENT_TIMESTAMP, 0),
    ('wiki:赤毒沙皇', 'wiki', '赤毒沙皇', '赤毒沙皇', CURRENT_TIMESTAMP, 0),
    ('wiki:赤毒洪潮', 'wiki', '赤毒洪潮', '赤毒洪潮', CURRENT_TIMESTAMP, 0),
    ('wiki:赤毒海克', 'wiki', '赤毒海克', '赤毒海克', CURRENT_TIMESTAMP, 0),
    ('wiki:赤毒玄骸', 'wiki', '赤毒玄骸', '赤毒玄骸', CURRENT_TIMESTAMP, 0),
    ('wiki:赤毒葛拉特勒', 'wiki', '赤毒葛拉特勒', '赤毒葛拉特勒', CURRENT_TIMESTAMP, 0),
    ('wiki:赤毒虹吸器', 'wiki', '赤毒虹吸器', '赤毒虹吸器', CURRENT_TIMESTAMP, 0),
    ('wiki:赤毒要塞', 'wiki', '赤毒要塞', '赤毒要塞', CURRENT_TIMESTAMP, 0),
    ('wiki:赤毒轻型艇', 'wiki', '赤毒轻型艇', '赤毒轻型艇', CURRENT_TIMESTAMP, 0),
    ('wiki:赤毒邪眼', 'wiki', '赤毒邪眼', '赤毒邪眼', CURRENT_TIMESTAMP, 0),
    ('wiki:赤毒食人女魔', 'wiki', '赤毒食人女魔', '赤毒食人女魔', CURRENT_TIMESTAMP, 0),
    ('wiki:赤毒龙骑兵', 'wiki', '赤毒龙骑兵', '赤毒龙骑兵', CURRENT_TIMESTAMP, 0),
    ('wiki:赤炎流星', 'wiki', '赤炎流星', '赤炎流星', CURRENT_TIMESTAMP, 0),
    ('wiki:赤红狂舞', 'wiki', '赤红狂舞', '赤红狂舞', CURRENT_TIMESTAMP, 0),
    ('wiki:赤阳&幽月', 'wiki', '赤阳&幽月', '赤阳&幽月', CURRENT_TIMESTAMP, 0),
    ('wiki:赤风', 'wiki', '赤风', '赤风', CURRENT_TIMESTAMP, 0),
    ('wiki:赫利俄光锤', 'wiki', '赫利俄光锤', '赫利俄光锤', CURRENT_TIMESTAMP, 0),
    ('wiki:赫利俄斯', 'wiki', '赫利俄斯', '赫利俄斯', CURRENT_TIMESTAMP, 0),
    ('wiki:赫利俄斯 Prime', 'wiki', '赫利俄斯 Prime', '赫利俄斯 Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:赫利俄斯Prime', 'wiki', '赫利俄斯Prime', '赫利俄斯Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:赫尔斯壮', 'wiki', '赫尔斯壮', '赫尔斯壮', CURRENT_TIMESTAMP, 0),
    ('wiki:超宏防护', 'wiki', '超宏防护', '超宏防护', CURRENT_TIMESTAMP, 0),
    ('wiki:超级弹跳', 'wiki', '超级弹跳', '超级弹跳', CURRENT_TIMESTAMP, 0),
    ('wiki:超级通量', 'wiki', '超级通量', '超级通量', CURRENT_TIMESTAMP, 0),
    ('wiki:跃动冲击', 'wiki', '跃动冲击', '跃动冲击', CURRENT_TIMESTAMP, 0),
    ('wiki:跨平台存档', 'wiki', '跨平台存档', '跨平台存档', CURRENT_TIMESTAMP, 0),
    ('wiki:跨平台游玩', 'wiki', '跨平台游玩', '跨平台游玩', CURRENT_TIMESTAMP, 0),
    ('wiki:路径点', 'wiki', '路径点', '路径点', CURRENT_TIMESTAMP, 0),
    ('wiki:路西尼娅', 'wiki', '路西尼娅', '路西尼娅', CURRENT_TIMESTAMP, 0),
    ('wiki:蹒跚断肢', 'wiki', '蹒跚断肢', '蹒跚断肢', CURRENT_TIMESTAMP, 0),
    ('wiki:身心和弦琴', 'wiki', '身心和弦琴', '身心和弦琴', CURRENT_TIMESTAMP, 0),
    ('wiki:轨道飞行器', 'wiki', '轨道飞行器', '轨道飞行器', CURRENT_TIMESTAMP, 0),
    ('wiki:轮次', 'wiki', '轮次', '轮次', CURRENT_TIMESTAMP, 0),
    ('wiki:轻型艇飞行员', 'wiki', '轻型艇飞行员', '轻型艇飞行员', CURRENT_TIMESTAMP, 0),
    ('wiki:辐光弩炮', 'wiki', '辐光弩炮', '辐光弩炮', CURRENT_TIMESTAMP, 0),
    ('wiki:辐光弩炮/大气层模式', 'wiki', '辐光弩炮/大气层模式', '辐光弩炮/大气层模式', CURRENT_TIMESTAMP, 0),
    ('wiki:辐射伤害', 'wiki', '伤害 2.0/辐射伤害', '辐射伤害', CURRENT_TIMESTAMP, 0),
    ('wiki:达克拉Prime', 'wiki', '达克拉Prime', '达克拉Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:达克洛', 'wiki', '达克洛', '达克洛', CURRENT_TIMESTAMP, 0),
    ('wiki:迅发电浆炮', 'wiki', '迅发电浆炮', '迅发电浆炮', CURRENT_TIMESTAMP, 0),
    ('wiki:迅发电浆炮Prime', 'wiki', '迅发电浆炮Prime', '迅发电浆炮Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:迅敏动量', 'wiki', '迅敏动量', '迅敏动量', CURRENT_TIMESTAMP, 0),
    ('wiki:过热', 'wiki', '过热', '过热', CURRENT_TIMESTAMP, 0),
    ('wiki:近战', 'wiki', '近战', '近战', CURRENT_TIMESTAMP, 0),
    ('wiki:近战 2.0', 'wiki', '近战 2.0', '近战 2.0', CURRENT_TIMESTAMP, 0),
    ('wiki:近战连击', 'wiki', '近战连击', '近战连击', CURRENT_TIMESTAMP, 0),
    ('wiki:远古剧毒者', 'wiki', '远古剧毒者', '远古剧毒者', CURRENT_TIMESTAMP, 0),
    ('wiki:远古治愈者', 'wiki', '远古治愈者', '远古治愈者', CURRENT_TIMESTAMP, 0),
    ('wiki:连杀', 'wiki', '连杀', '连杀', CURRENT_TIMESTAMP, 0),
    ('wiki:迦伦提恩', 'wiki', '迦伦提恩', '迦伦提恩', CURRENT_TIMESTAMP, 0),
    ('wiki:迦伦提恩Prime', 'wiki', '迦伦提恩Prime', '迦伦提恩Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:迪斯克支架', 'wiki', '迪斯克支架', '迪斯克支架', CURRENT_TIMESTAMP, 0),
    ('wiki:迪瑟斯抗原', 'wiki', '迪瑟斯抗原', '迪瑟斯抗原', CURRENT_TIMESTAMP, 0),
    ('wiki:迷惑', 'wiki', '迷惑', '迷惑', CURRENT_TIMESTAMP, 0),
    ('wiki:追击', 'wiki', '追击', '追击', CURRENT_TIMESTAMP, 0),
    ('wiki:追踪安格斯壮', 'wiki', '追踪安格斯壮', '追踪安格斯壮', CURRENT_TIMESTAMP, 0),
    ('wiki:送葬者', 'wiki', '送葬者', '送葬者', CURRENT_TIMESTAMP, 0),
    ('wiki:逆进恐鸟', 'wiki', '逆进恐鸟', '逆进恐鸟', CURRENT_TIMESTAMP, 0),
    ('wiki:选项', 'wiki', '选项', '选项', CURRENT_TIMESTAMP, 0),
    ('wiki:透出游戏', 'wiki', '透出游戏', '透出游戏', CURRENT_TIMESTAMP, 0),
    ('wiki:逐枭', 'wiki', '逐枭', '逐枭', CURRENT_TIMESTAMP, 0),
    ('wiki:通卡拐刃', 'wiki', '通卡拐刃', '通卡拐刃', CURRENT_TIMESTAMP, 0),
    ('wiki:通报者', 'wiki', '通报者', '通报者', CURRENT_TIMESTAMP, 0),
    ('wiki:通晓霰弹枪', 'wiki', '通晓霰弹枪', '通晓霰弹枪', CURRENT_TIMESTAMP, 0),
    ('wiki:通量步枪', 'wiki', '通量步枪', '通量步枪', CURRENT_TIMESTAMP, 0),
    ('wiki:通风小子', 'wiki', '通风小子', '通风小子', CURRENT_TIMESTAMP, 0),
    ('wiki:通风鼠护甲组合包', 'wiki', '通风鼠护甲组合包', '通风鼠护甲组合包', CURRENT_TIMESTAMP, 0),
    ('wiki:速力', 'wiki', '速力', '速力', CURRENT_TIMESTAMP, 0),
    ('wiki:速度窜升', 'wiki', '速度窜升', '速度窜升', CURRENT_TIMESTAMP, 0),
    ('wiki:速火', 'wiki', '速火', '速火', CURRENT_TIMESTAMP, 0),
    ('wiki:速针', 'wiki', '速针', '速针', CURRENT_TIMESTAMP, 0),
    ('wiki:遂心', 'wiki', '遂心', '遂心', CURRENT_TIMESTAMP, 0),
    ('wiki:遗忘之厅', 'wiki', '遗忘之厅', '遗忘之厅', CURRENT_TIMESTAMP, 0),
    ('wiki:遗迹大厅', 'wiki', '遗迹大厅', '遗迹大厅', CURRENT_TIMESTAMP, 0),
    ('wiki:邪恶蓄力', 'wiki', '邪恶蓄力', '邪恶蓄力', CURRENT_TIMESTAMP, 0),
    ('wiki:配备', 'wiki', '配备', '配备', CURRENT_TIMESTAMP, 0),
    ('wiki:采矿', 'wiki', '采矿', '采矿', CURRENT_TIMESTAMP, 0),
    ('wiki:采集机', 'wiki', '采集机', '采集机', CURRENT_TIMESTAMP, 0),
    ('wiki:里昂', 'wiki', '里昂', '里昂', CURRENT_TIMESTAMP, 0),
    ('wiki:重击巨锤', 'wiki', '重击巨锤', '重击巨锤', CURRENT_TIMESTAMP, 0),
    ('wiki:重击巨锤Prime', 'wiki', '重击巨锤Prime', '重击巨锤Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:重力奇点拟成枪', 'wiki', '重力奇点拟成枪', '重力奇点拟成枪', CURRENT_TIMESTAMP, 0),
    ('wiki:重力磁抵器', 'wiki', '重力磁抵器', '重力磁抵器', CURRENT_TIMESTAMP, 0),
    ('wiki:重拳', 'wiki', '重拳', '重拳', CURRENT_TIMESTAMP, 0),
    ('wiki:重生Prime', 'wiki', '重生Prime', '重生Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:重装巨兽', 'wiki', '重装巨兽', '重装巨兽', CURRENT_TIMESTAMP, 0),
    ('wiki:野火充能', 'wiki', '野火充能', '野火充能', CURRENT_TIMESTAMP, 0),
    ('wiki:野火充能Prime', 'wiki', '野火充能Prime', '野火充能Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:野猪', 'wiki', '野猪', '野猪', CURRENT_TIMESTAMP, 0),
    ('wiki:野猪Prime', 'wiki', '野猪Prime', '野猪Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:野猪灵化之源', 'wiki', '野猪灵化之源', '野猪灵化之源', CURRENT_TIMESTAMP, 0),
    ('wiki:野马灵化之源', 'wiki', '野马灵化之源', '野马灵化之源', CURRENT_TIMESTAMP, 0),
    ('wiki:量子切割器', 'wiki', '量子切割器', '量子切割器', CURRENT_TIMESTAMP, 0),
    ('wiki:量子切割器破坏者', 'wiki', '量子切割器破坏者', '量子切割器破坏者', CURRENT_TIMESTAMP, 0),
    ('wiki:量子切割器突击队员', 'wiki', '量子切割器突击队员', '量子切割器突击队员', CURRENT_TIMESTAMP, 0),
    ('wiki:金属纤维', 'wiki', '金属纤维', '金属纤维', CURRENT_TIMESTAMP, 0),
    ('wiki:金工火枪', 'wiki', '金工火枪', '金工火枪', CURRENT_TIMESTAMP, 0),
    ('wiki:金工火神', 'wiki', '金工火神', '金工火神', CURRENT_TIMESTAMP, 0),
    ('wiki:金工火神亡魂', 'wiki', '金工火神亡魂', '金工火神亡魂', CURRENT_TIMESTAMP, 0),
    ('wiki:金工火舌', 'wiki', '金工火舌', '金工火舌', CURRENT_TIMESTAMP, 0),
    ('wiki:金星', 'wiki', '金星', '金星', CURRENT_TIMESTAMP, 0),
    ('wiki:金星比邻星域', 'wiki', '金星比邻星域', '金星比邻星域', CURRENT_TIMESTAMP, 0),
    ('wiki:金璃剑', 'wiki', '金璃剑', '金璃剑', CURRENT_TIMESTAMP, 0),
    ('wiki:金辉', 'wiki', '金辉', '金辉', CURRENT_TIMESTAMP, 0),
    ('wiki:金辉合金', 'wiki', '金辉合金', '金辉合金', CURRENT_TIMESTAMP, 0),
    ('wiki:钢刃步枪', 'wiki', '钢刃步枪', '钢刃步枪', CURRENT_TIMESTAMP, 0),
    ('wiki:钢铁之路', 'wiki', '钢铁之路', '钢铁之路', CURRENT_TIMESTAMP, 0),
    ('wiki:钢铁地平线', 'wiki', '钢铁地平线', '钢铁地平线', CURRENT_TIMESTAMP, 0),
    ('wiki:钢铁守望', 'wiki', '钢铁守望', '钢铁守望', CURRENT_TIMESTAMP, 0),
    ('wiki:钢铁防线', 'wiki', '钢铁防线', '钢铁防线', CURRENT_TIMESTAMP, 0),
    ('wiki:钢铁防线竞技场', 'wiki', '钢铁防线竞技场', '钢铁防线竞技场', CURRENT_TIMESTAMP, 0),
    ('wiki:钩铳', 'wiki', '钩铳', '钩铳', CURRENT_TIMESTAMP, 0),
    ('wiki:钻孔尸鬼', 'wiki', '钻孔尸鬼', '钻孔尸鬼', CURRENT_TIMESTAMP, 0),
    ('wiki:铁嫁', 'wiki', '铁嫁', '铁嫁', CURRENT_TIMESTAMP, 0),
    ('wiki:铁晶磁轨炮', 'wiki', '铁晶磁轨炮', '铁晶磁轨炮', CURRENT_TIMESTAMP, 0),
    ('wiki:铁甲冲锋', 'wiki', '铁甲冲锋', '铁甲冲锋', CURRENT_TIMESTAMP, 0),
    ('wiki:铁甲利爪', 'wiki', '铁甲利爪', '铁甲利爪', CURRENT_TIMESTAMP, 0),
    ('wiki:铁甲狐帕菲拉', 'wiki', '铁甲狐帕菲拉', '铁甲狐帕菲拉', CURRENT_TIMESTAMP, 0),
    ('wiki:铁质装甲', 'wiki', '铁质装甲', '铁质装甲', CURRENT_TIMESTAMP, 0),
    ('wiki:铁钩手甲', 'wiki', '铁钩手甲', '铁钩手甲', CURRENT_TIMESTAMP, 0),
    ('wiki:铁钩手甲Prime', 'wiki', '铁钩手甲Prime', '铁钩手甲Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:铸造厂', 'wiki', '铸造厂', '铸造厂', CURRENT_TIMESTAMP, 0),
    ('wiki:链接纤维', 'wiki', '链接纤维', '链接纤维', CURRENT_TIMESTAMP, 0),
    ('wiki:锋月双斧', 'wiki', '锋月双斧', '锋月双斧', CURRENT_TIMESTAMP, 0),
    ('wiki:锐卡斯', 'wiki', '锐卡斯', '锐卡斯', CURRENT_TIMESTAMP, 0),
    ('wiki:锐铁', 'wiki', '锐铁', '锐铁', CURRENT_TIMESTAMP, 0),
    ('wiki:锡斯特灵化之源', 'wiki', '锡斯特灵化之源', '锡斯特灵化之源', CURRENT_TIMESTAMP, 0),
    ('wiki:镜像利爪', 'wiki', '镜像利爪', '镜像利爪', CURRENT_TIMESTAMP, 0),
    ('wiki:镜像型库娃', 'wiki', '镜像型库娃', '镜像型库娃', CURRENT_TIMESTAMP, 0),
    ('wiki:长鞭利爪', 'wiki', '长鞭利爪', '长鞭利爪', CURRENT_TIMESTAMP, 0),
    ('wiki:长鞭利爪（武器）', 'wiki', '长鞭利爪（武器）', '长鞭利爪（武器）', CURRENT_TIMESTAMP, 0),
    ('wiki:长鞭利爪Prime', 'wiki', '长鞭利爪Prime', '长鞭利爪Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:闪劫', 'wiki', '闪劫', '闪劫', CURRENT_TIMESTAMP, 0),
    ('wiki:闪劫Prime', 'wiki', '闪劫Prime', '闪劫Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:闪烁体', 'wiki', '闪烁体', '闪烁体', CURRENT_TIMESTAMP, 0),
    ('wiki:闪瞬', 'wiki', '闪瞬', '闪瞬', CURRENT_TIMESTAMP, 0),
    ('wiki:闪耀助燃', 'wiki', '闪耀助燃', '闪耀助燃', CURRENT_TIMESTAMP, 0),
    ('wiki:闭合激效', 'wiki', '闭合激效', '闭合激效', CURRENT_TIMESTAMP, 0),
    ('wiki:间谍', 'wiki', '间谍', '间谍', CURRENT_TIMESTAMP, 0),
    ('wiki:间谍 2.0/活动MOD奖励列表', 'wiki', '间谍 2.0/活动MOD奖励列表', '间谍 2.0/活动MOD奖励列表', CURRENT_TIMESTAMP, 0),
    ('wiki:阋神星', 'wiki', '阋神星', '阋神星', CURRENT_TIMESTAMP, 0),
    ('wiki:防御', 'wiki', '防御', '防御', CURRENT_TIMESTAMP, 0),
    ('wiki:防护利爪', 'wiki', '防护利爪', '防护利爪', CURRENT_TIMESTAMP, 0),
    ('wiki:防护型库狛', 'wiki', '防护型库狛', '防护型库狛', CURRENT_TIMESTAMP, 0),
    ('wiki:阳极电池', 'wiki', '阳极电池', '阳极电池', CURRENT_TIMESTAMP, 0),
    ('wiki:阴影', 'wiki', '阴影', '阴影', CURRENT_TIMESTAMP, 0),
    ('wiki:阴影Prime', 'wiki', '阴影Prime', '阴影Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:阿卡塔', 'wiki', '阿卡塔', '阿卡塔', CURRENT_TIMESTAMP, 0),
    ('wiki:阿尔布雷希特的实验室', 'wiki', '阿尔布雷希特的实验室', '阿尔布雷希特的实验室', CURRENT_TIMESTAMP, 0),
    ('wiki:阿米尔', 'wiki', '阿米尔', '阿米尔', CURRENT_TIMESTAMP, 0),
    ('wiki:阿耶檀识宝物', 'wiki', '阿耶檀识宝物', '阿耶檀识宝物', CURRENT_TIMESTAMP, 0),
    ('wiki:阿耶精华', 'wiki', '阿耶精华', '阿耶精华', CURRENT_TIMESTAMP, 0),
    ('wiki:陀螺仪', 'wiki', '陀螺仪', '陀螺仪', CURRENT_TIMESTAMP, 0),
    ('wiki:附肢寄生者', 'wiki', '附肢寄生者', '附肢寄生者', CURRENT_TIMESTAMP, 0),
    ('wiki:降灵追猎者', 'wiki', '降灵追猎者', '降灵追猎者', CURRENT_TIMESTAMP, 0),
    ('wiki:降灵追猎者Prime', 'wiki', '降灵追猎者Prime', '降灵追猎者Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:除役尸鬼', 'wiki', '除役尸鬼', '除役尸鬼', CURRENT_TIMESTAMP, 0),
    ('wiki:陨蜓Prime', 'wiki', '陨蜓Prime', '陨蜓Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:陶瓷匕首', 'wiki', '陶瓷匕首', '陶瓷匕首', CURRENT_TIMESTAMP, 0),
    ('wiki:陷入疯狂', 'wiki', '陷入疯狂', '陷入疯狂', CURRENT_TIMESTAMP, 0),
    ('wiki:隆沌', 'wiki', '隆沌', '隆沌', CURRENT_TIMESTAMP, 0),
    ('wiki:隆沌/语录', 'wiki', '隆沌/语录', '隆沌/语录', CURRENT_TIMESTAMP, 0),
    ('wiki:隐疾虫', 'wiki', '隐疾虫', '隐疾虫', CURRENT_TIMESTAMP, 0),
    ('wiki:隔离库', 'wiki', '隔离库', '隔离库', CURRENT_TIMESTAMP, 0),
    ('wiki:障碍训练场', 'wiki', '障碍训练场', '障碍训练场', CURRENT_TIMESTAMP, 0),
    ('wiki:集团', 'wiki', '集团', '集团', CURRENT_TIMESTAMP, 0),
    ('wiki:集团勋章', 'wiki', '集团勋章', '集团勋章', CURRENT_TIMESTAMP, 0),
    ('wiki:雕像', 'wiki', '雕像', '雕像', CURRENT_TIMESTAMP, 0),
    ('wiki:雷克斯Prime', 'wiki', '雷克斯Prime', '雷克斯Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:雷克斯双枪Prime', 'wiki', '雷克斯双枪Prime', '雷克斯双枪Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:雷石祭', 'wiki', '雷石祭', '雷石祭', CURRENT_TIMESTAMP, 0),
    ('wiki:雷霆', 'wiki', '雷霆', '雷霆', CURRENT_TIMESTAMP, 0),
    ('wiki:雷霆Prime', 'wiki', '雷霆Prime', '雷霆Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:雷霆之下', 'wiki', '雷霆之下', '雷霆之下', CURRENT_TIMESTAMP, 0),
    ('wiki:雷鼓', 'wiki', '雷鼓', '雷鼓', CURRENT_TIMESTAMP, 0),
    ('wiki:震地共鸣', 'wiki', '震地共鸣', '震地共鸣', CURRENT_TIMESTAMP, 0),
    ('wiki:震撼冲拳', 'wiki', '震撼冲拳', '震撼冲拳', CURRENT_TIMESTAMP, 0),
    ('wiki:震波驱动器', 'wiki', '震波驱动器', '震波驱动器', CURRENT_TIMESTAMP, 0),
    ('wiki:震荡使', 'wiki', '震荡使', '震荡使', CURRENT_TIMESTAMP, 0),
    ('wiki:霍姆巴斯', 'wiki', '霍姆巴斯', '霍姆巴斯', CURRENT_TIMESTAMP, 0),
    ('wiki:霍姆巴斯/语录', 'wiki', '霍姆巴斯/语录', '霍姆巴斯/语录', CURRENT_TIMESTAMP, 0),
    ('wiki:霍瓦尼亚', 'wiki', '霍瓦尼亚', '霍瓦尼亚', CURRENT_TIMESTAMP, 0),
    ('wiki:霍瓦尼亚中央商场/奖励', 'wiki', '霍瓦尼亚中央商场/奖励', '霍瓦尼亚中央商场/奖励', CURRENT_TIMESTAMP, 0),
    ('wiki:霰弹枪弹药转换', 'wiki', '霰弹枪弹药转换', '霰弹枪弹药转换', CURRENT_TIMESTAMP, 0),
    ('wiki:霰弹枪弹药转换Prime', 'wiki', '霰弹枪弹药转换Prime', '霰弹枪弹药转换Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:静态力场', 'wiki', '静态力场', '静态力场', CURRENT_TIMESTAMP, 0),
    ('wiki:面纱比邻星域', 'wiki', '面纱比邻星域', '面纱比邻星域', CURRENT_TIMESTAMP, 0),
    ('wiki:鞭击奔跳者', 'wiki', '鞭击奔跳者', '鞭击奔跳者', CURRENT_TIMESTAMP, 0),
    ('wiki:预言者', 'wiki', '预言者', '预言者', CURRENT_TIMESTAMP, 0),
    ('wiki:颜料', 'wiki', '颜料', '颜料', CURRENT_TIMESTAMP, 0),
    ('wiki:颤火', 'wiki', '颤火', '颤火', CURRENT_TIMESTAMP, 0),
    ('wiki:风箱', 'wiki', '风箱', '风箱', CURRENT_TIMESTAMP, 0),
    ('wiki:风起云涌', 'wiki', '风起云涌', '风起云涌', CURRENT_TIMESTAMP, 0),
    ('wiki:风鸣', 'wiki', '风鸣', '风鸣', CURRENT_TIMESTAMP, 0),
    ('wiki:飞行员（敌人）', 'wiki', '飞行员（敌人）', '飞行员（敌人）', CURRENT_TIMESTAMP, 0),
    ('wiki:食人女魔', 'wiki', '食人女魔', '食人女魔', CURRENT_TIMESTAMP, 0),
    ('wiki:马利可', 'wiki', '马利可', '马利可', CURRENT_TIMESTAMP, 0),
    ('wiki:驯象钩刃', 'wiki', '驯象钩刃', '驯象钩刃', CURRENT_TIMESTAMP, 0),
    ('wiki:驱逐员', 'wiki', '驱逐员', '驱逐员', CURRENT_TIMESTAMP, 0),
    ('wiki:驱逐舰', 'wiki', '驱逐舰', '驱逐舰', CURRENT_TIMESTAMP, 0),
    ('wiki:驱魔之刃', 'wiki', '驱魔之刃', '驱魔之刃', CURRENT_TIMESTAMP, 0),
    ('wiki:骄傲', 'wiki', '骄傲', '骄傲', CURRENT_TIMESTAMP, 0),
    ('wiki:骇入', 'wiki', '骇入', '骇入', CURRENT_TIMESTAMP, 0),
    ('wiki:骨葬Prime', 'wiki', '骨葬Prime', '骨葬Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:高克斯塔飞行员', 'wiki', '高克斯塔飞行员', '高克斯塔飞行员', CURRENT_TIMESTAMP, 0),
    ('wiki:高射水弹(武器)', 'wiki', '高射水弹(武器)', '高射水弹(武器)', CURRENT_TIMESTAMP, 0),
    ('wiki:高炮战机', 'wiki', '高炮战机', '高炮战机', CURRENT_TIMESTAMP, 0),
    ('wiki:魅影', 'wiki', '魅影', '魅影', CURRENT_TIMESTAMP, 0),
    ('wiki:魅影（友方）', 'wiki', '魅影（友方）', '魅影（友方）', CURRENT_TIMESTAMP, 0),
    ('wiki:魅影军团', 'wiki', '魅影军团', '魅影军团', CURRENT_TIMESTAMP, 0),
    ('wiki:魅影残粒', 'wiki', '魅影残粒', '魅影残粒', CURRENT_TIMESTAMP, 0),
    ('wiki:魔胎之境', 'wiki', '魔胎之境', '魔胎之境', CURRENT_TIMESTAMP, 0),
    ('wiki:鱼油', 'wiki', '鱼油', '鱼油', CURRENT_TIMESTAMP, 0),
    ('wiki:鱼鳞', 'wiki', '鱼鳞', '鱼鳞', CURRENT_TIMESTAMP, 0),
    ('wiki:鲨客牙齿', 'wiki', '鲨客牙齿', '鲨客牙齿', CURRENT_TIMESTAMP, 0),
    ('wiki:鲮鲤剑', 'wiki', '鲮鲤剑', '鲮鲤剑', CURRENT_TIMESTAMP, 0),
    ('wiki:鲮鲤剑Prime', 'wiki', '鲮鲤剑Prime', '鲮鲤剑Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:鹤影舞坠', 'wiki', '鹤影舞坠', '鹤影舞坠', CURRENT_TIMESTAMP, 0),
    ('wiki:鹦鹉螺', 'wiki', '鹦鹉螺', '鹦鹉螺', CURRENT_TIMESTAMP, 0),
    ('wiki:鹦鹉螺Prime', 'wiki', '鹦鹉螺Prime', '鹦鹉螺Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:鹰掠战机', 'wiki', '鹰掠战机', '鹰掠战机', CURRENT_TIMESTAMP, 0),
    ('wiki:麻木', 'wiki', '麻木', '麻木', CURRENT_TIMESTAMP, 0),
    ('wiki:黄蜂螫刺', 'wiki', '黄蜂螫刺', '黄蜂螫刺', CURRENT_TIMESTAMP, 0),
    ('wiki:黑影追猎者', 'wiki', '黑影追猎者', '黑影追猎者', CURRENT_TIMESTAMP, 0),
    ('wiki:黑暗地带', 'wiki', '黑暗地带', '黑暗地带', CURRENT_TIMESTAMP, 0),
    ('wiki:黑暗地带冲突', 'wiki', '黑暗地带冲突', '黑暗地带冲突', CURRENT_TIMESTAMP, 0),
    ('wiki:黑鸦', 'wiki', '黑鸦', '黑鸦', CURRENT_TIMESTAMP, 0),
    ('wiki:黑鸦Prime', 'wiki', '黑鸦Prime', '黑鸦Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:黑鸦Prime/大气层模式', 'wiki', '黑鸦Prime/大气层模式', '黑鸦Prime/大气层模式', CURRENT_TIMESTAMP, 0),
    ('wiki:黑鸦/大气层模式', 'wiki', '黑鸦/大气层模式', '黑鸦/大气层模式', CURRENT_TIMESTAMP, 0),
    ('wiki:龙之侍刃', 'wiki', '龙之侍刃', '龙之侍刃', CURRENT_TIMESTAMP, 0),
    ('wiki:龙辰', 'wiki', '龙辰', '龙辰', CURRENT_TIMESTAMP, 0),
    ('wiki:龙辰Prime', 'wiki', '龙辰Prime', '龙辰Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:龙骑兵', 'wiki', '龙骑兵', '龙骑兵', CURRENT_TIMESTAMP, 0)
ON CONFLICT (record_key) DO NOTHING;

-- Warframe Market 未为该交易条目提供中文名。关联到已经发布的市场商品 slug。
INSERT INTO nnmbot.wf_community_alias (record_key, alias_name, target_name, updated_at, version)
SELECT 'alias:market:legendary_fusion_core:zh-hans', '传说核心', 'legendary_fusion_core', CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (
    SELECT 1 FROM nnmbot.wf_community_alias
    WHERE alias_name = '传说核心' AND target_name = 'legendary_fusion_core'
)
ON CONFLICT (record_key) DO NOTHING;

-- 灰机 Wiki 的鱼类目录。
-- 灰机 Warframe Wiki 捕鱼主条目及站内图标索引提供的正式页名和英文入口。
-- https://warframe.huijiwiki.com/wiki/捕鱼
-- https://warframe.huijiwiki.com/wiki/模块:Icon/data/override
-- 国服鱼名对照：https://warframe.huijiwiki.com/wiki/国服名称对照
INSERT INTO nnmbot.wf_community_term (record_key, term_group, english_text, chinese_text, updated_at, version) VALUES
    ('wiki:Amniophysi', 'wiki', '针刺长鳄', 'Amniophysi', CURRENT_TIMESTAMP, 0),
    ('wiki:Barbisteo', 'wiki', '倒刺蒂鳌', 'Barbisteo', CURRENT_TIMESTAMP, 0),
    ('wiki:Brickie', 'wiki', '砖瓦匠', 'Brickie', CURRENT_TIMESTAMP, 0),
    ('wiki:Charamote', 'wiki', '重筑虾', 'Charamote', CURRENT_TIMESTAMP, 0),
    ('wiki:Cryptosuctus', 'wiki', '墓沼隐龙', 'Cryptosuctus', CURRENT_TIMESTAMP, 0),
    ('wiki:Echowinder', 'wiki', '回声环绕者', 'Echowinder', CURRENT_TIMESTAMP, 0),
    ('wiki:Eye-Eye', 'wiki', '目-目', 'Eye-Eye', CURRENT_TIMESTAMP, 0),
    ('wiki:Flagellocanth', 'wiki', '须腔棘鱼', 'Flagellocanth', CURRENT_TIMESTAMP, 0),
    ('wiki:Kriller', 'wiki', '磷虾杀手', 'Kriller', CURRENT_TIMESTAMP, 0),
    ('wiki:Longwinder', 'wiki', '长型环绕者', 'Longwinder', CURRENT_TIMESTAMP, 0),
    ('wiki:Mirewinder', 'wiki', '污泥环绕者', 'Mirewinder', CURRENT_TIMESTAMP, 0),
    ('wiki:Recaster', 'wiki', '续播机', 'Recaster', CURRENT_TIMESTAMP, 0),
    ('wiki:Sapcaddy', 'wiki', '液集者', 'Sapcaddy', CURRENT_TIMESTAMP, 0),
    ('wiki:Scrubber', 'wiki', '洗涤者', 'Scrubber', CURRENT_TIMESTAMP, 0),
    ('wiki:Synathid', 'wiki', '海龙', 'Synathid', CURRENT_TIMESTAMP, 0),
    ('wiki:Tink', 'wiki', '修补机', 'Tink', CURRENT_TIMESTAMP, 0),
    ('wiki:Tromyzon', 'wiki', '多目鳗', 'Tromyzon', CURRENT_TIMESTAMP, 0),
    ('wiki:传感鱼', 'wiki', '海龙', '传感鱼', CURRENT_TIMESTAMP, 0),
    ('wiki:修补机', 'wiki', '修补机', '修补机', CURRENT_TIMESTAMP, 0),
    ('wiki:倒刺蒂鳌', 'wiki', '倒刺蒂鳌', '倒刺蒂鳌', CURRENT_TIMESTAMP, 0),
    ('wiki:创生鱼', 'wiki', '重筑虾', '创生鱼', CURRENT_TIMESTAMP, 0),
    ('wiki:回声环绕者', 'wiki', '回声环绕者', '回声环绕者', CURRENT_TIMESTAMP, 0),
    ('wiki:墓沼隐龙', 'wiki', '墓沼隐龙', '墓沼隐龙', CURRENT_TIMESTAMP, 0),
    ('wiki:多目鳗', 'wiki', '多目鳗', '多目鳗', CURRENT_TIMESTAMP, 0),
    ('wiki:污泥环绕者', 'wiki', '污泥环绕者', '污泥环绕者', CURRENT_TIMESTAMP, 0),
    ('wiki:洗涤者', 'wiki', '洗涤者', '洗涤者', CURRENT_TIMESTAMP, 0),
    ('wiki:海龙', 'wiki', '海龙', '海龙', CURRENT_TIMESTAMP, 0),
    ('wiki:液集者', 'wiki', '液集者', '液集者', CURRENT_TIMESTAMP, 0),
    ('wiki:目-目', 'wiki', '目-目', '目-目', CURRENT_TIMESTAMP, 0),
    ('wiki:砖瓦匠', 'wiki', '砖瓦匠', '砖瓦匠', CURRENT_TIMESTAMP, 0),
    ('wiki:磷虾杀手', 'wiki', '磷虾杀手', '磷虾杀手', CURRENT_TIMESTAMP, 0),
    ('wiki:续播机', 'wiki', '续播机', '续播机', CURRENT_TIMESTAMP, 0),
    ('wiki:触媒鱼', 'wiki', '多目鳗', '触媒鱼', CURRENT_TIMESTAMP, 0),
    ('wiki:重筑虾', 'wiki', '重筑虾', '重筑虾', CURRENT_TIMESTAMP, 0),
    ('wiki:针刺长鳄', 'wiki', '针刺长鳄', '针刺长鳄', CURRENT_TIMESTAMP, 0),
    ('wiki:长卷鱼', 'wiki', '长型环绕者', '长卷鱼', CURRENT_TIMESTAMP, 0),
    ('wiki:长型环绕者', 'wiki', '长型环绕者', '长型环绕者', CURRENT_TIMESTAMP, 0),
    ('wiki:须腔棘鱼', 'wiki', '须腔棘鱼', '须腔棘鱼', CURRENT_TIMESTAMP, 0)
ON CONFLICT (record_key) DO NOTHING;

-- 灰机 Wiki 的玩法目录。
-- 核对灰机 Warframe Wiki 的独立条目、主条目导航、英文名及站内重定向。
-- https://warframe.huijiwiki.com/wiki/捕鱼
-- https://warframe.huijiwiki.com/wiki/保育活动
-- https://warframe.huijiwiki.com/wiki/采矿
-- https://warframe.huijiwiki.com/wiki/衰退室
-- https://warframe.huijiwiki.com/wiki/对手
-- https://warframe.huijiwiki.com/wiki/炽蛇军
-- https://warframe.huijiwiki.com/wiki/力量汲取
INSERT INTO nnmbot.wf_community_term (record_key, term_group, english_text, chinese_text, updated_at, version) VALUES
    ('wiki:Albrecht''s Laboratories', 'wiki', '阿尔布雷希特的实验室', 'Albrecht''s Laboratories', CURRENT_TIMESTAMP, 0),
    ('wiki:Charc Eel', 'wiki', '查克鳗', 'Charc Eel', CURRENT_TIMESTAMP, 0),
    ('wiki:Chondricord', 'wiki', '骨锥琼鲷', 'Chondricord', CURRENT_TIMESTAMP, 0),
    ('wiki:Crewmen''s Boot', 'wiki', '船员的靴子', 'Crewmen''s Boot', CURRENT_TIMESTAMP, 0),
    ('wiki:Cryotic', 'wiki', '永冻晶矿', 'Cryotic', CURRENT_TIMESTAMP, 0),
    ('wiki:Cuthol', 'wiki', '克苏尔', 'Cuthol', CURRENT_TIMESTAMP, 0),
    ('wiki:Duroid', 'wiki', '韧铠灵鲷', 'Duroid', CURRENT_TIMESTAMP, 0),
    ('wiki:Glappid', 'wiki', '盖拉佩德', 'Glappid', CURRENT_TIMESTAMP, 0),
    ('wiki:Glutinox', 'wiki', '狍鸮胶蛳', 'Glutinox', CURRENT_TIMESTAMP, 0),
    ('wiki:Goopolla', 'wiki', '古泊拉', 'Goopolla', CURRENT_TIMESTAMP, 0),
    ('wiki:Goopolla Spleen', 'wiki', '古泊拉脾脏', 'Goopolla Spleen', CURRENT_TIMESTAMP, 0),
    ('wiki:Hemorrhage', 'wiki', '失血', 'Hemorrhage', CURRENT_TIMESTAMP, 0),
    ('wiki:Hesperon', 'wiki', '长庚矿石', 'Hesperon', CURRENT_TIMESTAMP, 0),
    ('wiki:Karkina', 'wiki', '卡其那', 'Karkina', CURRENT_TIMESTAMP, 0),
    ('wiki:Karkina Antenna', 'wiki', '卡其那触须', 'Karkina Antenna', CURRENT_TIMESTAMP, 0),
    ('wiki:Khut-Khut Venom Sac', 'wiki', '库特-库特毒囊', 'Khut-Khut Venom Sac', CURRENT_TIMESTAMP, 0),
    ('wiki:Kosma Outrider', 'wiki', '先驱战机', 'Kosma Outrider', CURRENT_TIMESTAMP, 0),
    ('wiki:Kymaeros', 'wiki', '高额异鳍', 'Kymaeros', CURRENT_TIMESTAMP, 0),
    ('wiki:Mawfish', 'wiki', '喉鱼', 'Mawfish', CURRENT_TIMESTAMP, 0),
    ('wiki:Mawfish Bones', 'wiki', '喉鱼骨骼', 'Mawfish Bones', CURRENT_TIMESTAMP, 0),
    ('wiki:Mortus Horn', 'wiki', '摩图斯角', 'Mortus Horn', CURRENT_TIMESTAMP, 0),
    ('wiki:Mortus Lungfish', 'wiki', '摩图斯肺鱼', 'Mortus Lungfish', CURRENT_TIMESTAMP, 0),
    ('wiki:Murkray', 'wiki', '阴暗鳐', 'Murkray', CURRENT_TIMESTAMP, 0),
    ('wiki:Myxostomata', 'wiki', '独角米索鳎', 'Myxostomata', CURRENT_TIMESTAMP, 0),
    ('wiki:Norg', 'wiki', '诺格', 'Norg', CURRENT_TIMESTAMP, 0),
    ('wiki:Ostimyr', 'wiki', '奥斯蒂剑鱼', 'Ostimyr', CURRENT_TIMESTAMP, 0),
    ('wiki:Plains Kuaka', 'wiki', '库阿卡', 'Plains Kuaka', CURRENT_TIMESTAMP, 0),
    ('wiki:Pustulent Cognitive Nodule', 'wiki', '脓疱感知结节', 'Pustulent Cognitive Nodule', CURRENT_TIMESTAMP, 0),
    ('wiki:Saturated Muscle Mass', 'wiki', '饱和肌肉块', 'Saturated Muscle Mass', CURRENT_TIMESTAMP, 0),
    ('wiki:Scaldra', 'wiki', '炽蛇军', 'Scaldra', CURRENT_TIMESTAMP, 0),
    ('wiki:Scaldra Screamer', 'wiki', '炽蛇军尖啸者', 'Scaldra Screamer', CURRENT_TIMESTAMP, 0),
    ('wiki:Sharrac', 'wiki', '鲨客', 'Sharrac', CURRENT_TIMESTAMP, 0),
    ('wiki:Sharrac Teeth', 'wiki', '鲨客牙齿', 'Sharrac Teeth', CURRENT_TIMESTAMP, 0),
    ('wiki:Spinal Core Section', 'wiki', '脊髓核心节', 'Spinal Core Section', CURRENT_TIMESTAMP, 0),
    ('wiki:Steel Essence', 'wiki', '钢铁精华', 'Steel Essence', CURRENT_TIMESTAMP, 0),
    ('wiki:Sunpoint Plasma Drill', 'wiki', '采矿', 'Sunpoint Plasma Drill', CURRENT_TIMESTAMP, 0),
    ('wiki:Symbilyst', 'wiki', '共生使', 'Symbilyst', CURRENT_TIMESTAMP, 0),
    ('wiki:Synthesis/Location', 'wiki', 'Synthesis/Location', 'Synthesis/Location', CURRENT_TIMESTAMP, 0),
    ('wiki:TAU星系序章', 'wiki', 'TAU星系序章', 'TAU星系序章', CURRENT_TIMESTAMP, 0),
    ('wiki:Techrot Babau', 'wiki', '科腐者疫胞', 'Techrot Babau', CURRENT_TIMESTAMP, 0),
    ('wiki:The Fragmented', 'wiki', '接肢', 'The Fragmented', CURRENT_TIMESTAMP, 0),
    ('wiki:Tralok', 'wiki', '塔洛', 'Tralok', CURRENT_TIMESTAMP, 0),
    ('wiki:Travoride', 'wiki', '铁镍矿', 'Travoride', CURRENT_TIMESTAMP, 0),
    ('wiki:Undazoa', 'wiki', '水螅履虫', 'Undazoa', CURRENT_TIMESTAMP, 0),
    ('wiki:Venerdo Alloy', 'wiki', '启明合金', 'Venerdo Alloy', CURRENT_TIMESTAMP, 0),
    ('wiki:Vitreospina', 'wiki', '璃化脊鳎', 'Vitreospina', CURRENT_TIMESTAMP, 0),
    ('wiki:Yogwun', 'wiki', '约格温', 'Yogwun', CURRENT_TIMESTAMP, 0),
    ('wiki:Yogwun Stomach', 'wiki', '约格温鱼胃', 'Yogwun Stomach', CURRENT_TIMESTAMP, 0),
    ('wiki:“混乱”残留物', 'wiki', '“混乱”残留物', '“混乱”残留物', CURRENT_TIMESTAMP, 0),
    ('wiki:“父亲”', 'wiki', '“父亲”', '“父亲”', CURRENT_TIMESTAMP, 0),
    ('wiki:低语者', 'wiki', '低语者', '低语者', CURRENT_TIMESTAMP, 0),
    ('wiki:先驱战机', 'wiki', '先驱战机', '先驱战机', CURRENT_TIMESTAMP, 0),
    ('wiki:克苏尔', 'wiki', '克苏尔', '克苏尔', CURRENT_TIMESTAMP, 0),
    ('wiki:兰佐鱼叉', 'wiki', '兰佐鱼叉', '兰佐鱼叉', CURRENT_TIMESTAMP, 0),
    ('wiki:共生使', 'wiki', '共生使', '共生使', CURRENT_TIMESTAMP, 0),
    ('wiki:力量汲取', 'wiki', '力量汲取', '力量汲取', CURRENT_TIMESTAMP, 0),
    ('wiki:卓越的夜灵核心转化蓝图', 'wiki', '卓越的夜灵核心转化蓝图', '卓越的夜灵核心转化蓝图', CURRENT_TIMESTAMP, 0),
    ('wiki:卡其那', 'wiki', '卡其那', '卡其那', CURRENT_TIMESTAMP, 0),
    ('wiki:原始狂怒', 'wiki', '原始狂怒', '原始狂怒', CURRENT_TIMESTAMP, 0),
    ('wiki:发酵鱼鳔', 'wiki', '发酵鱼鳔', '发酵鱼鳔', CURRENT_TIMESTAMP, 0),
    ('wiki:古泊拉', 'wiki', '古泊拉', '古泊拉', CURRENT_TIMESTAMP, 0),
    ('wiki:古泊拉脾脏', 'wiki', '古泊拉脾脏', '古泊拉脾脏', CURRENT_TIMESTAMP, 0),
    ('wiki:合一众执事', 'wiki', '合一众执事', '合一众执事', CURRENT_TIMESTAMP, 0),
    ('wiki:启明合金', 'wiki', '启明合金', '启明合金', CURRENT_TIMESTAMP, 0),
    ('wiki:喉鱼', 'wiki', '喉鱼', '喉鱼', CURRENT_TIMESTAMP, 0),
    ('wiki:团队弹药补给', 'wiki', '团队弹药补给', '团队弹药补给', CURRENT_TIMESTAMP, 0),
    ('wiki:团队补给消耗品', 'wiki', '团队补给消耗品', '团队补给消耗品', CURRENT_TIMESTAMP, 0),
    ('wiki:塔洛', 'wiki', '塔洛', '塔洛', CURRENT_TIMESTAMP, 0),
    ('wiki:填弹上膛', 'wiki', '填弹上膛', '填弹上膛', CURRENT_TIMESTAMP, 0),
    ('wiki:失血', 'wiki', '失血', '失血', CURRENT_TIMESTAMP, 0),
    ('wiki:奥斯蒂剑鱼', 'wiki', '奥斯蒂剑鱼', '奥斯蒂剑鱼', CURRENT_TIMESTAMP, 0),
    ('wiki:对战', 'wiki', '对战', '对战', CURRENT_TIMESTAMP, 0),
    ('wiki:对手', 'wiki', '对手', '对手', CURRENT_TIMESTAMP, 0),
    ('wiki:库特-库特', 'wiki', '库特-库特', '库特-库特', CURRENT_TIMESTAMP, 0),
    ('wiki:库狛蛋', 'wiki', '库狛蛋', '库狛蛋', CURRENT_TIMESTAMP, 0),
    ('wiki:库狛顿', 'wiki', '库狛顿', '库狛顿', CURRENT_TIMESTAMP, 0),
    ('wiki:库阿卡', 'wiki', '库阿卡', '库阿卡', CURRENT_TIMESTAMP, 0),
    ('wiki:弹头扩散', 'wiki', '弹头扩散', '弹头扩散', CURRENT_TIMESTAMP, 0),
    ('wiki:强固连结', 'wiki', '强固连结', '强固连结', CURRENT_TIMESTAMP, 0),
    ('wiki:强攻矩阵', 'wiki', '强攻矩阵', '强攻矩阵', CURRENT_TIMESTAMP, 0),
    ('wiki:恒稳枪杆', 'wiki', '恒稳枪杆', '恒稳枪杆', CURRENT_TIMESTAMP, 0),
    ('wiki:战位', 'wiki', '战位', '战位', CURRENT_TIMESTAMP, 0),
    ('wiki:执刑官猎杀', 'wiki', '执刑官猎杀', '执刑官猎杀', CURRENT_TIMESTAMP, 0),
    ('wiki:承载体', 'wiki', '承载体', '承载体', CURRENT_TIMESTAMP, 0),
    ('wiki:接肢', 'wiki', '接肢', '接肢', CURRENT_TIMESTAMP, 0),
    ('wiki:接肢宗主', 'wiki', '接肢', '接肢宗主', CURRENT_TIMESTAMP, 0),
    ('wiki:提松奈大师', 'wiki', '提松奈大师', '提松奈大师', CURRENT_TIMESTAMP, 0),
    ('wiki:摩图斯肺鱼', 'wiki', '摩图斯肺鱼', '摩图斯肺鱼', CURRENT_TIMESTAMP, 0),
    ('wiki:无所属派系', 'wiki', '无所属派系', '无所属派系', CURRENT_TIMESTAMP, 0),
    ('wiki:查克鳗', 'wiki', '查克鳗', '查克鳗', CURRENT_TIMESTAMP, 0),
    ('wiki:殁世机甲钢铁纤维', 'wiki', '殁世机甲钢铁纤维', '殁世机甲钢铁纤维', CURRENT_TIMESTAMP, 0),
    ('wiki:水螅履虫', 'wiki', '水螅履虫', '水螅履虫', CURRENT_TIMESTAMP, 0),
    ('wiki:深矿/奖励', 'wiki', '深矿/奖励', '深矿/奖励', CURRENT_TIMESTAMP, 0),
    ('wiki:混沌蛇主之恨', 'wiki', '混沌蛇主之恨', '混沌蛇主之恨', CURRENT_TIMESTAMP, 0),
    ('wiki:炽蛇军', 'wiki', '炽蛇军', '炽蛇军', CURRENT_TIMESTAMP, 0),
    ('wiki:炽蛇军尖啸者', 'wiki', '炽蛇军尖啸者', '炽蛇军尖啸者', CURRENT_TIMESTAMP, 0),
    ('wiki:狍鸮胶蛳', 'wiki', '狍鸮胶蛳', '狍鸮胶蛳', CURRENT_TIMESTAMP, 0),
    ('wiki:独角米索鳎', 'wiki', '独角米索鳎', '独角米索鳎', CURRENT_TIMESTAMP, 0),
    ('wiki:璃化脊鳎', 'wiki', '璃化脊鳎', '璃化脊鳎', CURRENT_TIMESTAMP, 0),
    ('wiki:生物过滤组织', 'wiki', '生物过滤组织', '生物过滤组织', CURRENT_TIMESTAMP, 0),
    ('wiki:电击项圈', 'wiki', '电击项圈', '电击项圈', CURRENT_TIMESTAMP, 0),
    ('wiki:盖拉佩德', 'wiki', '盖拉佩德', '盖拉佩德', CURRENT_TIMESTAMP, 0),
    ('wiki:研究/化学实验室分页', 'wiki', '研究/化学实验室分页', '研究/化学实验室分页', CURRENT_TIMESTAMP, 0),
    ('wiki:科腐者', 'wiki', '科腐者', '科腐者', CURRENT_TIMESTAMP, 0),
    ('wiki:科腐者主板', 'wiki', '科腐者主板', '科腐者主板', CURRENT_TIMESTAMP, 0),
    ('wiki:科腐者疫胞', 'wiki', '科腐者疫胞', '科腐者疫胞', CURRENT_TIMESTAMP, 0),
    ('wiki:精算蓄能', 'wiki', '精算蓄能', '精算蓄能', CURRENT_TIMESTAMP, 0),
    ('wiki:精粹萨莫石', 'wiki', '精粹萨莫石', '精粹萨莫石', CURRENT_TIMESTAMP, 0),
    ('wiki:约格温', 'wiki', '约格温', '约格温', CURRENT_TIMESTAMP, 0),
    ('wiki:组合MOD', 'wiki', '组合MOD', '组合MOD', CURRENT_TIMESTAMP, 0),
    ('wiki:绘影图', 'wiki', '绘影图', '绘影图', CURRENT_TIMESTAMP, 0),
    ('wiki:脊髓核心节', 'wiki', '脊髓核心节', '脊髓核心节', CURRENT_TIMESTAMP, 0),
    ('wiki:脓疱感知结节', 'wiki', '脓疱感知结节', '脓疱感知结节', CURRENT_TIMESTAMP, 0),
    ('wiki:船员的靴子', 'wiki', '船员的靴子', '船员的靴子', CURRENT_TIMESTAMP, 0),
    ('wiki:良性感染肿瘤', 'wiki', '良性感染肿瘤', '良性感染肿瘤', CURRENT_TIMESTAMP, 0),
    ('wiki:补给', 'wiki', '补给', '补给', CURRENT_TIMESTAMP, 0),
    ('wiki:衰退室', 'wiki', '衰退室', '衰退室', CURRENT_TIMESTAMP, 0),
    ('wiki:解剖圣所/奖励', 'wiki', '解剖圣所/奖励', '解剖圣所/奖励', CURRENT_TIMESTAMP, 0),
    ('wiki:诺格', 'wiki', '诺格', '诺格', CURRENT_TIMESTAMP, 0),
    ('wiki:诺格鱼脑', 'wiki', '诺格鱼脑', '诺格鱼脑', CURRENT_TIMESTAMP, 0),
    ('wiki:转换', 'wiki', '转换', '转换', CURRENT_TIMESTAMP, 0),
    ('wiki:释放', 'wiki', '释放', '释放', CURRENT_TIMESTAMP, 0),
    ('wiki:钢铁精华', 'wiki', '钢铁精华', '钢铁精华', CURRENT_TIMESTAMP, 0),
    ('wiki:铁镍矿', 'wiki', '铁镍矿', '铁镍矿', CURRENT_TIMESTAMP, 0),
    ('wiki:长庚矿石', 'wiki', '长庚矿石', '长庚矿石', CURRENT_TIMESTAMP, 0),
    ('wiki:阳点等离子钻头', 'wiki', '采矿', '阳点等离子钻头', CURRENT_TIMESTAMP, 0),
    ('wiki:阴暗鳐', 'wiki', '阴暗鳐', '阴暗鳐', CURRENT_TIMESTAMP, 0),
    ('wiki:阿耶檀识星星', 'wiki', '阿耶檀识星星', '阿耶檀识星星', CURRENT_TIMESTAMP, 0),
    ('wiki:集团商品', 'wiki', '集团商品', '集团商品', CURRENT_TIMESTAMP, 0),
    ('wiki:韧铠灵鲷', 'wiki', '韧铠灵鲷', '韧铠灵鲷', CURRENT_TIMESTAMP, 0),
    ('wiki:颅骨前侧部分', 'wiki', '颅骨前侧部分', '颅骨前侧部分', CURRENT_TIMESTAMP, 0),
    ('wiki:饱和肌肉块', 'wiki', '饱和肌肉块', '饱和肌肉块', CURRENT_TIMESTAMP, 0),
    ('wiki:骨锥琼鲷', 'wiki', '骨锥琼鲷', '骨锥琼鲷', CURRENT_TIMESTAMP, 0),
    ('wiki:高额异鳍', 'wiki', '高额异鳍', '高额异鳍', CURRENT_TIMESTAMP, 0),
    ('wiki:魔导封锁', 'wiki', '魔导封锁', '魔导封锁', CURRENT_TIMESTAMP, 0),
    ('wiki:魔胎之境/奖励', 'wiki', '魔胎之境/奖励', '魔胎之境/奖励', CURRENT_TIMESTAMP, 0),
    ('wiki:鲨客', 'wiki', '鲨客', '鲨客', CURRENT_TIMESTAMP, 0),
    ('wiki:鸟三', 'wiki', '鸟三', '鸟三', CURRENT_TIMESTAMP, 0)
ON CONFLICT (record_key) DO NOTHING;

-- 灰机 Wiki 的游戏机制、地点与查询别名。
-- 游戏机制、任务、地点、装备页面以及指向受管 Wiki 页面或章节的查询别名。
-- 灰机游戏机制与任务导航、当前公开网页索引及已有的页面归档交叉核对。
-- https://warframe.huijiwiki.com/wiki/分类:游戏机制
-- https://warframe.huijiwiki.com/wiki/任务
-- https://warframe.huijiwiki.com/wiki/交易系统
-- https://warframe.huijiwiki.com/wiki/近战
-- https://warframe.huijiwiki.com/wiki/殁世机甲
-- https://warframe.huijiwiki.com/wiki/开放地形
-- https://warframe.huijiwiki.com/wiki/航道星舰/军备
-- https://warframe.huijiwiki.com/wiki/霍瓦尼亚中央商场
INSERT INTO nnmbot.wf_community_term (record_key, term_group, english_text, chinese_text, updated_at, version) VALUES
    ('wiki:Bonewidow', 'wiki', '骨骸寡妇', 'Bonewidow', CURRENT_TIMESTAMP, 0),
    ('wiki:Bullet Jump', 'wiki', '操控', 'Bullet Jump', CURRENT_TIMESTAMP, 0),
    ('wiki:Extractor', 'wiki', '采集机', 'Extractor', CURRENT_TIMESTAMP, 0),
    ('wiki:Höllvania Central Mall', 'wiki', '霍瓦尼亚中央商场', 'Höllvania Central Mall', CURRENT_TIMESTAMP, 0),
    ('wiki:Orb Vallis', 'wiki', '奥布山谷', 'Orb Vallis', CURRENT_TIMESTAMP, 0),
    ('wiki:Plague Star', 'wiki', '行动代号：瘟疫之星', 'Plague Star', CURRENT_TIMESTAMP, 0),
    ('wiki:Shield Gating', 'wiki', '护盾', 'Shield Gating', CURRENT_TIMESTAMP, 0),
    ('wiki:Status Chance', 'wiki', '异常状态', 'Status Chance', CURRENT_TIMESTAMP, 0),
    ('wiki:Synthesis Scanner', 'wiki', '结合扫描器', 'Synthesis Scanner', CURRENT_TIMESTAMP, 0),
    ('wiki:Technocyte Coda', 'wiki', '科技细胞终幕者', 'Technocyte Coda', CURRENT_TIMESTAMP, 0),
    ('wiki:The Deadlock Protocol', 'wiki', '僵局协议', 'The Deadlock Protocol', CURRENT_TIMESTAMP, 0),
    ('wiki:Voidrig', 'wiki', '虚空锐将', 'Voidrig', CURRENT_TIMESTAMP, 0),
    ('wiki:专精', 'wiki', '专精 3.0', '专精', CURRENT_TIMESTAMP, 0),
    ('wiki:交易', 'wiki', '交易系统', '交易', CURRENT_TIMESTAMP, 0),
    ('wiki:交易税', 'wiki', '交易系统', '交易税', CURRENT_TIMESTAMP, 0),
    ('wiki:动物保育', 'wiki', '保育活动', '动物保育', CURRENT_TIMESTAMP, 0),
    ('wiki:劫持', 'wiki', '劫持', '劫持', CURRENT_TIMESTAMP, 0),
    ('wiki:合成扫描器', 'wiki', '结合扫描器', '合成扫描器', CURRENT_TIMESTAMP, 0),
    ('wiki:处决攻击', 'wiki', '近战', '处决攻击', CURRENT_TIMESTAMP, 0),
    ('wiki:大师段位', 'wiki', '段位', '大师段位', CURRENT_TIMESTAMP, 0),
    ('wiki:奥布山谷', 'wiki', '奥布山谷', '奥布山谷', CURRENT_TIMESTAMP, 0),
    ('wiki:子弹跳', 'wiki', '操控', '子弹跳', CURRENT_TIMESTAMP, 0),
    ('wiki:库娃外观', 'wiki', '库娃外观', '库娃外观', CURRENT_TIMESTAMP, 0),
    ('wiki:异变之星', 'wiki', '行动代号：瘟疫之星', '异变之星', CURRENT_TIMESTAMP, 0),
    ('wiki:战甲属性', 'wiki', '战甲属性', '战甲属性', CURRENT_TIMESTAMP, 0),
    ('wiki:扰乱', 'wiki', '中断', '扰乱', CURRENT_TIMESTAMP, 0),
    ('wiki:护盾门', 'wiki', '护盾', '护盾门', CURRENT_TIMESTAMP, 0),
    ('wiki:拯救', 'wiki', '救援 2.0', '拯救', CURRENT_TIMESTAMP, 0),
    ('wiki:损坏的殁世机甲外壳', 'wiki', '损坏的殁世机甲外壳', '损坏的殁世机甲外壳', CURRENT_TIMESTAMP, 0),
    ('wiki:损坏的殁世机甲引擎', 'wiki', '损坏的殁世机甲引擎', '损坏的殁世机甲引擎', CURRENT_TIMESTAMP, 0),
    ('wiki:损坏的殁世机甲机舱', 'wiki', '损坏的殁世机甲机舱', '损坏的殁世机甲机舱', CURRENT_TIMESTAMP, 0),
    ('wiki:损坏的殁世机甲武器舱', 'wiki', '损坏的殁世机甲武器舱', '损坏的殁世机甲武器舱', CURRENT_TIMESTAMP, 0),
    ('wiki:敌方殁世机甲', 'wiki', '殁世机甲/敌方', '敌方殁世机甲', CURRENT_TIMESTAMP, 0),
    ('wiki:救援', 'wiki', '救援 2.0', '救援', CURRENT_TIMESTAMP, 0),
    ('wiki:救援 2.0', 'wiki', '救援 2.0', '救援 2.0', CURRENT_TIMESTAMP, 0),
    ('wiki:暴击倍率', 'wiki', '暴击', '暴击倍率', CURRENT_TIMESTAMP, 0),
    ('wiki:死锁协议', 'wiki', '僵局协议', '死锁协议', CURRENT_TIMESTAMP, 0),
    ('wiki:殁世机甲', 'wiki', '殁世机甲', '殁世机甲', CURRENT_TIMESTAMP, 0),
    ('wiki:洛德（人类）', 'wiki', '洛德（人类）', '洛德（人类）', CURRENT_TIMESTAMP, 0),
    ('wiki:活体心肌细胞', 'wiki', '活体心肌细胞', '活体心肌细胞', CURRENT_TIMESTAMP, 0),
    ('wiki:深层科研', 'wiki', '科研', '深层科研', CURRENT_TIMESTAMP, 0),
    ('wiki:滑行攻击', 'wiki', '近战', '滑行攻击', CURRENT_TIMESTAMP, 0),
    ('wiki:灵化之源', 'wiki', '灵化', '灵化之源', CURRENT_TIMESTAMP, 0),
    ('wiki:爆炸伤害', 'wiki', '伤害 2.0/爆炸伤害', '爆炸伤害', CURRENT_TIMESTAMP, 0),
    ('wiki:物品系列变种', 'wiki', '物品系列变种', '物品系列变种', CURRENT_TIMESTAMP, 0),
    ('wiki:瑕疵的压缩弹药', 'wiki', '瑕疵的MOD', '瑕疵的压缩弹药', CURRENT_TIMESTAMP, 0),
    ('wiki:盾门', 'wiki', '护盾', '盾门', CURRENT_TIMESTAMP, 0),
    ('wiki:科维兽', 'wiki', '科维兽', '科维兽', CURRENT_TIMESTAMP, 0),
    ('wiki:空刃灵化之源', 'wiki', '空刃灵化之源', '空刃灵化之源', CURRENT_TIMESTAMP, 0),
    ('wiki:精通段位', 'wiki', '段位', '精通段位', CURRENT_TIMESTAMP, 0),
    ('wiki:终幕对手', 'wiki', '科技细胞终幕者', '终幕对手', CURRENT_TIMESTAMP, 0),
    ('wiki:终结攻击', 'wiki', '近战', '终结攻击', CURRENT_TIMESTAMP, 0),
    ('wiki:航道星舰/军备', 'wiki', '航道星舰/军备', '航道星舰/军备', CURRENT_TIMESTAMP, 0),
    ('wiki:荣誉称号', 'wiki', '荣誉称号', '荣誉称号', CURRENT_TIMESTAMP, 0),
    ('wiki:虚空之翎', 'wiki', '虚空之翎', '虚空之翎', CURRENT_TIMESTAMP, 0),
    ('wiki:虚空锐将', 'wiki', '虚空锐将', '虚空锐将', CURRENT_TIMESTAMP, 0),
    ('wiki:解剖圣所', 'wiki', '解剖圣所', '解剖圣所', CURRENT_TIMESTAMP, 0),
    ('wiki:触发几率', 'wiki', '异常状态', '触发几率', CURRENT_TIMESTAMP, 0),
    ('wiki:近战侵染', 'wiki', '近战侵染', '近战侵染', CURRENT_TIMESTAMP, 0),
    ('wiki:近战憎恶', 'wiki', '近战憎恶', '近战憎恶', CURRENT_TIMESTAMP, 0),
    ('wiki:追踪合成', 'wiki', '结合仪式', '追踪合成', CURRENT_TIMESTAMP, 0),
    ('wiki:采集器', 'wiki', '采集机', '采集器', CURRENT_TIMESTAMP, 0),
    ('wiki:重击', 'wiki', '近战', '重击', CURRENT_TIMESTAMP, 0),
    ('wiki:震地冲击', 'wiki', '震地冲击', '震地冲击', CURRENT_TIMESTAMP, 0),
    ('wiki:震地攻击', 'wiki', '近战', '震地攻击', CURRENT_TIMESTAMP, 0),
    ('wiki:霍瓦尼亚中央商场', 'wiki', '霍瓦尼亚中央商场', '霍瓦尼亚中央商场', CURRENT_TIMESTAMP, 0),
    ('wiki:骨骸寡妇', 'wiki', '骨骸寡妇', '骨骸寡妇', CURRENT_TIMESTAMP, 0)
ON CONFLICT (record_key) DO NOTHING;

-- 地区到官方 BOUNTY 记录的身份映射。奖池奖励、概率及图标仍从官方表读取。
INSERT INTO nnmbot.wf_community_reference_mapping (record_key, mapping_scope, source_key, target_key, updated_at, version)
VALUES ('bounty-pool:TauFornaxSyndicate', 'bounty-pool', 'TauFornaxSyndicate',
    'rewardPools/Tau Fornax Bounty Rewards', CURRENT_TIMESTAMP, 0)
ON CONFLICT (record_key) DO NOTHING;

-- 纪元配图引用已采纳的官方图片表，缺图时沿用已解析的纪元名称。
-- 熔城映射只解释掉落表标出的据点，名称在运行时读取已采纳的官方语言表。
INSERT INTO nnmbot.wf_community_reference_mapping (record_key, mapping_scope, source_key, target_key, updated_at, version)
SELECT scope || ':' || source, scope, source, target, CURRENT_TIMESTAMP, 0
FROM (VALUES
    ('worldstate-image', 'fissure-tier:VoidT1', '/Lotus/Interface/Icons/Relics/RelicLithA.png'),
    ('worldstate-image', 'fissure-tier:VoidT2', '/Lotus/Interface/Icons/Relics/RelicMesoA.png'),
    ('worldstate-image', 'fissure-tier:VoidT3', '/Lotus/Interface/Icons/Relics/RelicNeoA.png'),
    ('worldstate-image', 'fissure-tier:VoidT4', '/Lotus/Interface/Icons/Relics/RelicAxiA.png'),
    ('worldstate-image', 'fissure-tier:VoidT5', '/Lotus/Interface/Icons/Relics/RelicImmortalA.png'),
    ('bounty-pool', 'TauFornaxSyndicate/Casino', '/Lotus/Language/TauMafia/HubCasinoName'),
    ('bounty-pool', 'TauFornaxSyndicate/Docks', '/Lotus/Language/TauMafia/HubDocksName'),
    ('bounty-pool', 'TauFornaxSyndicate/Junkyard', '/Lotus/Language/TauMafia/HubJunkyardName')
) AS mapping(scope, source, target)
ON CONFLICT (record_key) DO NOTHING;

-- TauFornax 的 Docks、Junkyard、Casino 使用同一套四档 ChallengeMissionDifficultyTiers。
-- 普通 70–75 起，每档加 10 级。钢铁额外加 100 级，声望为普通的 150%。
INSERT INTO nnmbot.wf_community_reference_mapping
    (record_key, mapping_scope, source_key, target_key, updated_at, version)
SELECT 'bounty-difficulty:' || 'TauFornaxSyndicate/' || tier || '/' || difficulty,
    'bounty-difficulty', 'TauFornaxSyndicate/' || tier || '/' || difficulty,
    profile, CURRENT_TIMESTAMP, 0
FROM (VALUES
    (1, 'normal', '70-75/1000'), (1, 'steel-path', '170-175/1500'),
    (2, 'normal', '80-85/2000'), (2, 'steel-path', '180-185/3000'),
    (3, 'normal', '90-95/3000'), (3, 'steel-path', '190-195/4500'),
    (4, 'normal', '100-105/4000'), (4, 'steel-path', '200-205/6000')
) AS profiles(tier, difficulty, profile)
ON CONFLICT (record_key) DO NOTHING;

-- 命令标题使用已核验的 Warframe 图标纹理，熔城使用官网发布的图片。
INSERT INTO nnmbot.wf_community_reference_mapping
    (record_key, mapping_scope, source_key, target_key, updated_at, version)
SELECT 'worldstate-image:command:' || command_code, 'worldstate-image', 'command:' || command_code,
    asset_path, CURRENT_TIMESTAMP, version
FROM (VALUES
    ('steel-path', '/Lotus/Interface/Icons/Episodes/Hardcore/CompleteSteelPathMissions.png!00_6+eGtR3DnMUeD6+zoH3UOg', 1),
    ('void-trader', '/Lotus/Interface/Icons/Player/BaroKiteerAvatar.png!00_8RoX+EEsi+DO0i4lMx2PRQ', 1),
    ('ostrons', '/Lotus/Interface/Icons/Player/OstronCommunityGlyph.png!00_7ODbrDo1o+Ci5VY6gQdYow', 1),
    ('solaris', '/Lotus/Interface/Icons/Syndicates/FactionSigilSolarisUnitedLevel5.png!00_f4xFTDgBtCVYOpwIrNkqFw', 1),
    ('entrati', '/Lotus/Interface/Icons/Syndicates/FactionSigilEntratiLevel5.png!00_cw5XGg0epctpr9meM6NYSQ', 1),
    ('cavia', '/Lotus/Interface/Icons/Syndicates/FactionSigilCaviaLevel5.png!00_kYChdrsZYumXU6KxOrdHDA', 1),
    ('holdfasts', '/Lotus/Interface/Icons/Syndicates/FactionHoldFastLevel5.png!00_ofjP72woFQGea1qlqj9DUQ', 1),
    ('hex-bounties', '/Lotus/Interface/Icons/Syndicates/FactionHexLevel5.png!00_yH5mpdvj6EFmkLqX2dqBQw', 1),
    ('tau-bounties', 'https://www-static.warframe.com/uploads/11d3f7cae3ee6c1739bd16c2358109fa.png', 0),
    ('fissures', '/Lotus/Interface/Icons/Episodes/Weekly/UnlockRelics.png!00_PHvxkuNy5bM+X8L+l5ENkg', 1),
    ('steel-fissures', '/Lotus/Interface/Icons/Episodes/Hardcore/CompleteSteelPathMissions.png!00_6+eGtR3DnMUeD6+zoH3UOg', 1),
    ('arbitration', '/Lotus/Materials/Emblems/EliteAlertIcon.png!00_lPlYHBxqP9jN5jmO0YuQAw', 0),
    ('archon-hunts', '/Lotus/Interface/Icons/Episodes/Hardcore/ArchonHunter.png!00_wPk8ic17GBWltkyPA7-Zrg', 0),
    ('calendar-1999', '/Lotus/Interface/Icons/Syndicates/FactionHexLevel5.png!00_yH5mpdvj6EFmkLqX2dqBQw', 0),
    ('hex-archimedeas', '/Lotus/Interface/Icons/Syndicates/FactionHexLevel5.png!00_yH5mpdvj6EFmkLqX2dqBQw', 0),
    ('nightwave', '/Lotus/Interface/Icons/AirSupport/AirSupportNightwave.png!00_ouq3eiYQz7RPdUD4+DE6Xg', 0),
    ('sorties', '/Lotus/Interface/Icons/Episodes/Hardcore/Sortie.png!00_-S1OwqpY26izTE9ZEWS5zw', 0),
    ('void-storms', '/Lotus/Interface/Icons/Episodes/Weekly/Complete3RailjackMissions.png!00_MG645cKcJbSvnrdOmumnEg', 0)
) AS icons(command_code, asset_path, version)
ON CONFLICT (record_key) DO NOTHING;

-- 官方文本图标的现金像素使用 Warframe 战星日页面公开的同一素材。
INSERT INTO nnmbot.wf_official_text_icon_root (
    maintenance_type, bkey, official_name, localized_name, created_at, updated_at,
    root_state, dit_agnostic_state, dit_agnostic, dit_auto_state, dit_auto
)
VALUES ('SELF_MAINTAINED', 'CREDITS', 'Credits', '现金', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP,
    5, 2, 'https://www-static.warframe.com/images/promo/star-days/Credits.png',
    2, '/Lotus/Interface/Icons/Credits.png')
ON CONFLICT (maintenance_type, bkey) DO NOTHING;

-- 紫卡市场和分析共用官方裂罅 MOD 纹理。
INSERT INTO nnmbot.wf_official_text_icon_root (
    maintenance_type, bkey, official_name, localized_name, created_at, updated_at,
    root_state, dit_agnostic_state, dit_agnostic, dit_auto_state, dit_auto
)
VALUES ('SELF_MAINTAINED', 'RIVEN', 'Riven Mod', '裂罅 Mod', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP,
    5, 2, '/Lotus/Interface/Cards/Images/OmegaMod.png!00_ruOfTkt9sdkVr+7q0FwRig', 2, '/Lotus/Interface/Cards/Images/OmegaMod.png')
ON CONFLICT (maintenance_type, bkey) DO NOTHING;

-- 灰机 Warframe Wiki 的赋能导航、Data:ArcaneData.tab、Data:ArcanesInfo.json 与可核实的游戏条目。
-- 同键保留已有记录，便于重复执行。
SET LOCAL standard_conforming_strings = on;

INSERT INTO nnmbot.wf_community_term (record_key, term_group, english_text, chinese_text, updated_at, version) VALUES
    ('wiki:Akimbo Slip Shot', 'wiki', '双枪滑射', 'Akimbo Slip Shot', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Acceleration', 'wiki', '加速赋能', 'Arcane Acceleration', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Aegis', 'wiki', '神盾赋能', 'Arcane Aegis', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Agility', 'wiki', '灵敏赋能', 'Arcane Agility', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Arachne', 'wiki', '蜘蛛赋能', 'Arcane Arachne', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Avenger', 'wiki', '复仇者赋能', 'Arcane Avenger', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Awakening', 'wiki', '觉醒赋能', 'Arcane Awakening', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Barrier', 'wiki', '壁垒赋能', 'Arcane Barrier', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Battery', 'wiki', '电池赋能', 'Arcane Battery', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Bellicose', 'wiki', '黩武赋能', 'Arcane Bellicose', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Blade Charger', 'wiki', '刀刃充能赋能', 'Arcane Blade Charger', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Blessing', 'wiki', '赐福赋能', 'Arcane Blessing', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Bodyguard', 'wiki', '卫士赋能', 'Arcane Bodyguard', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Camisado', 'wiki', '奇袭赋能', 'Arcane Camisado', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Circumvent', 'wiki', '规避赋能', 'Arcane Circumvent', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Concentration', 'wiki', '专注赋能', 'Arcane Concentration', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Consequence', 'wiki', '结果赋能', 'Arcane Consequence', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Crepuscular', 'wiki', '影袭赋能', 'Arcane Crepuscular', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Deflection', 'wiki', '偏折赋能', 'Arcane Deflection', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Double Back', 'wiki', '回返赋能', 'Arcane Double Back', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Energize', 'wiki', '充沛赋能', 'Arcane Energize', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Eruption', 'wiki', '爆发赋能', 'Arcane Eruption', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Escapist', 'wiki', '脱逃赋能', 'Arcane Escapist', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Expertise', 'wiki', '精湛赋能', 'Arcane Expertise', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Fury', 'wiki', '狂怒赋能', 'Arcane Fury', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Grace', 'wiki', '优雅赋能', 'Arcane Grace', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Guardian', 'wiki', '保卫者赋能', 'Arcane Guardian', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Healing', 'wiki', '复原赋能', 'Arcane Healing', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Hot Shot', 'wiki', '热火赋能', 'Arcane Hot Shot', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Ice', 'wiki', '冰冷赋能', 'Arcane Ice', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Ice Storm', 'wiki', '冰暴赋能', 'Arcane Ice Storm', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Impetus', 'wiki', '激励赋能', 'Arcane Impetus', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Intention', 'wiki', '心相赋能', 'Arcane Intention', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Momentum', 'wiki', '动量赋能', 'Arcane Momentum', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Nullifier', 'wiki', '消磁赋能', 'Arcane Nullifier', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Persistence', 'wiki', '坚韧赋能', 'Arcane Persistence', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Phantasm', 'wiki', '幻象赋能', 'Arcane Phantasm', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Pistoleer', 'wiki', '枪炮赋能', 'Arcane Pistoleer', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Power Ramp', 'wiki', '力升赋能', 'Arcane Power Ramp', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Precision', 'wiki', '精确赋能', 'Arcane Precision', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Primary Charger', 'wiki', '主武充能赋能', 'Arcane Primary Charger', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Pulse', 'wiki', '生机赋能', 'Arcane Pulse', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Rage', 'wiki', '愤怒赋能', 'Arcane Rage', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Reaper', 'wiki', '收割赋能', 'Arcane Reaper', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Resistance', 'wiki', '抗毒赋能', 'Arcane Resistance', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Rise', 'wiki', '崛起赋能', 'Arcane Rise', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Sculptor', 'wiki', '雕塑赋能', 'Arcane Sculptor', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Steadfast', 'wiki', '坚定赋能', 'Arcane Steadfast', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Strike', 'wiki', '速攻赋能', 'Arcane Strike', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Tanker', 'wiki', '坦克赋能', 'Arcane Tanker', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Tempo', 'wiki', '节奏赋能', 'Arcane Tempo', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Trickery', 'wiki', '诡计赋能', 'Arcane Trickery', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Truculence', 'wiki', '暴虐赋能', 'Arcane Truculence', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Ultimatum', 'wiki', '通牒赋能', 'Arcane Ultimatum', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Universal Fallout', 'wiki', '辐照赋能', 'Arcane Universal Fallout', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Velocity', 'wiki', '迅速赋能', 'Arcane Velocity', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Victory', 'wiki', '胜利赋能', 'Arcane Victory', CURRENT_TIMESTAMP, 0),
    ('wiki:Arcane Warmth', 'wiki', '温暖赋能', 'Arcane Warmth', CURRENT_TIMESTAMP, 0),
    ('wiki:Cascadia Accuracy', 'wiki', '瀑流精准', 'Cascadia Accuracy', CURRENT_TIMESTAMP, 0),
    ('wiki:Cascadia Empowered', 'wiki', '瀑流强化', 'Cascadia Empowered', CURRENT_TIMESTAMP, 0),
    ('wiki:Cascadia Flare', 'wiki', '瀑流耀炎', 'Cascadia Flare', CURRENT_TIMESTAMP, 0),
    ('wiki:Cascadia Overcharge', 'wiki', '瀑流溢能', 'Cascadia Overcharge', CURRENT_TIMESTAMP, 0),
    ('wiki:Conjunction Voltage', 'wiki', '联结电压', 'Conjunction Voltage', CURRENT_TIMESTAMP, 0),
    ('wiki:Emergence Dissipate', 'wiki', '始现消散', 'Emergence Dissipate', CURRENT_TIMESTAMP, 0),
    ('wiki:Emergence Renewed', 'wiki', '始现新生', 'Emergence Renewed', CURRENT_TIMESTAMP, 0),
    ('wiki:Emergence Savior', 'wiki', '始现救世', 'Emergence Savior', CURRENT_TIMESTAMP, 0),
    ('wiki:Eternal Eradicate', 'wiki', '永恒湮灭', 'Eternal Eradicate', CURRENT_TIMESTAMP, 0),
    ('wiki:Eternal Logistics', 'wiki', '永恒流转', 'Eternal Logistics', CURRENT_TIMESTAMP, 0),
    ('wiki:Eternal Onslaught', 'wiki', '永恒猛攻', 'Eternal Onslaught', CURRENT_TIMESTAMP, 0),
    ('wiki:Exodia Brave', 'wiki', '神威勇武', 'Exodia Brave', CURRENT_TIMESTAMP, 0),
    ('wiki:Exodia Contagion', 'wiki', '神威触染', 'Exodia Contagion', CURRENT_TIMESTAMP, 0),
    ('wiki:Exodia Epidemic', 'wiki', '神威流行病', 'Exodia Epidemic', CURRENT_TIMESTAMP, 0),
    ('wiki:Exodia Force', 'wiki', '神威气力', 'Exodia Force', CURRENT_TIMESTAMP, 0),
    ('wiki:Exodia Hunt', 'wiki', '神威狩猎', 'Exodia Hunt', CURRENT_TIMESTAMP, 0),
    ('wiki:Exodia Might', 'wiki', '神威力量', 'Exodia Might', CURRENT_TIMESTAMP, 0),
    ('wiki:Exodia Triumph', 'wiki', '神威凯旋', 'Exodia Triumph', CURRENT_TIMESTAMP, 0),
    ('wiki:Exodia Valor', 'wiki', '神威勇猛', 'Exodia Valor', CURRENT_TIMESTAMP, 0),
    ('wiki:Longbow Sharpshot', 'wiki', '弓箭利矢', 'Longbow Sharpshot', CURRENT_TIMESTAMP, 0),
    ('wiki:Magus Accelerant', 'wiki', '魔导触媒', 'Magus Accelerant', CURRENT_TIMESTAMP, 0),
    ('wiki:Magus Aggress', 'wiki', '魔导侵略', 'Magus Aggress', CURRENT_TIMESTAMP, 0),
    ('wiki:Magus Anomaly', 'wiki', '魔导近点', 'Magus Anomaly', CURRENT_TIMESTAMP, 0),
    ('wiki:Magus Cadence', 'wiki', '魔导韵律', 'Magus Cadence', CURRENT_TIMESTAMP, 0),
    ('wiki:Magus Cloud', 'wiki', '魔导游云', 'Magus Cloud', CURRENT_TIMESTAMP, 0),
    ('wiki:Magus Destruct', 'wiki', '魔导穿破', 'Magus Destruct', CURRENT_TIMESTAMP, 0),
    ('wiki:Magus Drive', 'wiki', '魔导驱动', 'Magus Drive', CURRENT_TIMESTAMP, 0),
    ('wiki:Magus Elevate', 'wiki', '魔导振奋', 'Magus Elevate', CURRENT_TIMESTAMP, 0),
    ('wiki:Magus Firewall', 'wiki', '魔导防火墙', 'Magus Firewall', CURRENT_TIMESTAMP, 0),
    ('wiki:Magus Glitch', 'wiki', '魔导干扰', 'Magus Glitch', CURRENT_TIMESTAMP, 0),
    ('wiki:Magus Husk', 'wiki', '魔导外壳', 'Magus Husk', CURRENT_TIMESTAMP, 0),
    ('wiki:Magus Lockdown', 'wiki', '魔导封锁', 'Magus Lockdown', CURRENT_TIMESTAMP, 0),
    ('wiki:Magus Melt', 'wiki', '魔导热熔', 'Magus Melt', CURRENT_TIMESTAMP, 0),
    ('wiki:Magus Nourish', 'wiki', '魔导滋养', 'Magus Nourish', CURRENT_TIMESTAMP, 0),
    ('wiki:Magus Overload', 'wiki', '魔导超载', 'Magus Overload', CURRENT_TIMESTAMP, 0),
    ('wiki:Magus Repair', 'wiki', '魔导修复', 'Magus Repair', CURRENT_TIMESTAMP, 0),
    ('wiki:Magus Replenish', 'wiki', '魔导充盈', 'Magus Replenish', CURRENT_TIMESTAMP, 0),
    ('wiki:Magus Revert', 'wiki', '魔导复位', 'Magus Revert', CURRENT_TIMESTAMP, 0),
    ('wiki:Magus Vigor', 'wiki', '魔导活力', 'Magus Vigor', CURRENT_TIMESTAMP, 0),
    ('wiki:Melee Afflictions', 'wiki', '近战苦痛', 'Melee Afflictions', CURRENT_TIMESTAMP, 0),
    ('wiki:Melee Animosity', 'wiki', '近战憎恶', 'Melee Animosity', CURRENT_TIMESTAMP, 0),
    ('wiki:Melee Assimilation', 'wiki', '近战同化', 'Melee Assimilation', CURRENT_TIMESTAMP, 0),
    ('wiki:Melee Careen', 'wiki', '近战疾驰', 'Melee Careen', CURRENT_TIMESTAMP, 0),
    ('wiki:Melee Crescendo', 'wiki', '近战渐强', 'Melee Crescendo', CURRENT_TIMESTAMP, 0),
    ('wiki:Melee Doughty', 'wiki', '近战无畏', 'Melee Doughty', CURRENT_TIMESTAMP, 0),
    ('wiki:Melee Duplicate', 'wiki', '近战刃影', 'Melee Duplicate', CURRENT_TIMESTAMP, 0),
    ('wiki:Melee Exposure', 'wiki', '近战暴露', 'Melee Exposure', CURRENT_TIMESTAMP, 0),
    ('wiki:Melee Fortification', 'wiki', '近战坚壁', 'Melee Fortification', CURRENT_TIMESTAMP, 0),
    ('wiki:Melee Influence', 'wiki', '近战侵染', 'Melee Influence', CURRENT_TIMESTAMP, 0),
    ('wiki:Melee Retaliation', 'wiki', '近战报复', 'Melee Retaliation', CURRENT_TIMESTAMP, 0),
    ('wiki:Melee Vortex', 'wiki', '近战漩涡', 'Melee Vortex', CURRENT_TIMESTAMP, 0),
    ('wiki:Molt Augmented', 'wiki', '蜕化升腾', 'Molt Augmented', CURRENT_TIMESTAMP, 0),
    ('wiki:Molt Efficiency', 'wiki', '蜕化效能', 'Molt Efficiency', CURRENT_TIMESTAMP, 0),
    ('wiki:Molt Reconstruct', 'wiki', '蜕化重塑', 'Molt Reconstruct', CURRENT_TIMESTAMP, 0),
    ('wiki:Molt Vigor', 'wiki', '蜕化活力', 'Molt Vigor', CURRENT_TIMESTAMP, 0),
    ('wiki:Pax Bolt', 'wiki', '和平电闪', 'Pax Bolt', CURRENT_TIMESTAMP, 0),
    ('wiki:Pax Charge', 'wiki', '和平电充', 'Pax Charge', CURRENT_TIMESTAMP, 0),
    ('wiki:Pax Seeker', 'wiki', '和平追寻者', 'Pax Seeker', CURRENT_TIMESTAMP, 0),
    ('wiki:Pax Soar', 'wiki', '和平高飞', 'Pax Soar', CURRENT_TIMESTAMP, 0),
    ('wiki:Primary Blight', 'wiki', '主要毒侵', 'Primary Blight', CURRENT_TIMESTAMP, 0),
    ('wiki:Primary Bulwark', 'wiki', '主要堡垒', 'Primary Bulwark', CURRENT_TIMESTAMP, 0),
    ('wiki:Primary Compression', 'wiki', '主要压缩', 'Primary Compression', CURRENT_TIMESTAMP, 0),
    ('wiki:Primary Crux', 'wiki', '主要准星', 'Primary Crux', CURRENT_TIMESTAMP, 0),
    ('wiki:Primary Deadhead', 'wiki', '主要死首', 'Primary Deadhead', CURRENT_TIMESTAMP, 0),
    ('wiki:Primary Debilitate', 'wiki', '主要衰弱', 'Primary Debilitate', CURRENT_TIMESTAMP, 0),
    ('wiki:Primary Dexterity', 'wiki', '主要熟练', 'Primary Dexterity', CURRENT_TIMESTAMP, 0),
    ('wiki:Primary Exhilarate', 'wiki', '主要激昂', 'Primary Exhilarate', CURRENT_TIMESTAMP, 0),
    ('wiki:Primary Frostbite', 'wiki', '主要霜冻', 'Primary Frostbite', CURRENT_TIMESTAMP, 0),
    ('wiki:Primary Merciless', 'wiki', '主要无情', 'Primary Merciless', CURRENT_TIMESTAMP, 0),
    ('wiki:Primary Obstruct', 'wiki', '主要滞阻', 'Primary Obstruct', CURRENT_TIMESTAMP, 0),
    ('wiki:Primary Overcharge', 'wiki', '主要过载', 'Primary Overcharge', CURRENT_TIMESTAMP, 0),
    ('wiki:Primary Plated Round', 'wiki', '主要镀金弹头', 'Primary Plated Round', CURRENT_TIMESTAMP, 0),
    ('wiki:Residual Boils', 'wiki', '残差燃沸', 'Residual Boils', CURRENT_TIMESTAMP, 0),
    ('wiki:Residual Malodor', 'wiki', '残差恶嗅', 'Residual Malodor', CURRENT_TIMESTAMP, 0),
    ('wiki:Residual Shock', 'wiki', '残差电击', 'Residual Shock', CURRENT_TIMESTAMP, 0),
    ('wiki:Residual Viremia', 'wiki', '残差毒血', 'Residual Viremia', CURRENT_TIMESTAMP, 0),
    ('wiki:Secondary Cryogenic', 'wiki', '次要低温', 'Secondary Cryogenic', CURRENT_TIMESTAMP, 0),
    ('wiki:Secondary Deadhead', 'wiki', '次要死首', 'Secondary Deadhead', CURRENT_TIMESTAMP, 0),
    ('wiki:Secondary Dexterity', 'wiki', '次要熟练', 'Secondary Dexterity', CURRENT_TIMESTAMP, 0),
    ('wiki:Secondary Encumber', 'wiki', '次要妨害', 'Secondary Encumber', CURRENT_TIMESTAMP, 0),
    ('wiki:Secondary Enervate', 'wiki', '次要失活', 'Secondary Enervate', CURRENT_TIMESTAMP, 0),
    ('wiki:Secondary Fortifier', 'wiki', '次要筑垒', 'Secondary Fortifier', CURRENT_TIMESTAMP, 0),
    ('wiki:Secondary Irradiate', 'wiki', '次要照射', 'Secondary Irradiate', CURRENT_TIMESTAMP, 0),
    ('wiki:Secondary Kinship', 'wiki', '次要手足', 'Secondary Kinship', CURRENT_TIMESTAMP, 0),
    ('wiki:Secondary Merciless', 'wiki', '次要无情', 'Secondary Merciless', CURRENT_TIMESTAMP, 0),
    ('wiki:Secondary Outburst', 'wiki', '次要爆发', 'Secondary Outburst', CURRENT_TIMESTAMP, 0),
    ('wiki:Secondary Shiver', 'wiki', '次要冷颤', 'Secondary Shiver', CURRENT_TIMESTAMP, 0),
    ('wiki:Secondary Surge', 'wiki', '次要激涌', 'Secondary Surge', CURRENT_TIMESTAMP, 0),
    ('wiki:Shotgun Vendetta', 'wiki', '霰弹仇杀', 'Shotgun Vendetta', CURRENT_TIMESTAMP, 0),
    ('wiki:Tau星系序章', 'wiki', 'Tau星系序章', 'Tau星系序章', CURRENT_TIMESTAMP, 0),
    ('wiki:Theorem Contagion', 'wiki', '定理触染', 'Theorem Contagion', CURRENT_TIMESTAMP, 0),
    ('wiki:Theorem Demulcent', 'wiki', '定理缓和', 'Theorem Demulcent', CURRENT_TIMESTAMP, 0),
    ('wiki:Theorem Infection', 'wiki', '定理感染', 'Theorem Infection', CURRENT_TIMESTAMP, 0),
    ('wiki:Virtuos Forge', 'wiki', '正直熔炉', 'Virtuos Forge', CURRENT_TIMESTAMP, 0),
    ('wiki:Virtuos Fury', 'wiki', '正直狂怒', 'Virtuos Fury', CURRENT_TIMESTAMP, 0),
    ('wiki:Virtuos Ghost', 'wiki', '正直鬼魅', 'Virtuos Ghost', CURRENT_TIMESTAMP, 0),
    ('wiki:Virtuos Null', 'wiki', '正直空无', 'Virtuos Null', CURRENT_TIMESTAMP, 0),
    ('wiki:Virtuos Shadow', 'wiki', '正直暗影', 'Virtuos Shadow', CURRENT_TIMESTAMP, 0),
    ('wiki:Virtuos Spike', 'wiki', '正直尖刺', 'Virtuos Spike', CURRENT_TIMESTAMP, 0),
    ('wiki:Virtuos Strike', 'wiki', '正直打击', 'Virtuos Strike', CURRENT_TIMESTAMP, 0),
    ('wiki:Virtuos Surge', 'wiki', '正直突波', 'Virtuos Surge', CURRENT_TIMESTAMP, 0),
    ('wiki:Virtuos Tempo', 'wiki', '正直节奏', 'Virtuos Tempo', CURRENT_TIMESTAMP, 0),
    ('wiki:Virtuos Trojan', 'wiki', '正直特洛伊', 'Virtuos Trojan', CURRENT_TIMESTAMP, 0),
    ('wiki:Zid-an Asheir', 'wiki', '齐阿', 'Zid-an Asheir', CURRENT_TIMESTAMP, 0),
    ('wiki:Zid-an Haras', 'wiki', '齐哈', 'Zid-an Haras', CURRENT_TIMESTAMP, 0),
    ('wiki:Zid-an Osbok', 'wiki', '齐奥', 'Zid-an Osbok', CURRENT_TIMESTAMP, 0),
    ('wiki:Zid-an Sek-eel', 'wiki', '齐塞', 'Zid-an Sek-eel', CURRENT_TIMESTAMP, 0),
    ('wiki:Zid-an Uskos', 'wiki', '齐乌', 'Zid-an Uskos', CURRENT_TIMESTAMP, 0),
    ('wiki:专注赋能', 'wiki', '专注赋能', '专注赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:主武充能赋能', 'wiki', '主武充能赋能', '主武充能赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:主要·准星', 'wiki', '主要准星', '主要·准星', CURRENT_TIMESTAMP, 0),
    ('wiki:主要·压缩', 'wiki', '主要压缩', '主要·压缩', CURRENT_TIMESTAMP, 0),
    ('wiki:主要·堡垒', 'wiki', '主要堡垒', '主要·堡垒', CURRENT_TIMESTAMP, 0),
    ('wiki:主要·无情', 'wiki', '主要无情', '主要·无情', CURRENT_TIMESTAMP, 0),
    ('wiki:主要·死首', 'wiki', '主要死首', '主要·死首', CURRENT_TIMESTAMP, 0),
    ('wiki:主要·毒侵', 'wiki', '主要毒侵', '主要·毒侵', CURRENT_TIMESTAMP, 0),
    ('wiki:主要·滞阻', 'wiki', '主要滞阻', '主要·滞阻', CURRENT_TIMESTAMP, 0),
    ('wiki:主要·激昂', 'wiki', '主要激昂', '主要·激昂', CURRENT_TIMESTAMP, 0),
    ('wiki:主要·衰弱', 'wiki', '主要衰弱', '主要·衰弱', CURRENT_TIMESTAMP, 0),
    ('wiki:主要·过载', 'wiki', '主要过载', '主要·过载', CURRENT_TIMESTAMP, 0),
    ('wiki:主要·镀金弹头', 'wiki', '主要镀金弹头', '主要·镀金弹头', CURRENT_TIMESTAMP, 0),
    ('wiki:主要·霜冻', 'wiki', '主要霜冻', '主要·霜冻', CURRENT_TIMESTAMP, 0),
    ('wiki:优雅赋能', 'wiki', '优雅赋能', '优雅赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:偏折赋能', 'wiki', '偏折赋能', '偏折赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:充沛赋能', 'wiki', '充沛赋能', '充沛赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:冰冷赋能', 'wiki', '冰冷赋能', '冰冷赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:冰暴赋能', 'wiki', '冰暴赋能', '冰暴赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:刀刃充能赋能', 'wiki', '刀刃充能赋能', '刀刃充能赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:力升赋能', 'wiki', '力升赋能', '力升赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:加速赋能', 'wiki', '加速赋能', '加速赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:动量赋能', 'wiki', '动量赋能', '动量赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:卫士赋能', 'wiki', '卫士赋能', '卫士赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:双枪·滑射', 'wiki', '双枪滑射', '双枪·滑射', CURRENT_TIMESTAMP, 0),
    ('wiki:和平·电充', 'wiki', '和平电充', '和平·电充', CURRENT_TIMESTAMP, 0),
    ('wiki:和平·电闪', 'wiki', '和平电闪', '和平·电闪', CURRENT_TIMESTAMP, 0),
    ('wiki:和平·追寻者', 'wiki', '和平追寻者', '和平·追寻者', CURRENT_TIMESTAMP, 0),
    ('wiki:和平·高飞', 'wiki', '和平高飞', '和平·高飞', CURRENT_TIMESTAMP, 0),
    ('wiki:回返赋能', 'wiki', '回返赋能', '回返赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:坚定赋能', 'wiki', '坚定赋能', '坚定赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:坚韧赋能', 'wiki', '坚韧赋能', '坚韧赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:坦克赋能', 'wiki', '坦克赋能', '坦克赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:塞塔', 'wiki', '塞塔', '塞塔', CURRENT_TIMESTAMP, 0),
    ('wiki:壁垒赋能', 'wiki', '壁垒赋能', '壁垒赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:复仇者赋能', 'wiki', '复仇者赋能', '复仇者赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:复原赋能', 'wiki', '复原赋能', '复原赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:奇袭赋能', 'wiki', '奇袭赋能', '奇袭赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:始现·救世', 'wiki', '始现救世', '始现·救世', CURRENT_TIMESTAMP, 0),
    ('wiki:始现·新生', 'wiki', '始现新生', '始现·新生', CURRENT_TIMESTAMP, 0),
    ('wiki:始现·消散', 'wiki', '始现消散', '始现·消散', CURRENT_TIMESTAMP, 0),
    ('wiki:定理·感染', 'wiki', '定理感染', '定理·感染', CURRENT_TIMESTAMP, 0),
    ('wiki:定理·缓和', 'wiki', '定理缓和', '定理·缓和', CURRENT_TIMESTAMP, 0),
    ('wiki:定理·触染', 'wiki', '定理触染', '定理·触染', CURRENT_TIMESTAMP, 0),
    ('wiki:崛起赋能', 'wiki', '崛起赋能', '崛起赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:幻象赋能', 'wiki', '幻象赋能', '幻象赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:弓箭·利矢', 'wiki', '弓箭利矢', '弓箭·利矢', CURRENT_TIMESTAMP, 0),
    ('wiki:影袭赋能', 'wiki', '影袭赋能', '影袭赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:心相赋能', 'wiki', '心相赋能', '心相赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:愤怒赋能', 'wiki', '愤怒赋能', '愤怒赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:抗毒赋能', 'wiki', '抗毒赋能', '抗毒赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:收割赋能', 'wiki', '收割赋能', '收割赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:暴虐赋能', 'wiki', '暴虐赋能', '暴虐赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:枪炮赋能', 'wiki', '枪炮赋能', '枪炮赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:次要·低温', 'wiki', '次要低温', '次要·低温', CURRENT_TIMESTAMP, 0),
    ('wiki:次要·冷颤', 'wiki', '次要冷颤', '次要·冷颤', CURRENT_TIMESTAMP, 0),
    ('wiki:次要·失活', 'wiki', '次要失活', '次要·失活', CURRENT_TIMESTAMP, 0),
    ('wiki:次要·妨害', 'wiki', '次要妨害', '次要·妨害', CURRENT_TIMESTAMP, 0),
    ('wiki:次要·手足', 'wiki', '次要手足', '次要·手足', CURRENT_TIMESTAMP, 0),
    ('wiki:次要·无情', 'wiki', '次要无情', '次要·无情', CURRENT_TIMESTAMP, 0),
    ('wiki:次要·死首', 'wiki', '次要死首', '次要·死首', CURRENT_TIMESTAMP, 0),
    ('wiki:次要·激涌', 'wiki', '次要激涌', '次要·激涌', CURRENT_TIMESTAMP, 0),
    ('wiki:次要·照射', 'wiki', '次要照射', '次要·照射', CURRENT_TIMESTAMP, 0),
    ('wiki:次要·爆发', 'wiki', '次要爆发', '次要·爆发', CURRENT_TIMESTAMP, 0),
    ('wiki:次要·筑垒', 'wiki', '次要筑垒', '次要·筑垒', CURRENT_TIMESTAMP, 0),
    ('wiki:正直·尖刺', 'wiki', '正直尖刺', '正直·尖刺', CURRENT_TIMESTAMP, 0),
    ('wiki:正直·打击', 'wiki', '正直打击', '正直·打击', CURRENT_TIMESTAMP, 0),
    ('wiki:正直·暗影', 'wiki', '正直暗影', '正直·暗影', CURRENT_TIMESTAMP, 0),
    ('wiki:正直·熔炉', 'wiki', '正直熔炉', '正直·熔炉', CURRENT_TIMESTAMP, 0),
    ('wiki:正直·特洛伊', 'wiki', '正直特洛伊', '正直·特洛伊', CURRENT_TIMESTAMP, 0),
    ('wiki:正直·狂怒', 'wiki', '正直狂怒', '正直·狂怒', CURRENT_TIMESTAMP, 0),
    ('wiki:正直·空无', 'wiki', '正直空无', '正直·空无', CURRENT_TIMESTAMP, 0),
    ('wiki:正直·突波', 'wiki', '正直突波', '正直·突波', CURRENT_TIMESTAMP, 0),
    ('wiki:正直·节奏', 'wiki', '正直节奏', '正直·节奏', CURRENT_TIMESTAMP, 0),
    ('wiki:正直·鬼魅', 'wiki', '正直鬼魅', '正直·鬼魅', CURRENT_TIMESTAMP, 0),
    ('wiki:残差·恶嗅', 'wiki', '残差恶嗅', '残差·恶嗅', CURRENT_TIMESTAMP, 0),
    ('wiki:残差·毒血', 'wiki', '残差毒血', '残差·毒血', CURRENT_TIMESTAMP, 0),
    ('wiki:残差·燃沸', 'wiki', '残差燃沸', '残差·燃沸', CURRENT_TIMESTAMP, 0),
    ('wiki:残差·电击', 'wiki', '残差电击', '残差·电击', CURRENT_TIMESTAMP, 0),
    ('wiki:永恒·流转', 'wiki', '永恒流转', '永恒·流转', CURRENT_TIMESTAMP, 0),
    ('wiki:永恒·湮灭', 'wiki', '永恒湮灭', '永恒·湮灭', CURRENT_TIMESTAMP, 0),
    ('wiki:永恒·猛攻', 'wiki', '永恒猛攻', '永恒·猛攻', CURRENT_TIMESTAMP, 0),
    ('wiki:消磁赋能', 'wiki', '消磁赋能', '消磁赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:渡界之塔', 'wiki', '渡界之塔', '渡界之塔', CURRENT_TIMESTAMP, 0),
    ('wiki:温暖赋能', 'wiki', '温暖赋能', '温暖赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:激励赋能', 'wiki', '激励赋能', '激励赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:瀑流·强化', 'wiki', '瀑流强化', '瀑流·强化', CURRENT_TIMESTAMP, 0),
    ('wiki:瀑流·溢能', 'wiki', '瀑流溢能', '瀑流·溢能', CURRENT_TIMESTAMP, 0),
    ('wiki:瀑流·精准', 'wiki', '瀑流精准', '瀑流·精准', CURRENT_TIMESTAMP, 0),
    ('wiki:瀑流·耀炎', 'wiki', '瀑流耀炎', '瀑流·耀炎', CURRENT_TIMESTAMP, 0),
    ('wiki:灵敏赋能', 'wiki', '灵敏赋能', '灵敏赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:热火赋能', 'wiki', '热火赋能', '热火赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:爆发赋能', 'wiki', '爆发赋能', '爆发赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:狂怒赋能', 'wiki', '狂怒赋能', '狂怒赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:生机赋能', 'wiki', '生机赋能', '生机赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:电池赋能', 'wiki', '电池赋能', '电池赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:神威·凯旋', 'wiki', '神威凯旋', '神威·凯旋', CURRENT_TIMESTAMP, 0),
    ('wiki:神威·力量', 'wiki', '神威力量', '神威·力量', CURRENT_TIMESTAMP, 0),
    ('wiki:神威·勇武', 'wiki', '神威勇武', '神威·勇武', CURRENT_TIMESTAMP, 0),
    ('wiki:神威·勇猛', 'wiki', '神威勇猛', '神威·勇猛', CURRENT_TIMESTAMP, 0),
    ('wiki:神威·气力', 'wiki', '神威气力', '神威·气力', CURRENT_TIMESTAMP, 0),
    ('wiki:神威·流行病', 'wiki', '神威流行病', '神威·流行病', CURRENT_TIMESTAMP, 0),
    ('wiki:神威·狩猎', 'wiki', '神威狩猎', '神威·狩猎', CURRENT_TIMESTAMP, 0),
    ('wiki:神威·触染', 'wiki', '神威触染', '神威·触染', CURRENT_TIMESTAMP, 0),
    ('wiki:神盾赋能', 'wiki', '神盾赋能', '神盾赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:精湛赋能', 'wiki', '精湛赋能', '精湛赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:精确赋能', 'wiki', '精确赋能', '精确赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:结果赋能', 'wiki', '结果赋能', '结果赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:联结·电压', 'wiki', '联结电压', '联结·电压', CURRENT_TIMESTAMP, 0),
    ('wiki:胜利赋能', 'wiki', '胜利赋能', '胜利赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:脱逃赋能', 'wiki', '脱逃赋能', '脱逃赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:节奏赋能', 'wiki', '节奏赋能', '节奏赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:蜕化·升腾', 'wiki', '蜕化升腾', '蜕化·升腾', CURRENT_TIMESTAMP, 0),
    ('wiki:蜕化·效能', 'wiki', '蜕化效能', '蜕化·效能', CURRENT_TIMESTAMP, 0),
    ('wiki:蜕化·活力', 'wiki', '蜕化活力', '蜕化·活力', CURRENT_TIMESTAMP, 0),
    ('wiki:蜕化·重塑', 'wiki', '蜕化重塑', '蜕化·重塑', CURRENT_TIMESTAMP, 0),
    ('wiki:蜘蛛赋能', 'wiki', '蜘蛛赋能', '蜘蛛赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:规避赋能', 'wiki', '规避赋能', '规避赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:觉醒赋能', 'wiki', '觉醒赋能', '觉醒赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:诡计赋能', 'wiki', '诡计赋能', '诡计赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能·专注', 'wiki', '专注赋能', '赋能·专注', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能·主武充能', 'wiki', '主武充能赋能', '赋能·主武充能', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能·优雅', 'wiki', '优雅赋能', '赋能·优雅', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能·保卫者', 'wiki', '保卫者赋能', '赋能·保卫者', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能·偏折', 'wiki', '偏折赋能', '赋能·偏折', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能·充沛', 'wiki', '充沛赋能', '赋能·充沛', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能·冰冷', 'wiki', '冰冷赋能', '赋能·冰冷', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能·冰暴', 'wiki', '冰暴赋能', '赋能·冰暴', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能·刀刃充能', 'wiki', '刀刃充能赋能', '赋能·刀刃充能', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能·力升', 'wiki', '力升赋能', '赋能·力升', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能·加速', 'wiki', '加速赋能', '赋能·加速', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能·动量', 'wiki', '动量赋能', '赋能·动量', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能·卫士', 'wiki', '卫士赋能', '赋能·卫士', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能·回返', 'wiki', '回返赋能', '赋能·回返', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能·坚定', 'wiki', '坚定赋能', '赋能·坚定', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能·坚韧', 'wiki', '坚韧赋能', '赋能·坚韧', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能·坦克', 'wiki', '坦克赋能', '赋能·坦克', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能·壁垒', 'wiki', '壁垒赋能', '赋能·壁垒', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能·复仇者', 'wiki', '复仇者赋能', '赋能·复仇者', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能·复原', 'wiki', '复原赋能', '赋能·复原', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能·奇袭', 'wiki', '奇袭赋能', '赋能·奇袭', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能·崛起', 'wiki', '崛起赋能', '赋能·崛起', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能·幻象', 'wiki', '幻象赋能', '赋能·幻象', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能·影袭', 'wiki', '影袭赋能', '赋能·影袭', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能·心相', 'wiki', '心相赋能', '赋能·心相', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能·愤怒', 'wiki', '愤怒赋能', '赋能·愤怒', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能·抗毒', 'wiki', '抗毒赋能', '赋能·抗毒', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能·收割', 'wiki', '收割赋能', '赋能·收割', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能·暴虐', 'wiki', '暴虐赋能', '赋能·暴虐', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能·枪炮', 'wiki', '枪炮赋能', '赋能·枪炮', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能·消磁', 'wiki', '消磁赋能', '赋能·消磁', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能·温暖', 'wiki', '温暖赋能', '赋能·温暖', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能·激励', 'wiki', '激励赋能', '赋能·激励', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能·灵敏', 'wiki', '灵敏赋能', '赋能·灵敏', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能·热火', 'wiki', '热火赋能', '赋能·热火', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能·爆发', 'wiki', '爆发赋能', '赋能·爆发', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能·狂怒', 'wiki', '狂怒赋能', '赋能·狂怒', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能·生机', 'wiki', '生机赋能', '赋能·生机', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能·电池', 'wiki', '电池赋能', '赋能·电池', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能·神盾', 'wiki', '神盾赋能', '赋能·神盾', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能·精湛', 'wiki', '精湛赋能', '赋能·精湛', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能·精确', 'wiki', '精确赋能', '赋能·精确', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能·结果', 'wiki', '结果赋能', '赋能·结果', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能·胜利', 'wiki', '胜利赋能', '赋能·胜利', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能·脱逃', 'wiki', '脱逃赋能', '赋能·脱逃', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能·节奏', 'wiki', '节奏赋能', '赋能·节奏', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能·蜘蛛', 'wiki', '蜘蛛赋能', '赋能·蜘蛛', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能·规避', 'wiki', '规避赋能', '赋能·规避', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能·觉醒', 'wiki', '觉醒赋能', '赋能·觉醒', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能·诡计', 'wiki', '诡计赋能', '赋能·诡计', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能·赐福', 'wiki', '赐福赋能', '赋能·赐福', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能·辐照', 'wiki', '辐照赋能', '赋能·辐照', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能·迅速', 'wiki', '迅速赋能', '赋能·迅速', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能·通牒', 'wiki', '通牒赋能', '赋能·通牒', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能·速攻', 'wiki', '速攻赋能', '赋能·速攻', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能·雕塑', 'wiki', '雕塑赋能', '赋能·雕塑', CURRENT_TIMESTAMP, 0),
    ('wiki:赋能·黩武', 'wiki', '黩武赋能', '赋能·黩武', CURRENT_TIMESTAMP, 0),
    ('wiki:赐福赋能', 'wiki', '赐福赋能', '赐福赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:辐照赋能', 'wiki', '辐照赋能', '辐照赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:迅速赋能', 'wiki', '迅速赋能', '迅速赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:近战·刃影', 'wiki', '近战刃影', '近战·刃影', CURRENT_TIMESTAMP, 0),
    ('wiki:近战·同化', 'wiki', '近战同化', '近战·同化', CURRENT_TIMESTAMP, 0),
    ('wiki:近战·坚壁', 'wiki', '近战坚壁', '近战·坚壁', CURRENT_TIMESTAMP, 0),
    ('wiki:近战·报复', 'wiki', '近战报复', '近战·报复', CURRENT_TIMESTAMP, 0),
    ('wiki:近战·无畏', 'wiki', '近战无畏', '近战·无畏', CURRENT_TIMESTAMP, 0),
    ('wiki:近战·暴露', 'wiki', '近战暴露', '近战·暴露', CURRENT_TIMESTAMP, 0),
    ('wiki:近战·渐强', 'wiki', '近战渐强', '近战·渐强', CURRENT_TIMESTAMP, 0),
    ('wiki:近战·漩涡', 'wiki', '近战漩涡', '近战·漩涡', CURRENT_TIMESTAMP, 0),
    ('wiki:近战·疾驰', 'wiki', '近战疾驰', '近战·疾驰', CURRENT_TIMESTAMP, 0),
    ('wiki:近战·苦痛', 'wiki', '近战苦痛', '近战·苦痛', CURRENT_TIMESTAMP, 0),
    ('wiki:通牒赋能', 'wiki', '通牒赋能', '通牒赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:速攻赋能', 'wiki', '速攻赋能', '速攻赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:雕塑赋能', 'wiki', '雕塑赋能', '雕塑赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:霰弹·仇杀', 'wiki', '霰弹仇杀', '霰弹·仇杀', CURRENT_TIMESTAMP, 0),
    ('wiki:魔导·侵略', 'wiki', '魔导侵略', '魔导·侵略', CURRENT_TIMESTAMP, 0),
    ('wiki:魔导·修复', 'wiki', '魔导修复', '魔导·修复', CURRENT_TIMESTAMP, 0),
    ('wiki:魔导·充盈', 'wiki', '魔导充盈', '魔导·充盈', CURRENT_TIMESTAMP, 0),
    ('wiki:魔导·复位', 'wiki', '魔导复位', '魔导·复位', CURRENT_TIMESTAMP, 0),
    ('wiki:魔导·外壳', 'wiki', '魔导外壳', '魔导·外壳', CURRENT_TIMESTAMP, 0),
    ('wiki:魔导·干扰', 'wiki', '魔导干扰', '魔导·干扰', CURRENT_TIMESTAMP, 0),
    ('wiki:魔导·振奋', 'wiki', '魔导振奋', '魔导·振奋', CURRENT_TIMESTAMP, 0),
    ('wiki:魔导·活力', 'wiki', '魔导活力', '魔导·活力', CURRENT_TIMESTAMP, 0),
    ('wiki:魔导·游云', 'wiki', '魔导游云', '魔导·游云', CURRENT_TIMESTAMP, 0),
    ('wiki:魔导·滋养', 'wiki', '魔导滋养', '魔导·滋养', CURRENT_TIMESTAMP, 0),
    ('wiki:魔导·热熔', 'wiki', '魔导热熔', '魔导·热熔', CURRENT_TIMESTAMP, 0),
    ('wiki:魔导·穿破', 'wiki', '魔导穿破', '魔导·穿破', CURRENT_TIMESTAMP, 0),
    ('wiki:魔导·触媒', 'wiki', '魔导触媒', '魔导·触媒', CURRENT_TIMESTAMP, 0),
    ('wiki:魔导·超载', 'wiki', '魔导超载', '魔导·超载', CURRENT_TIMESTAMP, 0),
    ('wiki:魔导·近点', 'wiki', '魔导近点', '魔导·近点', CURRENT_TIMESTAMP, 0),
    ('wiki:魔导·防火墙', 'wiki', '魔导防火墙', '魔导·防火墙', CURRENT_TIMESTAMP, 0),
    ('wiki:魔导·韵律', 'wiki', '魔导韵律', '魔导·韵律', CURRENT_TIMESTAMP, 0),
    ('wiki:魔导·驱动', 'wiki', '魔导驱动', '魔导·驱动', CURRENT_TIMESTAMP, 0),
    ('wiki:黩武赋能', 'wiki', '黩武赋能', '黩武赋能', CURRENT_TIMESTAMP, 0),
    ('wiki:齐乌', 'wiki', '齐乌', '齐乌', CURRENT_TIMESTAMP, 0),
    ('wiki:齐哈', 'wiki', '齐哈', '齐哈', CURRENT_TIMESTAMP, 0),
    ('wiki:齐塞', 'wiki', '齐塞', '齐塞', CURRENT_TIMESTAMP, 0),
    ('wiki:齐奥', 'wiki', '齐奥', '齐奥', CURRENT_TIMESTAMP, 0),
    ('wiki:齐阿', 'wiki', '齐阿', '齐阿', CURRENT_TIMESTAMP, 0)
ON CONFLICT (record_key) DO NOTHING;

-- 命令纹章和市场排行类别采用 NNM 已采集的 Warframe 官方 IMAGE 纹理。
-- 路径与内容哈希指向同一张素材，保留已存在的人工映射。
INSERT INTO nnmbot.wf_community_reference_mapping
    (record_key, mapping_scope, source_key, target_key, updated_at, version)
SELECT 'worldstate-image:command:' || role, 'worldstate-image', 'command:' || role,
    asset_path, CURRENT_TIMESTAMP, 0
FROM (VALUES
    ('alerts', '/Lotus/Interface/Icons/Player/LotusSymbol.png!00_WC8orfy4NOtWelndlH7qmQ'),
    ('invasions', '/Lotus/Interface/Icons/Episodes/Weekly/InvasionMissions.png!00_jxZynD2zjY4B3M4CFkh6Ng'),
    ('market', '/Lotus/Interface/Icons/Sigils/PrimeTraderSigil.png!00_FWJxeCi1bxpwPDdJAzIgMw'),
    ('warframe-ranking', '/Lotus/Interface/Icons/Player/BaroVoidTraderGlyph.png!00_KQ5muZ1H13CGUp16929oDQ'),
    ('warframe-ranking:overview', '/Lotus/Interface/Icons/Player/BaroVoidTraderGlyph.png!00_KQ5muZ1H13CGUp16929oDQ'),
    ('warframe-ranking:warframe', '/Lotus/Interface/Icons/StoreIcons/Warframes/Excalibur.png!00_rogoG1Uk9x46s7X-HwTx1A'),
    ('warframe-ranking:weapon', '/Lotus/Interface/Icons/StoreIcons/Weapons/PrimaryWeapons/Weapons/Braton.png!00_aLP996vHJrrQMBUOfWV4dA'),
    ('warframe-ranking:prime-weapon', '/Lotus/Interface/Icons/StoreIcons/Weapons/PrimaryWeapons/Weapons/BratonPrime.png!00_PCAHas9fsU8PVac+9N1lRg'),
    ('warframe-ranking:primary', '/Lotus/Interface/Icons/Episodes/Daily/CompleteMissionPrimaryWeapon.png!00_V9IZtnFArBspnPs15K1Uvw'),
    ('warframe-ranking:secondary', '/Lotus/Interface/Icons/Episodes/Daily/CompleteMissionSecondaryWeapon.png!00_k72vwgXZLpD-Ui37H9FM-Q'),
    ('warframe-ranking:melee', '/Lotus/Interface/Icons/Episodes/Daily/CompleteMissionMeleeWeapon.png!00_vYB-bBqJZrLirDcTMHGdjA'),
    ('warframe-ranking:mod', '/Lotus/Interface/Icons/Episodes/Daily/FindMod.png!00_+6eMHQFvcOOWCUnzYkQ4Rw'),
    ('warframe-ranking:prime-mod', '/Lotus/Interface/Icons/Episodes/Daily/TransmuteMods.png!00_pnn+xUmGwl5Jkf-j-wcMGQ'),
    ('warframe-ranking:arcane', '/Lotus/Interface/Icons/CosmeticEnhancers/Arcanes/Projections/ArcaneEnergise.png!00_Rq180X+K7xeLzlHptKlpgA'),
    ('warframe-ranking:relic', '/Lotus/Interface/Icons/Relics/RelicAxiA.png!00_Y7Yqi0KKUYDf-XOiKVHGOQ'),
    ('warframe-ranking:component', '/Lotus/Interface/Icons/StoreIcons/Resources/CraftingComponents/GenericArchwingSystems.png!00_uotWwFz2T4hxqBytVPDuHQ'),
    ('warframe-ranking:companion', '/Lotus/Interface/Icons/StoreIcons/Companions/Sentinels/Types/Carrier.png!00_AomgzWMcQko1jLAUG88DBA'),
    ('warframe-ranking:appearance', '/Lotus/Interface/Icons/StoreIcons/Cosmetics/Helmets/ExcaliburPrimeHelmet.png!00_sX94iTULMpcD1uE4E6MErA'),
    ('warframe-ranking:material', '/Lotus/Interface/Icons/StoreIcons/Resources/CraftingComponents/ArgonCrystal.png!00_se0cgRFlo90W8INxR3nTQA'),
    ('warframe-ranking:other', '/Lotus/Interface/Icons/Episodes/Weekly/AyatanSculptures.png!00_05LhfVCuvUgN+o1AcMnnJg'),
    ('warframe-ranking:riven', '/Lotus/Interface/Icons/StoreIcons/Gear/RivenCipher.png!00_EZkOI6rJOd1Xia3tcX2QlA'),
    ('warframe-ranking:riven-rifle', '/Lotus/Interface/Icons/StoreIcons/Weapons/PrimaryWeapons/Weapons/Braton.png!00_aLP996vHJrrQMBUOfWV4dA'),
    ('warframe-ranking:riven-shotgun', '/Lotus/Interface/Icons/StoreIcons/Weapons/PrimaryWeapons/Weapons/Hek.png!00_IyNMZLrLYJub+eCvoxh0ag'),
    ('warframe-ranking:riven-pistol', '/Lotus/Interface/Icons/StoreIcons/Weapons/SecondaryWeapons/Weapons/Lex.png!00_l7uQLoXyqpwGe3Wg8CbN5g'),
    ('warframe-ranking:riven-melee', '/Lotus/Interface/Icons/StoreIcons/Weapons/MeleeWeapons/Weapons/Skana.png!00_bmOTwJx1ub-wL0Y+L9JzqA'),
    ('warframe-ranking:riven-archgun', '/Lotus/Interface/Icons/Store/NewUI/SummonArchwingGun.png!00_xAvud1Cw1afAKQ+Ve6Fx7g')
) AS icons(role, asset_path)
ON CONFLICT (record_key) DO NOTHING;

-- 其余命令场景使用已核验的官方 IMAGE 纹理，紫卡融合与紫卡走势复用紫卡碎片。
-- 已有默认徽记按官方素材更新，保留不同于旧默认地址的手工覆盖。
WITH badges (role, asset_path, previous_path) AS (
    VALUES
    ('bind', '/Lotus/Interface/Icons/StoreIcons/Gear/Cipher.png!00_JdpdA31Aail1zibuJ04XPw', NULL),
    ('calendar-1999', '/Lotus/Interface/Icons/StoreIcons/MiscItems/Gifts/DigitalPhone.png!00_lmY3kvCBC2tVE88iiGfqQw', '/Lotus/Interface/Icons/Syndicates/FactionHexLevel5.png!00_yH5mpdvj6EFmkLqX2dqBQw'),
    ('circuit-hard', '/Lotus/Interface/Icons/StoreIcons/Weapons/IncarnonWeapons/BratonIncarnonAdapter.png!00_2GoRNk2Va8Jlco6OMo02xQ', NULL),
    ('circuit', '/Lotus/Interface/Icons/StoreIcons/Cosmetics/Sigils/DuviriDragonSigil.png!00_8OzU4QflGV5yqjAMBZDUOw', NULL),
    ('clan-initiative', '/Lotus/Interface/Icons/StoreIcons/Emblems/ClanEmblemHolo.png!00_kBUjZdD0e779yNX3xVncSA', NULL),
    ('construction-progress', '/Lotus/Interface/Icons/StoreIcons/Gear/FomorianDisruptor.png!00_33JCnkeX+TIqmSW9Qm0eFw', NULL),
    ('cycles', '/Lotus/Interface/Icons/Episodes/Weekly/NightAndDay.png!00_kcfevyhcpCWiiHcwZALFJQ', NULL),
    ('daily-deals', '/Lotus/Interface/Icons/StoreIcons/ShipDecos/Bobbleheads/BobbleheadDarvo.png!00_suDfBXgHmfvT9ME3Zzgwlw', NULL),
    ('deep-archimedeas', '/Lotus/Interface/Icons/Syndicates/FactionSigilNecraloidLevel2.png!00_6rKPpn+oIGPYRty-IpdX+g', NULL),
    ('descents', '/Lotus/Interface/Icons/Abilities/UrielDemonium.png!00_g8+CQ-FvRO-lQ5CtBlDUWQ', NULL),
    ('efficient-arbitration', '/Lotus/Interface/Icons/Player/Syndicates/ArbitersHexisAvatar.png!00_0xyJ6lraK4eTyezL4JUuiA', NULL),
    ('events', '/Lotus/Interface/Icons/Sigils/SplashEventIcon.png!00_wIscXOgcIFmdkeKNyrkzLA', NULL),
    ('flash-sales', '/Lotus/Interface/Icons/StoreIcons/Boosters/CreditBoosterSilver.png!00_dz+5reGTRauuXR56gZgdQQ', NULL),
    ('forum-loadout', '/Lotus/Interface/Icons/Episodes/Weekly/FormaWeapons.png!00_8HD-HsFu3c5IC9PoEvsoSw', NULL),
    ('global-upgrades', '/Lotus/Interface/Icons/StoreIcons/Boosters/AffinityBoosterGold.png!00_hRlLG4FHI16BijoeOetVvg', NULL),
    ('gold-trash', '/Lotus/Interface/Icons/StoreIcons/Currency/Ducat.png!00_-49OhiZUiif4NhKrOS8EpA', NULL),
    ('help', '/Lotus/Interface/Icons/Episodes/Weekly/HelpClem.png!00_XajtLD78SOpr8Ki95l2LNQ', NULL),
    ('hex-archimedeas', '/Lotus/Interface/Icons/Player/KayaPixelGlyph.png!00_CLCWvXSMd1iOkYdjEhMLQg', '/Lotus/Interface/Icons/Syndicates/FactionHexLevel5.png!00_yH5mpdvj6EFmkLqX2dqBQw'),
    ('in-game-market', '/Lotus/Interface/Icons/StoreIcons/MiscItems/CorpusExecutiveTrade.png!00_iYVcQFmCxv7zU9ewBcx5hQ', NULL),
    ('jm', '/Lotus/Interface/Icons/StoreIcons/ShipDecos/Decorations/YareliQuestComic.png!00_gGj3sEJGbNgX20aJpSubrQ', NULL),
    ('kuva-missions', '/Lotus/Interface/Icons/Episodes/Weekly/CompleteKuvaSiphonMissions.png!00_fvtdbJdTOARkQWlwoskN-g', NULL),
    ('market-batch-price', '/Lotus/Interface/Icons/StoreIcons/Currency/CorpusCreditCardMedium.png!00_yT3Wyuyu4pp995e9W13qnQ', NULL),
    ('market-lich', '/Lotus/Interface/Icons/Sigils/KuvaLichSigil.png!00_nAUjS-ttePyDWX0xW8Qkiw', NULL),
    ('market-riven', '/Lotus/Interface/Icons/StoreIcons/Gear/RivenCipher.png!00_EZkOI6rJOd1Xia3tcX2QlA', NULL),
    ('market:product-trend', '/Lotus/Interface/Icons/StoreIcons/Currency/CorpusCreditCardHigh.png!00_vJOgLs7rn60VxoMjIjpe1w', NULL),
    ('news', '/Lotus/Interface/Icons/StoreIcons/Emblems/RadioLegionEmblem.png!00_BrirvywkNr-yQLazZe5muw', NULL),
    ('relics', '/Lotus/Interface/Icons/Relics/RelicLithA.png!00_o+aB7CHT3LXTVTU2TWHRgw', NULL),
    ('riven-analyse', '/Lotus/Interface/Icons/Episodes/Daily/FindMod.png!00_+6eMHQFvcOOWCUnzYkQ4Rw', NULL),
    ('riven-price-trend', '/Lotus/Interface/Icons/StoreIcons/Consumables/RivenFragment.png!00_eRRMcWZURkoRHAuTkGm6iw', NULL),
    ('sentient-outposts', '/Lotus/Interface/Icons/StoreIcons/Currency/AnomalyShard.png!00_4V331h9pBKPQgIXUfPB0GA', NULL),
    ('sign-in', '/Lotus/Interface/Icons/Player/LoginGlyphA.png!00_1Fhj9JwzhXFAwbBhbqOEfQ', NULL),
    ('silver-trash', '/Lotus/Interface/Icons/Relics/RelicMesoA.png!00_7sltmEHPJwdU-LSMPdrFTA', NULL),
    ('status', '/Lotus/Interface/Icons/Player/Community10YearOrdis.png!00_7eOcS+wSWj5O2YW-P7tPmg', NULL),
    ('steel-fissures', '/Lotus/Interface/Icons/Episodes/Hardcore/UnlockRelicsHardcore.png!00_3sYn2zgrUfHF9c2RB46VQw', '/Lotus/Interface/Icons/Episodes/Hardcore/CompleteSteelPathMissions.png!00_6+eGtR3DnMUeD6+zoH3UOg'),
    ('steel-incursions', '/Lotus/Interface/Icons/Episodes/Hardcore/KillEnemiesonTheSteelPath.png!00_PisAemL1s5hWoW9ZuJ-FiA', NULL),
    ('subscribe', '/Lotus/Interface/Icons/Sigils/AmirHijackRadioSigil.png!00_8bYIaF23f+F5-BjVnvQGUg', NULL),
    ('syndicate-missions', '/Lotus/Interface/Icons/Episodes/Weekly/SyndicateDailies.png!00_3wENTlEEL6aeUDTqe5ErPA', NULL),
    ('tau-bounties', '/Lotus/Interface/Icons/StoreIcons/Resources/Tau/TwelveResourceCurrencyItem.png!00_wmS3EJ2oRT+tq-ahZI3zNA', 'https://www-static.warframe.com/uploads/11d3f7cae3ee6c1739bd16c2358109fa.png'),
    ('temporary-activities', '/Lotus/Interface/Icons/StoreIcons/ShipDecos/Decorations/ArthurPager.png!00_08LpXBVjweQyPRlWn8zh8Q', NULL),
    ('translation', '/Lotus/Interface/Icons/StoreIcons/Gear/OrokinCipher.png!00_wxT1DSt5lrzdwCH-UoyiOQ', NULL),
    ('twitch-drops', '/Lotus/Interface/Icons/Sigils/TwitchDropSigil.png!00_uJVXCaGjec9G38pPGvUIiw', NULL),
    ('unsubscribe', '/Lotus/Interface/Icons/Sigils/RadioLegionSigil.png!00_EATZib44KQPtUCLUAyns8g', NULL),
    ('vault-trader', '/Lotus/Interface/Icons/StoreIcons/Currency/Aya.png!00_g2EgEhh1p-TqSO9xMU-LgQ', NULL),
    ('void-trader', '/Lotus/Interface/Icons/Player/GlyphBaro.png!00_kD3z+IOEoJCxKAPvSByqug', '/Lotus/Interface/Icons/Player/BaroKiteerAvatar.png!00_8RoX+EEsi+DO0i4lMx2PRQ'),
    ('watch-list', '/Lotus/Interface/Icons/StoreIcons/MiscItems/Gifts/Notepad.png!00_yHkxnjZP3Uf2HoUp6Zx6JQ', NULL),
    ('weapon-vendors', '/Lotus/Interface/Icons/Sigils/CorpusLichSigil.png!00_Cm2Iz4wc5zYRgDgz3f4QhA', NULL),
    ('wiki', '/Lotus/Interface/Icons/Episodes/Daily/CodexScan.png!00_P6cBIk1pHYGstjBga+O8Uw', NULL),
    ('riven-splice', '/Lotus/Interface/Icons/StoreIcons/Consumables/RivenFragment.png!00_eRRMcWZURkoRHAuTkGm6iw', NULL)
)
INSERT INTO nnmbot.wf_community_reference_mapping AS mapping
    (record_key, mapping_scope, source_key, target_key, updated_at, version)
SELECT 'worldstate-image:command:' || role, 'worldstate-image', 'command:' || role,
    asset_path, CURRENT_TIMESTAMP, CASE WHEN role = 'circuit' THEN 1 ELSE 0 END
FROM badges
ON CONFLICT (record_key) DO UPDATE
SET target_key = EXCLUDED.target_key, updated_at = CURRENT_TIMESTAMP, version = mapping.version + 1
WHERE mapping.mapping_scope = EXCLUDED.mapping_scope
    AND mapping.source_key = EXCLUDED.source_key
    AND mapping.target_key = (
        SELECT previous_path FROM badges WHERE 'command:' || role = EXCLUDED.source_key
    )
    AND mapping.target_key IS DISTINCT FROM EXCLUDED.target_key;

-- 扎里曼普通敌人等级来自已采纳的官方赏金掉落表。钢铁档位按普通等级区间维护。
-- 官方 35.5 更新为扎里曼各赏金加入钢铁变体，官方 28.1 更新规定始源星系钢铁敌人等级提高 100。
-- https://www.warframe.com/en/patch-notes/pc/35-5-0
-- https://www.warframe.com/en/patch-notes/pc/28-1-0
INSERT INTO nnmbot.wf_community_reference_mapping
    (record_key, mapping_scope, source_key, target_key, updated_at, version)
SELECT 'bounty-difficulty:' || source_key, 'bounty-difficulty', source_key, level_range, CURRENT_TIMESTAMP, 0
FROM (VALUES
    ('ZarimanSyndicate/50-55/steel-path', '150-155'),
    ('ZarimanSyndicate/60-65/steel-path', '160-165'),
    ('ZarimanSyndicate/70-75/steel-path', '170-175'),
    ('ZarimanSyndicate/90-95/steel-path', '190-195'),
    ('ZarimanSyndicate/110-115/steel-path', '210-215')
) AS profiles(source_key, level_range)
ON CONFLICT (record_key) DO NOTHING;

-- 灰机 Warframe 中文 Wiki 已核对页面、条目英文名和站内重定向。核对清单位于 sql/wiki/verified_pages_20261213.tsv。
-- 同键保留已有人工映射，便于重复执行。
SET LOCAL standard_conforming_strings = on;

INSERT INTO nnmbot.wf_community_term (record_key, term_group, english_text, chinese_text, updated_at, version) VALUES
    ('wiki:Beating Heartstrings', 'wiki', '律动心弦', 'Beating Heartstrings', CURRENT_TIMESTAMP, 0),
    ('wiki:Carbides', 'wiki', '碳化物', 'Carbides', CURRENT_TIMESTAMP, 0),
    ('wiki:Crystal Fragment', 'wiki', '水晶碎片', 'Crystal Fragment', CURRENT_TIMESTAMP, 0),
    ('wiki:Entropic Kuva', 'wiki', '熵之赤毒', 'Entropic Kuva', CURRENT_TIMESTAMP, 0),
    ('wiki:Fate Pearl', 'wiki', '命运之珠', 'Fate Pearl', CURRENT_TIMESTAMP, 0),
    ('wiki:Follie的狩猎/掉落表', 'wiki', 'Follie的狩猎/掉落表', 'Follie的狩猎/掉落表', CURRENT_TIMESTAMP, 0),
    ('wiki:Narin', 'wiki', 'Narin', 'Narin', CURRENT_TIMESTAMP, 0),
    ('wiki:Nullstones', 'wiki', '虚无碎片', 'Nullstones', CURRENT_TIMESTAMP, 0),
    ('wiki:Primed Animal Instinct', 'wiki', '动物本能Prime', 'Primed Animal Instinct', CURRENT_TIMESTAMP, 0),
    ('wiki:Rania Crystal Fragment', 'wiki', '水晶碎片', 'Rania Crystal Fragment', CURRENT_TIMESTAMP, 0),
    ('wiki:Release Vestigial Motes', 'wiki', '残存微粒', 'Release Vestigial Motes', CURRENT_TIMESTAMP, 0),
    ('wiki:The Icebind', 'wiki', '冰封羁绊', 'The Icebind', CURRENT_TIMESTAMP, 0),
    ('wiki:Umbra系列MOD', 'wiki', 'Umbra系列MOD', 'Umbra系列MOD', CURRENT_TIMESTAMP, 0),
    ('wiki:Vainthorn', 'wiki', '浮华荆棘', 'Vainthorn', CURRENT_TIMESTAMP, 0),
    ('wiki:Vessel Capillaries', 'wiki', '承载体毛细血管', 'Vessel Capillaries', CURRENT_TIMESTAMP, 0),
    ('wiki:Vestigial Motes', 'wiki', '残存微粒', 'Vestigial Motes', CURRENT_TIMESTAMP, 0),
    ('wiki:中继站', 'wiki', '中继站', '中继站', CURRENT_TIMESTAMP, 0),
    ('wiki:伺航', 'wiki', '伺航', '伺航', CURRENT_TIMESTAMP, 0),
    ('wiki:冥王星比邻星域/奖励', 'wiki', '冥王星比邻星域/奖励', '冥王星比邻星域/奖励', CURRENT_TIMESTAMP, 0),
    ('wiki:冰冷雪崩', 'wiki', '冰冷雪崩', '冰冷雪崩', CURRENT_TIMESTAMP, 0),
    ('wiki:冰封羁绊', 'wiki', '冰封羁绊', '冰封羁绊', CURRENT_TIMESTAMP, 0),
    ('wiki:动物本能Prime', 'wiki', '动物本能Prime', '动物本能Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:卓越者', 'wiki', '卓越者', '卓越者', CURRENT_TIMESTAMP, 0),
    ('wiki:合一众指挥官', 'wiki', '合一众指挥官', '合一众指挥官', CURRENT_TIMESTAMP, 0),
    ('wiki:土星比邻星域', 'wiki', '土星比邻星域', '土星比邻星域', CURRENT_TIMESTAMP, 0),
    ('wiki:土星比邻星域/奖励', 'wiki', '土星比邻星域/奖励', '土星比邻星域/奖励', CURRENT_TIMESTAMP, 0),
    ('wiki:地球比邻星域/奖励', 'wiki', '地球比邻星域/奖励', '地球比邻星域/奖励', CURRENT_TIMESTAMP, 0),
    ('wiki:堕落全息密钥', 'wiki', '堕落全息密钥', '堕落全息密钥', CURRENT_TIMESTAMP, 0),
    ('wiki:夜灵', 'wiki', '夜灵', '夜灵', CURRENT_TIMESTAMP, 0),
    ('wiki:夜灵碎片', 'wiki', '夜灵碎片', '夜灵碎片', CURRENT_TIMESTAMP, 0),
    ('wiki:夜灵诱饵', 'wiki', '夜灵诱饵', '夜灵诱饵', CURRENT_TIMESTAMP, 0),
    ('wiki:天王星比邻星域', 'wiki', '天王星比邻星域', '天王星比邻星域', CURRENT_TIMESTAMP, 0),
    ('wiki:巨人战舰干扰器', 'wiki', '巨人战舰干扰器', '巨人战舰干扰器', CURRENT_TIMESTAMP, 0),
    ('wiki:巴罗尔巨人战舰', 'wiki', '巴罗尔巨人战舰', '巴罗尔巨人战舰', CURRENT_TIMESTAMP, 0),
    ('wiki:幻纹', 'wiki', '幻纹', '幻纹', CURRENT_TIMESTAMP, 0),
    ('wiki:弗莱尔', 'wiki', '弗莱尔', '弗莱尔', CURRENT_TIMESTAMP, 0),
    ('wiki:强力切换', 'wiki', '强力切换', '强力切换', CURRENT_TIMESTAMP, 0),
    ('wiki:彩色墨痕', 'wiki', '彩色墨痕', '彩色墨痕', CURRENT_TIMESTAMP, 0),
    ('wiki:律动心弦', 'wiki', '律动心弦', '律动心弦', CURRENT_TIMESTAMP, 0),
    ('wiki:承载体毛细血管', 'wiki', '承载体毛细血管', '承载体毛细血管', CURRENT_TIMESTAMP, 0),
    ('wiki:新纪之战/文录', 'wiki', '新纪之战/文录', '新纪之战/文录', CURRENT_TIMESTAMP, 0),
    ('wiki:暗影纤维', 'wiki', '暗影纤维', '暗影纤维', CURRENT_TIMESTAMP, 0),
    ('wiki:有罪之人', 'wiki', '有罪之人', '有罪之人', CURRENT_TIMESTAMP, 0),
    ('wiki:武器对比/主要', 'wiki', '武器对比/主要', '武器对比/主要', CURRENT_TIMESTAMP, 0),
    ('wiki:歼灭/奖励', 'wiki', '歼灭/奖励', '歼灭/奖励', CURRENT_TIMESTAMP, 0),
    ('wiki:残存微粒', 'wiki', '残存微粒', '残存微粒', CURRENT_TIMESTAMP, 0),
    ('wiki:海王星比邻星域/奖励', 'wiki', '海王星比邻星域/奖励', '海王星比邻星域/奖励', CURRENT_TIMESTAMP, 0),
    ('wiki:炎晶合金', 'wiki', '炎晶合金', '炎晶合金', CURRENT_TIMESTAMP, 0),
    ('wiki:熵之赤毒', 'wiki', '熵之赤毒', '熵之赤毒', CURRENT_TIMESTAMP, 0),
    ('wiki:电击', 'wiki', '电击', '电击', CURRENT_TIMESTAMP, 0),
    ('wiki:破坏者', 'wiki', '破坏者', '破坏者', CURRENT_TIMESTAMP, 0),
    ('wiki:碳化物', 'wiki', '碳化物', '碳化物', CURRENT_TIMESTAMP, 0),
    ('wiki:纳米孢子', 'wiki', '纳米孢子', '纳米孢子', CURRENT_TIMESTAMP, 0),
    ('wiki:终幕', 'wiki', '终幕', '终幕', CURRENT_TIMESTAMP, 0),
    ('wiki:翻滚防护', 'wiki', '翻滚防护', '翻滚防护', CURRENT_TIMESTAMP, 0),
    ('wiki:聚精会神', 'wiki', '聚精会神', '聚精会神', CURRENT_TIMESTAMP, 0),
    ('wiki:荣誉勋章', 'wiki', '荣誉勋章', '荣誉勋章', CURRENT_TIMESTAMP, 0),
    ('wiki:虚无碎片', 'wiki', '虚无碎片', '虚无碎片', CURRENT_TIMESTAMP, 0),
    ('wiki:虚空天使', 'wiki', '虚空天使', '虚空天使', CURRENT_TIMESTAMP, 0),
    ('wiki:融合', 'wiki', '融合', '融合', CURRENT_TIMESTAMP, 0),
    ('wiki:装填速度', 'wiki', '装填速度', '装填速度', CURRENT_TIMESTAMP, 0),
    ('wiki:遗迹（九重天）', 'wiki', '遗迹（九重天）', '遗迹（九重天）', CURRENT_TIMESTAMP, 0),
    ('wiki:遗迹残骸储藏箱/奖励', 'wiki', '遗迹残骸储藏箱/奖励', '遗迹残骸储藏箱/奖励', CURRENT_TIMESTAMP, 0),
    ('wiki:金星比邻星域/奖励', 'wiki', '金星比邻星域/奖励', '金星比邻星域/奖励', CURRENT_TIMESTAMP, 0),
    ('wiki:钛', 'wiki', '钛', '钛', CURRENT_TIMESTAMP, 0),
    ('wiki:闪亮的夜灵碎片', 'wiki', '闪亮的夜灵碎片', '闪亮的夜灵碎片', CURRENT_TIMESTAMP, 0),
    ('wiki:青春峰顶', 'wiki', '青春峰顶', '青春峰顶', CURRENT_TIMESTAMP, 0),
    ('wiki:高阶充能弹膛', 'wiki', '高阶充能弹膛', '高阶充能弹膛', CURRENT_TIMESTAMP, 0)
ON CONFLICT (record_key) DO NOTHING;

-- 仅在数据库仍使用旧自映射时改为核实的重定向目标。
INSERT INTO nnmbot.wf_community_term AS term (record_key, term_group, english_text, chinese_text, updated_at, version) VALUES
    ('wiki:Corrupted Holokey', 'wiki', '堕落全息密钥', 'Corrupted Holokey', CURRENT_TIMESTAMP, 0)
ON CONFLICT (record_key) DO UPDATE
SET english_text = EXCLUDED.english_text, updated_at = CURRENT_TIMESTAMP, version = term.version + 1
WHERE term.term_group = EXCLUDED.term_group
    AND term.chinese_text = EXCLUDED.chinese_text
    AND term.english_text = EXCLUDED.chinese_text
    AND term.english_text IS DISTINCT FROM EXCLUDED.english_text;

-- 已采纳的 NNM 游戏双语名称与灰机既有目录对照，并核对中文页和站内跳转。核对清单位于 sql/wiki/verified_chinese_names_20261213.tsv。
-- 同键保留已有人工映射，便于重复执行。
SET LOCAL standard_conforming_strings = on;

INSERT INTO nnmbot.wf_community_term (record_key, term_group, english_text, chinese_text, updated_at, version) VALUES
    ('wiki:Baruuk 铃僧外观', 'wiki', 'Baruuk Doan Skin', 'Baruuk 铃僧外观', CURRENT_TIMESTAMP, 0),
    ('wiki:Baruuk 铃僧组合包', 'wiki', 'Baruuk Doan Collection', 'Baruuk 铃僧组合包', CURRENT_TIMESTAMP, 0),
    ('wiki:Ember 燃烬外观', 'wiki', 'Ember Pyraxis Skin', 'Ember 燃烬外观', CURRENT_TIMESTAMP, 0),
    ('wiki:Ember 燃烬组合包', 'wiki', 'Ember Pyraxis Collection', 'Ember 燃烬组合包', CURRENT_TIMESTAMP, 0),
    ('wiki:Excalibur 名望外观', 'wiki', 'Excalibur Prominence Skin', 'Excalibur 名望外观', CURRENT_TIMESTAMP, 0),
    ('wiki:Loki 热忱外观', 'wiki', 'Loki Verv Skin', 'Loki 热忱外观', CURRENT_TIMESTAMP, 0),
    ('wiki:Orokin Catalyst', 'wiki', 'Orokin催化剂', 'Orokin Catalyst', CURRENT_TIMESTAMP, 0),
    ('wiki:Primed Rubedo-Lined Barrel', 'wiki', '红晶枪管Prime', 'Primed Rubedo-Lined Barrel', CURRENT_TIMESTAMP, 0),
    ('wiki:不竭贪婪', 'wiki', '不竭贪婪', '不竭贪婪', CURRENT_TIMESTAMP, 0),
    ('wiki:不绝护甲', 'wiki', 'Negation Armor', '不绝护甲', CURRENT_TIMESTAMP, 0),
    ('wiki:中枢争夺', 'wiki', 'Cephalon Capture', '中枢争夺', CURRENT_TIMESTAMP, 0),
    ('wiki:中枢苏达', 'wiki', '中枢苏达', '中枢苏达', CURRENT_TIMESTAMP, 0),
    ('wiki:主机迁移', 'wiki', '主机迁移', '主机迁移', CURRENT_TIMESTAMP, 0),
    ('wiki:传识', 'wiki', 'Transference', '传识', CURRENT_TIMESTAMP, 0),
    ('wiki:修复支援', 'wiki', 'Repair Dispensary', '修复支援', CURRENT_TIMESTAMP, 0),
    ('wiki:催眠护盾', 'wiki', 'Mesmer Shield', '催眠护盾', CURRENT_TIMESTAMP, 0),
    ('wiki:元素沙暴', 'wiki', 'Elemental Sandstorm', '元素沙暴', CURRENT_TIMESTAMP, 0),
    ('wiki:光子续能器', 'wiki', 'Photon Repeater', '光子续能器', CURRENT_TIMESTAMP, 0),
    ('wiki:内务热忱无人机', 'wiki', 'Domestik Verv Drone', '内务热忱无人机', CURRENT_TIMESTAMP, 0),
    ('wiki:刺骨战吼', 'wiki', 'Piercing Roar', '刺骨战吼', CURRENT_TIMESTAMP, 0),
    ('wiki:剑刃风暴', 'wiki', 'Blade Storm', '剑刃风暴', CURRENT_TIMESTAMP, 0),
    ('wiki:剑刃风暴（MOD）', 'wiki', '剑刃风暴（MOD）', '剑刃风暴（MOD）', CURRENT_TIMESTAMP, 0),
    ('wiki:华丽演出 Prime 坠饰', 'wiki', 'Spektaka Prime Sugatra', '华丽演出 Prime 坠饰', CURRENT_TIMESTAMP, 0),
    ('wiki:华丽演出 Prime 披饰', 'wiki', 'Spektaka Prime Syandana', '华丽演出 Prime 披饰', CURRENT_TIMESTAMP, 0),
    ('wiki:反转脉冲', 'wiki', 'Counter Pulse', '反转脉冲', CURRENT_TIMESTAMP, 0),
    ('wiki:名望幽魂图腾', 'wiki', 'Prominence Wisp Totem', '名望幽魂图腾', CURRENT_TIMESTAMP, 0),
    ('wiki:名望纹章', 'wiki', 'Prominence Sigil', '名望纹章', CURRENT_TIMESTAMP, 0),
    ('wiki:和平使者', 'wiki', 'Peacemaker', '和平使者', CURRENT_TIMESTAMP, 0),
    ('wiki:团队歼夺', 'wiki', 'Team Annihilation', '团队歼夺', CURRENT_TIMESTAMP, 0),
    ('wiki:基因密码模板', 'wiki', '基因密码模板', '基因密码模板', CURRENT_TIMESTAMP, 0),
    ('wiki:堕落恐鸟', 'wiki', 'Corrupted MOA', '堕落恐鸟', CURRENT_TIMESTAMP, 0),
    ('wiki:堕落枪兵', 'wiki', 'Corrupted Lancer', '堕落枪兵', CURRENT_TIMESTAMP, 0),
    ('wiki:堕落者', 'wiki', 'Corrupted', '堕落者', CURRENT_TIMESTAMP, 0),
    ('wiki:堕落船员', 'wiki', 'Corrupted Crewman', '堕落船员', CURRENT_TIMESTAMP, 0),
    ('wiki:堕落虚能者', 'wiki', '堕落虚能者', '堕落虚能者', CURRENT_TIMESTAMP, 0),
    ('wiki:堕落轰击者', 'wiki', 'Corrupted Bombard', '堕落轰击者', CURRENT_TIMESTAMP, 0),
    ('wiki:堕落重型机枪手', 'wiki', 'Corrupted Heavy Gunner', '堕落重型机枪手', CURRENT_TIMESTAMP, 0),
    ('wiki:增生突变', 'wiki', 'Abundant Mutation', '增生突变', CURRENT_TIMESTAMP, 0),
    ('wiki:天蝎', 'wiki', 'Scorpion', '天蝎', CURRENT_TIMESTAMP, 0),
    ('wiki:奥席金属鱼鹰', 'wiki', 'Oxium Osprey', '奥席金属鱼鹰', CURRENT_TIMESTAMP, 0),
    ('wiki:奥罗金', 'wiki', 'Orokin', '奥罗金', CURRENT_TIMESTAMP, 0),
    ('wiki:奥罗金催化剂', 'wiki', 'Orokin催化剂', '奥罗金催化剂', CURRENT_TIMESTAMP, 0),
    ('wiki:奥罗金反应堆', 'wiki', 'Orokin Reactor', '奥罗金反应堆', CURRENT_TIMESTAMP, 0),
    ('wiki:奥罗金无人机', 'wiki', 'Orokin Drone', '奥罗金无人机', CURRENT_TIMESTAMP, 0),
    ('wiki:奥罗金杜卡德金币', 'wiki', '杜卡德金币', '奥罗金杜卡德金币', CURRENT_TIMESTAMP, 0),
    ('wiki:奥罗金遗迹', 'wiki', 'Orokin Derelict', '奥罗金遗迹', CURRENT_TIMESTAMP, 0),
    ('wiki:奴仆契约', 'wiki', 'Thrall Pact', '奴仆契约', CURRENT_TIMESTAMP, 0),
    ('wiki:始源星系', 'wiki', 'Origin System', '始源星系', CURRENT_TIMESTAMP, 0),
    ('wiki:寄生 生命力', 'wiki', 'Parasitic Vitality', '寄生 生命力', CURRENT_TIMESTAMP, 0),
    ('wiki:导路龙骸', 'wiki', 'Guided Effigy', '导路龙骸', CURRENT_TIMESTAMP, 0),
    ('wiki:巨兽', 'wiki', 'Juggernaut', '巨兽', CURRENT_TIMESTAMP, 0),
    ('wiki:布洛卡名望披饰', 'wiki', 'Broca Prominence Syandana', '布洛卡名望披饰', CURRENT_TIMESTAMP, 0),
    ('wiki:帕尔沃斯的姐妹', 'wiki', '帕尔沃斯的姐妹们', '帕尔沃斯的姐妹', CURRENT_TIMESTAMP, 0),
    ('wiki:带电枪管', 'wiki', 'Electrified Barrel', '带电枪管', CURRENT_TIMESTAMP, 0),
    ('wiki:幸存生灵', 'wiki', 'Soul Survivor', '幸存生灵', CURRENT_TIMESTAMP, 0),
    ('wiki:幼体', 'wiki', 'Larva', '幼体', CURRENT_TIMESTAMP, 0),
    ('wiki:幼体爆发', 'wiki', 'Larva Burst', '幼体爆发', CURRENT_TIMESTAMP, 0),
    ('wiki:幽影之护', 'wiki', 'Shield of Shadows', '幽影之护', CURRENT_TIMESTAMP, 0),
    ('wiki:幽暗蔓延', 'wiki', 'Dark Propagation', '幽暗蔓延', CURRENT_TIMESTAMP, 0),
    ('wiki:庇佑护甲', 'wiki', 'Guardian Armor', '庇佑护甲', CURRENT_TIMESTAMP, 0),
    ('wiki:延烧数列', 'wiki', 'Sequence Burn', '延烧数列', CURRENT_TIMESTAMP, 0),
    ('wiki:强化箭袋', 'wiki', 'Empowered Quiver', '强化箭袋', CURRENT_TIMESTAMP, 0),
    ('wiki:强者祝福', 'wiki', 'Champion''s Blessing', '强者祝福', CURRENT_TIMESTAMP, 0),
    ('wiki:强袭', 'wiki', '强袭', '强袭', CURRENT_TIMESTAMP, 0),
    ('wiki:快乐的 Zephyr', 'wiki', 'Happy Zephyr', '快乐的 Zephyr', CURRENT_TIMESTAMP, 0),
    ('wiki:怒焚者', 'wiki', '怒焚者', '怒焚者', CURRENT_TIMESTAMP, 0),
    ('wiki:怨怒报复', 'wiki', 'Vexing Retaliation', '怨怒报复', CURRENT_TIMESTAMP, 0),
    ('wiki:恐鸟', 'wiki', '恐鸟', '恐鸟', CURRENT_TIMESTAMP, 0),
    ('wiki:恐鸟同伴', 'wiki', '恐鸟（同伴）', '恐鸟同伴', CURRENT_TIMESTAMP, 0),
    ('wiki:恐鸟敌人', 'wiki', '恐鸟', '恐鸟敌人', CURRENT_TIMESTAMP, 0),
    ('wiki:战甲霸王', 'wiki', '战甲霸王', '战甲霸王', CURRENT_TIMESTAMP, 0),
    ('wiki:抢劫', 'wiki', '抢劫', '抢劫', CURRENT_TIMESTAMP, 0),
    ('wiki:指数之场', 'wiki', '指数之场', '指数之场', CURRENT_TIMESTAMP, 0),
    ('wiki:摆荡钩索', 'wiki', 'Swing Line', '摆荡钩索', CURRENT_TIMESTAMP, 0),
    ('wiki:时光科研', 'wiki', 'Temporal Archimedea', '时光科研', CURRENT_TIMESTAMP, 0),
    ('wiki:时协炮击', 'wiki', 'Temporal Artillery', '时协炮击', CURRENT_TIMESTAMP, 0),
    ('wiki:时空侵蚀', 'wiki', 'Temporal Erosion', '时空侵蚀', CURRENT_TIMESTAMP, 0),
    ('wiki:星体震荡', 'wiki', 'Cosmic Crush', '星体震荡', CURRENT_TIMESTAMP, 0),
    ('wiki:暗影迷雾', 'wiki', '暗影迷雾', '暗影迷雾', CURRENT_TIMESTAMP, 0),
    ('wiki:月动球', 'wiki', '月动球', '月动球', CURRENT_TIMESTAMP, 0),
    ('wiki:极乐 Prime 披饰', 'wiki', 'Vistapa Prime Syandana', '极乐 Prime 披饰', CURRENT_TIMESTAMP, 0),
    ('wiki:枯竭诅咒', 'wiki', 'Desiccation''s Curse', '枯竭诅咒', CURRENT_TIMESTAMP, 0),
    ('wiki:歼夺', 'wiki', 'Annihilation', '歼夺', CURRENT_TIMESTAMP, 0),
    ('wiki:残响共鸣', 'wiki', 'Resonance', '残响共鸣', CURRENT_TIMESTAMP, 0),
    ('wiki:残酷无息', 'wiki', 'Savage Silence', '残酷无息', CURRENT_TIMESTAMP, 0),
    ('wiki:毒素数列', 'wiki', 'Toxic Sequence', '毒素数列', CURRENT_TIMESTAMP, 0),
    ('wiki:氏族道场', 'wiki', '氏族道场', '氏族道场', CURRENT_TIMESTAMP, 0),
    ('wiki:永恒之护', 'wiki', 'Everlasting Ward', '永恒之护', CURRENT_TIMESTAMP, 0),
    ('wiki:永恒战意', 'wiki', '永恒战意', '永恒战意', CURRENT_TIMESTAMP, 0),
    ('wiki:汲能榨取', 'wiki', 'Vampire Leech', '汲能榨取', CURRENT_TIMESTAMP, 0),
    ('wiki:沃尔上尉', 'wiki', 'Captain Vor', '沃尔上尉', CURRENT_TIMESTAMP, 0),
    ('wiki:泥炭萃取物', 'wiki', '泥炭萃取物', '泥炭萃取物', CURRENT_TIMESTAMP, 0),
    ('wiki:泰坦采集机', 'wiki', '采集机', '泰坦采集机', CURRENT_TIMESTAMP, 0),
    ('wiki:泰坦采集者', 'wiki', '采集机', '泰坦采集者', CURRENT_TIMESTAMP, 0),
    ('wiki:渗透', 'wiki', 'Infiltrate', '渗透', CURRENT_TIMESTAMP, 0),
    ('wiki:火球', 'wiki', 'Fireball', '火球', CURRENT_TIMESTAMP, 0),
    ('wiki:灾变', 'wiki', 'Cataclysm', '灾变', CURRENT_TIMESTAMP, 0),
    ('wiki:炽燃劫掠', 'wiki', 'Blazing Pillage', '炽燃劫掠', CURRENT_TIMESTAMP, 0),
    ('wiki:热忱伊弗利特库狛护甲', 'wiki', 'Verv Ifrit Kubrow Armor', '热忱伊弗利特库狛护甲', CURRENT_TIMESTAMP, 0),
    ('wiki:热忱幻纹', 'wiki', 'Verv Ephemera', '热忱幻纹', CURRENT_TIMESTAMP, 0),
    ('wiki:热忱 救赎者外观', 'wiki', 'Verv Redeemer Skin', '热忱 救赎者外观', CURRENT_TIMESTAMP, 0),
    ('wiki:热忱纹章', 'wiki', 'Verv Sigil', '热忱纹章', CURRENT_TIMESTAMP, 0),
    ('wiki:热忱 绝路外观', 'wiki', 'Verv Rubico Skin', '热忱 绝路外观', CURRENT_TIMESTAMP, 0),
    ('wiki:热能传递', 'wiki', 'Thermal Transfer', '热能传递', CURRENT_TIMESTAMP, 0),
    ('wiki:爆燃安瓿', 'wiki', 'Detonite Ampule', '爆燃安瓿', CURRENT_TIMESTAMP, 0),
    ('wiki:特斯拉电容', 'wiki', 'Tesla Bank', '特斯拉电容', CURRENT_TIMESTAMP, 0),
    ('wiki:狂化突击', 'wiki', 'Hysterical Assault', '狂化突击', CURRENT_TIMESTAMP, 0),
    ('wiki:狂化震怒', 'wiki', 'Enraged', '狂化震怒', CURRENT_TIMESTAMP, 0),
    ('wiki:猛爆致病', 'wiki', 'Teeming Virulence', '猛爆致病', CURRENT_TIMESTAMP, 0),
    ('wiki:猛虎 名望外观', 'wiki', 'Tigris Prominence Skin', '猛虎 名望外观', CURRENT_TIMESTAMP, 0),
    ('wiki:环境灾害', 'wiki', '环境灾害', '环境灾害', CURRENT_TIMESTAMP, 0),
    ('wiki:生命之井', 'wiki', 'Well of Life', '生命之井', CURRENT_TIMESTAMP, 0),
    ('wiki:生命之池', 'wiki', 'Pool of Life', '生命之池', CURRENT_TIMESTAMP, 0),
    ('wiki:电力屏障', 'wiki', 'Electric Shield', '电力屏障', CURRENT_TIMESTAMP, 0),
    ('wiki:电压数列', 'wiki', 'Voltage Sequence', '电压数列', CURRENT_TIMESTAMP, 0),
    ('wiki:电能释放', 'wiki', 'Discharge', '电能释放', CURRENT_TIMESTAMP, 0),
    ('wiki:电路', 'wiki', '电路', '电路', CURRENT_TIMESTAMP, 0),
    ('wiki:碎铁弹片', 'wiki', 'Iron Shrapnel', '碎铁弹片', CURRENT_TIMESTAMP, 0),
    ('wiki:磁吸释放', 'wiki', 'Magnetized Discharge', '磁吸释放', CURRENT_TIMESTAMP, 0),
    ('wiki:穿刺抛体', 'wiki', 'Piercing Navigator', '穿刺抛体', CURRENT_TIMESTAMP, 0),
    ('wiki:突斩', 'wiki', 'Slash Dash', '突斩', CURRENT_TIMESTAMP, 0),
    ('wiki:竞技场', 'wiki', 'Arena', '竞技场', CURRENT_TIMESTAMP, 0),
    ('wiki:精神控制', 'wiki', 'Mind Control', '精神控制', CURRENT_TIMESTAMP, 0),
    ('wiki:精神混乱', 'wiki', 'Chaos', '精神混乱', CURRENT_TIMESTAMP, 0),
    ('wiki:精粹采集机', 'wiki', '采集机', '精粹采集机', CURRENT_TIMESTAMP, 0),
    ('wiki:红晶枪管', 'wiki', '红晶枪管', '红晶枪管', CURRENT_TIMESTAMP, 0),
    ('wiki:红晶枪管Prime', 'wiki', '红晶枪管Prime', '红晶枪管Prime', CURRENT_TIMESTAMP, 0),
    ('wiki:续燃', 'wiki', 'Afterburn', '续燃', CURRENT_TIMESTAMP, 0),
    ('wiki:缓动惊骇', 'wiki', 'Creeping Terrify', '缓动惊骇', CURRENT_TIMESTAMP, 0),
    ('wiki:耗弱链接', 'wiki', '耗弱链接', '耗弱链接', CURRENT_TIMESTAMP, 0),
    ('wiki:聚合吸收', 'wiki', '聚合吸收', '聚合吸收', CURRENT_TIMESTAMP, 0),
    ('wiki:聚合物束', 'wiki', 'Polymer Bundle', '聚合物束', CURRENT_TIMESTAMP, 0),
    ('wiki:致命数列', 'wiki', 'Deadly Sequence', '致命数列', CURRENT_TIMESTAMP, 0),
    ('wiki:致盲掠夺', 'wiki', 'Blinding Reave', '致盲掠夺', CURRENT_TIMESTAMP, 0),
    ('wiki:薇娜丽', 'wiki', '薇娜丽', '薇娜丽', CURRENT_TIMESTAMP, 0),
    ('wiki:蛟龙巡航机', 'wiki', 'Wyrmius', '蛟龙巡航机', CURRENT_TIMESTAMP, 0),
    ('wiki:血色面纱', 'wiki', '血色面纱', '血色面纱', CURRENT_TIMESTAMP, 0),
    ('wiki:街机游戏', 'wiki', 'Ludoplex', '街机游戏', CURRENT_TIMESTAMP, 0),
    ('wiki:裂罅转换器', 'wiki', '裂罅转换器', '裂罅转换器', CURRENT_TIMESTAMP, 0),
    ('wiki:贪婪吸引', 'wiki', 'Greedy Pull', '贪婪吸引', CURRENT_TIMESTAMP, 0),
    ('wiki:超维炼狱', 'wiki', 'The Vast Untime', '超维炼狱', CURRENT_TIMESTAMP, 0),
    ('wiki:践踏加固', 'wiki', 'Reinforcing Stomp', '践踏加固', CURRENT_TIMESTAMP, 0),
    ('wiki:轰击者', 'wiki', 'Bombard', '轰击者', CURRENT_TIMESTAMP, 0),
    ('wiki:远古堕落者', 'wiki', 'Corrupted Ancient', '远古堕落者', CURRENT_TIMESTAMP, 0),
    ('wiki:追猎者', 'wiki', '追猎者', '追猎者', CURRENT_TIMESTAMP, 0),
    ('wiki:野火涌流', 'wiki', 'Balefire Surge', '野火涌流', CURRENT_TIMESTAMP, 0),
    ('wiki:钢化皮肤', 'wiki', 'Iron Skin', '钢化皮肤', CURRENT_TIMESTAMP, 0),
    ('wiki:铁离石', 'wiki', 'Fergolyte', '铁离石', CURRENT_TIMESTAMP, 0),
    ('wiki:长时瘫痪', 'wiki', 'Prolonged Paralysis', '长时瘫痪', CURRENT_TIMESTAMP, 0),
    ('wiki:阴极电流', 'wiki', 'Cathode Current', '阴极电流', CURRENT_TIMESTAMP, 0),
    ('wiki:阿拉德 V', 'wiki', 'Alad V', '阿拉德 V', CURRENT_TIMESTAMP, 0),
    ('wiki:集中箭矢', 'wiki', 'Concentrated Arrow', '集中箭矢', CURRENT_TIMESTAMP, 0),
    ('wiki:静态反应堆 Prime 纹章', 'wiki', 'Static Reactor Prime Sigil', '静态反应堆 Prime 纹章', CURRENT_TIMESTAMP, 0),
    ('wiki:顺风', 'wiki', 'Tail Wind', '顺风', CURRENT_TIMESTAMP, 0),
    ('wiki:飞空 Prime 护甲套装', 'wiki', 'Avia Prime Armor Set', '飞空 Prime 护甲套装', CURRENT_TIMESTAMP, 0),
    ('wiki:飞空 Prime 披饰', 'wiki', 'Avia Prime Syandana', '飞空 Prime 披饰', CURRENT_TIMESTAMP, 0),
    ('wiki:马赫崩毁', 'wiki', 'Mach Crash', '马赫崩毁', CURRENT_TIMESTAMP, 0),
    ('wiki:高压粉碎', 'wiki', 'Fracturing Crush', '高压粉碎', CURRENT_TIMESTAMP, 0),
    ('wiki:魅影魂灵', 'wiki', 'Spectral Spirit', '魅影魂灵', CURRENT_TIMESTAMP, 0)
ON CONFLICT (record_key) DO NOTHING;

-- 仅在数据库仍使用旧自映射时改为核实的重定向目标。
INSERT INTO nnmbot.wf_community_term AS term (record_key, term_group, english_text, chinese_text, updated_at, version) VALUES
    ('wiki:Abating Link', 'wiki', '耗弱链接', 'Abating Link', CURRENT_TIMESTAMP, 0),
    ('wiki:Absorb', 'wiki', '聚合吸收', 'Absorb', CURRENT_TIMESTAMP, 0),
    ('wiki:Assault', 'wiki', '强袭', 'Assault', CURRENT_TIMESTAMP, 0),
    ('wiki:Cephalon Suda', 'wiki', '中枢苏达', 'Cephalon Suda', CURRENT_TIMESTAMP, 0),
    ('wiki:Circuits', 'wiki', '电路', 'Circuits', CURRENT_TIMESTAMP, 0),
    ('wiki:Clan Dojo', 'wiki', '氏族道场', 'Clan Dojo', CURRENT_TIMESTAMP, 0),
    ('wiki:Corrupted Nullifier', 'wiki', '堕落虚能者', 'Corrupted Nullifier', CURRENT_TIMESTAMP, 0),
    ('wiki:Distilling Extractor', 'wiki', '采集机', 'Distilling Extractor', CURRENT_TIMESTAMP, 0),
    ('wiki:Environmental Hazards', 'wiki', '环境灾害', 'Environmental Hazards', CURRENT_TIMESTAMP, 0),
    ('wiki:Eternal War', 'wiki', '永恒战意', 'Eternal War', CURRENT_TIMESTAMP, 0),
    ('wiki:Frame Fighter', 'wiki', '战甲霸王', 'Frame Fighter', CURRENT_TIMESTAMP, 0),
    ('wiki:Genetic Code Template', 'wiki', '基因密码模板', 'Genetic Code Template', CURRENT_TIMESTAMP, 0),
    ('wiki:Heist', 'wiki', '抢劫', 'Heist', CURRENT_TIMESTAMP, 0),
    ('wiki:Host Migration', 'wiki', '主机迁移', 'Host Migration', CURRENT_TIMESTAMP, 0),
    ('wiki:Insatiable', 'wiki', '不竭贪婪', 'Insatiable', CURRENT_TIMESTAMP, 0),
    ('wiki:Ironclad Charge', 'wiki', '铁甲冲锋', 'Ironclad Charge', CURRENT_TIMESTAMP, 0),
    ('wiki:Lunaro', 'wiki', '月动球', 'Lunaro', CURRENT_TIMESTAMP, 0),
    ('wiki:MOA', 'wiki', '恐鸟', 'MOA', CURRENT_TIMESTAMP, 0),
    ('wiki:MOA (Companion)', 'wiki', '恐鸟（同伴）', 'MOA (Companion)', CURRENT_TIMESTAMP, 0),
    ('wiki:Nitain Extract', 'wiki', '泥炭萃取物', 'Nitain Extract', CURRENT_TIMESTAMP, 0),
    ('wiki:Orokin Ducats', 'wiki', '杜卡德金币', 'Orokin Ducats', CURRENT_TIMESTAMP, 0),
    ('wiki:Red Veil', 'wiki', '血色面纱', 'Red Veil', CURRENT_TIMESTAMP, 0),
    ('wiki:Riven Transmuter', 'wiki', '裂罅转换器', 'Riven Transmuter', CURRENT_TIMESTAMP, 0),
    ('wiki:Rubedo-Lined Barrel', 'wiki', '红晶枪管', 'Rubedo-Lined Barrel', CURRENT_TIMESTAMP, 0),
    ('wiki:Scorch', 'wiki', '怒焚者', 'Scorch', CURRENT_TIMESTAMP, 0),
    ('wiki:Shadow Haze', 'wiki', '暗影迷雾', 'Shadow Haze', CURRENT_TIMESTAMP, 0),
    ('wiki:Sisters of Parvos', 'wiki', '帕尔沃斯的姐妹们', 'Sisters of Parvos', CURRENT_TIMESTAMP, 0),
    ('wiki:Stalker', 'wiki', '追猎者', 'Stalker', CURRENT_TIMESTAMP, 0),
    ('wiki:The Index', 'wiki', '指数之场', 'The Index', CURRENT_TIMESTAMP, 0),
    ('wiki:Titan Extractor', 'wiki', '采集机', 'Titan Extractor', CURRENT_TIMESTAMP, 0)
ON CONFLICT (record_key) DO UPDATE
SET english_text = EXCLUDED.english_text, updated_at = CURRENT_TIMESTAMP, version = term.version + 1
WHERE term.term_group = EXCLUDED.term_group
    AND term.chinese_text = EXCLUDED.chinese_text
    AND term.english_text = EXCLUDED.chinese_text
    AND term.english_text IS DISTINCT FROM EXCLUDED.english_text;

-- 只补充市场词条缺少的类别关联，名称、参数和单位由已采纳的官方记录提供。
INSERT INTO nnmbot.wf_community_reference_mapping
    (record_key, mapping_scope, source_key, target_key, updated_at, version)
SELECT 'riven-attribute-tag:' || source_key, 'riven-attribute-tag', source_key, target_key, CURRENT_TIMESTAMP, 0
FROM (VALUES
    ('base_damage_/_melee_damage', 'WeaponMeleeDamageMod'),
    ('damage_vs_corpus', 'WeaponMeleeFactionDamageCorpus'),
    ('damage_vs_grineer', 'WeaponMeleeFactionDamageGrineer'),
    ('damage_vs_infested', 'WeaponMeleeFactionDamageInfested')
) AS tags(source_key, target_key)
ON CONFLICT (record_key) DO NOTHING;

-- 紫卡市场的中文简称、阵营别名与组合词统一使用已采纳的词条编码。
INSERT INTO nnmbot.wf_community_riven_alias (record_key, alias_name, attribute_code, updated_at, version)
SELECT names.alias_name, names.alias_name, names.attribute_code, CURRENT_TIMESTAMP, 0
FROM (VALUES
    ('攻速', 'fire_rate_/_attack_speed'),
    ('射速', 'fire_rate_/_attack_speed'),
    ('攻击速度', 'fire_rate_/_attack_speed'),
    ('弹效', 'ammo_efficiency'),
    ('弹药上限', 'ammo_maximum'),
    ('近战伤害', 'base_damage_/_melee_damage'),
    ('爆炸', 'blast'),
    ('连击获取率', 'chance_to_gain_combo_count'),
    ('额外连击', 'chance_to_gain_extra_combo_count'),
    ('额外连击率', 'chance_to_gain_extra_combo_count'),
    ('初连', 'channeling_damage'),
    ('重效', 'channeling_efficiency'),
    ('冰冻', 'cold_damage'),
    ('连击时间', 'combo_duration'),
    ('连时', 'combo_duration'),
    ('腐蚀', 'corrosive'),
    ('奥罗金伤害', 'damage_to_orokin'),
    ('炽蛇军伤害', 'damage_to_scaldra'),
    ('科腐伤害', 'damage_to_techrot'),
    ('C伤', 'damage_vs_corpus'),
    ('G伤', 'damage_vs_grineer'),
    ('I伤', 'damage_vs_infested'),
    ('电击', 'electric_damage'),
    ('处决', 'finisher_damage'),
    ('毒气', 'gas'),
    ('火伤', 'heat_damage'),
    ('重击蓄力', 'heavy_attack_wind_up_speed'),
    ('重蓄', 'heavy_attack_wind_up_speed'),
    ('弹匣', 'magazine_capacity'),
    ('弹容', 'magazine_capacity'),
    ('收枪装填', 'magazine_reloaded_s_when_holstered'),
    ('磁力', 'magnetic'),
    ('重击伤害', 'melee_damage_on_heavy_attack'),
    ('重击伤', 'melee_damage_on_heavy_attack'),
    ('招架', 'parry_angle'),
    ('弹速', 'projectile_speed'),
    ('辐射', 'radiation'),
    ('后坐力', 'recoil'),
    ('装填', 'reload_speed'),
    ('震地', 'slam_attack_damage'),
    ('震地伤', 'slam_attack_damage'),
    ('异常几率', 'status_chance'),
    ('触发率', 'status_chance'),
    ('异伤', 'status_damage'),
    ('异常伤害', 'status_damage'),
    ('触发时长', 'status_duration'),
    ('异常持续', 'status_duration'),
    ('毒素', 'toxin_damage'),
    ('病毒', 'viral'),
    ('弱点爆率', 'weak_point_critical_chance'),
    ('弱点伤', 'weak_point_damage'),
    ('弱伤', 'weak_point_damage'),
    ('弱点增伤', 'weak_point_damage'),
    ('弱爆率', 'weak_point_critical_chance'),
    ('弱点暴击率', 'weak_point_critical_chance'),
    ('暴击率', 'critical_chance'),
    ('爆击率', 'critical_chance'),
    ('爆击伤害', 'critical_damage'),
    ('双爆', 'critical_chance+critical_damage'),
    ('双暴', 'critical_chance+critical_damage'),
    ('基双暴', 'base_damage_/_melee_damage+critical_chance+critical_damage'),
    ('多双暴', 'multishot+critical_chance+critical_damage'),
    ('冰伤', 'cold_damage'),
    ('电伤', 'electric_damage'),
    ('毒伤', 'toxin_damage'),
    ('毒气伤', 'gas'),
    ('磁伤', 'magnetic'),
    ('腐蚀伤', 'corrosive'),
    ('辐射伤', 'radiation'),
    ('病毒伤', 'viral'),
    ('冲伤', 'impact_damage'),
    ('刺伤', 'puncture_damage'),
    ('切伤', 'slash_damage'),
    ('穿深', 'punch_through'),
    ('对C', 'damage_vs_corpus'),
    ('对G', 'damage_vs_grineer'),
    ('对I', 'damage_vs_infested'),
    ('C歧视', 'damage_vs_corpus'),
    ('G歧视', 'damage_vs_grineer'),
    ('I歧视', 'damage_vs_infested'),
    ('炽蛇伤', 'damage_to_scaldra'),
    ('科腐伤', 'damage_to_techrot'),
    ('后座力', 'recoil'),
    ('弹夹容量', 'magazine_capacity'),
    ('备弹量', 'ammo_maximum'),
    ('上弹速度', 'reload_speed'),
    ('连击时长', 'combo_duration'),
    ('重击蓄力速度', 'heavy_attack_wind_up_speed'),
    ('重击增伤', 'melee_damage_on_heavy_attack'),
    ('砸地伤害', 'slam_attack_damage'),
    ('处决伤', 'finisher_damage'),
    ('异常率', 'status_chance'),
    ('异常时长', 'status_duration'),
    ('状态伤害', 'status_damage')
) AS names(alias_name, attribute_code)
WHERE NOT EXISTS (
    SELECT 1
    FROM nnmbot.wf_community_riven_alias existing
    WHERE existing.record_key = names.alias_name OR existing.alias_name = names.alias_name
)
ON CONFLICT DO NOTHING;

-- 本族的市场分类与紫卡系数类别不同，按已核对的霰弹枪参数计算。
INSERT INTO nnmbot.wf_community_reference_mapping
    (record_key, mapping_scope, source_key, target_key, updated_at, version)
VALUES ('riven-stat-type:bubonico', 'riven-stat-type', 'bubonico', 'shotgun', CURRENT_TIMESTAMP, 0)
ON CONFLICT (record_key) DO NOTHING;

/* 市场信誉图标来自 KingPrimes/DataSource 的市场交易列表素材。
 * https://github.com/KingPrimes/DataSource/blob/main/Template/img/market/icon-smile.png
 *
MIT License

Copyright (c) 2023 KingPrimes

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
*/
INSERT INTO nnmbot.wf_community_reference_mapping
    (record_key, mapping_scope, source_key, target_key, updated_at, version)
VALUES ('worldstate-image:market-reputation', 'worldstate-image', 'market-reputation',
    '/api/bot-template-assets/built-in/market-reputation.png?v=8a5af3a7bab0', CURRENT_TIMESTAMP, 0)
ON CONFLICT (record_key) DO NOTHING;

-- 赋能底座及 MOD 边框，按官方稀有度和卡面系列复用，紫卡保留原图。
-- 素材 WFCD/genesis-assets (Apache-2.0)，原图未改动。
-- https://github.com/WFCD/genesis-assets/tree/b1a88bfc13ede3779ce6d7a44ed8e85105009cc9/img
INSERT INTO nnmbot.wf_community_reference_mapping
    (record_key, mapping_scope, source_key, target_key, updated_at, version)
VALUES
    ('worldstate-image:frame-arcane-base', 'worldstate-image', 'frame-arcane-base', '/api/bot-template-assets/built-in/frame-arcane-base.png?v=5b2e777bc0fc', CURRENT_TIMESTAMP, 0),
    ('worldstate-image:frame-mod-bronze-top', 'worldstate-image', 'frame-mod-bronze-top', '/api/bot-template-assets/built-in/frame-mod-bronze-top.png?v=97a14ea8f5fc', CURRENT_TIMESTAMP, 0),
    ('worldstate-image:frame-mod-bronze-bottom', 'worldstate-image', 'frame-mod-bronze-bottom', '/api/bot-template-assets/built-in/frame-mod-bronze-bottom.png?v=583975b295a6', CURRENT_TIMESTAMP, 0),
    ('worldstate-image:frame-mod-silver-top', 'worldstate-image', 'frame-mod-silver-top', '/api/bot-template-assets/built-in/frame-mod-silver-top.png?v=48a6bc0ebeb2', CURRENT_TIMESTAMP, 0),
    ('worldstate-image:frame-mod-silver-bottom', 'worldstate-image', 'frame-mod-silver-bottom', '/api/bot-template-assets/built-in/frame-mod-silver-bottom.png?v=2f715f3f067d', CURRENT_TIMESTAMP, 0),
    ('worldstate-image:frame-mod-gold-top', 'worldstate-image', 'frame-mod-gold-top', '/api/bot-template-assets/built-in/frame-mod-gold-top.png?v=5bc4ecb68a8f', CURRENT_TIMESTAMP, 0),
    ('worldstate-image:frame-mod-gold-bottom', 'worldstate-image', 'frame-mod-gold-bottom', '/api/bot-template-assets/built-in/frame-mod-gold-bottom.png?v=a9a132fbbd55', CURRENT_TIMESTAMP, 0),
    ('worldstate-image:frame-mod-legendary-top', 'worldstate-image', 'frame-mod-legendary-top', '/api/bot-template-assets/built-in/frame-mod-legendary-top.png?v=ab2c5d991ad6', CURRENT_TIMESTAMP, 0),
    ('worldstate-image:frame-mod-legendary-bottom', 'worldstate-image', 'frame-mod-legendary-bottom', '/api/bot-template-assets/built-in/frame-mod-legendary-bottom.png?v=8ee9c9a78167', CURRENT_TIMESTAMP, 0),
    ('worldstate-image:frame-mod-amalgam-top', 'worldstate-image', 'frame-mod-amalgam-top', '/api/bot-template-assets/built-in/frame-mod-amalgam-top.png?v=b1d17a35ccc1', CURRENT_TIMESTAMP, 0),
    ('worldstate-image:frame-mod-amalgam-bottom', 'worldstate-image', 'frame-mod-amalgam-bottom', '/api/bot-template-assets/built-in/frame-mod-amalgam-bottom.png?v=d1a85406cb92', CURRENT_TIMESTAMP, 0),
    ('worldstate-image:frame-mod-galvanized-top', 'worldstate-image', 'frame-mod-galvanized-top', '/api/bot-template-assets/built-in/frame-mod-galvanized-top.png?v=af53a9b4924a', CURRENT_TIMESTAMP, 0),
    ('worldstate-image:frame-mod-galvanized-bottom', 'worldstate-image', 'frame-mod-galvanized-bottom', '/api/bot-template-assets/built-in/frame-mod-galvanized-bottom.png?v=7e32d96be614', CURRENT_TIMESTAMP, 0),
    ('worldstate-image:frame-mod-peculiar-top', 'worldstate-image', 'frame-mod-peculiar-top', '/api/bot-template-assets/built-in/frame-mod-peculiar-top.png?v=dc65bb0e9de3', CURRENT_TIMESTAMP, 0),
    ('worldstate-image:frame-mod-peculiar-bottom', 'worldstate-image', 'frame-mod-peculiar-bottom', '/api/bot-template-assets/built-in/frame-mod-peculiar-bottom.png?v=7bb188413fbf', CURRENT_TIMESTAMP, 0)
ON CONFLICT (record_key) DO NOTHING;

COMMIT;
