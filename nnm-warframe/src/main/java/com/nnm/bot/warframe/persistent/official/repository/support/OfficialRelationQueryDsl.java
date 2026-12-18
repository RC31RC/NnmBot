package com.nnm.bot.warframe.persistent.official.repository.support;

import static com.nnm.bot.warframe.persistent.official.constant.OfficialQueryAliases.ROW;
import com.nnm.bot.warframe.persistent.official.pojo.dto.support.OfficialRelationRowDTO;
import com.querydsl.jpa.impl.JPAQueryFactory;
import java.util.Collection;
import java.util.List;

/** 各官方关系表的强类型 QueryDSL 标量投影与批量 DML。由模型生成器维护。 */
public final class OfficialRelationQueryDsl {
    /** 按关系表名分派静态查询和批量写操作，无需持有实例。 */
    private OfficialRelationQueryDsl() {}

    /**
     * 查询官方关系表指定主记录的类型化标量投影。
     *
     * @param query 执行查询的 QueryDSL 工厂。
     * @param table 官方关系表名。
     * @param ids 待查询的主记录标识。
     * @return 按记录标识排序的关系行投影。
     */
    public static List<OfficialRelationRowDTO> select(JPAQueryFactory query, String table, Collection<Long> ids) {
        if (ids.isEmpty())
            return List.of();
        return switch (part(table)) {
            case 0 -> OfficialRelationQueryDslPart00.select(query, table, ids);
            case 1 -> OfficialRelationQueryDslPart01.select(query, table, ids);
            case 2 -> OfficialRelationQueryDslPart02.select(query, table, ids);
            case 3 -> OfficialRelationQueryDslPart03.select(query, table, ids);
            case 4 -> OfficialRelationQueryDslPart04.select(query, table, ids);
            case 5 -> OfficialRelationQueryDslPart05.select(query, table, ids);
            case 6 -> OfficialRelationQueryDslPart06.select(query, table, ids);
            case 7 -> OfficialRelationQueryDslPart07.select(query, table, ids);
            case 8 -> OfficialRelationQueryDslPart08.select(query, table, ids);
            case 9 -> OfficialRelationQueryDslPart09.select(query, table, ids);
            case 10 -> OfficialRelationQueryDslPart10.select(query, table, ids);
            case 11 -> OfficialRelationQueryDslPart11.select(query, table, ids);
            case 12 -> OfficialRelationQueryDslPart12.select(query, table, ids);
            case 13 -> OfficialRelationQueryDslPart13.select(query, table, ids);
            case 14 -> OfficialRelationQueryDslPart14.select(query, table, ids);
            case 15 -> OfficialRelationQueryDslPart15.select(query, table, ids);
            case 16 -> OfficialRelationQueryDslPart16.select(query, table, ids);
            case 17 -> OfficialRelationQueryDslPart17.select(query, table, ids);
            case 18 -> OfficialRelationQueryDslPart18.select(query, table, ids);
            case 19 -> OfficialRelationQueryDslPart19.select(query, table, ids);
            case 20 -> OfficialRelationQueryDslPart20.select(query, table, ids);
            case 21 -> OfficialRelationQueryDslPart21.select(query, table, ids);
            case 22 -> OfficialRelationQueryDslPart22.select(query, table, ids);
            case 23 -> OfficialRelationQueryDslPart23.select(query, table, ids);
            case 24 -> OfficialRelationQueryDslPart24.select(query, table, ids);
            case 25 -> OfficialRelationQueryDslPart25.select(query, table, ids);
            case 26 -> OfficialRelationQueryDslPart26.select(query, table, ids);
            case 27 -> OfficialRelationQueryDslPart27.select(query, table, ids);
            case 28 -> OfficialRelationQueryDslPart28.select(query, table, ids);
            case 29 -> OfficialRelationQueryDslPart29.select(query, table, ids);
            case 30 -> OfficialRelationQueryDslPart30.select(query, table, ids);
            case 31 -> OfficialRelationQueryDslPart31.select(query, table, ids);
            case 32 -> OfficialRelationQueryDslPart32.select(query, table, ids);
            case 33 -> OfficialRelationQueryDslPart33.select(query, table, ids);
            case 34 -> OfficialRelationQueryDslPart34.select(query, table, ids);
            case 35 -> OfficialRelationQueryDslPart35.select(query, table, ids);
            case 36 -> OfficialRelationQueryDslPart36.select(query, table, ids);
            case 37 -> OfficialRelationQueryDslPart37.select(query, table, ids);
            case 38 -> OfficialRelationQueryDslPart38.select(query, table, ids);
            default -> throw new IllegalArgumentException("Unsupported official relation table: " + table);
        };
    }

