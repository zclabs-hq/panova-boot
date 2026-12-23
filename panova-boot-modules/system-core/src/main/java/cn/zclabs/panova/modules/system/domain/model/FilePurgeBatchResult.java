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

package cn.zclabs.panova.modules.system.domain.model;

import lombok.Builder;

/**
 * 一批清理的结果
 *
 * @param lastId  本批最后一个文件 ID；没有数据时等于传入的 afterId
 * @param removed 已删除的数量
 * @param failed  失败、等待下次重试的数量
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-29
 */
@Builder
public record FilePurgeBatchResult(long lastId, int removed, int failed) {
}
