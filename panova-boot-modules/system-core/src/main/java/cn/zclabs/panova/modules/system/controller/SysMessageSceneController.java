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
import cn.zclabs.panova.common.dto.IdVersionDTO;
import cn.zclabs.panova.modules.system.application.dto.message.SysMessageReceiverPreviewDTO;
import cn.zclabs.panova.modules.system.application.dto.message.SysMessageSceneUpdateDTO;
import cn.zclabs.panova.modules.system.application.service.SysMessageSceneService;
import cn.zclabs.panova.modules.system.application.service.SysMessageTemplateService;
import cn.zclabs.panova.modules.system.application.service.SysUserService;
import cn.zclabs.panova.modules.system.controller.vo.message.SysMessageReceiverPreviewVO;
import cn.zclabs.panova.modules.system.controller.vo.message.SysMessageSceneEditOptionsVO;
import cn.zclabs.panova.modules.system.controller.vo.message.SysMessageSceneVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 消息场景：平台和租户各自配置场景的开关、名称、渠道和接收人规则
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-12
 */
@RestController
@Validated
@RequiredArgsConstructor
@Tag(name = "消息场景")
@RequestMapping("/sys/message-scene")
public class SysMessageSceneController {

    private final SysMessageSceneService sysMessageSceneService;
    private final SysMessageTemplateService sysMessageTemplateService;
    private final SysUserService sysUserService;

    /**
     * @return {@link R} 全部场景及当前工作区的配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    @GetMapping
    @SaCheckPermission("sys:message-scene:list")
    @Operation(summary = "查询场景列表", description = "返回代码中注册的全部场景及当前工作区的配置；未保存过的场景显示系统默认值")
    public R<List<SysMessageSceneVO>> listScenes() {
        return R.ok(sysMessageSceneService.listScenes());
    }

    /**
     * 场景配置表单的下拉选项
     *
     * @return {@link R} 渠道账号、接收人和可关联的模板
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    @GetMapping("/options")
    @SaCheckPermission("sys:message-scene:list")
    @Operation(summary = "查询场景配置选项", description = "返回可绑定的渠道账号（含停用的）、当前工作区的接收人可选项和可关联的模板；租户可关联本租户和平台的模板")
    public R<SysMessageSceneEditOptionsVO> options() {
        return R.ok(SysMessageSceneEditOptionsVO.builder()
            .channels(sysMessageSceneService.listChannelOptions())
            .receivers(sysUserService.getContextOptions())
            .templates(sysMessageTemplateService.listTemplateOptions())
            .build());
    }

    /**
     * @param sceneCode 场景编码
     * @return {@link R} 场景及当前工作区的配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    @GetMapping("/detail")
    @SaCheckPermission("sys:message-scene:list")
    @Operation(summary = "查询场景", description = "返回一个场景及当前工作区的配置，并标记规则中已失效的引用")
    public R<SysMessageSceneVO> getScene(
        @RequestParam @NotBlank(message = "{message.validation.scene-code.required}") String sceneCode) {
        return R.ok(sysMessageSceneService.getScene(sceneCode));
    }

    /**
     * @param updateDTO 场景编码与配置
     * @return {@link R} 空结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    @PutMapping
    @SaCheckPermission("sys:message-scene:update")
    @Operation(summary = "保存场景配置", description = "整体替换当前工作区的配置，首次保存时新建；租户只能选择平台已开放的渠道")
    public R<Void> updateScene(@Valid @RequestBody SysMessageSceneUpdateDTO updateDTO) {
        sysMessageSceneService.updateScene(updateDTO);
        return R.ok();
    }

    /**
     * @param dto 原配置行主键与版本号
     * @return {@link R} 空结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    @DeleteMapping
    @SaCheckPermission("sys:message-scene:restore")
    @Operation(summary = "恢复默认", description = "删除当前工作区保存的配置，模板关联一并清除，之后使用代码默认值；租户恢复后整份沿用平台配置")
    public R<Void> restoreScene(@Valid @RequestBody IdVersionDTO dto) {
        sysMessageSceneService.restoreScene(dto.id(), dto.version());
        return R.ok();
    }

    /**
     * @param previewDTO 场景编码与模拟参数
     * @return {@link R} 预览结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    @PostMapping("/preview")
    @SaCheckPermission("sys:message-scene:preview")
    @Operation(summary = "预览接收人", description = "用模拟的相关人、组织基准和外部联系人计算一次接收人，不发送；跳过的规则返回原因")
    public R<SysMessageReceiverPreviewVO> previewReceivers(@Valid @RequestBody SysMessageReceiverPreviewDTO previewDTO) {
        return R.ok(sysMessageSceneService.previewReceivers(previewDTO));
    }
}
