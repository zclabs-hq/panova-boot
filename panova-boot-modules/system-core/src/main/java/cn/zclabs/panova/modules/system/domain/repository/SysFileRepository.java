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

package cn.zclabs.panova.modules.system.domain.repository;

import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.file.SysFileOverviewVO;
import cn.zclabs.panova.modules.system.controller.vo.file.SysFileVO;
import cn.zclabs.panova.modules.system.domain.entity.SysFile;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Set;

/**
 * 文件记录的查询、登记、状态更新和清理
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-08
 */
public interface SysFileRepository {
    /**
     * 在当前工作区和数据范围内分页查询文件
     *
     * @param query 分页及筛选条件
     * @return {@link RPage} 分页结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-08
     */
    RPage<SysFileVO> findPage(SysFileQueryDTO query);

    /**
     * 按分类和存储统计当前可见的有效文件，范围与分页查询一致
     *
     * @return {@link List} 每个分类与存储组合一行
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-08
     */
    List<SysFileOverviewVO> findOverview();

    /**
     * 按主键查询单个文件
     *
     * @param id 文件 ID
     * @return {@link SysFile} 文件；不存在时为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-08
     */
    SysFile findById(Long id);

    /**
     * 按 ID 升序读取多个有效文件，用于批量删除（配合带版本条件更新）
     *
     * @param ids 文件 ID，调用方已去重
     * @return {@link List} 存在且未删除的文件，可能少于请求数量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-08
     */
    List<SysFile> findActiveByIds(List<Long> ids);

    /**
     * 按主键列表查询多个文件，状态和工作区由调用方校验，状态和工作区由调用方再次检查
     *
     * @param ids 文件 ID，调用方已去重
     * @return {@link List} 存在的文件，可能少于请求数量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-08
     */
    List<SysFile> findAllById(List<Long> ids);

    /**
     * 读取当前工作区内指定业务记录的有效附件，业务权限由调用方检查
     *
     * @param module     业务模块
     * @param type       业务类型
     * @param businessId 业务记录 ID
     * @return {@link List} 该业务记录的附件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-08
     */
    List<SysFileVO> findByBusiness(String module, String type, Long businessId);

    /**
     * 读取当前工作区内多条业务记录的有效附件，业务权限由调用方检查
     *
     * @param module      业务模块
     * @param type        业务类型
     * @param businessIds 业务记录 ID，不能为空
     * @return {@link List} 这些业务记录的附件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-08
     */
    List<SysFileVO> findByBusinessIds(String module, String type, Collection<Long> businessIds);

    /**
     * 登记已经写入存储的原件，并回填生成的主键
     *
     * @param file 待登记的文件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-08
     */
    void save(SysFile file);

    /**
     * 按主键和版本更新业务关联；文件已删除或版本已变化时抛出冲突
     *
     * @param file 更新后的文件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-08
     */
    void updateBinding(SysFile file);

    /**
     * 用一条 SQL 逻辑删除整批文件，任一文件版本冲突时抛出异常，由事务回滚
     *
     * @param files 待更新的文件列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-08
     */
    void removeAll(List<SysFile> files);

    /**
     * 用一条 SQL 解除整批文件的业务关联，任一文件版本冲突时抛出异常，由事务回滚
     *
     * @param files 待标记删除的文件列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-15
     */
    void unbindAll(List<SysFile> files);

    /**
     * 按主键游标读取一批已逻辑删除的文件，不受租户和数据范围限制
     *
     * @param afterId 上一批最后一个 ID，首批为 0
     * @param limit   本批最多读取的行数
     * @return {@link List} 按 ID 升序的已删除文件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-08
     */
    List<SysFile> findDeletedBatch(long afterId, int limit);

    /**
     * 存储是否仍被文件记录引用，包含尚未物理清理的已删除文件；不受数据范围限制，平台工作区调用时不限租户
     *
     * @param storageCode 存储标识
     * @return {@code boolean} 有引用时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-08
     */
    boolean existsByStorageCode(String storageCode);

    /**
     * 物理删除原件已清理的文件记录
     *
     * @param ids 文件 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-29
     */
    void removePurged(List<Long> ids);

    /**
     * 读取当前工作区内多条业务记录的全部有效附件，用于随业务一起删除或解绑（配合带版本条件更新）
     *
     * @param module      业务模块
     * @param type        业务类型
     * @param businessIds 业务记录 ID
     * @return {@link List} 按 ID 升序的附件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-08
     */
    List<SysFile> findBusinessFiles(String module, String type, List<Long> businessIds);

    /**
     * 从当前可见的有效文件中提取来源编码
     *
     * @return {@link List} 按模块、类型排序的来源编码（模块:类型 或 模块）
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-08
     */
    List<String> findBusinessSources();

    /**
     * 在给定时间后登记的文件中，找出已登记的对象键；包括已逻辑删除、原件尚未清理的文件
     *
     * @param storageCode 存储标识
     * @param objectKeys  待核对的对象键
     * @param since       只核对此时刻及之后登记的文件
     * @return {@link Set} 已登记的对象键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-08
     */
    Set<String> findRegisteredKeys(String storageCode, List<String> objectKeys, Instant since);

    /**
     * 统计本租户持久文件的完整用量，任务临时结果不计入
     *
     * @param tenantId 租户 ID
     * @return {@code long} 字节数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-08
     */
    long countQuotaBytes(Long tenantId);
}
