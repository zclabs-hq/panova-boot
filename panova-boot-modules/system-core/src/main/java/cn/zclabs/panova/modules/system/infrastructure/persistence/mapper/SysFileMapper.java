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

package cn.zclabs.panova.modules.system.infrastructure.persistence.mapper;

import cn.zclabs.panova.modules.system.api.file.spi.FileBusinessType;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.file.SysFileOverviewVO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysFileDO;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;

/**
 * 文件表的分页、统计、分页、统计和清理查询
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-08
 */
@Mapper
public interface SysFileMapper extends BaseMapper<SysFileDO> {

    /**
     * 按普通条件分页查询当前工作区的有效文件，数据范围由拦截器追加
     *
     * @param page   分页参数
     * @param query  筛选条件
     * @param source 已解析的文件来源，不筛选时为 null
     * @param tenant 当前租户，平台为 null
     * @return {@link IPage} 按创建时间倒序的分页结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-08
     */
    IPage<SysFileDO> selectFilePage(IPage<SysFileDO> page, @Param("query") SysFileQueryDTO query,
                                    @Param("source") FileBusinessType source, @Param("tenant") Long tenant);

    /**
     * 按文件分类和存储统计当前工作区有效文件的数量与总大小
     *
     * @param tenant 当前租户，平台为 null
     * @return {@link List} 每个分类与存储组合一行
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-08
     */
    List<SysFileOverviewVO> selectOverview(@Param("tenant") Long tenant);

    /**
     * 按 ID 升序读取多个有效文件，用于批量删除
     *
     * @param ids 文件 ID
     * @return {@link List} 存在且未删除的文件行，可能少于请求数量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-08
     */
    List<SysFileDO> selectActiveByIds(@Param("ids") List<Long> ids);

    /**
     * 按主键和版本更新业务关联，文件已删除或版本已变化时不更新
     *
     * @param file 更新后的文件
     * @return {@code int} 实际更新的行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-08
     */
    int updateBinding(@Param("file") SysFileDO file);

    /**
     * 按主键和版本批量逻辑删除，并写入操作人信息
     *
     * @param files 待更新的文件列表
     * @return {@code int} 实际更新的行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-08
     */
    int updateDeleted(@Param("files") List<SysFileDO> files);

    /**
     * 按主键和版本批量清空业务关联，审计信息取第一个文件
     *
     * @param files 已清空业务关联的文件
     * @return {@code int} 更新行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-08
     */
    int updateUnbound(@Param("files") List<SysFileDO> files);

    /**
     * 按主键游标读取一批已逻辑删除的文件
     *
     * @param afterId 上一批最后一个 ID，首批为 0
     * @param limit   本批最多读取的行数
     * @return {@link List} 按 ID 升序的已删除文件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-08
     */
    List<SysFileDO> selectDeletedBatch(@Param("afterId") long afterId, @Param("limit") int limit);

    /**
     * 存储是否仍被文件记录引用，包含尚未物理清理的已删除文件
     *
     * @param storageCode 存储标识
     * @return {@code boolean} 有引用时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-08
     */
    boolean selectStorageReferenced(@Param("storageCode") String storageCode);

    /**
     * 物理删除原件已清理的文件记录，只删除仍处于逻辑删除状态的行
     *
     * @param ids 文件 ID
     * @return {@code int} 实际删除的行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-29
     */
    int deletePurged(@Param("ids") List<Long> ids);

    /**
     * 读取当前工作区内指定业务记录的全部有效附件
     *
     * @param module 业务模块
     * @param type   业务类型
     * @param ids    业务记录 ID
     * @param tenant 当前租户，平台为 null
     * @return {@link List} 按 ID 升序的附件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-08
     */
    List<SysFileDO> selectBusinessFiles(@Param("module") String module, @Param("type") String type, @Param("ids") List<Long> ids,
                                        @Param("tenant") Long tenant);

    /**
     * 提取当前工作区有效文件中出现过的业务模块与类型组合
     *
     * @param tenant 当前租户，平台为 null
     * @return {@link List} 只填充业务模块和类型的去重记录
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-08
     */
    List<SysFileDO> selectBusinessSources(@Param("tenant") Long tenant);

    /**
     * 在给定时间后登记的文件中查找已登记的对象键，不区分逻辑删除状态
     *
     * @param storageCode 存储标识
     * @param keys        待核对的对象键
     * @param since       只核对此时刻及之后登记的文件
     * @return {@link List} 已登记的对象键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-08
     */
    List<String> selectRegisteredKeys(@Param("storageCode") String storageCode, @Param("keys") List<String> keys,
                                      @Param("since") Instant since);

    /**
     * 统计租户持久文件，排除指定的临时文件类型
     *
     * @param tenantId 租户 ID
     * @param excluded 不计入空间的文件类型，由调用方传入，SQL 不重复定义
     * @return {@code long} 字节数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-08
     */
    long selectQuotaBytes(@Param("tenantId") Long tenantId, @Param("excluded") FileBusinessType excluded);
}