    /**
     * 查询指定官方子表中关联到父记录的子行标识。
     *
     * @param query 执行查询的 QueryDSL 工厂。
     * @param table 官方子表名。
     * @param parentIds 父记录主键集合。
     * @return 匹配的子行主键。
     */
    public static List<Long> selectChildIds(JPAQueryFactory query, String table, Collection<Long> parentIds) {
        if (parentIds.isEmpty())
            return List.of();
        return switch (part(table)) {
            case 0 -> OfficialRelationQueryDslPart00.selectChildIds(query, table, parentIds);
            case 1 -> OfficialRelationQueryDslPart01.selectChildIds(query, table, parentIds);
            case 2 -> OfficialRelationQueryDslPart02.selectChildIds(query, table, parentIds);
            case 3 -> OfficialRelationQueryDslPart03.selectChildIds(query, table, parentIds);
            case 4 -> OfficialRelationQueryDslPart04.selectChildIds(query, table, parentIds);
            case 5 -> OfficialRelationQueryDslPart05.selectChildIds(query, table, parentIds);
            case 6 -> OfficialRelationQueryDslPart06.selectChildIds(query, table, parentIds);
            case 7 -> OfficialRelationQueryDslPart07.selectChildIds(query, table, parentIds);
            case 8 -> OfficialRelationQueryDslPart08.selectChildIds(query, table, parentIds);
            case 9 -> OfficialRelationQueryDslPart09.selectChildIds(query, table, parentIds);
            case 10 -> OfficialRelationQueryDslPart10.selectChildIds(query, table, parentIds);
            case 11 -> OfficialRelationQueryDslPart11.selectChildIds(query, table, parentIds);
            case 12 -> OfficialRelationQueryDslPart12.selectChildIds(query, table, parentIds);
            case 13 -> OfficialRelationQueryDslPart13.selectChildIds(query, table, parentIds);
            case 14 -> OfficialRelationQueryDslPart14.selectChildIds(query, table, parentIds);
            case 15 -> OfficialRelationQueryDslPart15.selectChildIds(query, table, parentIds);
            case 16 -> OfficialRelationQueryDslPart16.selectChildIds(query, table, parentIds);
            case 17 -> OfficialRelationQueryDslPart17.selectChildIds(query, table, parentIds);
            case 18 -> OfficialRelationQueryDslPart18.selectChildIds(query, table, parentIds);
            case 19 -> OfficialRelationQueryDslPart19.selectChildIds(query, table, parentIds);
            case 20 -> OfficialRelationQueryDslPart20.selectChildIds(query, table, parentIds);
            case 21 -> OfficialRelationQueryDslPart21.selectChildIds(query, table, parentIds);
            case 22 -> OfficialRelationQueryDslPart22.selectChildIds(query, table, parentIds);
            case 23 -> OfficialRelationQueryDslPart23.selectChildIds(query, table, parentIds);
            case 24 -> OfficialRelationQueryDslPart24.selectChildIds(query, table, parentIds);
            case 25 -> OfficialRelationQueryDslPart25.selectChildIds(query, table, parentIds);
            case 26 -> OfficialRelationQueryDslPart26.selectChildIds(query, table, parentIds);
            case 27 -> OfficialRelationQueryDslPart27.selectChildIds(query, table, parentIds);
            case 28 -> OfficialRelationQueryDslPart28.selectChildIds(query, table, parentIds);
            case 29 -> OfficialRelationQueryDslPart29.selectChildIds(query, table, parentIds);
            case 30 -> OfficialRelationQueryDslPart30.selectChildIds(query, table, parentIds);
            case 31 -> OfficialRelationQueryDslPart31.selectChildIds(query, table, parentIds);
            case 32 -> OfficialRelationQueryDslPart32.selectChildIds(query, table, parentIds);
            case 33 -> OfficialRelationQueryDslPart33.selectChildIds(query, table, parentIds);
            case 34 -> OfficialRelationQueryDslPart34.selectChildIds(query, table, parentIds);
            case 35 -> OfficialRelationQueryDslPart35.selectChildIds(query, table, parentIds);
            case 36 -> OfficialRelationQueryDslPart36.selectChildIds(query, table, parentIds);
            case 37 -> OfficialRelationQueryDslPart37.selectChildIds(query, table, parentIds);
            case 38 -> OfficialRelationQueryDslPart38.selectChildIds(query, table, parentIds);
            default -> throw new IllegalArgumentException("Not an official child table: " + table);
        };
    }

