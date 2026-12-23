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

package cn.zclabs.panova.modules.system.domain.entity;

import cn.zclabs.panova.common.entity.BaseEntity;
import cn.zclabs.panova.modules.system.api.enums.TaskStatus;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.io.Serial;
import java.time.Instant;

/**
 * 后台任务，记录用户发起的上传、打包下载等工作的过程与结果
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-22
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
public class SysTask extends BaseEntity {

    /**
     * 序列化版本
     */
    @Serial
    private static final long serialVersionUID = -4878081520321065237L;

    /**
     * 任务类型键，模块:编码
     */
    private String type;

    /**
     * 状态
     */
    private TaskStatus status;

    /**
     * 关联单据的业务模块，可为空
     */
    private String businessModule;

    /**
     * 关联单据的业务类型，可为空
     */
    private String businessType;

    /**
     * 关联单据的记录 ID，可为空
     */
    private Long businessId;

    /**
     * 关联单据的单号，可为空
     */
    private String businessNo;

    /**
     * 处理对象总数
     */
    private Integer total;

    /**
     * 成功数
     */
    private Integer succeeded;

    /**
     * 失败数
     */
    private Integer failed;

    /**
     * 任务输入的 JSON 对象文本
     */
    private String payload;

    /**
     * 结构化结果的 JSON 对象文本
     */
    private String result;

    /**
     * 结果文件 ID，可为空
     */
    private Long resultFileId;

    /**
     * 整体失败原因的 i18n 键，可为空
     */
    private String errorCode;

    /**
     * 到期时间，到期后由清理任务处理，可为空
     */
    private Instant expiresAt;

    /**
     * 开始时间
     */
    private Instant startedAt;

    /**
     * 最近心跳时间
     */
    private Instant heartbeatAt;

    /**
     * 结束时间
     */
    private Instant finishedAt;

    /**
     * 所属租户 ID，平台任务为空
     */
    private Long tenantId;

    /**
     * 逻辑删除标记，1 表示用户已在任务面板清除
     */
    private Integer deleted;

    /**
     * 是否由指定用户发起
     *
     * @param userId 用户 ID
     * @return {@code boolean} 发起人一致时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-22
     */
    public boolean isOwnedBy(Long userId) {
        return userId != null && userId.equals(getCreatedBy());
    }
}
