package com.nnm.bot.warframe.persistent.official.repository.support;

import static com.nnm.bot.warframe.persistent.official.constant.OfficialQueryAliases.ROW;
import com.nnm.bot.warframe.persistent.official.pojo.dto.support.OfficialRelationRowDTO;
import com.querydsl.core.types.Expression;
import com.querydsl.core.types.dsl.EntityPathBase;
import com.querydsl.core.types.dsl.NumberPath;
import com.querydsl.jpa.impl.JPAQueryFactory;
import java.util.Collection;
import java.util.List;

import com.nnm.bot.warframe.persistent.official.pojo.entity.equipment.QOfficialWeaponDefaultUpgradesItemsItemReferencesItems;
import com.nnm.bot.warframe.persistent.official.pojo.entity.equipment.QOfficialWeaponItemReferencesItems;
import com.nnm.bot.warframe.persistent.official.pojo.entity.items.QOfficialAyatanRoot;
import com.nnm.bot.warframe.persistent.official.pojo.entity.items.QOfficialAyatanItemReferencesItems;
import com.nnm.bot.warframe.persistent.official.pojo.entity.items.QOfficialAyatanSocketsItems;
import com.nnm.bot.warframe.persistent.official.pojo.entity.items.QOfficialBoosterRoot;
import com.nnm.bot.warframe.persistent.official.pojo.entity.items.QOfficialBoosterItemReferencesItems;
import com.nnm.bot.warframe.persistent.official.pojo.entity.items.QOfficialBundleRoot;

/** 官方关系表 QueryDSL 标量投影分片 6；由模型生成器维护。 */
final class OfficialRelationQueryDslPart06 {
    /** 关系表投影分片通过静态方法调用，无需持有实例。 */
    private OfficialRelationQueryDslPart06() {}

