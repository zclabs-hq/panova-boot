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

package cn.zclabs.panova.modules.system.application.guard;

import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.modules.system.api.file.spi.FileAccessProvider;
import cn.zclabs.panova.modules.system.api.file.spi.FileBusinessType;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileOwnerDTO;
import cn.zclabs.panova.modules.system.domain.entity.SysFile;
import cn.zclabs.panova.modules.system.infrastructure.file.FileAccessRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

/**
 * 校验文件与单据的关联及单据读写权限
 * 无单据 ID 时使用文件自身的数据范围，有单据 ID 且校验通过后可豁免文件数据范围
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-15
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class FileAccessGuard {

    private final FileAccessRegistry fileAccessRegistry;

    /**
     * 请求是否带单据 ID
     *
     * @param owner 所属单据，可为空
     * @return {@code boolean} 带单据 ID 时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-15
     */
    public static boolean hasBusiness(SysFileOwnerDTO owner) {
        return owner != null && owner.businessId() != null;
    }

    /**
     * 断言当前用户能读取文件所属单据；不带单据 ID 时不拦
     *
     * @param owner 所属单据，可为空
     * @return {@link FileBusinessType} 单据的业务类型，不带单据 ID 时为 null
     * @throws BizException 业务类型未登记或单据不在读取范围内时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-15
     */
    public FileBusinessType checkRead(SysFileOwnerDTO owner) {
        if (!hasBusiness(owner)) {
            return null;
        }
        FileAccessProvider provider = requireProvider(owner);
        if (!provider.canRead(owner.businessId())) {
            log.warn("文件所属单据不在读取范围内，操作已拒绝: module={}, type={}, businessId={}",
                owner.businessModule(), owner.businessType(), owner.businessId());
            throw BizException.of(ResultCode.DATA_PERMISSION_DENIED);
        }
        return provider.businessType();
    }

    /**
     * 断言当前用户能修改文件所属单据；不带单据 ID 时不拦
     *
     * @param owner 所属单据，可为空
     * @return {@link FileBusinessType} 单据的业务类型，不带单据 ID 时为 null
     * @throws BizException 业务类型未登记或单据不在修改范围内时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-15
     */
    public FileBusinessType checkWrite(SysFileOwnerDTO owner) {
        if (!hasBusiness(owner)) {
            return null;
        }
        FileAccessProvider provider = requireProvider(owner);
        if (!provider.canWrite(owner.businessId())) {
            log.warn("文件所属单据不在修改范围内，操作已拒绝: module={}, type={}, businessId={}",
                owner.businessModule(), owner.businessType(), owner.businessId());
            throw BizException.of(ResultCode.DATA_PERMISSION_DENIED);
        }
        return provider.businessType();
    }

    /**
     * 带单据 ID 时校验文件关联到该单据，防止借单据权限读写其他文件；不带单据 ID 时不拦
     *
     * @param file  有效文件
     * @param owner 所属单据，可为空
     * @throws BizException 文件不属于该单据时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-15
     */
    public void checkAttached(SysFile file, SysFileOwnerDTO owner) {
        if (hasBusiness(owner)
            && !file.isAttachedTo(owner.businessModule(), owner.businessType(), owner.businessId())) {
            throw BizException.i18n("common.row.not-accessible");
        }
    }

    /**
     * 核对附件类型属于该业务声明的附件类型；不传时不归类
     *
     * @param businessType 单据的业务类型，不带单据 ID 时为 null
     * @param category     附件类型的枚举名，可为空
     * @return {@link String} 核对后的附件类型，不传时为 null
     * @throws BizException 附件类型不属于该业务时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-15
     */
    public String checkCategory(FileBusinessType businessType, String category) {
        if (!StringUtils.isNotBlank(category)) {
            return null;
        }
        if (businessType == null || businessType.findCategory(category).isEmpty()) {
            log.warn("附件类型不属于该业务，上传已拒绝: source={}, category={}",
                businessType == null ? null : businessType.code(), category);
            throw BizException.i18n("file.category.invalid");
        }
        return category;
    }

    /**
     * 取得业务类型对应的单据访问判断，没有登记的业务类型不能按单据访问文件
     *
     * @param owner 所属单据
     * @return {@link FileAccessProvider} 单据访问判断
     * @throws BizException 业务类型未登记时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-15
     */
    private FileAccessProvider requireProvider(SysFileOwnerDTO owner) {
        return fileAccessRegistry.find(owner.businessModule(), owner.businessType()).orElseThrow(() -> {
            log.warn("业务类型没有登记单据访问判断，操作已拒绝: module={}, type={}", owner.businessModule(),
                owner.businessType());
            return BizException.i18n("file.business.unsupported");
        });
    }
}
