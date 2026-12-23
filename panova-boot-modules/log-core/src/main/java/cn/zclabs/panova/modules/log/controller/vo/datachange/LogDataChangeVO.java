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

package cn.zclabs.panova.modules.log.controller.vo.datachange;

import cn.zclabs.panova.modules.log.controller.vo.LogRecordVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import lombok.experimental.SuperBuilder;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * 数据变更日志
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-04
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@Schema(title = "数据变更日志", description = "数据变更日志。")
public class LogDataChangeVO extends LogRecordVO {

    @Serial
    private static final long serialVersionUID = 8542463402621421775L;

    /**
     * 物理表名
     */
    @Schema(title = "物理表名", description = "被变更的表。")
    private String tableName;

    /**
     * 被变更记录的主键，与表名一起用于查询同一记录的变更履历
     */
    @Schema(title = "记录 ID", description = "被变更记录的主键文本，不是日志 ID。")
    private String rowId;

    /**
     * 变更类型
     */
    @Schema(title = "变更类型", description = "INSERT / UPDATE / DELETE。")
    private String changeKind;

    /**
     * 变化列名
     */
    @Schema(title = "变化列名", description = "发生变化的列。")
    private String[] changedFields;

    /**
     * 变化明细
     */
    @Schema(title = "变化明细", description = "带列注释的字段级变更。")
    private List<Field> changes;

    /**
     * 代入时被代入成员的姓名，从 context 中取出；未代入或旧记录没有记下姓名时为空
     */
    @Schema(title = "代入成员", description = "代入时被代入成员的姓名，未代入时为空。")
    private String effectiveUserName;

    /**
     * 上下文 jsonb 原文
     */
    @Schema(title = "上下文", description = "上下文 jsonb 原文。")
    private String context;

    /**
     * 来源 IP
     */
    @Schema(title = "来源 IP", description = "客户端 IP。")
    private String clientIp;

    /**
     * IP 归属地
     */
    @Schema(title = "IP 归属地", description = "来源 IP 归属地。")
    private String clientRegion;

    /**
     * 数据变更字段
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(name = "LogDataChangeVO.Field", title = "数据变更字段", description = "数据变更字段。")
    public static class Field implements Serializable {

        @Serial
        private static final long serialVersionUID = -4376394015004304956L;

        /**
         * 列名
         */
        @Schema(title = "列名", description = "物理列名。")
        private String field;

        /**
         * 列注释
         */
        @Schema(title = "列注释", description = "pg_description 中的列注释，没有则回退列名。")
        private String label;

        /**
         * 变更前
         */
        @Schema(title = "变更前", description = "变更前的值。")
        private Object before;

        /**
         * 变更后
         */
        @Schema(title = "变更后", description = "变更后的值。")
        private Object after;

        /**
         * 是否脱敏
         */
        @Schema(title = "是否脱敏", description = "值为脱敏结果时为 true。")
        private Boolean masked;

        /**
         * 值类型
         */
        @Schema(title = "值类型", description = "changes 里的 value_type。")
        private String valueType;

        /**
         * 旧行快照是否存在
         */
        @Schema(title = "旧行是否存在", description = "p_old 整行快照是否存在。INSERT 为 false。与 before 是否为 null 无关。")
        private Boolean beforePresent;

        /**
         * 新行快照是否存在
         */
        @Schema(title = "新行是否存在", description = "p_new 整行快照是否存在。DELETE 为 false。与 after 是否为 null 无关。")
        private Boolean afterPresent;

    }
}