    /**
     * 查询官方关系表指定主记录的类型化标量投影。
     *
     * @param query 执行查询的 QueryDSL 工厂。
     * @param table 官方关系表名。
     * @param ids 待查询的主记录标识。
     * @return 按记录标识排序的关系行投影。
     */
    static List<OfficialRelationRowDTO> select(JPAQueryFactory query, String table, Collection<Long> ids) {
        return switch (table) {
            case "wf_official_weapon_defaultupgrades_items_itemreferences_items" -> {
                QOfficialWeaponDefaultUpgradesItemsItemReferencesItems row =
                    new QOfficialWeaponDefaultUpgradesItemsItemReferencesItems(ROW);
                OfficialRelationRowProjection projection = new OfficialRelationRowProjection(
                    List.of("id", "bkey", "rootState", "domainState", "domain", "fieldState", "field",
                        "iconStatusState", "iconStatus", "iconUrlState", "iconUrl", "nameState", "name", "nameEnState",
                        "nameEn", "nameZhState", "nameZh", "resolutionState", "resolution", "uniqueNameState",
                        "uniqueName"),
                    List.<Expression<?>>of(row.id, row.bkey, row.rootState, row.domainState, row.domain, row.fieldState,
                        row.field, row.iconStatusState, row.iconStatus, row.iconUrlState, row.iconUrl, row.nameState,
                        row.name, row.nameEnState, row.nameEn, row.nameZhState, row.nameZh, row.resolutionState,
                        row.resolution, row.uniqueNameState, row.uniqueName));
                yield selectChildren(query, row, row.id, row.bkey, row.sortOrder, ids, projection);
            }
            case "wf_official_weapon_itemreferences_items" -> {
                QOfficialWeaponItemReferencesItems row = new QOfficialWeaponItemReferencesItems(ROW);
                OfficialRelationRowProjection projection = new OfficialRelationRowProjection(
                    List.of("id", "bkey", "rootState", "domainState", "domain", "fieldState", "field",
                        "iconStatusState", "iconStatus", "iconUrlState", "iconUrl", "nameState", "name", "nameEnState",
                        "nameEn", "nameZhState", "nameZh", "referenceKindState", "referenceKind", "resolutionState",
                        "resolution", "uniqueNameState", "uniqueName"),
                    List.<Expression<?>>of(row.id, row.bkey, row.rootState, row.domainState, row.domain, row.fieldState,
                        row.field, row.iconStatusState, row.iconStatus, row.iconUrlState, row.iconUrl, row.nameState,
                        row.name, row.nameEnState, row.nameEn, row.nameZhState, row.nameZh, row.referenceKindState,
                        row.referenceKind, row.resolutionState, row.resolution, row.uniqueNameState, row.uniqueName));
                yield selectChildren(query, row, row.id, row.bkey, row.sortOrder, ids, projection);
            }
            case "wf_official_ayatan_root" -> {
                QOfficialAyatanRoot row = new QOfficialAyatanRoot(ROW);
                OfficialRelationRowProjection projection = new OfficialRelationRowProjection(
                    List.of("id", "bkey", "rootState", "capacityCostState", "capacityCost", "codexSecretState",
                        "codexSecret", "decoState", "deco", "descriptionState", "descriptionValue",
                        "descriptionEnState", "descriptionEn", "descriptionZhState", "descriptionZh",
                        "dojoCapacityCostState", "dojoCapacityCost", "excludeFromMarketState", "excludeFromMarket",
                        "iconState", "icon", "iconStatusState", "iconStatus", "iconUrlState", "iconUrl",
                        "itemReferencesState", "nameState", "name", "nameEnState", "nameEn", "nameZhState", "nameZh",
                        "parentNameState", "parentNameValue", "productCategoryState", "productCategoryValue",
                        "rarityState", "rarity", "recordKeyState", "recordKey", "socketsState", "uniqueNameState",
                        "uniqueName"),
                    List.<Expression<?>>of(row.id, row.bkey, row.rootState, row.capacityCostState, row.capacityCost,
                        row.codexSecretState, row.codexSecret, row.decoState, row.deco, row.descriptionState,
                        row.descriptionValue, row.descriptionEnState, row.descriptionEn, row.descriptionZhState,
                        row.descriptionZh, row.dojoCapacityCostState, row.dojoCapacityCost, row.excludeFromMarketState,
                        row.excludeFromMarket, row.iconState, row.icon, row.iconStatusState, row.iconStatus,
                        row.iconUrlState, row.iconUrl, row.itemReferencesState, row.nameState, row.name,
                        row.nameEnState, row.nameEn, row.nameZhState, row.nameZh, row.parentNameState,
                        row.parentNameValue, row.productCategoryState, row.productCategoryValue, row.rarityState,
                        row.rarity, row.recordKeyState, row.recordKey, row.socketsState, row.uniqueNameState,
                        row.uniqueName));
                yield selectRoot(query, row, row.id, ids, projection);
            }
            case "wf_official_ayatan_itemreferences_items" -> {
                QOfficialAyatanItemReferencesItems row = new QOfficialAyatanItemReferencesItems(ROW);
                OfficialRelationRowProjection projection = new OfficialRelationRowProjection(
                    List.of("id", "bkey", "rootState", "domainState", "domain", "fieldState", "field",
                        "iconStatusState", "iconStatus", "nameState", "name", "nameEnState", "nameEn", "nameZhState",
                        "nameZh", "referenceKindState", "referenceKind", "resolutionState", "resolution",
                        "uniqueNameState", "uniqueName"),
                    List.<Expression<?>>of(row.id, row.bkey, row.rootState, row.domainState, row.domain, row.fieldState,
                        row.field, row.iconStatusState, row.iconStatus, row.nameState, row.name, row.nameEnState,
                        row.nameEn, row.nameZhState, row.nameZh, row.referenceKindState, row.referenceKind,
                        row.resolutionState, row.resolution, row.uniqueNameState, row.uniqueName));
                yield selectChildren(query, row, row.id, row.bkey, row.sortOrder, ids, projection);
            }
            case "wf_official_ayatan_sockets_items" -> {
                QOfficialAyatanSocketsItems row = new QOfficialAyatanSocketsItems(ROW);
                OfficialRelationRowProjection projection =
                    new OfficialRelationRowProjection(List.of("id", "bkey", "rootState", "root"),
                        List.<Expression<?>>of(row.id, row.bkey, row.rootState, row.root));
                yield selectChildren(query, row, row.id, row.bkey, row.sortOrder, ids, projection);
            }
            case "wf_official_booster_root" -> {
                QOfficialBoosterRoot row = new QOfficialBoosterRoot(ROW);
                OfficialRelationRowProjection projection = new OfficialRelationRowProjection(
                    List.of("id", "bkey", "rootState", "descriptionState", "descriptionValue", "descriptionEnState",
                        "descriptionEn", "descriptionZhState", "descriptionZh", "iconState", "icon", "iconAssetState",
                        "iconAsset", "iconStatusState", "iconStatus", "itemReferencesState", "nameState", "name",
                        "nameEnState", "nameEn", "nameZhState", "nameZh", "typeNameState", "typeName"),
                    List.<Expression<?>>of(row.id, row.bkey, row.rootState, row.descriptionState, row.descriptionValue,
                        row.descriptionEnState, row.descriptionEn, row.descriptionZhState, row.descriptionZh,
                        row.iconState, row.icon, row.iconAssetState, row.iconAsset, row.iconStatusState, row.iconStatus,
                        row.itemReferencesState, row.nameState, row.name, row.nameEnState, row.nameEn, row.nameZhState,
                        row.nameZh, row.typeNameState, row.typeName));
                yield selectRoot(query, row, row.id, ids, projection);
            }
            case "wf_official_booster_itemreferences_items" -> {
                QOfficialBoosterItemReferencesItems row = new QOfficialBoosterItemReferencesItems(ROW);
                OfficialRelationRowProjection projection = new OfficialRelationRowProjection(
                    List.of("id", "bkey", "rootState", "fieldState", "field", "iconStatusState", "iconStatus",
                        "nameState", "name", "nameEnState", "nameEn", "nameZhState", "nameZh", "referenceKindState",
                        "referenceKind", "resolutionState", "resolution", "uniqueNameState", "uniqueName"),
                    List.<Expression<?>>of(row.id, row.bkey, row.rootState, row.fieldState, row.field,
                        row.iconStatusState, row.iconStatus, row.nameState, row.name, row.nameEnState, row.nameEn,
                        row.nameZhState, row.nameZh, row.referenceKindState, row.referenceKind, row.resolutionState,
                        row.resolution, row.uniqueNameState, row.uniqueName));
                yield selectChildren(query, row, row.id, row.bkey, row.sortOrder, ids, projection);
            }
            case "wf_official_bundle_root" -> {
                QOfficialBundleRoot row = new QOfficialBundleRoot(ROW);
                OfficialRelationRowProjection projection = new OfficialRelationRowProjection(
                    List.of("id", "bkey", "rootState", "bundledPlatinumState", "bundledPlatinum", "componentsState",
                        "creditsCostState", "creditsCost", "descriptionState", "descriptionValue", "descriptionEnState",
                        "descriptionEn", "descriptionZhState", "descriptionZh", "excludedPlatformsState",
                        "excludeFromCodexState", "excludeFromCodexValue", "excludeFromMarketState", "excludeFromMarket",
                        "giftingBonusState", "giftingBonus", "iconState", "icon", "iconAssetState", "iconAsset",
                        "iconStatusState", "iconStatus", "iconUrlState", "iconUrl", "itemReferencesState", "nameState",
                        "name", "nameEnState", "nameEn", "nameZhState", "nameZh", "oneTimePurchasableState",
                        "oneTimePurchasable", "packageDiscountState", "packageDiscount", "platinumBundlePairState",
                        "platinumBundlePair", "platinumCostState", "platinumCost"),
                    List.<Expression<?>>of(row.id, row.bkey, row.rootState, row.bundledPlatinumState,
                        row.bundledPlatinum, row.componentsState, row.creditsCostState, row.creditsCost,
                        row.descriptionState, row.descriptionValue, row.descriptionEnState, row.descriptionEn,
                        row.descriptionZhState, row.descriptionZh, row.excludedPlatformsState,
                        row.excludeFromCodexState, row.excludeFromCodexValue, row.excludeFromMarketState,
                        row.excludeFromMarket, row.giftingBonusState, row.giftingBonus, row.iconState, row.icon,
                        row.iconAssetState, row.iconAsset, row.iconStatusState, row.iconStatus, row.iconUrlState,
                        row.iconUrl, row.itemReferencesState, row.nameState, row.name, row.nameEnState, row.nameEn,
                        row.nameZhState, row.nameZh, row.oneTimePurchasableState, row.oneTimePurchasable,
                        row.packageDiscountState, row.packageDiscount, row.platinumBundlePairState,
                        row.platinumBundlePair, row.platinumCostState, row.platinumCost));
                yield selectRoot(query, row, row.id, ids, projection);
            }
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
    static List<Long> selectChildIds(JPAQueryFactory query, String table, Collection<Long> parentIds) {
        return switch (table) {
            case "wf_official_weapon_defaultupgrades_items_itemreferences_items" -> {
                QOfficialWeaponDefaultUpgradesItemsItemReferencesItems row =
                    new QOfficialWeaponDefaultUpgradesItemsItemReferencesItems(ROW);
                yield query.select(row.id).from(row).where(row.bkey.in(parentIds)).fetch();
            }
            case "wf_official_weapon_itemreferences_items" -> {
                QOfficialWeaponItemReferencesItems row = new QOfficialWeaponItemReferencesItems(ROW);
                yield query.select(row.id).from(row).where(row.bkey.in(parentIds)).fetch();
            }
            case "wf_official_ayatan_itemreferences_items" -> {
                QOfficialAyatanItemReferencesItems row = new QOfficialAyatanItemReferencesItems(ROW);
                yield query.select(row.id).from(row).where(row.bkey.in(parentIds)).fetch();
            }
            case "wf_official_ayatan_sockets_items" -> {
                QOfficialAyatanSocketsItems row = new QOfficialAyatanSocketsItems(ROW);
                yield query.select(row.id).from(row).where(row.bkey.in(parentIds)).fetch();
            }
            case "wf_official_booster_itemreferences_items" -> {
                QOfficialBoosterItemReferencesItems row = new QOfficialBoosterItemReferencesItems(ROW);
                yield query.select(row.id).from(row).where(row.bkey.in(parentIds)).fetch();
            }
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
    static long deleteByIds(JPAQueryFactory query, String table, Collection<Long> ids) {
        return switch (table) {
            case "wf_official_weapon_defaultupgrades_items_itemreferences_items" -> {
                QOfficialWeaponDefaultUpgradesItemsItemReferencesItems row =
                    new QOfficialWeaponDefaultUpgradesItemsItemReferencesItems(ROW);
                yield query.delete(row).where(row.id.in(ids)).execute();
            }
            case "wf_official_weapon_itemreferences_items" -> {
                QOfficialWeaponItemReferencesItems row = new QOfficialWeaponItemReferencesItems(ROW);
                yield query.delete(row).where(row.id.in(ids)).execute();
            }
            case "wf_official_ayatan_root" -> {
                QOfficialAyatanRoot row = new QOfficialAyatanRoot(ROW);
                yield query.delete(row).where(row.id.in(ids)).execute();
            }
            case "wf_official_ayatan_itemreferences_items" -> {
                QOfficialAyatanItemReferencesItems row = new QOfficialAyatanItemReferencesItems(ROW);
                yield query.delete(row).where(row.id.in(ids)).execute();
            }
            case "wf_official_ayatan_sockets_items" -> {
                QOfficialAyatanSocketsItems row = new QOfficialAyatanSocketsItems(ROW);
                yield query.delete(row).where(row.id.in(ids)).execute();
            }
            case "wf_official_booster_root" -> {
                QOfficialBoosterRoot row = new QOfficialBoosterRoot(ROW);
                yield query.delete(row).where(row.id.in(ids)).execute();
            }
            case "wf_official_booster_itemreferences_items" -> {
                QOfficialBoosterItemReferencesItems row = new QOfficialBoosterItemReferencesItems(ROW);
                yield query.delete(row).where(row.id.in(ids)).execute();
            }
            case "wf_official_bundle_root" -> {
                QOfficialBundleRoot row = new QOfficialBundleRoot(ROW);
                yield query.delete(row).where(row.id.in(ids)).execute();
            }
            default -> throw new IllegalArgumentException("Unsupported official relation table: " + table);
        };
    }

    /**
     * 查询官方独立主表的关系字段投影。
     *
     * @param query 执行查询的 QueryDSL 工厂。
     * @param row 当前官方主表的实体路径。
     * @param id 主表主键路径。
     * @param ids 待查询的主记录标识。
     * @param projection 关系字段到非受管 DTO 的投影。
     * @return 按主键排序的关系行投影。
     */
    private static <T> List<OfficialRelationRowDTO> selectRoot(JPAQueryFactory query, EntityPathBase<T> row,
        NumberPath<Long> id, Collection<Long> ids, OfficialRelationRowProjection projection) {
        return query.select(projection).from(row).where(id.in(ids)).orderBy(id.asc()).fetch();
    }

    /**
     * 按父记录及源顺序查询官方子表字段投影。
     *
     * @param query 执行查询的 QueryDSL 工厂。
     * @param row 当前官方子表的实体路径。
     * @param id 子表主键路径。
     * @param parentId 直接父记录主键路径。
     * @param sortOrder 源文件中的子行顺序路径。
     * @param ids 父记录主键集合。
     * @param projection 关系字段到非受管 DTO 的投影。
     * @return 按父记录和源顺序排列的关系行投影。
     */
    private static <T> List<OfficialRelationRowDTO> selectChildren(JPAQueryFactory query, EntityPathBase<T> row,
        NumberPath<Long> id, NumberPath<Long> parentId, NumberPath<Integer> sortOrder, Collection<Long> ids,
        OfficialRelationRowProjection projection) {
        return query.select(projection).from(row).where(parentId.in(ids))
            .orderBy(parentId.asc(), sortOrder.asc(), id.asc()).fetch();
    }
}
