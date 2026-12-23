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

package cn.zclabs.panova.modules.system.infrastructure.file;

import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.modules.system.api.file.spi.FileAccessProvider;
import cn.zclabs.panova.modules.system.api.file.spi.FileBusinessType;
import cn.zclabs.panova.modules.system.domain.constants.SystemFileTypes;
import org.springframework.stereotype.Component;

import java.util.Objects;

/**
 * 手写签名的读写判断：签名归属到用户，只有本人可以读写
 * <p>
 * 审批记录中的签名由 workflow-core 按审批的查看权限另行放行，不经过这里
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-15
 */
@Component
public class SysSignatureFileAccessProvider implements FileAccessProvider {

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-15
     */
    @Override
    public FileBusinessType businessType() {
        return SystemFileTypes.SIGNATURE;
    }

    /**
     * 只有本人可读
     *
     * @param bizId 签名所属的用户 ID
     * @return {@code boolean} 是当前用户本人时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-15
     */
    @Override
    public boolean canRead(Long bizId) {
        return isSelf(bizId);
    }

    /**
     * 只有本人可写
     *
     * @param bizId 签名所属的用户 ID
     * @return {@code boolean} 是当前用户本人时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-15
     */
    @Override
    public boolean canWrite(Long bizId) {
        return isSelf(bizId);
    }

    /**
     * 签名附件的归属 ID 是用户 ID，判断是否为当前登录用户
     *
     * @param bizId 签名所属的用户 ID
     * @return {@code boolean} 已登录且 ID 相同时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-15
     */
    private static boolean isSelf(Long bizId) {
        return bizId != null && UserContextHolder.isPresent()
            && Objects.equals(bizId, UserContextHolder.require().userId());
    }
}