    /**
     * 按标识批量删除官方关系表记录。
     *
     * @param query 执行删除的 QueryDSL 工厂。
     * @param table 官方关系表名。
     * @param ids 待删除的关系记录主键。
     * @return 实际删除的记录数。
     */
    public static long deleteByIds(JPAQueryFactory query, String table, Collection<Long> ids) {
        if (ids.isEmpty())
            return 0;
        return switch (part(table)) {
            case 0 -> OfficialRelationQueryDslPart00.deleteByIds(query, table, ids);
            case 1 -> OfficialRelationQueryDslPart01.deleteByIds(query, table, ids);
            case 2 -> OfficialRelationQueryDslPart02.deleteByIds(query, table, ids);
            case 3 -> OfficialRelationQueryDslPart03.deleteByIds(query, table, ids);
            case 4 -> OfficialRelationQueryDslPart04.deleteByIds(query, table, ids);
            case 5 -> OfficialRelationQueryDslPart05.deleteByIds(query, table, ids);
            case 6 -> OfficialRelationQueryDslPart06.deleteByIds(query, table, ids);
            case 7 -> OfficialRelationQueryDslPart07.deleteByIds(query, table, ids);
            case 8 -> OfficialRelationQueryDslPart08.deleteByIds(query, table, ids);
            case 9 -> OfficialRelationQueryDslPart09.deleteByIds(query, table, ids);
            case 10 -> OfficialRelationQueryDslPart10.deleteByIds(query, table, ids);
            case 11 -> OfficialRelationQueryDslPart11.deleteByIds(query, table, ids);
            case 12 -> OfficialRelationQueryDslPart12.deleteByIds(query, table, ids);
            case 13 -> OfficialRelationQueryDslPart13.deleteByIds(query, table, ids);
            case 14 -> OfficialRelationQueryDslPart14.deleteByIds(query, table, ids);
            case 15 -> OfficialRelationQueryDslPart15.deleteByIds(query, table, ids);
            case 16 -> OfficialRelationQueryDslPart16.deleteByIds(query, table, ids);
            case 17 -> OfficialRelationQueryDslPart17.deleteByIds(query, table, ids);
            case 18 -> OfficialRelationQueryDslPart18.deleteByIds(query, table, ids);
            case 19 -> OfficialRelationQueryDslPart19.deleteByIds(query, table, ids);
            case 20 -> OfficialRelationQueryDslPart20.deleteByIds(query, table, ids);
            case 21 -> OfficialRelationQueryDslPart21.deleteByIds(query, table, ids);
            case 22 -> OfficialRelationQueryDslPart22.deleteByIds(query, table, ids);
            case 23 -> OfficialRelationQueryDslPart23.deleteByIds(query, table, ids);
            case 24 -> OfficialRelationQueryDslPart24.deleteByIds(query, table, ids);
            case 25 -> OfficialRelationQueryDslPart25.deleteByIds(query, table, ids);
            case 26 -> OfficialRelationQueryDslPart26.deleteByIds(query, table, ids);
            case 27 -> OfficialRelationQueryDslPart27.deleteByIds(query, table, ids);
            case 28 -> OfficialRelationQueryDslPart28.deleteByIds(query, table, ids);
            case 29 -> OfficialRelationQueryDslPart29.deleteByIds(query, table, ids);
            case 30 -> OfficialRelationQueryDslPart30.deleteByIds(query, table, ids);
            case 31 -> OfficialRelationQueryDslPart31.deleteByIds(query, table, ids);
            case 32 -> OfficialRelationQueryDslPart32.deleteByIds(query, table, ids);
            case 33 -> OfficialRelationQueryDslPart33.deleteByIds(query, table, ids);
            case 34 -> OfficialRelationQueryDslPart34.deleteByIds(query, table, ids);
            case 35 -> OfficialRelationQueryDslPart35.deleteByIds(query, table, ids);
            case 36 -> OfficialRelationQueryDslPart36.deleteByIds(query, table, ids);
            case 37 -> OfficialRelationQueryDslPart37.deleteByIds(query, table, ids);
            case 38 -> OfficialRelationQueryDslPart38.deleteByIds(query, table, ids);
            default -> throw new IllegalArgumentException("Unsupported official relation table: " + table);
        };
    }

