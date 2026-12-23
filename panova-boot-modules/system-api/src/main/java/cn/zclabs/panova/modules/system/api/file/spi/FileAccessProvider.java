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

package cn.zclabs.panova.modules.system.api.file.spi;

/**
 * 由业务模块判断单据文件的读写权限，未登记实现的业务类型拒绝访问
 * 列表和下载要求单据可读，上传和删除要求单据可写；还要接入操作记录的单据，由同一个类再实现 {@code BizAccessProvider}
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-15
 */
public interface FileAccessProvider {

    /**
     * 本实现负责的业务类型
     *
     * @return {@link FileBusinessType} 业务模块与类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-15
     */
    FileBusinessType businessType();

    /**
     * 当前用户能否读取该单据，决定能否查看和下载其文件
     *
     * @param bizId 单据 ID
     * @return {@code boolean} true 表示单据在当前用户的读取范围内
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-15
     */
    boolean canRead(Long bizId);

    /**
     * 当前用户能否修改该单据，决定能否上传和删除其文件
     *
     * @param bizId 单据 ID
     * @return {@code boolean} true 表示单据在当前用户的修改范围内
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-15
     */
    boolean canWrite(Long bizId);
}
