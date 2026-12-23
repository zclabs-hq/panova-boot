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

package cn.zclabs.panova.modules.system.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.zclabs.panova.common.core.R;
import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.common.dto.IdVersionDTO;
import cn.zclabs.panova.modules.system.application.dto.coderule.*;
import cn.zclabs.panova.modules.system.application.service.SysCodeIssuedService;
import cn.zclabs.panova.modules.system.application.service.SysCodeRuleService;
import cn.zclabs.panova.modules.system.application.service.SysCodeSequenceService;
import cn.zclabs.panova.modules.system.controller.vo.coderule.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 管理当前工作区的编码规则和计数，平台后台可指定租户
 * 校验失败仅返回首个问题，段级问题附带位置
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-26
 */
@RestController
@Validated
@RequiredArgsConstructor
@Tag(name = "编码规则")
@RequestMapping("/sys/code-rule")
public class SysCodeRuleController {

    private final SysCodeIssuedService sysCodeIssuedService;
    private final SysCodeRuleService sysCodeRuleService;
    private final SysCodeSequenceService sysCodeSequenceService;

    /**
     * @return {@link R} 全部平台规则
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @GetMapping
    @SaCheckPermission("sys:code-rule:list")
    @Operation(summary = "查询平台规则列表", description = "返回全部平台规则，包括已停用的，带名称、编码、预览编号和状态；平台和租户工作区均可调用，租户用于选择要复制的平台规则")
    public R<List<SysCodeRuleVO>> listRules() {
        return R.ok(sysCodeRuleService.listRules());
    }

    /**
     * @return {@link R} 内置变量，名称为 i18n 键，displayName 为当前语言翻译
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @GetMapping("/options/variables")
    @SaCheckPermission("sys:code-rule:list")
    @Operation(summary = "查询内置变量", description = "返回所有规则都可以使用的内置变量及其显示名称")
    public R<List<SysCodeVariableVO>> listBuiltInVariables() {
        return R.ok(sysCodeRuleService.listBuiltInVariables());
    }

    /**
     * @param ruleCode 规则编码
     * @return {@link R} 平台规则
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @GetMapping("/detail")
    @SaCheckPermission("sys:code-rule:list")
    @Operation(summary = "查询平台规则", description = "按规则编码返回一条平台规则")
    public R<SysCodeRuleVO> getRule(
        @RequestParam @NotBlank(message = "{code.rule.validation.rule-code.required}") String ruleCode) {
        return R.ok(sysCodeRuleService.getRule(ruleCode));
    }

    /**
     * @param createDTO 新建请求
     * @return {@link R} 规则主键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @PostMapping
    @SaCheckPermission("sys:code-rule:create")
    @Operation(summary = "新建平台规则", description = "填写规则编码、名称、最大长度、业务变量和规则配置；校验未通过时返回第一个问题的说明")
    public R<Long> createRule(@Valid @RequestBody SysCodeRuleCreateDTO createDTO) {
        return R.ok(sysCodeRuleService.createRule(createDTO));
    }

    /**
     * @param updateDTO 修改请求
     * @return {@link R} 空结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @PutMapping
    @SaCheckPermission("sys:code-rule:update")
    @Operation(summary = "修改平台规则", description = "规则编码创建后不能修改；校验未通过时返回第一个问题的说明")
    public R<Void> updateRule(@Valid @RequestBody SysCodeRuleUpdateDTO updateDTO) {
        sysCodeRuleService.updateRule(updateDTO);
        return R.ok();
    }

    /**
     * @param dto 平台规则主键与乐观锁版本号
     * @return {@link R} 空结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @DeleteMapping
    @SaCheckPermission("sys:code-rule:delete")
    @Operation(summary = "删除平台规则", description = "同时删除各租户对应的租户规则，已有计数和已发编号不受影响")
    public R<Void> removeRule(@Valid @RequestBody IdVersionDTO dto) {
        sysCodeRuleService.removeRule(dto.id(), dto.version());
        return R.ok();
    }

    /**
     * @return {@link R} 当前租户规则
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @GetMapping("/tenant")
    @SaCheckPermission("sys:code-rule:list")
    @Operation(summary = "查询当前租户规则列表", description = "返回当前会话租户的全部租户规则，包括已停用的，并标记与平台规则不兼容的规则")
    public R<List<SysCodeRuleVO>> listCurrentTenantRules() {
        return R.ok(sysCodeRuleService.listTenantRules(null));
    }

    /**
     * @param tenantId 租户 ID
     * @return {@link R} 指定租户规则
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-22
     */
    @GetMapping("/tenant/{tenantId}")
    @SaCheckPermission("sys:code-rule:list")
    @Operation(summary = "查询指定租户规则列表", description = "平台工作区返回指定租户的全部租户规则；租户工作区固定取会话租户")
    public R<List<SysCodeRuleVO>> listTenantRules(@Parameter(description = "租户 ID") @PathVariable Long tenantId) {
        return R.ok(sysCodeRuleService.listTenantRules(tenantId));
    }

