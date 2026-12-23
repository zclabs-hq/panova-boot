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

package cn.zclabs.panova.modules.system.domain.entity;

import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.entity.BaseEntity;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.FlagUtils;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;

import java.io.Serial;
import java.time.Instant;
import java.util.Objects;

/**
 * 已保存文件的信息；未关联业务记录的文件也会保留
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-08
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
public class SysFile extends BaseEntity {
    /**
     * 序列化版本
     */
    @Serial
    private static final long serialVersionUID = 5463216614716909208L;

    /**
     * 文件名
     */
    private String originalName;

    /**
     * 文件扩展名，小写且不含点号
     */
    private String extension;

    /**
     * 服务端校验后的文件内容类型
     */
    private String mimeType;

    /**
     * 文件分类
     */
    private String fileType;

    /**
     * 原文件大小，单位为字节
     */
    private Long sizeBytes;

    /**
     * 文件所在存储的标识，对应 sys_file_storage.code
     */
    private String storageCode;

    /**
     * 文件在存储内的相对路径，已包含配置前缀，读写时不再追加
     */
    private String objectKey;

    /**
     * 文件所属业务模块，可为空
     */
    private String businessModule;

    /**
     * 文件所属业务类型，可为空
     */
    private String businessType;

    /**
     * 关联的业务记录 ID，可为空
     */
    private Long businessId;

    /**
     * 关联的业务单号，用于展示和搜索，可为空
     */
    private String businessNo;

    /**
     * 附件类型，保存业务声明的枚举名；业务没有声明附件类型时为空
     */
    private String category;

    /**
     * 所属租户 ID，平台文件为空
     */
    private Long tenantId;

    /**
     * 逻辑删除标记
     */
    private Integer deleted;

    /**
     * 登记时的初始版本
     */
    public static final int INITIAL_VERSION = 0;

    /**
     * 检查绑定请求是否仍针对当前文件版本
     *
     * @param expected 预期文件版本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-08
     */
    public void assertVersion(Integer expected) {
        if (expected == null || !Objects.equals(getVersion(), expected)) {
            throw BizException.i18n("file.conflict");
        }
    }

    /**
     * 保存调用方确认的业务关联并更新审计信息
     *
     * @param module 业务模块
     * @param type   业务类型
     * @param id     业务记录 ID
     * @param number 业务单号
     * @param user   可信操作人上下文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-15
     */
    public void bind(String module, String type, Long id, String number, UserContext user) {
        businessModule = module;
        businessType = type;
        businessId = id;
        businessNo = number;
        touch(user);
    }

    /**
     * 解除业务关联，文件回到未绑定状态，并更新审计信息
     *
     * @param user 可信操作人上下文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-15
     */
    public void unbind(UserContext user) {
        businessModule = null;
        businessType = null;
        businessId = null;
        businessNo = null;
        touch(user);
    }

    /**
     * 标记逻辑删除并更新本次操作审计信息
     *
     * @param user 可信操作人上下文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-08
     */
    public void markDeleted(UserContext user) {
        deleted = FlagUtils.toValue(true);
        touch(user);
    }

    /**
     * 文件是否关联到指定单据：业务模块、业务类型和业务 ID 都一致，请求值忽略首尾空白
     *
     * @param module 业务模块
     * @param type   业务类型
     * @param id     业务记录 ID
     * @return {@code boolean} 属于该单据时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-08
     */
    public boolean isAttachedTo(String module, String type, Long id) {
        return Objects.equals(businessModule, strip(module)) && Objects.equals(businessType, strip(type))
            && Objects.equals(businessId, id);
    }

    /**
     * 文件是否尚未关联任何业务记录
     *
     * @return {@code boolean} 业务模块、业务类型和业务 ID 均为空时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public boolean isUnbound() {
        return ObjectUtils.allNull(businessModule, businessType, businessId);
    }

    /**
     * 去掉首尾空白，空值保持为空
     *
     * @param value 请求值
     * @return {@link String} 去掉首尾空白后的值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-08
     */
    private static String strip(String value) {
        return StringUtils.strip(value);
    }

    /**
     * 记录当前操作者和服务端更新时间
     *
     * @param user 可信操作人上下文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-08
     */
    private void touch(UserContext user) {
        setUpdatedAt(Instant.now());
        setUpdatedBy(user.userId());
        setUpdatedByName(user.realName());
    }
}
