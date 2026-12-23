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

import lombok.Getter;

import java.io.ByteArrayOutputStream;

/**
 * 保存传入字节的有界前缀，副本达到 maxBytes 后不再增长，观察计数仍继续累加
 * 观察计数在 Long.MAX_VALUE 处饱和，不按副本上限截断，也不据此证明输入已经结束
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-03
 */
public final class LimitedBodyBuffer {

    /**
     * 正文缓冲的初始分配上限，后续仍按采集字节上限增长
     *
     * @since 1.0.0 - 2026-05-03
     */
    private static final int INITIAL_BUFFER_CAPACITY_BYTES = 4096;

    /**
     * 最多保留的正文副本字节数
     */
    private final int maxBytes;

    /**
     * 已保留的正文副本，大小不超过配置上限
     */
    private final ByteArrayOutputStream captured;

    /**
     * 调用 accept 传入的累计字节数，超过副本大小时表示只有前缀被保留
     */
    @Getter
    private long observed;

    /**
     * 创建有大小上限的正文采集缓冲
     *
     * @param maxBytes 采集字节上限
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    public LimitedBodyBuffer(int maxBytes) {
        this.maxBytes = Math.max(maxBytes, 0);
        this.captured = new ByteArrayOutputStream(Math.min(this.maxBytes, INITIAL_BUFFER_CAPACITY_BYTES));
    }

    /**
     * 记一个字节
     *
     * @param value 字节
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    public synchronized void accept(int value) {
        observed = saturateAdd(observed, 1);
        if (captured.size() < maxBytes) {
            captured.write(value);
        }
    }

    /**
     * 记一段字节
     *
     * @param buffer 缓冲
     * @param offset 起点
     * @param length 长度
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    public synchronized void accept(byte[] buffer, int offset, int length) {
        if (buffer == null || length <= 0) {
            return;
        }
        observed = saturateAdd(observed, length);
        int room = maxBytes - captured.size();
        if (room > 0) {
            captured.write(buffer, offset, Math.min(room, length));
        }
    }

    /**
     * 返回已采集前缀，不按 UTF-8 削尾
     * 调用方按 Content-Type 字符集解析，GBK 完整正文末字节落在 {@code 0x80-0xBF} 时不能当残缺 UTF-8 丢掉
     *
     * @return {@code byte[]} 已保留的字节副本，不对末尾做编码修正
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    public synchronized byte[] captured() {
        return captured.toByteArray();
    }

    /**
     * 对非负观察计数做 long 饱和累加，溢出时保留 Long.MAX_VALUE
     *
     * @param current 当前值
     * @param delta   增量
     * @return {@code long} 饱和后的和
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    static long saturateAdd(long current, long delta) {
        if (delta <= 0) {
            return current;
        }
        long sum = current + delta;
        return sum < current ? Long.MAX_VALUE : sum;
    }
}