    /**
     * @param createDTO 新增请求
     * @return {@link R} 规则主键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @PostMapping("/tenant")
    @SaCheckPermission("sys:code-rule:create")
    @Operation(summary = "新增当前租户规则", description = "从平台规则复制配置到当前会话租户，请求不带配置时原样复制")
    public R<Long> createCurrentTenantRule(@Valid @RequestBody SysCodeTenantRuleCreateDTO createDTO) {
        return R.ok(sysCodeRuleService.createTenantRule(null, createDTO));
    }

    /**
     * @param tenantId  租户 ID
     * @param createDTO 新增请求
     * @return {@link R} 规则主键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-22
     */
    @PostMapping("/tenant/{tenantId}")
    @SaCheckPermission("sys:code-rule:create")
    @Operation(summary = "新增指定租户规则", description = "平台工作区为指定租户从平台规则复制配置；租户工作区固定取会话租户")
    public R<Long> createTenantRule(@Parameter(description = "租户 ID") @PathVariable Long tenantId,
                                    @Valid @RequestBody SysCodeTenantRuleCreateDTO createDTO) {
        return R.ok(sysCodeRuleService.createTenantRule(tenantId, createDTO));
    }

    /**
     * @param updateDTO 含租户规则及平台规则 ID/版本的新规则配置
     * @return {@link R} 空结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @PutMapping("/tenant")
    @SaCheckPermission("sys:code-rule:update")
    @Operation(summary = "修改当前租户规则", description = "只能修改规则配置，名称、最大长度和业务变量沿用平台规则")
    public R<Void> updateCurrentTenantRule(@Valid @RequestBody SysCodeTenantRuleUpdateDTO updateDTO) {
        sysCodeRuleService.updateTenantRule(null, updateDTO);
        return R.ok();
    }

    /**
     * @param tenantId  租户 ID
     * @param updateDTO 含租户规则及平台规则 ID/版本的新规则配置
     * @return {@link R} 空结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-22
     */
    @PutMapping("/tenant/{tenantId}")
    @SaCheckPermission("sys:code-rule:update")
    @Operation(summary = "修改指定租户规则", description = "只能修改规则配置，名称、最大长度和业务变量沿用平台规则；租户工作区固定取会话租户")
    public R<Void> updateTenantRule(@Parameter(description = "租户 ID") @PathVariable Long tenantId,
                                    @Valid @RequestBody SysCodeTenantRuleUpdateDTO updateDTO) {
        sysCodeRuleService.updateTenantRule(tenantId, updateDTO);
        return R.ok();
    }

    /**
     * @param dto 租户规则主键与乐观锁版本号
     * @return {@link R} 空结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @DeleteMapping("/tenant")
    @SaCheckPermission("sys:code-rule:delete")
    @Operation(summary = "删除当前租户规则", description = "删除后当前租户回到平台规则，已有计数和已发编号不受影响")
    public R<Void> removeCurrentTenantRule(@Valid @RequestBody IdVersionDTO dto) {
        sysCodeRuleService.removeTenantRule(null, dto.id(), dto.version());
        return R.ok();
    }

    /**
     * @param tenantId 租户 ID
     * @param dto      租户规则主键与乐观锁版本号
     * @return {@link R} 空结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-22
     */
    @DeleteMapping("/tenant/{tenantId}")
    @SaCheckPermission("sys:code-rule:delete")
    @Operation(summary = "删除指定租户规则", description = "删除后该租户回到平台规则，已有计数和已发编号不受影响；租户工作区固定取会话租户")
    public R<Void> removeTenantRule(@Parameter(description = "租户 ID") @PathVariable Long tenantId,
                                    @Valid @RequestBody IdVersionDTO dto) {
        sysCodeRuleService.removeTenantRule(tenantId, dto.id(), dto.version());
        return R.ok();
    }

