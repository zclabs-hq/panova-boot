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

import cn.zclabs.panova.common.entity.BaseEntity;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.Objects;

/**
 * 乐观锁版本入参校验、快照比较与条件写结果判断工具
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-20
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class VersionChecks {

    /**
     * 校验必传乐观锁版本，空值或负数按参数错误拒绝，0 为合法初始版本
     *
     * @param version 客户端或上游传入的版本号
     * @return {@code int} 校验通过的非负版本号
     * @throws BizException 版本缺失或为负数时抛出 {@link ResultCode#BAD_REQUEST}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    public static int requireVersion(Integer version) {
        if (version == null || version < 0) {
            throw BizException.i18n(ResultCode.BAD_REQUEST, "common.version.required");
        }
        return version;
    }

    /**
     * 比较数据库当前版本与提交的预期版本，先校验预期版本格式再判等
     *
     * @param actualVersion   数据库当前版本
     * @param expectedVersion 请求携带的预期版本
     * @return {@code int} 校验通过的非负预期版本号
     * @throws BizException 预期版本无效报 {@link ResultCode#BAD_REQUEST}，不一致报 {@link ResultCode#CONCURRENT_UPDATE}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    public static int assertMatches(Integer actualVersion, Integer expectedVersion) {
        int requiredVersion = requireVersion(expectedVersion);
        if (!Objects.equals(actualVersion, requiredVersion)) {
            throw BizException.of(ResultCode.CONCURRENT_UPDATE);
        }
        return requiredVersion;
    }

    /**
     * 同时核对记录存在性、ID 与乐观锁版本，防止可删除重建的业务键用旧表单命中新行
     *
     * @param existing        数据库当前实体，可能为 {@code null}
     * @param expectedId      打开表单时的记录 ID
     * @param expectedVersion 打开表单时的预期版本
     * @return {@code int} 校验通过的非负预期版本号
     * @throws BizException 预期 ID 或版本非法报 {@link ResultCode#BAD_REQUEST}，记录缺失或不匹配报 {@link ResultCode#CONCURRENT_UPDATE}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    public static int assertMatchedIdAndVersion(BaseEntity existing, Long expectedId, Integer expectedVersion) {
        int requiredVersion = requireVersion(expectedVersion);
        if (expectedId == null) {
            throw BizException.i18n(ResultCode.BAD_REQUEST, "common.bad-request");
        }
        if (existing == null || !Objects.equals(existing.getId(), expectedId)
            || !Objects.equals(existing.getVersion(), requiredVersion)) {
            throw BizException.of(ResultCode.CONCURRENT_UPDATE);
        }
        return requiredVersion;
    }

    /**
     * 核对可新建或编辑的记录：预期 ID 与版本均为空时要求库中不存在，否则按 ID 与版本精确匹配
     *
     * @param existing        数据库当前实体，首次保存时为 {@code null}
     * @param expectedId      打开表单时的记录 ID
     * @param expectedVersion 打开表单时的预期版本
     * @throws BizException 预期 ID 或版本仅传其一或版本非法报 {@link ResultCode#BAD_REQUEST}，存在性或版本不匹配报 {@link ResultCode#CONCURRENT_UPDATE}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    public static void assertMatchedOrAbsent(BaseEntity existing, Long expectedId, Integer expectedVersion) {
        if (expectedId == null && expectedVersion == null) {
            if (existing != null) {
                throw BizException.of(ResultCode.CONCURRENT_UPDATE);
            }
            return;
        }
        assertMatchedIdAndVersion(existing, expectedId, expectedVersion);
    }

    /**
     * 断言布尔结果的条件更新已生效，否则抛出并发冲突
     *
     * @param updated 更新是否成功
     * @throws BizException 未更新时抛出 {@link ResultCode#CONCURRENT_UPDATE}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    public static void assertUpdated(boolean updated) {
        if (!updated) {
            throw BizException.of(ResultCode.CONCURRENT_UPDATE);
        }
    }
}
