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

package cn.zclabs.panova.modules.system.controller.vo.setting;

import cn.zclabs.panova.common.util.CollectionUtils;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * 系统能力清单视图对象
 * <p>
 * 仅暴露已装配的业务模块、技术插件及其能力标识，不包含任何敏感配置
 *
 * @param modules 已装配的业务模块列表
 * @param plugins 已启用的技术插件标识列表
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@Builder
@Schema(title = "系统能力清单结果", description = "当前已装配业务模块与已启用技术插件列表")
public record SysSettingCapabilitiesVO(
    @Schema(description = "已装配的可选业务模块标识列表", example = "[\"job\",\"log\",\"open\",\"sales\",\"workflow\"]")
    List<String> modules,
    @Schema(description = "已装配的插件标识与其提供的通用能力", example = "[\"file-storage-local\",\"ip-region-ip2region\",\"log-storage-postgres\",\"message-channel-smtp\",\"oauth-login-wecom\",\"workflow-engine-builtin\"]")
    List<String> plugins) implements Serializable {

    @Serial
    private static final long serialVersionUID = -1515552668089722878L;

    /**
     * 规范化列表为不可变副本
     *
     * @param modules 已装配的可选业务模块列表
     * @param plugins 已装配的插件标识与其提供的通用能力
     */
    public SysSettingCapabilitiesVO {
        modules = CollectionUtils.copyList(modules);
        plugins = CollectionUtils.copyList(plugins);
    }
}
