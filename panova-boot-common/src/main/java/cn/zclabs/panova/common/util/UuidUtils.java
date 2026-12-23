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

package cn.zclabs.panova.common.util;

import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.UUID;

/**
 * UUID 工具类，统一封装 UUID 生成逻辑
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-03
 */
public final class UuidUtils {

    /**
     * UUIDv7 的版本号
     *
     * @since 1.0.0 - 2026-01-03
     */
    private static final int UUID_V7_VERSION = 7;

    /**
     * 高 64 位中时间戳后保留版本号和计数器的位数
     *
     * @since 1.0.0 - 2026-01-03
     */
    private static final int TIMESTAMP_SHIFT_BITS = 16;

    /**
     * 计数器随机起点落在 12 位空间的下半区，为单调递增留出余量
     *
     * @since 1.0.0 - 2026-01-03
     */
    private static final int COUNTER_SEED_BOUND = 1 << 11;

    /**
     * UUIDv7 rand_a 的 12 位计数器掩码
     *
     * @since 1.0.0 - 2026-01-03
     */
    private static final long COUNTER_MASK = 0xFFFL;

    /**
     * UUID 高位中的版本 7 标志
     *
     * @since 1.0.0 - 2026-01-03
     */
    private static final long VERSION_BITS = 0x7000L;

    /**
     * UUID 低位中可随机填充的 62 位
     *
     * @since 1.0.0 - 2026-01-03
     */
    private static final long RANDOM_BITS_MASK = 0x3FFFFFFFFFFFFFFFL;

    /**
     * UUID 低位采用 IETF 变体标志
     *
     * @since 1.0.0 - 2026-01-03
     */
    private static final long IETF_VARIANT_BITS = 0x8000000000000000L;


    /**
     * HexFormat 实例，线程安全，可复用
     *
     * @since 1.0.0 - 2026-01-03
     */
    private static final HexFormat HEX = HexFormat.of();

    /**
     * UUIDv7 的 rand_a 播种与 rand_b 随机源
     *
     * @since 1.0.0 - 2026-01-03
     */
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    /**
     * 上次发出的 Unix 毫秒时间戳，与 counter 组成单 JVM 内单调序列
     *
     * @since 1.0.0 - 2026-01-03
     */
    private static long lastMillis;

    /**
     * 12 位单调计数器，对应 UUIDv7 rand_a
     *
     * @since 1.0.0 - 2026-01-03
     */
    private static int counter;

    private UuidUtils() {
    }

    /**
     * 生成标准格式的 UUID（含连字符）
     *
     * @return {@link String} 标准 UUID 字符串
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    public static String uuid() {
        return UUID.randomUUID().toString();
    }

    /**
     * 生成不含连字符的 UUID（32 位紧凑格式）
     *
     * @return {@link String} 32 位紧凑 UUID 字符串
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    public static String compactUuid() {
        UUID uuid = UUID.randomUUID();
        return HEX.toHexDigits(uuid.getMostSignificantBits()) + HEX.toHexDigits(uuid.getLeastSignificantBits());
    }

    /**
     * 按 RFC 9562 生成 UUIDv7，48 位毫秒时间戳加 12 位单调计数器，单 JVM 内严格递增
     *
     * @return {@link UUID} UUIDv7
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    public static synchronized UUID generateV7() {
        // 1. 新毫秒重置计数，同毫秒或时钟回拨时继续推进计数
        long now = System.currentTimeMillis();
        if (now > lastMillis) {
            lastMillis = now;
            counter = SECURE_RANDOM.nextInt(COUNTER_SEED_BOUND);
        } else {
            // 时钟回拨按同毫秒处理，保证单调，不回退 id 顺序
            counter++;

            // 2. 计数耗尽时推进逻辑毫秒，避免生成更小或重复的 ID
            if (counter > COUNTER_MASK) {
                lastMillis++;
                counter = SECURE_RANDOM.nextInt(COUNTER_SEED_BOUND);
            }
        }

        // 3. 写入时间、版本及变体位，剩余低位使用随机数
        long mostSigBits = (lastMillis << TIMESTAMP_SHIFT_BITS) | VERSION_BITS | (counter & COUNTER_MASK);
        long random62 = SECURE_RANDOM.nextLong();
        long leastSigBits = (random62 & RANDOM_BITS_MASK) | IETF_VARIANT_BITS;
        return new UUID(mostSigBits, leastSigBits);
    }

    /**
     * 从 UUIDv7 反解 Unix 毫秒时间戳，日志中心详情查询用它推分区范围
     *
     * @param uuid 待解析的 UUID
     * @return {@code long} Unix 毫秒时间戳
     * @throws IllegalArgumentException 当 uuid 不是 version 7 时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    public static long getV7TimestampMillis(UUID uuid) {
        if (uuid.version() != UUID_V7_VERSION) {
            throw new IllegalArgumentException("仅支持解析 UUIDv7，实际版本 %d".formatted(uuid.version()));
        }
        return uuid.getMostSignificantBits() >>> TIMESTAMP_SHIFT_BITS;
    }
}
