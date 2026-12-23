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

package cn.zclabs.panova.infrastructure.persistence.changetracking.fixture;

import com.baomidou.mybatisplus.annotation.TableName;
import cn.zclabs.panova.infrastructure.persistence.changetracking.ChangeIgnored;
import cn.zclabs.panova.infrastructure.persistence.changetracking.ChangeMasked;
import cn.zclabs.panova.infrastructure.persistence.changetracking.ChangeTracked;
import cn.zclabs.panova.infrastructure.persistence.dataobject.BaseDO;

import java.io.Serial;

/**
 * 供目录扫描单测使用的探测实体
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-05
 */
@ChangeTracked
@TableName("t_catalog_probe")
public class CatalogProbeDO extends BaseDO {

    @Serial
    private static final long serialVersionUID = -2811816002418651751L;

    /**
     * 用于验证变更审计敏感值遮罩的字段
     */
    @ChangeMasked
    private String apiKey;

    /**
     * 用于验证变更审计忽略规则的临时字段
     */
    @ChangeIgnored
    private String scratch;

    /**
     * 遮罩列
     *
     * @return {@link String} 密钥
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-05
     */
    public String getApiKey() {
        return apiKey;
    }

    /**
     * 设置遮罩列
     *
     * @param apiKey 密钥
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-05
     */
    public void setApiKey(String apiKey) {
        this.apiKey = apiKey;
    }

    /**
     * 忽略列
     *
     * @return {@link String} 草稿
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-05
     */
    public String getScratch() {
        return scratch;
    }

    /**
     * 设置忽略列
     *
     * @param scratch 草稿
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-05
     */
    public void setScratch(String scratch) {
        this.scratch = scratch;
    }
}
