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
import cn.zclabs.panova.common.enums.CommonStatus;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.enums.WorkspaceType;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.common.util.VersionChecks;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.security.WorkspaceContextGuard;
import cn.zclabs.panova.infrastructure.transaction.BizTransactional;
import cn.zclabs.panova.modules.system.application.assembler.SysCodeRuleAssembler;
import cn.zclabs.panova.modules.system.application.dto.coderule.*;
import cn.zclabs.panova.modules.system.controller.vo.coderule.*;
import cn.zclabs.panova.modules.system.domain.entity.SysCodeRule;
import cn.zclabs.panova.modules.system.domain.enums.CodeDateFormat;
import cn.zclabs.panova.modules.system.domain.repository.SysCodeRuleRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * 管理、试算和选择生效的编码规则
 * 平台后台可管理平台及指定租户规则，租户工作区只管理本租户
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-26
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SysCodeRuleService {

    /**
     * 规则编码格式，小写字母开头，可含小写字母、数字、点、中划线和下划线
     */
    private static final Pattern RULE_CODE_PATTERN = Pattern.compile("^[a-z][a-z0-9._-]{0,63}$");

    private final SysCodeRuleRepository sysCodeRuleRepository;
    private final SysTenantRepository sysTenantRepository;

    private final OperationLogRecorder operationLog;

    private final SysCodeRuleAssembler sysCodeRuleAssembler;

    /**
     * 查询全部平台规则，含已停用，租户工作区用于选择要复制的平台规则
     *
     * @return {@link List} 平台规则
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    public List<SysCodeRuleVO> listRules() {
        return listByTenant(null);
    }

    /**
     * 查询租户规则，含已停用
     *
     * @param tenantId 租户 ID，平台工作区必填，租户工作区忽略
     * @return {@link List} 租户规则，带兼容性标记
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    public List<SysCodeRuleVO> listTenantRules(Long tenantId) {
        return listByTenant(pickTenantRuleTenantId(tenantId));
    }

    /**
     * 查询一条平台规则
     *
     * @param ruleCode 规则编码
     * @return {@link SysCodeRuleVO} 平台规则
     * @throws BizException 非平台工作区或规则不存在时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    public SysCodeRuleVO getRule(String ruleCode) {
        WorkspaceContextGuard.assertPlatform();
        SysCodeRule rule = requireRule(null, ruleCode);
        return toVO(rule, rule);
    }

    /**
     * 新建平台规则
     *
     * @param createDTO 新建请求
     * @return {@link Long} 规则主键
     * @throws BizException 非平台工作区、编码格式不对或已存在，或配置未通过校验时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @BizTransactional
    public Long createRule(SysCodeRuleCreateDTO createDTO) {
        WorkspaceContextGuard.assertPlatform();
        String ruleCode = StringUtils.trim(createDTO.ruleCode());
        if (!RULE_CODE_PATTERN.matcher(ruleCode).matches()) {
            throw BizException.i18n("code.rule.rule-code.invalid");
        }
        assertRuleAbsent(null, ruleCode);
        SysCodeRule entity = sysCodeRuleAssembler.toEntity(createDTO);
        entity.validate();
        saveNew(entity);
        operationLog.create(entity.getId(), ruleCode)
            .record("system.operation.code-rule.create");
        return entity.getId();
    }

    /**
     * 修改平台规则，编码不可改
     *
     * @param updateDTO 修改请求
     * @throws BizException 非平台工作区、规则不存在、配置未通过校验或已被他人修改时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public void updateRule(SysCodeRuleUpdateDTO updateDTO) {
        WorkspaceContextGuard.assertPlatform();
        SysCodeRule entity = requireRuleById(null, updateDTO.id());
        VersionChecks.assertMatches(entity.getVersion(), updateDTO.version());
        sysCodeRuleAssembler.updateEntity(updateDTO, entity);
        entity.validate();
        saveChanges(entity);
        operationLog.update(entity.getId(), entity.getRuleCode())
            .record("system.operation.code-rule.update");
    }

    /**
     * 按 ID 和版本号删除平台规则及各租户的同编码规则，已有计数和已发编号保留
     *
     * @param id      平台规则主键
     * @param version 平台规则乐观锁版本号
     * @throws BizException 非平台工作区、规则不存在或版本冲突时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public void removeRule(Long id, Integer version) {
        WorkspaceContextGuard.assertPlatform();
        SysCodeRule removed = requireRuleById(null, id);
        int expectedVersion = VersionChecks.assertMatches(removed.getVersion(), version);
        VersionChecks.assertUpdated(sysCodeRuleRepository.removeByIdAndVersion(null, id, expectedVersion));
        sysCodeRuleRepository.removeAllTenantRules(removed.getRuleCode());
        operationLog.delete(removed.getId(), removed.getRuleCode())
            .record("system.operation.code-rule.remove");
    }

    /**
     * 从平台规则新增租户规则，请求不带配置时原样复制平台规则的配置
     *
     * @param tenantId  租户 ID，平台工作区必填，租户工作区忽略
     * @param createDTO 新增请求
     * @return {@link Long} 规则主键
     * @throws BizException 平台规则不存在、租户已有该规则或配置未通过校验时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @BizTransactional
    public Long createTenantRule(Long tenantId, SysCodeTenantRuleCreateDTO createDTO) {
        Long pickedTenantId = pickTenantRuleTenantId(tenantId);
        String ruleCode = StringUtils.trim(createDTO.ruleCode());
        SysCodeRule platform = requireRule(null, ruleCode);
        assertRuleAbsent(pickedTenantId, ruleCode);
        SysCodeRule entity = sysCodeRuleAssembler.toTenantRule(platform, pickedTenantId);
        if (createDTO.config() != null) {
            sysCodeRuleAssembler.updateConfig(createDTO.config(), entity);
            entity.inheritDefinition(platform);
            entity.validate();
        }
        saveNew(entity);
        operationLog.create(entity.getId(), ruleCode)
            .record("system.operation.code-rule.create");
        return entity.getId();
    }

    /**
     * 修改租户规则的配置，名称、最大长度和业务变量沿用平台规则
     *
     * @param tenantId  租户 ID，平台工作区必填，租户工作区忽略
     * @param updateDTO 含租户规则及平台规则 ID/版本的新配置请求
     * @throws BizException 租户或平台规则不存在、配置未通过校验或已被他人修改时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public void updateTenantRule(Long tenantId, SysCodeTenantRuleUpdateDTO updateDTO) {
        Long pickedTenantId = pickTenantRuleTenantId(tenantId);
        SysCodeRule entity = requireRuleById(pickedTenantId, updateDTO.id());
        VersionChecks.assertMatches(entity.getVersion(), updateDTO.version());
        SysCodeRule platform = requireRule(null, entity.getRuleCode());
        VersionChecks.assertMatchedIdAndVersion(
            platform, updateDTO.platformRuleId(), updateDTO.platformRuleVersion());
        entity.inheritDefinition(platform);
        sysCodeRuleAssembler.updateConfig(updateDTO.config(), entity);
        entity.validate();
        saveChanges(entity);
        operationLog.update(entity.getId(), entity.getRuleCode())
            .record("system.operation.code-rule.update");
    }

    /**
     * 按 ID 和版本号删除租户规则，之后回到平台规则，已有计数和已发编号保留
     *
     * @param tenantId 租户 ID，平台工作区必填，租户工作区忽略
     * @param id       租户规则主键
     * @param version  租户规则乐观锁版本号
     * @throws BizException 租户规则不存在或版本冲突时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public void removeTenantRule(Long tenantId, Long id, Integer version) {
        Long pickedTenantId = pickTenantRuleTenantId(tenantId);
        SysCodeRule removed = requireRuleById(pickedTenantId, id);
        int expectedVersion = VersionChecks.assertMatches(removed.getVersion(), version);
        VersionChecks.assertUpdated(sysCodeRuleRepository.removeByIdAndVersion(pickedTenantId, id, expectedVersion));
        operationLog.delete(removed.getId(), removed.getRuleCode())
            .record("system.operation.code-rule.remove");
    }

    /**
     * 取号时实际使用的规则，租户优先用自己已启用的规则，否则用平台规则
     * <p>
     * 返回的规则带平台规则的最大长度和业务变量
     *
     * @param tenantId 当前工作区的租户 ID，平台为 {@code null}
     * @param ruleCode 规则编码
     * @return {@link SysCodeRule} 实际使用的规则
     * @throws BizException 平台规则不存在或已停用，或租户规则与平台规则不兼容时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    public SysCodeRule getEffectiveRule(Long tenantId, String ruleCode) {
        // 1. 平台规则必须启用，租户规则缺失或停用时直接使用平台规则
        SysCodeRule platform = requireRule(null, ruleCode);
        if (!CommonStatus.ENABLED.matches(platform.getStatus())) {
            throw BizException.i18n("code.rule.disabled", ruleCode);
        }
        SysCodeRule tenantRule = tenantId == null ? null : sysCodeRuleRepository.findByRuleCode(tenantId, ruleCode);
        if (tenantRule == null || !CommonStatus.ENABLED.matches(tenantRule.getStatus())) {
            return platform;
        }

        // 2. 租户规则继承平台定义后重新校验，配置不兼容时拒绝使用
        tenantRule.inheritDefinition(platform);
        try {
            tenantRule.validateConfig();
        } catch (BizException ex) {
            throw BizException.i18n("code.rule.incompatible", ruleCode);
        }
        return tenantRule;
    }

    /**
     * 内置变量，名称为 i18n 键并带当前语言的显示名称
     *
     * @return {@link List} 内置变量视图
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    public List<SysCodeVariableVO> listBuiltInVariables() {
        return sysCodeRuleAssembler.toBuiltInVariableVOs();
    }

    /**
     * 预览未保存的规则，不占号，规则不合法时返回第一个问题而不报错
     * <p>
     * 平台工作区编辑平台规则时请求的最大长度和业务变量优先，租户工作区沿用平台规则；变量不取值，缺值变量显示 {变量编码}
     *
     * @param previewDTO 预览请求
     * @return {@link SysCodeRulePreviewVO} 预览编号、校验结果和周期容量
     * @throws BizException 租户工作区预览时同编码平台规则不存在
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    public SysCodeRulePreviewVO previewRule(SysCodeRulePreviewDTO previewDTO) {
        // 1. 读取同编码平台规则，租户工作区必须存在
        boolean platformDefinition = WorkspaceContextGuard.current() == WorkspaceType.PLATFORM;
        String ruleCode = StringUtils.trim(previewDTO.ruleCode());
        SysCodeRule platform = sysCodeRuleRepository.findByRuleCode(null, ruleCode);
        if (!platformDefinition && platform == null) {
            throw BizException.i18n(ResultCode.NOT_FOUND, "code.rule.not-found", ruleCode);
        }

        // 2. 组装并校验待预览规则，枚举或段无法识别、配置不合法时只报第一个问题，组装成功才带周期容量
        SysCodeRule rule;
        SysCodeCapacityVO capacity = null;
        try {
            rule = toPreviewRule(platformDefinition, ruleCode, platform, previewDTO);
            capacity = sysCodeRuleAssembler.toCapacityVO(rule);
            if (platformDefinition) {
                rule.validate();
            } else {
                rule.validateConfig();
            }
        } catch (BizException ex) {
            return SysCodeRulePreviewVO.builder().errorMessage(I18nUtils.getMessage(ex)).capacity(capacity).build();
        }

        // 3. 以起始值渲染预览编号
        try {
            String code = rule.renderPreview(LocalDate.now(TimeZones.DEFAULT_ZONE), Map.of(),
                rule.sequenceSegment().start());
            return SysCodeRulePreviewVO.builder().valid(true).code(code).capacity(capacity).build();
        } catch (BizException ex) {
            return SysCodeRulePreviewVO.builder().valid(true).message(I18nUtils.getMessage(ex)).capacity(capacity)
                .build();
        }
    }

    /**
     * 日期段可用的格式白名单
     *
     * @return {@link List} 格式列表，带以当前日期生成的示例
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    public List<SysCodeDateFormatVO> listDateFormats() {
        LocalDate today = LocalDate.now(TimeZones.DEFAULT_ZONE);
        return Arrays.stream(CodeDateFormat.values())
            .map(format -> sysCodeRuleAssembler.toDateFormatVO(format, today))
            .toList();
    }

    /**
     * 查询工作区内的全部规则，含已停用
     *
     * @param tenantId 租户 ID，平台规则为 {@code null}
     * @return {@link List} 规则列表，租户规则带兼容性标记
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private List<SysCodeRuleVO> listByTenant(Long tenantId) {
        List<SysCodeRule> platformList = sysCodeRuleRepository.findAllByTenant(null);
        Map<String, SysCodeRule> platformRules = platformList.stream()
            .collect(Collectors.toMap(SysCodeRule::getRuleCode, Function.identity()));
        List<SysCodeRule> rules = tenantId == null ? platformList : sysCodeRuleRepository.findAllByTenant(tenantId);
        return rules.stream().map(rule -> toVO(rule, platformRules.get(rule.getRuleCode()))).toList();
    }

    /**
     * 按当前工作区确定操作的租户，租户工作区取会话租户，平台工作区取请求租户并确认其存在
     *
     * @param id 请求租户ID，可为空
     * @return {@link Long} 租户ID，平台工作区未指定租户时为 {@code null}
     * @throws BizException 平台工作区指定的租户不存在时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    public Long getWorkspaceTenantId(Long id) {
        if (WorkspaceContextGuard.current() == WorkspaceType.TENANT) {
            return WorkspaceContextGuard.assertTenant();
        }
        WorkspaceContextGuard.assertPlatform();
        if (id != null && sysTenantRepository.findById(id) == null) {
            throw BizException.i18n(ResultCode.NOT_FOUND, "system.tenant.invalid");
        }
        return id;
    }

    /**
     * 确定租户规则所属租户，平台工作区必须指定已存在的租户
     *
     * @param tenantId 请求租户 ID
     * @return {@link Long} 租户 ID
     * @throws BizException 平台工作区未指定租户时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private Long pickTenantRuleTenantId(Long tenantId) {
        Long picked = getWorkspaceTenantId(tenantId);
        if (picked == null) {
            throw BizException.i18n("system.tenant.invalid");
        }
        return picked;
    }

    /**
     * 组装待预览的规则，平台工作区编辑平台规则时请求的最大长度和业务变量优先，否则沿用平台规则
     *
     * @param platformDefinition 是否平台工作区编辑平台规则
     * @param ruleCode           规则编码
     * @param platform           同编码的平台规则，新建时可能为 {@code null}
     * @param previewDTO         预览请求
     * @return {@link SysCodeRule} 待预览的规则
     * @throws BizException 枚举名称或段种类无法识别时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private SysCodeRule toPreviewRule(boolean platformDefinition, String ruleCode,
                                      SysCodeRule platform, SysCodeRulePreviewDTO previewDTO) {
        SysCodeRule rule = sysCodeRuleAssembler.toEntity(previewDTO.config());
        rule.setRuleCode(ruleCode);
        if (!platformDefinition) {
            rule.inheritDefinition(platform);
            return rule;
        }
        rule.setRuleName(platform == null ? Chars.PLACEHOLDER : platform.getRuleName());
        rule.setMaxLength(previewDTO.maxLength() != null || platform == null
            ? previewDTO.maxLength() : platform.getMaxLength());
        rule.setVariables(previewDTO.variables() != null || platform == null
            ? sysCodeRuleAssembler.toVariables(previewDTO.variables()) : platform.getVariables());
        return rule;
    }

    /**
     * 列表预览编号，流水取起始值，缺值变量显示 {变量编码}
     * <p>
     * 渲染失败返回 {@code null}，列表预览留空，不影响列表加载，原因记 debug 日志
     *
     * @param rule 规则，租户规则已沿用平台规则的最大长度和业务变量
     * @return {@link String} 预览编号，渲染失败或最大长度未知时为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private String getPreviewCode(SysCodeRule rule) {
        if (rule.getMaxLength() == null) {
            return null;
        }
        try {
            return rule.renderPreview(LocalDate.now(TimeZones.DEFAULT_ZONE), Map.of(), rule.sequenceSegment().start());
        } catch (BizException ex) {
            log.debug("列表预览编号渲染失败: ruleCode={}, messageKey={}", rule.getRuleCode(), ex.getMessageKey());
            return null;
        }
    }

    /**
     * 按工作区和主键取规则，不存在时报错
     *
     * @param tenantId 租户 ID，平台规则为 {@code null}
     * @param id       规则主键
     * @return {@link SysCodeRule} 规则
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-22
     */
    private SysCodeRule requireRuleById(Long tenantId, Long id) {
        SysCodeRule rule = sysCodeRuleRepository.findById(tenantId, id);
        if (rule == null) {
            throw BizException.i18n(ResultCode.NOT_FOUND, "code.rule.not-found", id);
        }
        return rule;
    }

    /**
     * 按工作区和规则编码取规则，不存在时报错
     *
     * @param tenantId 租户 ID，平台规则为 {@code null}
     * @param ruleCode 规则编码
     * @return {@link SysCodeRule} 规则
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private SysCodeRule requireRule(Long tenantId, String ruleCode) {
        SysCodeRule rule = sysCodeRuleRepository.findByRuleCode(tenantId, ruleCode);
        if (rule == null) {
            throw BizException.i18n(ResultCode.NOT_FOUND, "code.rule.not-found", ruleCode);
        }
        return rule;
    }

    /**
     * 确认工作区内还没有该规则编码，新建前检查
     *
     * @param tenantId 租户 ID，平台规则为 {@code null}
     * @param ruleCode 规则编码
     * @throws BizException 工作区已有该规则编码时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private void assertRuleAbsent(Long tenantId, String ruleCode) {
        if (sysCodeRuleRepository.findByRuleCode(tenantId, ruleCode) != null) {
            throw BizException.i18n("code.rule.code.duplicate", ruleCode);
        }
    }

    /**
     * 保存新规则，并发创建同编码规则时唯一索引拒绝后到的请求，转成与前置检查一致的业务异常
     *
     * @param entity 新规则
     * @throws BizException 工作区已有该规则编码时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private void saveNew(SysCodeRule entity) {
        try {
            sysCodeRuleRepository.save(entity);
        } catch (DuplicateKeyException ex) {
            throw BizException.i18n("code.rule.code.duplicate", entity.getRuleCode());
        }
    }

    /**
     * 按版本号保存修改，版本已变化时报冲突
     *
     * @param entity 规则实体，携带读取时的版本号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private void saveChanges(SysCodeRule entity) {
        VersionChecks.assertUpdated(sysCodeRuleRepository.update(entity));
    }

    /**
     * 规则实体转视图，租户规则按平台规则补全名称、最大长度和变量并检查兼容性
     *
     * @param entity   规则实体
     * @param platform 同编码的平台规则，平台规则传自己，已不存在时为 {@code null}
     * @return {@link SysCodeRuleVO} 规则视图
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private SysCodeRuleVO toVO(SysCodeRule entity, SysCodeRule platform) {
        String incompatibleMessage = entity.isTenantRule() ? getIncompatibleMessage(entity, platform) : null;
        String previewCode = incompatibleMessage == null ? getPreviewCode(entity) : null;
        return sysCodeRuleAssembler.toRuleVO(entity, platform, previewCode, incompatibleMessage);
    }

    /**
     * 检查租户规则与平台规则是否兼容，兼容时租户规则已带上平台规则的名称、最大长度和变量
     *
     * @param entity   租户规则
     * @param platform 同编码的平台规则，已不存在时为 {@code null}
     * @return {@link String} 第一个问题的翻译文案，兼容时为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private String getIncompatibleMessage(SysCodeRule entity, SysCodeRule platform) {
        if (platform == null) {
            return I18nUtils.getMessage("code.rule.not-found", entity.getRuleCode());
        }
        entity.inheritDefinition(platform);
        try {
            entity.validateConfig();
            return null;
        } catch (BizException ex) {
            return I18nUtils.getMessage(ex);
        }
    }
}
