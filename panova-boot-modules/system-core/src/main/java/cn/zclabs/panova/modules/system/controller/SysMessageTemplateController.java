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
import cn.zclabs.panova.common.dto.VersionDTO;
import cn.zclabs.panova.infrastructure.ratelimit.RateLimit;
import cn.zclabs.panova.modules.system.application.dto.message.SysMessageTemplateCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.message.SysMessageTemplatePreviewDTO;
import cn.zclabs.panova.modules.system.application.dto.message.SysMessageTemplateTestDTO;
import cn.zclabs.panova.modules.system.application.dto.message.SysMessageTemplateUpdateDTO;
import cn.zclabs.panova.modules.system.application.service.SysMessageDeliveryService;
import cn.zclabs.panova.modules.system.application.service.SysMessageTemplateService;
import cn.zclabs.panova.modules.system.application.service.SysUserService;
import cn.zclabs.panova.modules.system.controller.vo.message.SysMessageDeliveryVO;
import cn.zclabs.panova.modules.system.controller.vo.message.SysMessageTemplatePreviewVO;
import cn.zclabs.panova.modules.system.controller.vo.message.SysMessageTemplateVO;
import cn.zclabs.panova.modules.system.controller.vo.user.SysUserContextVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 消息模板：平台和租户各自修改场景的通知文案，未修改时继承上一级
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-12
 */
@RestController
@Validated
@RequiredArgsConstructor
@Tag(name = "消息模板")
@RequestMapping("/sys/message-template")
public class SysMessageTemplateController {

    private final SysMessageDeliveryService sysMessageDeliveryService;
    private final SysMessageTemplateService sysMessageTemplateService;
    private final SysUserService sysUserService;

    /**
     * @return {@link R} 当前工作区的模板
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    @GetMapping
    @SaCheckPermission("sys:message-template:list")
    @Operation(summary = "查询模板列表", description = "返回当前工作区的模板及使用它的场景，租户还返回平台模板，不含各语言内容")
    public R<List<SysMessageTemplateVO>> listTemplates() {
        return R.ok(sysMessageTemplateService.listTemplates());
    }

    /**
     * @param sceneCode    场景编码
     * @param templateCode 底稿模板编码，可为空
     * @return {@link R} 新建模板的草稿
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    @GetMapping("/draft")
    @SaCheckPermission("sys:message-template:create")
    @Operation(summary = "查询新建模板的草稿", description = "内容取指定的底稿，须是场景的可用模板；未指定时取场景当前的默认模板。可插入的变量为该场景声明的变量")
    public R<SysMessageTemplateVO> getTemplateDraft(@RequestParam String sceneCode,
                                                    @RequestParam(required = false) String templateCode) {
        return R.ok(sysMessageTemplateService.getTemplateDraft(sceneCode, templateCode));
    }

    /**
     * @param id 模板 ID
     * @return {@link R} 模板
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    @GetMapping("/{id}")
    @SaCheckPermission("sys:message-template:list")
    @Operation(summary = "查询模板", description = "返回各渠道、各语言的内容和可插入的变量；可插入的变量为使用它的场景共同声明的变量加内置变量，租户查看平台模板时只读")
    public R<SysMessageTemplateVO> getTemplate(@PathVariable Long id) {
        return R.ok(sysMessageTemplateService.getTemplate(id));
    }

    /**
     * @param createDTO 模板及所属场景
     * @return {@link R} 模板 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    @PostMapping
    @SaCheckPermission("sys:message-template:create")
    @Operation(summary = "新建模板", description = "新建后关联到当前工作区的该场景，默认模板不变；编码在工作区内唯一，租户不能使用平台已有的编码；须覆盖场景开启的全部渠道和已选语言")
    public R<Long> createTemplate(@Valid @RequestBody SysMessageTemplateCreateDTO createDTO) {
        return R.ok(sysMessageTemplateService.createTemplate(createDTO));
    }

    /**
     * @param id        模板 ID
     * @param updateDTO 模板
     * @return {@link R} 空结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    @PutMapping("/{id}")
    @SaCheckPermission("sys:message-template:update")
    @Operation(summary = "修改模板", description = "整份替换本工作区的模板，编码不变；须满足使用它的全部场景，平台模板还要满足关联或沿用它的租户")
    public R<Void> updateTemplate(@PathVariable Long id, @Valid @RequestBody SysMessageTemplateUpdateDTO updateDTO) {
        sysMessageTemplateService.updateTemplate(id, updateDTO);
        return R.ok();
    }

    /**
     * @param id  模板 ID
     * @param dto 读取时的乐观锁版本号
     * @return {@link R} 空结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    @DeleteMapping("/{id}")
    @SaCheckPermission("sys:message-template:delete")
    @Operation(summary = "删除模板", description = "场景的预置模板不能删除；被任何场景关联时也不能删除，先在场景中取消关联")
    public R<Void> removeTemplate(@PathVariable Long id, @Valid @RequestBody VersionDTO dto) {
        sysMessageTemplateService.removeTemplate(id, dto.version());
        return R.ok();
    }

    /**
     * @param previewDTO 编辑中的内容
     * @return {@link R} 预览结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    @PostMapping("/preview")
    @SaCheckPermission("sys:message-template:preview")
    @Operation(summary = "预览模板", description = "用变量示例值渲染编辑中的内容，不保存；邮件返回套用布局后的完整 HTML，短信返回字数和计费条数")
    public R<SysMessageTemplatePreviewVO> previewTemplate(@Valid @RequestBody SysMessageTemplatePreviewDTO previewDTO) {
        return R.ok(sysMessageTemplateService.previewTemplate(previewDTO));
    }

    /**
     * 测试发送表单的接收人可选项
     *
     * @return {@link R} 当前工作区的角色、组织、部门、岗位和有效成员
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    @GetMapping("/test/options")
    @SaCheckPermission("sys:message-template:test")
    @Operation(summary = "查询测试发送选项", description = "返回当前工作区的接收人可选项")
    public R<SysUserContextVO.Options> testOptions() {
        return R.ok(sysUserService.getContextOptions());
    }

    /**
     * 用已保存的模板按选定场景立即发送测试邮件或短信，等待渠道返回结果
     *
     * @param id      模板 ID
     * @param testDTO 场景、渠道、接收人和变量取值
     * @return {@link R} 每个接收人在每个渠道上的发送结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    @PostMapping("/{id}/test")
    @RateLimit(key = "'message-template:test:' + #currentUserId", max = 5)
    @SaCheckPermission("sys:message-template:test")
    @Operation(summary = "测试发送", description = "模板须是所选场景的可用模板；只发邮件和短信，站内信请用预览；不写发送记录，不按场景接收人规则展开。未填写的变量使用示例值，填写外部地址需要外部发送权限")
    public R<List<SysMessageDeliveryVO>> testTemplate(@PathVariable Long id,
                                                      @Valid @RequestBody SysMessageTemplateTestDTO testDTO) {
        return R.ok(sysMessageDeliveryService.sendTemplateTest(id, testDTO));
    }
}