    /**
     * @param previewDTO 预览请求
     * @return {@link R} 预览编号、校验结果和周期容量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @PostMapping("/preview")
    @SaCheckPermission("sys:code-rule:list")
    @Operation(summary = "预览规则", description = "对未保存的规则实时预览编号和周期容量，不占号；规则不合法时返回问题列表而不是报错")
    public R<SysCodeRulePreviewVO> previewRule(@Valid @RequestBody SysCodeRulePreviewDTO previewDTO) {
        return R.ok(sysCodeRuleService.previewRule(previewDTO));
    }

    /**
     * @return {@link R} 日期段允许使用的格式
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @GetMapping("/options/date-formats")
    @SaCheckPermission("sys:code-rule:list")
    @Operation(summary = "查询日期格式", description = "返回日期段允许使用的格式白名单和输出示例")
    public R<List<SysCodeDateFormatVO>> listDateFormats() {
        return R.ok(sysCodeRuleService.listDateFormats());
    }

    /**
     * @param ruleCode 规则编码
     * @return {@link R} 当前工作区计数行
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @GetMapping("/sequence")
    @SaCheckPermission("sys:code-rule:list")
    @Operation(summary = "查询当前工作区计数", description = "返回当前工作区的计数行，附带当前规则下的下一个编号")
    public R<List<SysCodeSequenceVO>> listCurrentSequences(
        @RequestParam @NotBlank(message = "{code.rule.validation.rule-code.required}") String ruleCode) {
        return R.ok(sysCodeSequenceService.listSequences(null, ruleCode));
    }

    /**
     * @param tenantId 租户 ID
     * @param ruleCode 规则编码
     * @return {@link R} 指定租户计数行
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-22
     */
    @GetMapping("/tenant/{tenantId}/sequence")
    @SaCheckPermission("sys:code-rule:list")
    @Operation(summary = "查询指定租户计数", description = "平台工作区返回指定租户的计数行，租户工作区固定取会话租户")
    public R<List<SysCodeSequenceVO>> listTenantSequences(
        @Parameter(description = "租户 ID") @PathVariable Long tenantId,
        @RequestParam @NotBlank(message = "{code.rule.validation.rule-code.required}") String ruleCode) {
        return R.ok(sysCodeSequenceService.listSequences(tenantId, ruleCode));
    }

    /**
     * @param setDTO 规则编码及要设置的计数键与值
     * @return {@link R} 设置后各计数键的当前值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @PutMapping("/sequence")
    @SaCheckPermission("sys:code-rule:sequence")
    @Operation(summary = "设置当前工作区流水值", description = "批量设置当前工作区计数键的当前流水值，只能调大")
    public R<List<SysCodeSequenceVO>> updateCurrentSequences(@Valid @RequestBody SysCodeSequenceSetDTO setDTO) {
        return R.ok(sysCodeSequenceService.updateSequences(null, setDTO));
    }

    /**
     * @param tenantId 租户 ID
     * @param setDTO   规则编码及要设置的计数键与值
     * @return {@link R} 设置后各计数键的当前值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-22
     */
    @PutMapping("/tenant/{tenantId}/sequence")
    @SaCheckPermission("sys:code-rule:sequence")
    @Operation(summary = "设置指定租户流水值", description = "批量设置指定租户计数键的当前流水值，只能调大；租户工作区固定取会话租户")
    public R<List<SysCodeSequenceVO>> updateTenantSequences(
        @Parameter(description = "租户 ID") @PathVariable Long tenantId,
        @Valid @RequestBody SysCodeSequenceSetDTO setDTO) {
        return R.ok(sysCodeSequenceService.updateSequences(tenantId, setDTO));
    }

    /**
     * @param queryDTO 规则编码、分页和编号关键字
     * @return {@link R} 当前工作区已发编号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @PostMapping("/issued/page")
    @SaCheckPermission("sys:code-rule:list")
    @Operation(summary = "分页查询当前工作区已发编号", description = "返回当前工作区内发出的编号，最近发出的在前")
    public R<RPage<SysCodeIssuedVO>> pageCurrentIssued(@Valid @RequestBody SysCodeIssuedQueryDTO queryDTO) {
        return R.ok(sysCodeIssuedService.page(null, queryDTO));
    }

    /**
     * @param tenantId 租户 ID
     * @param queryDTO 规则编码、分页和编号关键字
     * @return {@link R} 指定租户已发编号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-22
     */
    @PostMapping("/tenant/{tenantId}/issued/page")
    @SaCheckPermission("sys:code-rule:list")
    @Operation(summary = "分页查询指定租户已发编号", description = "返回指定租户内发出的编号，最近发出的在前；租户工作区固定取会话租户")
    public R<RPage<SysCodeIssuedVO>> pageTenantIssued(@Parameter(description = "租户 ID") @PathVariable Long tenantId,
                                                      @Valid @RequestBody SysCodeIssuedQueryDTO queryDTO) {
        return R.ok(sysCodeIssuedService.page(tenantId, queryDTO));
    }
}
