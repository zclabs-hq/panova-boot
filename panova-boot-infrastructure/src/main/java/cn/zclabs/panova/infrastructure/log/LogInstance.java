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

package cn.zclabs.panova.infrastructure.log;

import cn.zclabs.panova.common.constants.Chars;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.net.InetAddress;
import java.net.UnknownHostException;

/**
 * 当前应用实例标识，写入日志 {@code instance_id} 并用于异常告警
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-01
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class LogInstance {

    /**
     * 实例标识 hostname:pid，取不到主机名时主机名部分为 unknown
     */
    public static final String ID = detectId();

    /**
     * 计算实例标识 hostname:pid
     *
     * @return {@link String} 实例标识
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    private static String detectId() {
        String hostname;
        try {
            hostname = InetAddress.getLocalHost().getHostName();
        } catch (UnknownHostException ex) {
            hostname = Chars.UNKNOWN;
        }
        return "%s:%d".formatted(hostname, ProcessHandle.current().pid());
    }
}