    /**
     * 解析官方关系表对应的生成分片编号。
     *
     * @param table 官方关系表名。
     * @return 零起始的 QueryDSL 生成分片编号。
     */
    private static int part(String table) {
        return switch (table) {
            case "wf_official_dojo_recipe_root" -> 0;
            case "wf_official_dojo_recipe_ingredients_items" -> 0;
            case "wf_official_dojo_recipe_ingredients_items_itemreferences_items" -> 0;
            case "wf_official_dojo_recipe_itemreferences_items" -> 0;
            case "wf_official_recipe_root" -> 0;
            case "wf_official_recipe_identityaliases_items" -> 0;
            case "wf_official_recipe_ingredients_items" -> 0;
            case "wf_official_recipe_ingredients_items_itemreferences_items" -> 0;
            case "wf_official_recipe_itemreferences_items" -> 1;
            case "wf_official_recipe_secretingredients_items" -> 1;
            case "wf_official_recipe_secretingredients_items_itemreferences_items" -> 1;
            case "wf_official_ability_root" -> 1;
            case "wf_official_ability_ownerbkeys_items" -> 1;
            case "wf_official_archwing_root" -> 1;
            case "wf_official_archwing_abilities_items" -> 1;
            case "wf_official_archwing_itemreferences_items" -> 1;
            case "wf_official_animal_root" -> 2;
            case "wf_official_animal_conservation_itemreferences_items" -> 2;
            case "wf_official_sentinels_root" -> 2;
            case "wf_official_sentinels_defaultupgrades_items" -> 2;
            case "wf_official_sentinels_defaultupgrades_items_itemrefe_139910031e" -> 2;
            case "wf_official_sentinels_exalted_items" -> 2;
            case "wf_official_sentinels_itemreferences_items" -> 2;
            case "wf_official_gear_root" -> 2;
            case "wf_official_gear_itemreferences_items" -> 3;
            case "wf_official_railjack_weapon_root" -> 3;
            case "wf_official_railjack_weapon_behaviours_items" -> 3;
            case "wf_official_railjack_weapon_compatibilitytags_items" -> 3;
            case "wf_official_railjack_weapon_damagepershot_items" -> 3;
            case "wf_official_railjack_weapon_defaultupgrades_items" -> 3;
            case "wf_official_railjack_weapon_defaultupgrades_items_it_86b44aa1db" -> 3;
            case "wf_official_railjack_weapon_itemreferences_items" -> 3;
            case "wf_official_drones_root" -> 4;
            case "wf_official_drones_capacitymultiplier_items" -> 4;
            case "wf_official_drones_specialities_items" -> 4;
            case "wf_official_ship_root" -> 4;
            case "wf_official_ship_itemreferences_items" -> 4;
            case "wf_official_warframe_root" -> 4;
            case "wf_official_warframe_abilities_items" -> 4;
            case "wf_official_warframe_additionalitems_items" -> 4;
            case "wf_official_warframe_exalted_items" -> 5;
            case "wf_official_warframe_itemreferences_items" -> 5;
            case "wf_official_weapon_root" -> 5;
            case "wf_official_weapon_additionalitems_items" -> 5;
            case "wf_official_weapon_behaviours_items" -> 5;
            case "wf_official_weapon_compatibilitytags_items" -> 5;
            case "wf_official_weapon_damagepershot_items" -> 5;
            case "wf_official_weapon_defaultupgrades_items" -> 5;
            case "wf_official_weapon_defaultupgrades_items_itemreferences_items" -> 6;
            case "wf_official_weapon_itemreferences_items" -> 6;
            case "wf_official_ayatan_root" -> 6;
            case "wf_official_ayatan_itemreferences_items" -> 6;
            case "wf_official_ayatan_sockets_items" -> 6;
            case "wf_official_booster_root" -> 6;
            case "wf_official_booster_itemreferences_items" -> 6;
            case "wf_official_bundle_root" -> 6;
            case "wf_official_bundle_components_items" -> 7;
            case "wf_official_bundle_components_items_itemreferences_items" -> 7;
            case "wf_official_bundle_excludedplatforms_items" -> 7;
            case "wf_official_bundle_itemreferences_items" -> 7;
            case "wf_official_captura_root" -> 7;
            case "wf_official_captura_itemreferences_items" -> 7;
            case "wf_official_component_root" -> 7;
            case "wf_official_component_itemreferences_items" -> 7;
            case "wf_official_credit_bundle_root" -> 8;
            case "wf_official_customs_root" -> 8;
            case "wf_official_customs_hexcolours_items" -> 8;
            case "wf_official_customs_itemreferences_items" -> 8;
            case "wf_official_customs_legacycolours_items" -> 8;
            case "wf_official_decoration_root" -> 8;
            case "wf_official_decoration_itemreferences_items" -> 8;
            case "wf_official_fusion_bundles_root" -> 8;
            case "wf_official_internal_definition_root" -> 9;
            case "wf_official_internal_definition_itemreferences_items" -> 9;
            case "wf_official_misc_root" -> 9;
            case "wf_official_misc_dissectionparts_items" -> 9;
            case "wf_official_misc_dissectionparts_items_itemreferences_items" -> 9;
            case "wf_official_misc_helminthsnack_itemreferences_items" -> 9;
            case "wf_official_misc_itemreferences_items" -> 9;
            case "wf_official_resources_root" -> 9;
            case "wf_official_resources_helminthsnack_itemreferences_items" -> 10;
            case "wf_official_resources_itemreferences_items" -> 10;
            case "wf_official_reward_pack_root" -> 10;
            case "wf_official_reward_pack_components_items" -> 10;
            case "wf_official_reward_pack_components_items_itemreferences_items" -> 10;
            case "wf_official_reward_pack_rarityweightsperroll_items" -> 10;
            case "wf_official_skin_root" -> 10;
            case "wf_official_skin_additionalitems_items" -> 10;
            case "wf_official_skin_excludedplatforms_items" -> 11;
            case "wf_official_skin_itemreferences_items" -> 11;
            case "wf_official_skin_randomisedupgrades_items" -> 11;
            case "wf_official_skin_randomisedupgrades_items_range_items" -> 11;
            case "wf_official_skin_subroutines_items" -> 11;
            case "wf_official_song_root" -> 11;
            case "wf_official_song_itemreferences_items" -> 11;
            case "wf_official_supply_drop_root" -> 11;
            case "wf_official_supply_drop_itemreferences_items" -> 12;
            case "wf_official_market_item_root" -> 12;
            case "wf_official_market_item_subtypes_items" -> 12;
            case "wf_official_market_item_tags_items" -> 12;
            case "wf_official_achievement_root" -> 12;
            case "wf_official_achievement_children_items" -> 12;
            case "wf_official_challenge_root" -> 12;
            case "wf_official_challenge_countedrewards_items" -> 12;
            case "wf_official_challenge_countedrewards_items_itemreferences_items" -> 13;
            case "wf_official_challenge_message_attachments_items" -> 13;
            case "wf_official_challenge_message_countedattachments_items" -> 13;
            case "wf_official_intrinsic_root" -> 13;
            case "wf_official_intrinsic_ranks_items" -> 13;
            case "wf_official_nightwave_root" -> 13;
            case "wf_official_nightwave_itemreferences_items" -> 13;
            case "wf_official_ability_owner_localization_root" -> 13;
            case "wf_official_ability_owner_localization_abilities_items" -> 14;
            case "wf_official_image_root" -> 14;
            case "wf_official_item_localization_root" -> 14;
            case "wf_official_language_string_root" -> 14;
            case "wf_official_text_icon_root" -> 14;
            case "wf_official_text_icon_itemreferences_items" -> 14;
            case "wf_official_upgrade_localization_root" -> 14;
            case "wf_official_upgrade_localization_descriptions_items" -> 14;
            case "wf_official_bounty_root" -> 15;
            case "wf_official_bounty_stagereferences_items" -> 15;
            case "wf_official_bounty_stagereferences_items_items" -> 15;
            case "wf_official_bounty_stages_items" -> 15;
            case "wf_official_bounty_stages_items_groups_items" -> 15;
            case "wf_official_bounty_stages_items_groups_items_groups_items" -> 15;
            case "wf_official_bounty_stages_items_groups_items_groups__20e875307f" -> 15;
            case "wf_official_bounty_stages_items_groups_items_groups__575ef48c93" -> 15;
            case "wf_official_bounty_stages_items_groups_items_groups__b308a061aa" -> 16;
            case "wf_official_bounty_stages_items_groups_items_groups__91ce8b9ab5" -> 16;
            case "wf_official_bounty_stages_items_groups_items_groups__d46a605e6d" -> 16;
            case "wf_official_bounty_stages_items_groups_items_groups__b74c8b29bf" -> 16;
            case "wf_official_bounty_stages_items_groups_items_rewards_items" -> 16;
            case "wf_official_bounty_stages_items_rewards_items" -> 16;
            case "wf_official_bounty_stages_items_items" -> 16;
            case "wf_official_drop_table_root" -> 16;
            case "wf_official_drop_table_groups_items" -> 17;
            case "wf_official_drop_table_groups_items_groups_items" -> 17;
            case "wf_official_drop_table_groups_items_rewards_items" -> 17;
            case "wf_official_drop_table_groups_items_rewards_items_it_bafb9689bd" -> 17;
            case "wf_official_drop_table_resources_items" -> 17;
            case "wf_official_drop_table_resources_items_itemreferences_items" -> 17;
            case "wf_official_drop_table_rewards_items" -> 17;
            case "wf_official_drop_table_rewards_items_item_candidates_items" -> 17;
            case "wf_official_drop_table_source_candidateuniquenames_items" -> 18;
            case "wf_official_relic_root" -> 18;
            case "wf_official_relic_locations_items" -> 18;
            case "wf_official_relic_locations_items_groups_items" -> 18;
            case "wf_official_relic_marketlistings_items" -> 18;
            case "wf_official_relic_states_entries" -> 18;
            case "wf_official_relic_states_entries_itemreferences_items" -> 18;
            case "wf_official_relic_states_entries_itemreferences_item_71d5962619" -> 18;
            case "wf_official_relic_states_entries_itemreferences_item_29f51a750c" -> 19;
            case "wf_official_relic_states_entries_rewards_items" -> 19;
            case "wf_official_relic_states_entries_rewards_items_dropt_5dab4ce4aa" -> 19;
            case "wf_official_relic_states_entries_rewards_items_dropt_0252b10b41" -> 19;
            case "wf_official_relic_states_entries_rewards_items_itemr_8a9c8ba3ab" -> 19;
            case "wf_official_relic_states_entries_unresolveddroprewards_items" -> 19;
            case "wf_official_relic_unresolveddroprows_items" -> 19;
            case "wf_official_relic_unresolvedlocationrows_items" -> 19;
            case "wf_official_reward_pool_root" -> 20;
            case "wf_official_reward_pool_stages_items" -> 20;
            case "wf_official_reward_pool_stages_items_items" -> 20;
            case "wf_official_reward_pool_stages_items_items_itemreferences_items" -> 20;
            case "wf_official_usage_2020_root" -> 20;
            case "wf_official_usage_2021_root" -> 20;
            case "wf_official_usage_2022_root" -> 20;
            case "wf_official_usage_2023_root" -> 20;
            case "wf_official_usage_2024_root" -> 21;
            case "wf_official_usage_2025_root" -> 21;
            case "wf_official_arcane_root" -> 21;
            case "wf_official_arcane_ranks_items" -> 21;
            case "wf_official_arcane_ranks_items_stats_items" -> 21;
            case "wf_official_avionic_root" -> 21;
            case "wf_official_avionic_ranks_items" -> 21;
            case "wf_official_avionic_ranks_items_stats_items" -> 21;
            case "wf_official_focus_root" -> 22;
            case "wf_official_focus_ranks_items" -> 22;
            case "wf_official_focus_ranks_items_stats_items" -> 22;
            case "wf_official_mod_set_root" -> 22;
            case "wf_official_mod_set_members_items" -> 22;
            case "wf_official_mod_set_ranks_items" -> 22;
            case "wf_official_upgrade_root" -> 22;
            case "wf_official_upgrade_availablechallenges_items" -> 22;
            case "wf_official_upgrade_availablechallenges_items_compli_83e830471d" -> 23;
            case "wf_official_upgrade_availablechallenges_items_compli_d54e06cd05" -> 23;
            case "wf_official_upgrade_availablechallenges_items_itemre_2bfddfa1fb" -> 23;
            case "wf_official_upgrade_compatibilitytags_items" -> 23;
            case "wf_official_upgrade_compatibleitems_items" -> 23;
            case "wf_official_upgrade_descriptionlines_items" -> 23;
            case "wf_official_upgrade_incompatibilitytags_items" -> 23;
            case "wf_official_upgrade_itemreferences_items" -> 23;
            case "wf_official_upgrade_modsetvalues_items" -> 24;
            case "wf_official_upgrade_ranks_items" -> 24;
            case "wf_official_upgrade_ranks_items_stats_items" -> 24;
            case "wf_official_upgrade_upgradeentries_items" -> 24;
            case "wf_official_upgrade_upgradeentries_items_upgradevalues_items" -> 24;
            case "wf_official_riven_attribute_root" -> 24;
            case "wf_official_riven_attribute_exclusiveto_items" -> 24;
            case "wf_official_riven_attribute_officialentries_items" -> 24;
            case "wf_official_riven_attribute_officialentries_items_it_79b125e9c1" -> 25;
            case "wf_official_riven_attribute_officialentries_items_up_66a2e31130" -> 25;
            case "wf_official_riven_attribute_templateszh_items" -> 25;
            case "wf_official_riven_definition_root" -> 25;
            case "wf_official_riven_definition_availablechallenges_items" -> 25;
            case "wf_official_riven_definition_availablechallenges_ite_60794493f7" -> 25;
            case "wf_official_riven_definition_availablechallenges_ite_915f85dea9" -> 25;
            case "wf_official_riven_definition_availablechallenges_ite_0751326f03" -> 25;
            case "wf_official_riven_definition_upgradeentries_items" -> 26;
            case "wf_official_riven_definition_upgradeentries_items_up_8ca075a8e7" -> 26;
            case "wf_official_riven_weapon_root" -> 26;
            case "wf_official_riven_weapon_marketlistings_items" -> 26;
            case "wf_official_riven_weapon_unresolvedmarketweapons_items" -> 26;
            case "wf_official_codex_root" -> 26;
            case "wf_official_codex_itemreferences_items" -> 26;
            case "wf_official_codex_secrettransmission_itemreferences_items" -> 26;
            case "wf_official_enemy_root" -> 27;
            case "wf_official_enemy_avatartypes_items" -> 27;
            case "wf_official_enemy_behaviours_items" -> 27;
            case "wf_official_enemy_hitproxies_items" -> 27;
            case "wf_official_enemy_hitproxies_items_itemreferences_items" -> 27;
            case "wf_official_enemy_itemreferences_items" -> 27;
            case "wf_official_enemy_items_items" -> 27;
            case "wf_official_enemy_items_items_itemreferences_items" -> 27;
            case "wf_official_enemy_stages_items" -> 28;
            case "wf_official_enemy_stages_items_items_items" -> 28;
            case "wf_official_enemy_stages_items_items_items_itemreferences_items" -> 28;
            case "wf_official_enemy_unhandledproctypes_items" -> 28;
            case "wf_official_inbox_root" -> 28;
            case "wf_official_inbox_message_attachments_items" -> 28;
            case "wf_official_inbox_message_countedattachments_items" -> 28;
            case "wf_official_inbox_message_itemreferences_items" -> 28;
            case "wf_official_keys_root" -> 29;
            case "wf_official_keys_chainstages_items" -> 29;
            case "wf_official_keys_chainstages_items_itemreferences_items" -> 29;
            case "wf_official_keys_chainstages_items_itemstogivewhentr_d7e64375fb" -> 29;
            case "wf_official_keys_chainstages_items_messagetosendwhen_cbd479e087" -> 29;
            case "wf_official_keys_chainstages_items_messagetosendwhen_c826d7fe1f" -> 29;
            case "wf_official_keys_chainstages_items_messagetosendwhen_5ec60f729f" -> 29;
            case "wf_official_keys_chainstages_items_messagetosendwhen_dc0fe50668" -> 29;
            case "wf_official_keys_itemreferences_items" -> 30;
            case "wf_official_keys_itemreferences_items_rotations_items" -> 30;
            case "wf_official_keys_itemreferences_items_rotations_items_items" -> 30;
            case "wf_official_keys_missionreward_counteditems_items" -> 30;
            case "wf_official_keys_missionreward_counteditems_items_it_61068887b8" -> 30;
            case "wf_official_keys_missionreward_countedstoreitems_items" -> 30;
            case "wf_official_keys_missionreward_countedstoreitems_ite_4e2205c8cc" -> 30;
            case "wf_official_keys_missionreward_itemreferences_items" -> 30;
            case "wf_official_keys_missionreward_itemreferences_items__a46ffc0dfe" -> 31;
            case "wf_official_keys_missionreward_itemreferences_items__7aa64fee7f" -> 31;
            case "wf_official_keys_missionreward_items_items" -> 31;
            case "wf_official_keys_rewards_items" -> 31;
            case "wf_official_keys_rewards_items_itemreferences_items" -> 31;
            case "wf_official_region_root" -> 31;
            case "wf_official_region_challenges_items" -> 31;
            case "wf_official_region_customadvancedspawners_items" -> 31;
            case "wf_official_region_founders_items" -> 32;
            case "wf_official_region_itemreferences_items" -> 32;
            case "wf_official_region_itemreferences_items_rotations_items" -> 32;
            case "wf_official_region_itemreferences_items_rotations_items_items" -> 32;
            case "wf_official_region_miscitemfee_itemreferences_items" -> 32;
            case "wf_official_region_missionreward_counteditems_items" -> 32;
            case "wf_official_region_missionreward_counteditems_items__2f2c059ad8" -> 32;
            case "wf_official_region_missionreward_items_items" -> 32;
            case "wf_official_region_nextnodes_items" -> 33;
            case "wf_official_region_questreqs_items" -> 33;
            case "wf_official_region_rewardmanifests_items" -> 33;
            case "wf_official_region_systems_items" -> 33;
            case "wf_official_region_systems_items_resources_items" -> 33;
            case "wf_official_region_systems_items_resources_items_ite_b571aa65e8" -> 33;
            case "wf_official_tileset_root" -> 33;
            case "wf_official_tileset_missiondefinitions_items" -> 33;
            case "wf_official_tileset_missiondefinitions_items_advance_5b88cc826b" -> 34;
            case "wf_official_tileset_missiondefinitions_items_enemyspecs_items" -> 34;
            case "wf_official_tileset_missiondefinitions_items_extraen_5acf4c8d13" -> 34;
            case "wf_official_tileset_missiondefinitions_items_itemref_fd49f61252" -> 34;
            case "wf_official_vendor_root" -> 34;
            case "wf_official_vendor_items_items" -> 34;
            case "wf_official_vendor_items_items_itemprices_items" -> 34;
            case "wf_official_vendor_items_items_itemprices_items_item_1d5b0c9f7b" -> 34;
            case "wf_official_vendor_items_items_itemreferences_items" -> 35;
            case "wf_official_vendor_numitemsperbin_items" -> 35;
            case "wf_official_vendor_randomitempricesperbin_items" -> 35;
            case "wf_official_vendor_randomitempricesperbin_items_items" -> 35;
            case "wf_official_vendor_randomitempricesperbin_items_item_1a10245a72" -> 35;
            case "wf_official_activity_root" -> 35;
            case "wf_official_boss_root" -> 35;
            case "wf_official_boss_shardcategory_variants_items" -> 35;
            case "wf_official_faction_root" -> 36;
            case "wf_official_fissure_modifier_root" -> 36;
            case "wf_official_mission_type_root" -> 36;
            case "wf_official_syndicate_root" -> 36;
            case "wf_official_syndicate_dailychallenges_items" -> 36;
            case "wf_official_syndicate_favours_items" -> 36;
            case "wf_official_syndicate_favours_items_itemreferences_items" -> 36;
            case "wf_official_syndicate_initiationsacrifice_items_items" -> 36;
            case "wf_official_syndicate_initiationsacrifice_items_item_807f86dba4" -> 37;
            case "wf_official_syndicate_itemreferences_items" -> 37;
            case "wf_official_syndicate_medallions_items" -> 37;
            case "wf_official_syndicate_medallions_items_itemreferences_items" -> 37;
            case "wf_official_syndicate_titles_items" -> 37;
            case "wf_official_syndicate_titles_items_itemreferences_items" -> 37;
            case "wf_official_syndicate_titles_items_reward_itemreferences_items" -> 37;
            case "wf_official_syndicate_titles_items_sacrifice_items_items" -> 37;
            case "wf_official_syndicate_titles_items_sacrifice_items_i_e36fee76db" -> 38;
            case "wf_official_syndicate_weeklychallenges_items" -> 38;
            case "wf_official_upgrade_type_root" -> 38;
            case "wf_official_relic_states_entries_unresolveddroprewar_88215a1c83" -> 38;
            case "wf_official_relic_unresolveddroprows_items_candidate_a64e1b6baf" -> 38;
            case "wf_official_relic_unresolveddroprows_items_groups_items" -> 38;
            case "wf_official_upgrade_mergeoptions_items" -> 38;
            default -> throw new IllegalArgumentException("Unsupported official relation table: " + table);
        };
    }
}
