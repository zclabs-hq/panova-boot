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

package cn.zclabs.panova.infrastructure.log.capture;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * 接口日志采集信息的字段名、状态、原因及正文替代标记，供各采集组件共用
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-03
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ApiCaptureConstants {

    /**
     * 采集信息顶层键
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class Key {

        /**
         * 请求正文元数据
         */
        public static final String REQUEST_BODY = "request_body";

        /**
         * 响应正文元数据
         */
        public static final String RESPONSE_BODY = "response_body";

        /**
         * 请求头计数
         */
        public static final String REQUEST_HEADERS = "request_headers";

        /**
         * 查询参数计数
         */
        public static final String QUERY_PARAMS = "query_params";

        /**
         * 出站响应读取状态
         */
        public static final String RESPONSE_READ = "response_read";

        /**
         * 未采集正文的原因
         */
        public static final String REASON = "reason";

        /**
         * 计数类采集信息中的数量
         */
        public static final String COUNT = "count";
    }

    /**
     * 正文元数据键
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class Meta {

        /**
         * 采集状态，取值见 {@link LogCaptureStatus}
         */
        public static final String STATUS = "status";

        /**
         * 未完整采集的原因，取值见 {@link Reason}
         */
        public static final String REASON = "reason";

        /**
         * 当前采集路径已观察到的正文字节数，读取不完整时不表示完整正文长度
         */
        public static final String OBSERVED_BYTES = "observed_bytes";

        /**
         * 入库正文大小，单位为字节
         */
        public static final String STORED_BYTES = "stored_bytes";

        /**
         * 敏感键或签名参数规则是否替换过值，仅在 true 时写入，不涵盖序列化模块的全部转换
         */
        public static final String TRANSFORMED = "transformed";
    }

    /**
     * 出站响应读取状态键
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class Read {

        /**
         * 是否读到正文结尾
         */
        public static final String EOF = "eof";

        /**
         * 是否只读到部分正文
         */
        public static final String PARTIAL = "partial";

        /**
         * 读取失败异常的简单类名
         */
        public static final String ERROR = "error";
    }

    /**
     * 正文未完整采集的原因
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class Reason {

        /**
         * 请求未进入控制器方法
         */
        public static final String NOT_ENTERED_CONTROLLER = "not_entered_controller";

        /**
         * 采集过程自身失败，正文不可用但请求不受影响
         */
        public static final String CAPTURE_FAILED = "capture_failed";

        /**
         * Content-Type 不在 {@code body-content-types} 中，或不具备当前路径的解析能力
         */
        public static final String CONTENT_TYPE = "content-type";

        /**
         * JSON 解析或脱敏结果序列化失败
         */
        public static final String PARSE_FAILED = "parse-failed";

        /**
         * 采集到的字节只包含部分正文，不能作为完整 JSON 解析
         */
        public static final String INCOMPLETE = "incomplete";

        /**
         * 脱敏后的正文超过存储上限
         */
        public static final String TOO_LARGE = "too-large";

        /**
         * 异步响应尚未完成
         */
        public static final String ASYNC_RESPONSE = "async";

        /**
         * 二进制或流式响应
         */
        public static final String BINARY_RESPONSE = "binary";

        /**
         * 接口用 {@link ApiLog} 声明了不存正文
         */
        public static final String NO_BODY = "no-body";
    }

    /**
     * 写进正文的替代标记，代替不能或不该记录的原值
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class Marker {

        /**
         * 二进制内容替代对象的键，与 {@link #BINARY} 组成 {@code {"omitted":"binary"}}
         */
        public static final String OMITTED = "omitted";

        /**
         * 二进制内容替代对象的值
         */
        public static final String BINARY = "binary";

        /**
         * 循环引用处的替代文本
         */
        public static final String CYCLE = "<cycle>";
    }
}
