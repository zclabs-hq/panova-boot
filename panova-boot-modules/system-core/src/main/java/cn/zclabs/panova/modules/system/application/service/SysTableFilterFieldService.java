/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev). All rights reserved.
 *
 * This file is part of Panova and is licensed under the Panova Source License, Version 1.0.
 * Free for personal, non-commercial study and internal, non-production evaluation only.
 * Commercial use, production deployment, and customer delivery require prior authorization.
 *
 * Provided "AS IS", without warranty of any kind.
 * See the LICENSE file in the repository root for full terms and authorization requests.
 */

package cn.zclabs.panova.modules.system.application.service;

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.enums.FieldPermissionLevel;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.filter.FilterOperator;
import cn.zclabs.panova.common.filter.FilterOptionType;
import cn.zclabs.panova.common.filter.FilterSubmitTarget;
import cn.zclabs.panova.common.filter.FilterValueKind;
import cn.zclabs.panova.common.util.FlagUtils;
import cn.zclabs.panova.common.util.VersionChecks;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionAuthorizer;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionRegistry;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.scaffold.AbstractService;
import cn.zclabs.panova.infrastructure.tablefilter.FilterFieldSource;
import cn.zclabs.panova.infrastructure.tablefilter.FilterScalarType;
import cn.zclabs.panova.infrastructure.tablefilter.compile.EffectiveFilterField;
import cn.zclabs.panova.infrastructure.tablefilter.compile.TableFilterCompiler;
import cn.zclabs.panova.infrastructure.tablefilter.compile.TableFilterValueParser;
import cn.zclabs.panova.infrastructure.tablefilter.registry.FilterFieldDefinition;
import cn.zclabs.panova.infrastructure.tablefilter.registry.FilterableTableDefinition;
import cn.zclabs.panova.infrastructure.tablefilter.registry.FilterableTableRegistry;
import cn.zclabs.panova.infrastructure.tablefilter.registry.TableFilterFieldValidator;
import cn.zclabs.panova.infrastructure.transaction.BizTransactional;
import cn.zclabs.panova.modules.system.api.dict.SysDictApi;
import cn.zclabs.panova.modules.system.api.enums.CustomFieldType;
import cn.zclabs.panova.modules.system.application.assembler.SysTableFilterFieldAssembler;
import cn.zclabs.panova.modules.system.application.dto.table.filter.SysTableFilterFieldCommand;
import cn.zclabs.panova.modules.system.application.dto.table.filter.SysTableFilterFieldCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.table.filter.SysTableFilterFieldQueryDTO;
import cn.zclabs.panova.modules.system.application.dto.table.filter.SysTableFilterFieldUpdateDTO;
import cn.zclabs.panova.modules.system.controller.vo.table.filter.SysTableFilterCandidateFieldVO;
import cn.zclabs.panova.modules.system.controller.vo.table.filter.SysTableFilterFieldVO;
import cn.zclabs.panova.modules.system.controller.vo.table.filter.SysTableFilterInitFieldVO;
import cn.zclabs.panova.modules.system.domain.entity.SysCustomFieldDef;
import cn.zclabs.panova.modules.system.domain.entity.SysTableFilterField;
import cn.zclabs.panova.modules.system.domain.model.MatchedFilterField;
import cn.zclabs.panova.modules.system.domain.model.ValidatedFilterFieldSource;
import cn.zclabs.panova.modules.system.domain.repository.SysTableFilterFieldRepository;
import cn.zclabs.panova.modules.system.infrastructure.cache.TableFilterFieldCache;
import cn.zclabs.panova.modules.system.infrastructure.customfield.CustomFieldEntityRegistry;
import cn.zclabs.panova.modules.system.infrastructure.fieldpermission.FieldPermissionCatalog;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.BooleanUtils;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 管理表格筛选字段的启停、展示和收窄配置
 * 以 {@link FilterableTableRegistry} 的代码定义为准，读取时剔除失效或越界配置
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-07
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class SysTableFilterFieldService extends
    AbstractService<SysTableFilterField, SysTableFilterFieldVO, SysTableFilterFieldQueryDTO,
        SysTableFilterFieldCreateDTO, SysTableFilterFieldUpdateDTO, SysTableFilterFieldRepository> {

    /**
     * 选项类自定义字段（SELECT / DICT）开放的常规筛选操作符
     */
    private static final List<FilterOperator> CUSTOM_OPTION_OPERATORS = List.of(
        FilterOperator.EQ, FilterOperator.NE, FilterOperator.IN, FilterOperator.NOT_IN,
        FilterOperator.IS_EMPTY, FilterOperator.IS_NOT_EMPTY);

    private final CustomFieldEntityRegistry customFieldEntityRegistry;
    private final FieldPermissionRegistry fieldPermissionRegistry;
    private final FilterableTableRegistry tableFilterRegistry;

    private final OperationLogRecorder operationLog;

    private final SysTableFilterFieldRepository sysTableFilterFieldRepository;

    private final SysTableFilterFieldAssembler sysTableFilterFieldAssembler;

    private final SysDictApi sysDictApi;

    private final FieldPermissionAuthorizer fieldPermissionAuthorizer;
    private final FieldPermissionCatalog fieldPermissionCatalog;

    private final TableFilterFieldCache tableFilterFieldCache;

    @Override
    protected SysTableFilterFieldRepository repository() {
        return sysTableFilterFieldRepository;
    }

    @Override
    protected SysTableFilterFieldAssembler assembler() {
        return sysTableFilterFieldAssembler;
    }

    /**
     * 校验当前工作区与分页权限
     *
     * @param tableKey 表格标识
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    public void assertPageAccess(String tableKey) {
        tableFilterRegistry.requireAccessible(tableKey);
    }

    /**
     * 初始化显示与个人视图校验共用一次字段匹配结果
     *
     * @param table      已通过工作区和页面权限校验的表格
     * @param fixed      仍符合登记规则的固定字段
     * @param custom     当前可见且可筛选的自定义字段
     * @param hiddenKeys 当前用户不可见的字段键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    public record RuntimeFields(FilterableTableDefinition table, List<MatchedFilterField> fixed,
                                List<FilterFieldDefinition> custom, Set<String> hiddenKeys) {
    }

    /**
     * 在读取筛选配置前校验表格访问权限
     *
     * @param tableKey 表格标识
     * @return {@link RuntimeFields} 本次读取可用的字段
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    public RuntimeFields loadRuntimeFields(String tableKey) {
        FilterableTableDefinition table = tableFilterRegistry.requireAccessible(tableKey);
        Set<String> hiddenKeys = hiddenFieldKeys(tableKey);
        List<SysCustomFieldDef> definitions = customFieldEntityRegistry.findByTableKey(tableKey)
            .map(provider -> fieldPermissionCatalog.listEnabledCustomDefs(provider.entityCode()))
            .orElse(List.of());
        return loadRuntimeFields(table, definitions, hiddenKeys);
    }

    /**
     * 匹配已通过访问校验的表格，只保留可见的筛选项
     *
     * @param table       已校验的表格
     * @param definitions 当前租户启用的自定义字段
     * @param hiddenKeys  当前用户不可见的字段键
     * @return {@link RuntimeFields} 用于展示及校验视图的字段
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    RuntimeFields loadRuntimeFields(FilterableTableDefinition table, List<SysCustomFieldDef> definitions,
                                    Set<String> hiddenKeys) {
        List<MatchedFilterField> fixed = loadMatchedFields(table).values().stream()
            .filter(matched -> matched.spec().advancedFilterable())
            .filter(matched -> isFieldVisible(matched, hiddenKeys))
            .toList();
        List<FilterFieldDefinition> custom = definitions.stream()
            .filter(def -> BooleanUtils.isTrue(def.getFilterable()))
            .filter(def -> !hiddenKeys.contains(TableFilterCompiler.CUSTOM_FIELD_PREFIX + def.getFieldKey()))
            .map(SysTableFilterFieldService::toCustomFilterField)
            .toList();
        return new RuntimeFields(table, fixed, custom, hiddenKeys);
    }

    /**
     * 将已匹配的固定字段和自定义字段组装为页面筛选项
     *
     * @param fields 当前用户可用的字段
     * @return {@link List} 页面筛选项
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    public List<SysTableFilterInitFieldVO> listRuntimeFields(RuntimeFields fields) {
        return Stream.concat(fields.fixed().stream().map(this::toRuntimeVO),
            fields.custom().stream().map(spec -> SysTableFilterInitFieldVO.builder()
                .fieldKey(spec.fieldKey())
                .label(spec.fieldName())
                .valueKind(spec.valueKind())
                .allowedOperators(spec.operators())
                .defaultOperator(spec.defaultOperator())
                .sortable(false)
                .basicBarVisible(false)
                .basicBarPinned(false)
                .queryRequired(false)
                .basicBarWidth(spec.layoutSpan())
                .basicBarMaxWidth(spec.layoutSpanMax())
                .valueSource(spec.optionType().name())
                .valueSourceKey(spec.optionKey())
                .submitTarget(FilterSubmitTarget.FILTER)
                .options(spec.options())
                .build())).toList();
    }

    /**
     * 查询一张表可用于编译的字段，不匹配当前代码登记的配置不会进入结果
     *
     * @param tableKey 服务端固定绑定的表格标识
     * @return {@link Map} 字段标识到运行时字段的映射
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    public Map<String, EffectiveFilterField> listCompilableFields(String tableKey) {
        return compilableFields(loadRuntimeFields(tableKey));
    }

    /**
     * 仅在编译查询或校验已有视图时生成字段索引
     *
     * @param fields 当前用户可用的字段
     * @return {@link Map} 允许编译的查询条件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    Map<String, EffectiveFilterField> compilableFields(RuntimeFields fields) {
        Map<String, EffectiveFilterField> merged = new LinkedHashMap<>();
        for (MatchedFilterField field : fields.fixed()) {
            if (isRuntimeCompilable(field)) {
                merged.put(field.config().getFieldKey(), field.toRuntimeField());
            }
        }
        for (FilterFieldDefinition spec : fields.custom()) {
            merged.putIfAbsent(spec.fieldKey(), EffectiveFilterField.builder()
                .spec(spec)
                .operators(spec.operators())
                .submitTarget(FilterSubmitTarget.FILTER)
                .queryRequired(false)
                .build());
        }
        return Map.copyOf(merged);
    }

    /**
     * 查询当前查看人在指定表格关联业务资源上被设为 {@link FieldPermissionLevel#HIDDEN} 的字段集合
     *
     * @param tableKey 表格标识
     * @return {@link Set} 当前身份不可见的字段属性名集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private Set<String> hiddenFieldKeys(String tableKey) {
        return fieldPermissionRegistry.findByTableKey(tableKey)
            .map(fieldPermissionAuthorizer::hiddenFieldKeys)
            .orElse(Set.of());
    }

    /**
     * 判断筛选字段是否对当前查看人可见，未配置隐藏权限或未绑定字段权限资源时默认放行
     *
     * @param matched    已匹配的筛选字段
     * @param hiddenKeys 当前身份被隐藏的字段属性名集合
     * @return {@code boolean} 允许出现在筛选选项与编译白名单中时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private static boolean isFieldVisible(MatchedFilterField matched, Set<String> hiddenKeys) {
        if (hiddenKeys.isEmpty()) {
            return true;
        }
        String property = StringUtils.defaultIfBlank(matched.spec().property(), matched.spec().fieldKey());
        return !hiddenKeys.contains(property) && !hiddenKeys.contains(matched.spec().fieldKey());
    }

    /**
     * 把租户自定义字段定义转换为高级筛选字段，字段键加 {@link TableFilterCompiler#CUSTOM_FIELD_PREFIX} 前缀
     *
     * @param def 已启用且允许筛选的自定义字段定义
     * @return {@link FilterFieldDefinition} 筛选字段定义
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private static FilterFieldDefinition toCustomFilterField(SysCustomFieldDef def) {
        CustomFieldType type = def.getFieldType();
        FilterScalarType scalarType = switch (type) {
            case NUMBER -> FilterScalarType.LONG;
            case DECIMAL -> FilterScalarType.DECIMAL;
            case DATE -> FilterScalarType.DATE;
            case BOOLEAN -> FilterScalarType.BOOLEAN;
            case TEXT, SELECT, DICT -> FilterScalarType.TEXT;
        };
        boolean optionType = type == CustomFieldType.SELECT || type == CustomFieldType.DICT;
        FilterValueKind valueKind = optionType ? FilterValueKind.OPTION : scalarType.getDefaultValueKind();
        List<FilterOperator> operators = optionType ? CUSTOM_OPTION_OPERATORS : scalarType.operators();
        FilterOptionType optionSource = switch (type) {
            case SELECT -> FilterOptionType.FIXED;
            case DICT -> FilterOptionType.DICT;
            default -> FilterOptionType.NONE;
        };
        return FilterFieldDefinition.builder()
            .fieldKey(TableFilterCompiler.CUSTOM_FIELD_PREFIX + def.getFieldKey())
            .fieldName(def.getLabel())
            .source(FilterFieldSource.RESULT_FIELD)
            .valueKind(valueKind)
            .scalarType(scalarType)
            .operators(operators)
            .defaultOperator(FilterOperator.EQ)
            .optionType(optionSource)
            .optionKey(type == CustomFieldType.DICT ? def.getDictCode() : null)
            .options(type == CustomFieldType.SELECT ? def.getOptions() : null)
            .sortable(false)
            .defaultVisible(false)
            .fixed(false)
            .layoutSpan(SysTableFilterField.DEFAULT_BASIC_BAR_WIDTH)
            .layoutSpanMax(FilterFieldDefinition.recommendedLayoutSpanMax(valueKind))
            .submitTarget(FilterSubmitTarget.FILTER)
            .advancedFilterable(true)
            .build();
    }

    /**
     * 查询指定表格的候选字段和配置状态
     *
     * @param tableKey 表格标识
     * @return {@link List} 候选字段
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    public List<SysTableFilterCandidateFieldVO> listCandidateFields(String tableKey) {
        // 1. 库内配置只用来补充状态，候选字段仍以当前代码目录为准
        FilterableTableDefinition table = tableFilterRegistry.requireAccessible(tableKey);
        Map<String, SysTableFilterFieldVO> configurations = sysTableFilterFieldRepository
            .findAllByTableKey(tableKey).stream()
            .collect(Collectors.toMap(SysTableFilterFieldVO::getFieldKey, Function.identity(),
                (first, _) -> first, LinkedHashMap::new));

        // 2. 已配置字段按保存的顺序排列，尚未配置的候选项放在后面
        Comparator<SysTableFilterCandidateFieldVO> fieldVOComparator = Comparator
            .comparingInt(SysTableFilterFieldService::candidateDisplayOrder)
            .thenComparing(SysTableFilterCandidateFieldVO::fieldKey);
        return table.fields().stream()
            .filter(FilterFieldDefinition::advancedFilterable)
            .map(spec -> sysTableFilterFieldAssembler.toCandidate(spec,
                configurationState(configurations.get(spec.fieldKey()), table.fieldIndex())))
            .sorted(fieldVOComparator)
            .toList();
    }

    /**
     * 按 QueryDTO 目录启用筛选字段；列类型这类属性以后端登记为准
     *
     * @param createDTO 字段配置
     * @return {@link Long} 新配置 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    @Override
    @BizTransactional
    public Long create(SysTableFilterFieldCreateDTO createDTO) {
        // 1. 按这张表在代码里登记的字段定义做完整校验
        FilterableTableDefinition table = tableFilterRegistry.requireAccessible(createDTO.getTableKey());
        ValidatedFilterFieldSource source = validateFieldSource(table, createDTO.getFieldKey(), createDTO);
        validateDefaultValue(createDTO, source);

        // 2. 拒绝重复开放同一表格字段
        if (sysTableFilterFieldRepository.findVOByIdentity(table.tableKey(), createDTO.getFieldKey()) != null) {
            throw BizException.i18n("system.table-filter.already-enabled");
        }

        // 3. 列类型、取值方式这类技术属性以代码登记为准，前端配置改不了
        SysTableFilterField entity = sysTableFilterFieldAssembler.toCreateEntity(createDTO);
        applyValidatedSource(entity, createDTO, source);

        // 4. 保存配置，并发重复启用由唯一索引拒绝
        try {
            sysTableFilterFieldRepository.save(entity);
        } catch (DuplicateKeyException exception) {
            throw BizException.i18n("system.table-filter.enable.concurrent");
        }
        tableFilterFieldCache.evictAfterCommit(table.tableKey());
        operationLog.create(entity.getId(), operationBizNo(entity))
            .record("system.operation.table-filter.create");
        return entity.getId();
    }

    /**
     * 更新展示字段、开放操作符与选项来源，技术快照继续由注册表覆盖
     *
     * @param id        配置 ID
     * @param updateDTO 字段配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    @BizTransactional
    public void update(Long id, SysTableFilterFieldUpdateDTO updateDTO) {
        // 1. 按当前代码定义校验字段仍可使用的筛选方式
        SysTableFilterField existing = requireEntity(id);
        FilterableTableDefinition table = tableFilterRegistry.requireAccessible(existing.getTableKey());
        ValidatedFilterFieldSource source = validateFieldSource(table, existing.getFieldKey(), updateDTO);
        validateDefaultValue(updateDTO, source);

        // 2. 保留表格和字段标识，按代码定义更新字段类型等技术属性
        SysTableFilterField patch = sysTableFilterFieldAssembler.toUpdateEntity(updateDTO);
        patch.setId(id);
        patch.setTableKey(existing.getTableKey());
        patch.setFieldKey(existing.getFieldKey());
        applyValidatedSource(patch, updateDTO, source);

        // 3. 保存配置，提交后清除当前表格的筛选字段缓存，下次查询重新读库校验
        VersionChecks.assertUpdated(sysTableFilterFieldRepository.update(patch));
        tableFilterFieldCache.evictAfterCommit(existing.getTableKey());
        operationLog.update(id, operationBizNo(existing))
            .record("system.operation.table-filter.update");
    }

    /**
     * 启用或停用字段；重新启用前按当前注册表重新完整校验
     *
     * @param id           配置 ID
     * @param filterActive 筛选启停
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    @BizTransactional
    public void updateFilterActive(Long id, Integer filterActive) {
        // 1. 校验目标状态
        SysTableFilterField existing = requireEntity(id);
        tableFilterRegistry.requireAccessible(existing.getTableKey());
        if (FlagUtils.isInvalid(filterActive)) {
            throw BizException.i18n("system.table-filter.active.invalid");
        }
        if (Objects.equals(existing.getFilterActive(), filterActive)) {
            return;
        }

        // 2. 重新启用前确认数据库配置仍与当前代码定义一致，不一致则拒绝启用
        if (FlagUtils.isTrue(filterActive)) {
            SysTableFilterFieldVO config = sysTableFilterFieldAssembler.toVO(existing);
            String reason = configInvalidReason(config);
            if (reason != null) {
                logRejection(existing.getTableKey(), existing.getFieldKey(), "re-enable-capability-invalid");
                throw BizException.i18n("system.table-filter.re-enable.capability-invalid");
            }
        }

        // 3. 保存启停状态，提交后再清这张表的筛选字段缓存，下次查询会重新读库
        existing.setFilterActive(filterActive);
        VersionChecks.assertUpdated(sysTableFilterFieldRepository.update(existing));
        tableFilterFieldCache.evictAfterCommit(existing.getTableKey());
        operationLog.update(id, operationBizNo(existing))
            .record("system.operation.table-filter.status");
    }

    /**
     * 操作日志里标识一条筛选字段配置，写成「表格标识.字段标识」
     *
     * @param field 筛选字段配置
     * @return {@link String} 表格标识与字段标识
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    private static String operationBizNo(SysTableFilterField field) {
        return String.join(Chars.DOT, field.getTableKey(), field.getFieldKey());
    }

    /**
     * 从共享字段配置缓存读取已启用项，再按当前代码目录逐项匹配
     * 共享缓存未命中时查询仓储；本方法不延长共享缓存有效期
     *
     * @param table 当前表格定义
     * @return {@link Map} 字段标识到与代码定义匹配的字段
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    private Map<String, MatchedFilterField> loadMatchedFields(FilterableTableDefinition table) {
        // 1. 字段能开放哪些操作符、哪种选项，以代码登记为上限
        Map<String, FilterFieldDefinition> specs = table.fieldIndex();
        Map<String, MatchedFilterField> fields = new LinkedHashMap<>();

        // 2. 只把启用且仍然有效的数据库配置加入运行时映射
        for (SysTableFilterFieldVO config : tableFilterFieldCache.get(table.tableKey(),
            () -> List.copyOf(sysTableFilterFieldRepository.findEnabledByTableKey(table.tableKey())))) {
            if (!Objects.equals(table.tableKey(), config.getTableKey())) {
                logRejection(table.tableKey(), config.getFieldKey(), "runtime-config-table-key-mismatch");
                continue;
            }
            MatchedFilterField matched = matchField(config, specs);
            if (matched == null) {
                logRejection(table.tableKey(), config.getFieldKey(), "runtime-field-not-in-catalog");
                continue;
            }
            if (invalidReason(matched) == null) {
                fields.put(config.getFieldKey(), matched);
            } else {
                logRejection(table.tableKey(), config.getFieldKey(), "runtime-config-invalid");
            }
        }

        // 3. 返回只读映射，避免缓存内容被调用方修改
        return Collections.unmodifiableMap(fields);
    }

    /**
     * 按字段标识匹配数据库配置与 QueryDTO 的字段定义
     *
     * @param config 数据库配置
     * @param specs  本次校验使用的字段目录
     * @return {@link MatchedFilterField} 匹配的字段；代码未声明该字段时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    private MatchedFilterField matchField(SysTableFilterFieldVO config, Map<String, FilterFieldDefinition> specs) {
        FilterFieldDefinition spec = specs.get(config.getFieldKey());
        if (spec == null) {
            return null;
        }

        // 库内提交位置无法识别时先用目录值，后续校验仍会将其标记为无效
        FilterSubmitTarget submitTarget = parseSubmitTarget(config.getSubmitTarget());
        if (submitTarget == null) {
            submitTarget = spec.submitTarget();
        }
        return MatchedFilterField.builder()
            .config(config)
            .spec(spec)
            .submitTarget(submitTarget)
            .build();
    }

    /**
     * 检查数据库配置是否仍与当前注册表一致
     *
     * @param matched 与代码定义匹配的字段
     * @return {@link String} 不匹配的原因，匹配时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    private String invalidReason(MatchedFilterField matched) {
        SysTableFilterFieldVO config = matched.config();
        FilterFieldDefinition spec = matched.spec();

        // 1. 库内快照不能超出当前代码允许的选项来源和值类型
        FilterOptionType valueSource = parseOptionType(config.getValueSource());
        if (valueSource == null) {
            return I18nUtils.getMessage("system.table-filter.invalid-reason.option-source-type.unsupported");
        }
        String optionReason = optionInvalidReason(spec, valueSource, config.getValueSourceKey());
        if (optionReason != null) {
            return optionReason;
        }
        if (spec.valueKind() != parseValueKind(config.getValueKind())) {
            return I18nUtils.getMessage("system.table-filter.invalid-reason.value-kind.mismatch");
        }

        // 2. 布局尺寸和提交位置直接影响前端渲染与查询编译；提交位置在库内存的是自由字符串，可能读到无法识别的值，此时直接判为失效
        int basicBarWidth =
            ObjectUtils.getIfNull(config.getBasicBarWidth(), SysTableFilterField.DEFAULT_BASIC_BAR_WIDTH);
        int basicBarMaxWidth =
            ObjectUtils.getIfNull(config.getBasicBarMaxWidth(), SysTableFilterField.DEFAULT_BASIC_BAR_WIDTH);
        if (TableFilterFieldValidator.isInvalidLayoutSpan(basicBarWidth, basicBarMaxWidth)) {
            return I18nUtils.getMessage("system.table-filter.width.invalid");
        }
        if (parseSubmitTarget(config.getSubmitTarget()) == null) {
            return I18nUtils.getMessage("system.table-filter.invalid-reason.submit-target.unsupported");
        }

        // 3. 库里开放的操作符，不能超出代码允许的范围
        if (TableFilterFieldValidator.operatorsOutOfRange(spec.operators(), config.getAllowedOperators())) {
            return I18nUtils.getMessage("system.table-filter.invalid-reason.operators.out-of-range");
        }

        // 4. 默认操作符和默认值必须能按当前字段类型一起使用
        if (TableFilterFieldValidator.defaultOperatorOutOfRange(config.getAllowedOperators(), config.getDefaultOperator())) {
            return I18nUtils.getMessage("system.table-filter.invalid-reason.default-operator.out-of-range");
        }
        try {
            TableFilterValueParser.validateDefaultValue(
                config.getDefaultValue(), config.getDefaultOperator(), matched.scalarType(),
                I18nUtils.getMessage("system.table-filter.default-value.label"));
        } catch (BizException exception) {
            return I18nUtils.getMessage(exception);
        }
        return null;
    }

    /**
     * DTO 标为 QUERY 的字段只能交给 Mapper 手写条件，不能切换成通用 FILTER
     *
     * @param matched 与代码定义匹配的字段
     * @return {@code boolean} 提交位置仍在代码声明范围内时返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    private boolean isRuntimeCompilable(MatchedFilterField matched) {
        if (matched.submitTarget() != FilterSubmitTarget.FILTER) {
            return true;
        }
        if (matched.spec().submitTarget() == FilterSubmitTarget.FILTER) {
            return true;
        }
        logRejection(matched.config().getTableKey(), matched.config().getFieldKey(), "runtime-filter-query-parameter");
        return false;
    }

    /**
     * 校验选项来源并抛出国际化业务异常
     *
     * @param tableKey       表格标识
     * @param fieldKey       字段标识
     * @param spec           字段规格
     * @param valueSource    选项来源
     * @param valueSourceKey 选项来源键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    private void rejectInvalidOptionSource(String tableKey, String fieldKey, FilterFieldDefinition spec,
                                           FilterOptionType valueSource, String valueSourceKey) {
        String messageKey = optionSourceIssueKey(spec, valueSource, valueSourceKey);
        if (messageKey == null) {
            return;
        }
        logRejection(tableKey, fieldKey, "option-source-invalid");
        throw BizException.i18n(messageKey);
    }

    /**
     * 校验选项来源是否还在 QueryDTO 允许的范围内
     *
     * @param spec           代码字段定义
     * @param valueSource    数据库选项来源
     * @param valueSourceKey 数据库选项编码
     * @return {@link String} 不匹配的原因，通过时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    private String optionInvalidReason(FilterFieldDefinition spec, FilterOptionType valueSource, String valueSourceKey) {
        String messageKey = optionSourceIssueKey(spec, valueSource, valueSourceKey);
        return messageKey == null ? null : I18nUtils.getMessage(messageKey);
    }

    /**
     * 检查选项来源是否仍被字段规格允许；参数格式不合法时不再查询字典
     *
     * @param spec           代码字段定义
     * @param valueSource    选项来源
     * @param valueSourceKey 选项来源键
     * @return {@link String} 不匹配时的国际化消息键，通过时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    private String optionSourceIssueKey(FilterFieldDefinition spec, FilterOptionType valueSource, String valueSourceKey) {
        if (!spec.allowedOptionTypes().contains(valueSource)) {
            return "system.table-filter.option.type-unsupported";
        }
        // 无选项来源时禁止附带来源键，避免残留旧字典配置改变查询含义
        if (valueSource == FilterOptionType.NONE) {
            return StringUtils.isBlank(valueSourceKey) ? null : "system.table-filter.option.source-not-needed";
        }
        if (StringUtils.isBlank(valueSourceKey)) {
            return "system.table-filter.option.dict.required";
        }
        if (TableFilterFieldValidator.isInvalidOptionShape(valueSource, valueSourceKey)
            || ObjectUtils.isEmpty(sysDictApi.listByCode(valueSourceKey))) {
            return "system.table-filter.option.dict.invalid";
        }
        return null;
    }

    /**
     * 按当前注册表完成配置写入前的完整校验
     *
     * @param table    表格定义
     * @param fieldKey 字段标识
     * @param command  创建或更新命令
     * @return {@link ValidatedFilterFieldSource} 校验通过的字段来源快照
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    private ValidatedFilterFieldSource validateFieldSource(FilterableTableDefinition table, String fieldKey,
                                                           SysTableFilterFieldCommand command) {
        // 1. 字段必须存在于代码注册表
        FilterFieldDefinition spec = table.fieldIndex().get(fieldKey);
        if (spec == null) {
            logRejection(table.tableKey(), fieldKey, "field-not-in-catalog");
            throw BizException.i18n("system.table-filter.field.invalid");
        }
        if (!spec.advancedFilterable()) {
            logRejection(table.tableKey(), fieldKey, "advanced-filter-disabled-by-code");
            throw BizException.i18n("system.table-filter.advanced.unsupported");
        }

        // 2. 先校验会影响布局和查询路径的基础属性
        int basicBarWidth =
            ObjectUtils.getIfNull(command.getBasicBarWidth(), SysTableFilterField.DEFAULT_BASIC_BAR_WIDTH);
        int basicBarMaxWidth = ObjectUtils.getIfNull(command.getBasicBarMaxWidth(), spec.layoutSpanMax());
        if (TableFilterFieldValidator.isInvalidLayoutSpan(basicBarWidth, basicBarMaxWidth)) {
            logRejection(table.tableKey(), fieldKey, "layout-span-invalid");
            throw BizException.i18n("system.table-filter.width.invalid");
        }

        FilterSubmitTarget submitTarget = ObjectUtils.getIfNull(command.getSubmitTarget(), spec.submitTarget());
        if (submitTarget == null) {
            logRejection(table.tableKey(), fieldKey, "submit-target-invalid");
            throw BizException.i18n("system.table-filter.submit-target.required");
        }

        // 3. 选项来源只能使用代码声明的类型，字典编码需真实存在
        FilterOptionType requestedValueSource = ObjectUtils.getIfNull(command.getValueSource(), spec.optionType());
        String requestedValueSourceKey = StringUtils.trimToNull(command.getValueSourceKey());
        if (requestedValueSource == FilterOptionType.DICT && requestedValueSourceKey == null) {
            requestedValueSourceKey = spec.optionKey();
        }
        rejectInvalidOptionSource(table.tableKey(), fieldKey, spec, requestedValueSource, requestedValueSourceKey);

        // 4. 开放的操作符不能超出代码允许范围，且必须包含默认操作符
        validateOperators(
            table.tableKey(),
            fieldKey,
            spec.operators(),
            command.getAllowedOperators(),
            command.getDefaultOperator()
        );
        return ValidatedFilterFieldSource.builder()
            .scalarType(spec.scalarType())
            .valueKind(spec.valueKind())
            .valueSource(requestedValueSource)
            .valueSourceKey(requestedValueSource == FilterOptionType.NONE ? null : requestedValueSourceKey)
            .submitTarget(submitTarget)
            .defaultLabel(spec.fieldName())
            .defaultI18nKey(spec.i18nKey())
            .build();
    }

    /**
     * 将已匹配的字段转换为前端运行时元数据
     *
     * @param matched 与代码定义匹配的字段
     * @return {@link SysTableFilterInitFieldVO} 运行时字段元数据
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    private SysTableFilterInitFieldVO toRuntimeVO(MatchedFilterField matched) {
        return sysTableFilterFieldAssembler.toRuntimeVO(matched.config(), matched.spec(), matched.submitTarget());
    }

    /**
     * 组装候选字段的配置状态
     *
     * @param config 数据库配置，未配置时为 {@code null}
     * @param specs  本次请求的字段目录快照
     * @return {@link SysTableFilterCandidateFieldVO.ConfigurationState} 配置状态；未配置时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    private SysTableFilterCandidateFieldVO.ConfigurationState configurationState(
        SysTableFilterFieldVO config, Map<String, FilterFieldDefinition> specs) {
        if (config == null) {
            return null;
        }
        String reason = configInvalidReason(config, specs);
        return sysTableFilterFieldAssembler.toConfigurationState(config, parseSubmitTarget(config.getSubmitTarget()),
            reason);
    }

    /**
     * 计算数据库配置相对当前目录不匹配的原因
     *
     * @param config 筛选字段配置
     * @return {@link String} 不匹配的原因，匹配时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    private String configInvalidReason(SysTableFilterFieldVO config) {
        try {
            return configInvalidReason(config, tableFilterRegistry.require(config.getTableKey()).fieldIndex());
        } catch (BizException exception) {
            return I18nUtils.getMessage("system.table-filter.invalid-reason.page-capability-missing");
        }
    }

    /**
     * 使用同一字段目录快照检查配置
     *
     * @param config 筛选字段配置
     * @param specs  字段目录快照
     * @return {@link String} 不匹配的原因，匹配时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    private String configInvalidReason(SysTableFilterFieldVO config, Map<String, FilterFieldDefinition> specs) {
        MatchedFilterField matched = matchField(config, specs);
        return Optional.ofNullable(matched).map(this::invalidReason)
            .orElseGet(() -> I18nUtils.getMessage("system.table-filter.invalid-reason.candidate-field-missing"));
    }

    /**
     * 校验已开放操作符和默认操作符
     *
     * @param tableKey        表格标识
     * @param fieldKey        字段标识
     * @param maxOperators    目录允许的最大操作符集合
     * @param operators       已开放操作符
     * @param defaultOperator 默认操作符
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    private void validateOperators(String tableKey, String fieldKey, List<FilterOperator> maxOperators,
                                   List<FilterOperator> operators,
                                   FilterOperator defaultOperator) {
        if (TableFilterFieldValidator.operatorsOutOfRange(maxOperators, operators)) {
            logRejection(tableKey, fieldKey, "operators-out-of-range");
            throw BizException.i18n("system.table-filter.operators.unsupported");
        }
        if (!operators.contains(defaultOperator)) {
            logRejection(tableKey, fieldKey, "default-operator-not-open");
            throw BizException.i18n("system.table-filter.default-operator.invalid");
        }
    }

    /**
     * 解析数据库中的选项来源类型
     *
     * @param optionType 选项来源类型编码
     * @return {@link FilterOptionType} 选项来源类型，无法识别时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    private static FilterOptionType parseOptionType(String optionType) {
        try {
            return FilterOptionType.valueOf(optionType);
        } catch (IllegalArgumentException | NullPointerException exception) {
            return null;
        }
    }

    /**
     * 解析数据库中的提交位置
     *
     * @param submitTarget 提交位置编码
     * @return {@link FilterSubmitTarget} 提交位置，无法识别时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    private static FilterSubmitTarget parseSubmitTarget(String submitTarget) {
        try {
            return Optional.ofNullable(submitTarget).map(FilterSubmitTarget::valueOf).orElse(null);
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    /**
     * 解析数据库中的值编辑类型
     *
     * @param valueKind 值编辑类型编码
     * @return {@link FilterValueKind} 值编辑类型，无法识别时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    private static FilterValueKind parseValueKind(String valueKind) {
        try {
            return Optional.ofNullable(valueKind).map(FilterValueKind::valueOf).orElse(null);
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    /**
     * 查询指定筛选字段配置
     *
     * @param id 配置 ID
     * @return {@link SysTableFilterField} 筛选字段实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    private SysTableFilterField requireEntity(Long id) {
        return Optional.ofNullable(sysTableFilterFieldRepository.findById(id))
            .orElseThrow(() -> BizException.i18n("system.table-filter.config.not-found"));
    }

    /**
     * 记录不包含物理列、SQL 和选项值的结构化拒绝日志
     *
     * @param tableKey 表格标识
     * @param fieldKey 字段标识
     * @param reason   拒绝原因代码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    private static void logRejection(String tableKey, String fieldKey, String reason) {
        log.warn("筛选配置被拒绝 userId={} tenantId={} contextType={} tableKey={} fieldKey={} reason={}",
            UserContextHolder.userId(), UserContextHolder.tenantId(), UserContextHolder.workspaceType(),
            tableKey, fieldKey, reason);
    }

    /**
     * 把注册表确认后的技术属性写入创建或更新实体
     *
     * @param entity  筛选字段实体
     * @param command 创建或更新命令
     * @param source  已校验字段来源
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    private static void applyValidatedSource(SysTableFilterField entity, SysTableFilterFieldCommand command, ValidatedFilterFieldSource source) {
        // 1. 展示文案允许自定义，字段类型和提交位置必须使用已校验的代码定义
        entity.setFieldName(StringUtils.defaultIfBlank(command.getFieldName(), source.defaultLabel()));
        entity.setI18nKey(StringUtils.defaultIfBlank(command.getI18nKey(), source.defaultI18nKey()));
        entity.setValueKind(source.valueKind().name());
        entity.setValueSource(source.valueSource().name());
        entity.setValueSourceKey(source.valueSourceKey());
        entity.setSubmitTarget(source.submitTarget().name());

        // 2. 写入数据库前补齐可选状态默认值，避免运行时各自处理 null
        entity.setFilterActive(FlagUtils.normalize(command.getFilterActive(), true));
        entity.setBasicBarVisible(FlagUtils.normalize(command.getBasicBarVisible(), false));
        entity.setBasicBarPinned(FlagUtils.normalize(command.getBasicBarPinned(), false));
        entity.setQueryRequired(FlagUtils.normalize(command.getQueryRequired(), false));
        entity.setBasicBarWidth(
            ObjectUtils.getIfNull(command.getBasicBarWidth(), SysTableFilterField.DEFAULT_BASIC_BAR_WIDTH));
        entity.setBasicBarMaxWidth(
            ObjectUtils.getIfNull(command.getBasicBarMaxWidth(), SysTableFilterField.DEFAULT_BASIC_BAR_WIDTH));
        entity.setDisplayOrder(ObjectUtils.getIfNull(command.getDisplayOrder(), 0));
    }

    /**
     * 配置列表按已保存的展示顺序排列，尚未保存配置的字段排在最后
     *
     * @param candidate 候选字段
     * @return {@code int} 展示顺序；未配置时返回最大值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    private static int candidateDisplayOrder(SysTableFilterCandidateFieldVO candidate) {
        SysTableFilterCandidateFieldVO.ConfigurationState configuration = candidate.configuration();
        if (configuration == null || configuration.displayOrder() == null) {
            return Integer.MAX_VALUE;
        }
        return configuration.displayOrder();
    }

    /**
     * 校验命令中的默认值与字段类型、默认操作符一致
     *
     * @param command 创建或更新命令
     * @param source  已校验字段来源
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    private void validateDefaultValue(SysTableFilterFieldCommand command, ValidatedFilterFieldSource source) {
        TableFilterValueParser.validateDefaultValue(
            command.getDefaultValue(), command.getDefaultOperator(), source.scalarType(), I18nUtils.getMessage("system.table-filter.default-value.label"));
    }
}
