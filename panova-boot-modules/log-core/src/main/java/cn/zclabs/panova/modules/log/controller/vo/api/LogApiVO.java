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

package cn.zclabs.panova.modules.log.controller.vo.api;

import cn.zclabs.panova.modules.log.controller.vo.LogRecordVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.io.Serial;
import java.time.Instant;

/**
 * 接口日志
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-03
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@Schema(title = "接口日志", description = "接口日志。")
public class LogApiVO extends LogRecordVO {

    @Serial
    private static final long serialVersionUID = -7420794417414484381L;

    /**
     * 接口名称
     */
    @Schema(title = "接口名称")
    private String actionName;

    /**
     * 接口权限码列表
     */
    @Schema(title = "接口权限码列表")
    private java.util.List<String> permissionCodes;


    /**
     * 方向
     */
    @Schema(title = "方向", description = "INBOUND / OUTBOUND。")
    private String direction;

    /**
     * 开始时间
     */
    @Schema(title = "开始时间", description = "调用开始时间。")
    private Instant startedAt;

    /**
     * HTTP 方法
     */
    @Schema(title = "HTTP 方法", description = "GET / POST 等。")
    private String method;

    /**
     * 路径
     */
    @Schema(title = "路径", description = "请求路径，不含查询串。")
    private String path;

    /**
     * 路由模板
     */
    @Schema(title = "路由", description = "入站路由模板。")
    private String route;

    /**
     * 对端
     */
    @Schema(title = "对端", description = "出站对端。")
    private String peer;

    /**
     * HTTP 状态
     */
    @Schema(title = "HTTP 状态", description = "HTTP 状态码。")
    private Integer httpStatus;

    /**
     * 业务码
     */
    @Schema(title = "业务码", description = "业务响应码。")
    private String bizCode;

    /**
     * 结果
     */
    @Schema(title = "结果", description = "SUCCESS / REJECTED / FAILURE / UNKNOWN / CANCELLED。")
    private String result;

    /**
     * 耗时毫秒
     */
    @Schema(title = "耗时毫秒", description = "处理耗时。")
    private Integer durationMs;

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

}
