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

package cn.zclabs.panova.modules.system.controller.vo.message;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * 接收人预览结果
 *
 * @param users     内部接收人
 * @param externals 外部接收人
 * @param issues    跳过的规则或地址
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
@Builder
@Schema(title = "接收人预览结果")
public record SysMessageReceiverPreviewVO(
    @Schema(title = "内部接收人") List<User> users,
    @Schema(title = "外部接收人") List<SysMessageReceiverExternalVO> externals,
    @Schema(title = "跳过的规则或地址") List<Issue> issues) implements Serializable {

    @Serial
    private static final long serialVersionUID = -2903377125548120664L;

    /**
     * 预览得到的内部接收人
     *
     * @param id   用户 ID
     * @param name 显示名称
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    @Builder
    @Schema(name = "SysMessageReceiverPreviewVO.User", title = "预览得到的内部接收人")
    public record User(
        @Schema(title = "用户 ID") Long id,
        @Schema(title = "显示名称") String name) implements Serializable {

        @Serial
        private static final long serialVersionUID = 5524716690021483374L;

    }

    /**
     * 预览时跳过的规则或地址
     *
     * @param position 规则序号，从 1 开始；业务补入的接收人为空
     * @param message  原因，已按当前语言翻译
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    @Builder
    @Schema(name = "SysMessageReceiverPreviewVO.Issue", title = "预览时跳过的规则或地址")
    public record Issue(
        @Schema(title = "规则序号") Integer position,
        @Schema(title = "原因") String message) implements Serializable {

        @Serial
        private static final long serialVersionUID = 1835570026417330958L;

    }
}
