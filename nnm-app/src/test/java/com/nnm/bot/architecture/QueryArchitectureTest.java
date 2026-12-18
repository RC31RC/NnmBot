package com.nnm.bot.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain;
import com.nnm.bot.warframe.persistent.official.pojo.entity.support.OfficialChildRow;
import com.nnm.bot.warframe.persistent.official.repository.support.OfficialMainRepository;
import com.tngtech.archunit.core.domain.Dependency;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import jakarta.persistence.Entity;
import jakarta.persistence.MapsId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.core.ResolvableType;
import org.springframework.data.repository.NoRepositoryBean;
import org.springframework.data.repository.Repository;

/** 从编译后的业务类检查依赖，覆盖构造器、字段、方法参数和直接方法调用。 */
class QueryArchitectureTest {
    private static final String ROOT = "com.nnm.bot.";
    private static final String OFFICIAL = ROOT + "warframe.persistent.official.";
    private static final Set<String> DATABASE_APIS = Set.of("jakarta.persistence.EntityManager",
        "org.springframework.jdbc.core.JdbcTemplate", "org.springframework.jdbc.core.simple.JdbcClient",
        "com.querydsl.jpa.impl.JPAQueryFactory", "javax.sql.DataSource", "java.sql.Connection");
    private static final JavaClasses BUSINESS =
        new ClassFileImporter().withImportOption(new ImportOption.DoNotIncludeTests()).importPackages("com.nnm.bot");

    /** Repository 仅供同一模块和数据来源的服务及持久化实现使用。 */
    @Test
    void repositoriesStayInsideOwningServices() {
        List<String> violations = new ArrayList<>();
        for (JavaClass origin : BUSINESS) {
            String source = origin.getPackageName() + ".";
            boolean internal = source.contains(".service.") || source.contains(".repository.");
            for (Dependency dependency : origin.getDirectDependenciesFromSelf()) {
                String target = dependency.getTargetClass().getName();
                if (target.startsWith(ROOT) && target.contains(".repository.")) {
                    String owner = target.substring(0, target.indexOf(".repository.") + 1);
                    if (!internal || !source.startsWith(owner))
                        violations.add(dependency.getDescription());
                }
                // RDT 只探测连接池压力。允许配置类引用数据源类型，仍禁止它获取数据库连接。
                if (origin.getName().equals(ROOT + "core.config.ClusterConfiguration")
                    && target.equals("javax.sql.DataSource") && origin.getMethodCallsFromSelf().stream()
                        .noneMatch(call -> call.getName().equals("getConnection"))) {
                    continue;
                }
                if (!internal
                    && (DATABASE_APIS.contains(target) || target.startsWith("org.springframework.data.jpa.repository.")
                        || target.startsWith("org.springframework.data.repository."))) {
                    violations.add(dependency.getDescription());
                }
            }
        }
        assertThat(violations).isEmpty();
    }

    /** 入口和渲染层不可选择原始数据集，跨来源业务只能使用批查服务。 */
    @Test
    void onlyOfficialServicesCanLoadCompleteTrees() {
        List<String> violations = new ArrayList<>();
        for (JavaClass origin : BUSINESS) {
            String source = origin.getPackageName() + ".";
            for (Dependency dependency : origin.getDirectDependenciesFromSelf()) {
                String target = dependency.getTargetClass().getName();
                if (!target.startsWith(OFFICIAL))
                    continue;
                boolean index = source.startsWith(OFFICIAL + "cache.");
                boolean service = source.contains(".service.");
                if (target.equals(OFFICIAL + "service.record.WarframeOfficialLookupService") && !service && !index)
                    violations.add(dependency.getDescription());
                if (target.equals(OFFICIAL + "service.record.WarframeOfficialRecordReadService") && !index
                    && !source.startsWith(OFFICIAL + "service."))
                    violations.add(dependency.getDescription());
                if (!source.startsWith(OFFICIAL)
                    && (target.startsWith(OFFICIAL + "cache.") || target.startsWith(OFFICIAL + "pojo.entity.")))
                    violations.add(dependency.getDescription());
            }
        }
        assertThat(violations).isEmpty();
    }

    /** 每个独立实体恰有一个持久化入口，官方明细和共享主键的渠道配置由父表维护。 */
    @Test
    void eachAggregateRootOwnsExactlyOneRepository() {
        List<Class<?>> roots = new ArrayList<>();
        List<Class<?>> persisted = new ArrayList<>();
        for (JavaClass type : BUSINESS) {
            if (type.isAnnotatedWith(Entity.class) && !type.isAssignableTo(OfficialChildRow.class)
                && type.getFields().stream().noneMatch(field -> field.isAnnotatedWith(MapsId.class))) {
                roots.add(type.reflect());
            }
            if (type.isInterface() && type.isAssignableTo(Repository.class)
                && !type.isAnnotatedWith(NoRepositoryBean.class)) {
                persisted.add(ResolvableType.forClass(Repository.class, type.reflect()).getGeneric(0).resolve());
            }
        }
        assertThat(roots).isNotEmpty();
        assertThat(persisted).doesNotHaveDuplicates().containsExactlyInAnyOrderElementsOf(roots);
    }

    /** 每个已支持的 JSON 必须有独立具体仓库，不能复用其他数据集的主表。 */
    @Test
    void everyOfficialDatasetOwnsItsRepository() throws NoSuchMethodException {
        List<Class<?>> roots = new ArrayList<>();
        for (JavaClass type : BUSINESS) {
            if (type.getRawInterfaces().stream()
                .anyMatch(parent -> parent.isEquivalentTo(OfficialMainRepository.class)))
                roots.add(type.reflect().getMethod("newRecord").getReturnType());
        }
        long domains = Arrays.stream(WarframeOfficialDataDomain.values())
            .filter(domain -> domain != WarframeOfficialDataDomain.OTHER).count();
        assertThat(roots).hasSize(Math.toIntExact(domains)).doesNotHaveDuplicates();
    }
}
