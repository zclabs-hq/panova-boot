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

package cn.zclabs.panova.infrastructure.persistence.repository;

import cn.zclabs.panova.common.core.PageQuery;
import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.common.entity.BaseEntity;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.persistence.dataobject.BaseDO;
import cn.zclabs.panova.infrastructure.persistence.mybatis.PageSupport;
import cn.zclabs.panova.infrastructure.scaffold.Assembler;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.ibatis.executor.BatchResult;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.stream.IntStream;

/**
 * 通过子类提供的 Mapper 和 Assembler 执行通用查询、写入及分页，接口主键类型固定为 Long
 * <p>
 * 不在本类声明事务或补充业务校验，调用方负责事务边界，SQL 仍受已配置的拦截器约束
 * 主键生成方式来自具体 DO 映射，回填仅在实体和 DO 分别属于 BaseEntity、BaseDO 时执行
 *
 * @param <ENTITY> 领域实体类型
 * @param <VO>     视图对象类型
 * @param <QUERY>  分页查询 DTO
 * @param <DO>     持久化数据对象类型（基础设施层）
 * @param <MAPPER> MyBatis-Plus Mapper 类型（基础设施层）
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-18
 */
public abstract class AbstractRepositoryImpl<ENTITY, VO, QUERY, DO, MAPPER extends BaseMapper<DO>>
    implements Repository<ENTITY, VO, QUERY, Long> {

    /**
     * 暴露 Mapper 给基类使用
     *
     * @return {@code MAPPER} Mapper 实例
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-18
     */
    protected abstract MAPPER mapper();

    /**
     * 暴露 Assembler 给基类使用
     *
     * @return {@link Assembler} Assembler 实例
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-18
     */
    protected abstract Assembler<ENTITY, VO, DO> assembler();

    // ==================== Repository 标准实现 ====================

    /**
     * 按 ID 查询 DO 并转为领域实体，未命中时 MapStruct 直接返回空
     *
     * @param id 主键 ID
     * @return {@code ENTITY} 当前查询范围内的实体，未命中时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-18
     */
    @Override
    public ENTITY findById(Long id) {
        return assembler().toEntity(mapper().selectById(id));
    }

    /**
     * 按 ID 查询 DO 并在仓储内转为视图对象，不先经过领域实体
     *
     * @param id 主键 ID
     * @return {@code VO} 当前查询范围内的视图对象，未命中时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-18
     */
    @Override
    public VO findVOById(Long id) {
        return assembler().toVO(mapper().selectById(id));
    }

    /**
     * 查询 ID 集合中的可见记录并转为领域实体，不保证结果与输入 ID 的顺序或数量一致
     *
     * @param ids 主键集合，空引用或空集合不访问 Mapper
     * @return {@link List} 实体列表，空输入返回空列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-18
     */
    @Override
    public List<ENTITY> findByIds(Collection<Long> ids) {
        if (ObjectUtils.isEmpty(ids)) {
            return List.of();
        }
        return mapper().selectByIds(ids).stream().map(assembler()::toEntity).toList();
    }

    /**
     * 将实体映射为 DO 并调用插入，基础实体与基础 DO 配对时回填 DO 当前的主键与版本号
     * 不在本方法提交事务，也不单独检查插入返回的影响行数
     *
     * @param entity 待插入的领域实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-18
     */
    @Override
    public void save(ENTITY entity) {
        DO dataObject = assembler().toDO(entity);
        mapper().insert(dataObject);
        // MyBatis-Plus 插入后将生成的 ID 与版本号同步回 Entity
        if (entity instanceof BaseEntity baseEntity && dataObject instanceof BaseDO baseDO) {
            baseEntity.setId(baseDO.getId());
            if (baseDO.getVersion() != null) {
                baseEntity.setVersion(baseDO.getVersion());
            }
        }
    }

    /**
     * 映射实体后按主键更新，返回是否影响了记录，成功且 DO 带有新版本号时回填到原实体
     *
     * @param entity 待更新实体，主键和版本等条件来自映射后的 DO
     * @return {@code boolean} Mapper 返回影响行数大于零时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-18
     */
    @Override
    public boolean update(ENTITY entity) {
        DO dataObject = assembler().toDO(entity);
        boolean updated = mapper().updateById(dataObject) > 0;
        if (updated && entity instanceof BaseEntity baseEntity
            && dataObject instanceof BaseDO baseDO && baseDO.getVersion() != null) {
            baseEntity.setVersion(baseDO.getVersion());
        }
        return updated;
    }

    /**
     * 按 ID 删除当前写入范围内的记录，未影响任何记录时报告不可操作
     *
     * @param id 主键 ID
     * @throws BizException Mapper 返回零影响行时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-18
     */
    @Override
    public void remove(Long id) {
        if (mapper().deleteById(id) == 0) {
            throw BizException.i18n("common.row.not-accessible");
        }
    }

    /**
     * 批量删除并比较影响行数与输入数量，不在此处去重 ID 或自动回滚已执行的删除
     * 调用方负责事务，重复 ID、不存在或无权限的记录都可能使数量校验失败
     *
     * @param ids 待删除的主键集合，空引用或空集合不执行删除
     * @throws BizException 影响行数与输入集合大小不一致时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-18
     */
    @Override
    public void removeByIds(Collection<Long> ids) {
        if (ObjectUtils.isEmpty(ids)) {
            return;
        }
        int deleted = mapper().deleteByIds(ids);
        if (deleted != ids.size()) {
            throw BizException.i18n("common.row.not-accessible");
        }
    }

    // ==================== 列表查询辅助 ====================

    /**
     * 根据条件查询并转换为 VO 列表
     *
     * @param wrapper 查询条件
     * @return {@link List} 视图对象列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-18
     */
    public List<VO> findVOList(LambdaQueryWrapper<DO> wrapper) {
        return mapper().selectList(wrapper).stream().map(assembler()::toVO).toList();
    }

    /**
     * 按持久化条件查询并转换为领域实体，保留数据库返回顺序
     *
     * @param wrapper 仓储内部构造的查询条件
     * @return {@link List} 领域实体列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-18
     */
    protected List<ENTITY> findEntityList(LambdaQueryWrapper<DO> wrapper) {
        return mapper().selectList(wrapper).stream().map(assembler()::toEntity).toList();
    }

    /**
     * 根据 ID 集合查询并转换为 VO 列表
     *
     * @param ids 主键 ID 集合
     * @return {@link List} 视图对象列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-18
     */
    public List<VO> findVOByIds(Collection<Long> ids) {
        if (ObjectUtils.isEmpty(ids)) {
            return List.of();
        }
        return mapper().selectByIds(ids).stream().map(assembler()::toVO).toList();
    }

    // ==================== 批量写操作 ====================

    /**
     * 批量插入
     *
     * @param entities 实体集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-18
     */
    protected void saveBatch(Collection<ENTITY> entities) {
        if (ObjectUtils.isEmpty(entities)) {
            return;
        }
        List<ENTITY> entityList = List.copyOf(entities);
        List<DO> dataObjects = entityList.stream().map(assembler()::toDO).toList();
        mapper().insert(dataObjects);
        backfillIds(entityList, dataObjects);
    }

    /**
     * 批量更新并检查每项影响行数，只有反馈数量一致且每项恰好更新一行才返回成功
     * 驱动返回不确定行数时不按成功处理，空集合视为无需更新
     *
     * @param entities 实体集合
     * @return {@code boolean} 全部更新成功为 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-18
     */
    protected boolean updateBatch(Collection<ENTITY> entities) {
        if (ObjectUtils.isEmpty(entities)) {
            return true;
        }
        List<DO> dataObjects = entities.stream().map(assembler()::toDO).toList();
        List<BatchResult> results = mapper().updateById(dataObjects);
        int[] updateCounts = results.stream()
            .flatMapToInt(result -> Arrays.stream(result.getUpdateCounts()))
            .toArray();
        return updateCounts.length == dataObjects.size()
            && Arrays.stream(updateCounts).allMatch(count -> count == 1);
    }

    // ==================== 分页查询 ====================

    /**
     * 执行分页并在仓储内转换为视图对象
     *
     * @param pageQuery 页码、页大小等查询参数
     * @param wrapper   仓储内部构造的过滤条件
     * @return {@link RPage} 带总条数的视图分页
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-18
     */
    protected RPage<VO> findPage(PageQuery pageQuery, LambdaQueryWrapper<DO> wrapper) {
        IPage<DO> page = PageSupport.toPage(pageQuery);
        IPage<DO> dataPage = mapper().selectPage(page, wrapper);
        return PageSupport.toResult(dataPage).map(assembler()::toVO);
    }

    // ==================== 统计 ====================

    /**
     * 统计满足仓储条件的记录数
     *
     * @param wrapper 仓储内部构造的过滤条件
     * @return {@code long} 命中记录数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-18
     */
    protected long count(LambdaQueryWrapper<DO> wrapper) {
        return mapper().selectCount(wrapper);
    }

    /**
     * 判断仓储条件是否命中记录
     *
     * @param wrapper 仓储内部构造的过滤条件
     * @return {@code boolean} 至少命中一条时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-18
     */
    protected boolean exists(LambdaQueryWrapper<DO> wrapper) {
        return mapper().exists(wrapper);
    }

    /**
     * 按两个列表共有的下标，将基础 DO 当前主键与版本号回填到对应基础实体
     * 不再次生成主键，类型不支持基础主键时跳过，列表长度不一致时只处理较短部分
     *
     * @param entities    领域实体列表
     * @param dataObjects 已写入数据库的数据对象列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-18
     */
    private void backfillIds(List<ENTITY> entities, List<DO> dataObjects) {
        int size = Math.min(entities.size(), dataObjects.size());
        IntStream.range(0, size).forEach(i -> {
            ENTITY entity = entities.get(i);
            DO dataObject = dataObjects.get(i);
            if (entity instanceof BaseEntity baseEntity && dataObject instanceof BaseDO baseDO) {
                baseEntity.setId(baseDO.getId());
                if (baseDO.getVersion() != null) {
                    baseEntity.setVersion(baseDO.getVersion());
                }
            }
        });
    }

}
