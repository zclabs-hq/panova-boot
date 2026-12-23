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

package cn.zclabs.panova.modules.system.api.customfield;

import java.util.List;
import java.util.Map;

/**
 * 按当前租户和用户的字段权限校验业务单据的自定义字段
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
public interface SysCustomFieldApi {

    /**
     * 按当前用户字段权限校验新增提交的自定义字段值
     * <p>
     * 有必填字段不可写，或提交了未知、不可写的字段时，拒绝新增且不回显受限字段名称
     *
     * @param entityCode 业务实体编码
     * @param rawValues  原始提交的扩展字段键值映射，可为空
     * @return {@link Map} 已校验转换的键值对
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    Map<String, Object> validateForCreate(String entityCode, Map<String, Object> rawValues);

    /**
     * 按当前用户字段权限批量校验新增提交的自定义字段值，同一批次只读取一次字段定义和权限
     *
     * @param entityCode 业务实体编码
     * @param rows       各行原始扩展字段键值映射
     * @return {@link List} 与输入逐行对应的已校验键值对
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    List<Map<String, Object>> validateBatchForCreate(String entityCode, List<Map<String, Object>> rows);

    /**
     * 按提交键合并更新扩展字段，不修改原始映射
     * <p>
     * 缺键保留原值（含只读、隐藏、停用与历史键）；仅显式 {@code null} 可清空可编辑的可选键，
     * 提交未知、停用、已删除或不可写的键（含显式 {@code null}）时整单拒绝且不泄露隐藏字段名称
     *
     * @param entityCode     业务实体编码
     * @param existingValues 数据库中的原始扩展字段映射，可为空
     * @param submittedPatch 本次提交的补丁映射，可为空
     * @return {@link Map} 合并后的完整扩展字段副本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    Map<String, Object> mergeForUpdate(String entityCode, Map<String, Object> existingValues,
                                       Map<String, Object> submittedPatch);

    /**
     * 导入时拒绝模板无法填写或当前用户无权写入的必填字段，提示中不显示字段名
     *
     * @param entityCode 业务实体编码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    void assertImportable(String entityCode);
}
