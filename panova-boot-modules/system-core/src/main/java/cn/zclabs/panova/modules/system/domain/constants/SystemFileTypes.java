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

package cn.zclabs.panova.modules.system.domain.constants;

import cn.zclabs.panova.modules.system.api.enums.FileBusinessSource;
import cn.zclabs.panova.modules.system.api.enums.FileRemovePolicy;
import cn.zclabs.panova.modules.system.api.file.spi.FileBusinessType;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * 系统模块所属的文件类型；新增类型先在 {@link FileBusinessSource} 增加常量
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-15
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SystemFileTypes {

    /**
     * 后台任务的结果文件，如打包下载的 zip，归属 system:task:任务 ID；任务到期时随任务删除
     */
    public static final FileBusinessType TASK_RESULT = FileBusinessType.of(FileBusinessSource.SYSTEM_TASK).withRemovePolicy(FileRemovePolicy.REMOVE);

    /**
     * 单据模板的文件，归属 system:template:模板 ID；模板删除时一起删除
     */
    public static final FileBusinessType TEMPLATE = FileBusinessType.of(FileBusinessSource.SYSTEM_TEMPLATE).withRemovePolicy(FileRemovePolicy.REMOVE);

    /**
     * 公告的附件，上传时不关联公告 ID，引用记在公告的附件清单上；删除公告时保留附件
     */
    public static final FileBusinessType ANNOUNCEMENT = FileBusinessType.of(FileBusinessSource.SYSTEM_ANNOUNCEMENT);

    /**
     * 邮件页眉 Logo，上传时不关联业务记录，文件 ID 记在消息设置中；删除策略为默认的保留
     */
    public static final FileBusinessType EMAIL_LOGO = FileBusinessType.of(FileBusinessSource.SYSTEM_MESSAGE_EMAIL_LOGO);

    /**
     * 用户手写签名，归属 system:signature:用户 ID，存放在平台工作区；当前签名记在 sys_user.signature_file_id，
     * 更换或删除签名时保留文件，审批记录仍引用旧签名
     */
    public static final FileBusinessType SIGNATURE = FileBusinessType.of(FileBusinessSource.SYSTEM_SIGNATURE);

    /**
     * 手写签名的扩展名，签名只接受透明底 PNG
     */
    public static final String SIGNATURE_EXTENSION = "png";

    /**
     * 手写签名的 MIME 类型
     */
    public static final String SIGNATURE_MIME_TYPE = "image/png";

    /**
     * 手写签名保存时使用的文件名，不沿用浏览器提交的名称
     */
    public static final String SIGNATURE_FILE_NAME = "signature.png";

    /**
     * 手写签名的大小上限，单位 KB
     */
    public static final int SIGNATURE_MAX_KB = 512;

    /**
     * 手写签名的大小上限，单位字节
     */
    public static final long SIGNATURE_MAX_BYTES = SIGNATURE_MAX_KB * 1024L;
}
