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

package cn.zclabs.panova.infrastructure.scaffold;

import cn.zclabs.panova.common.context.DataScopeContextHolder;
import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.common.entity.BaseEntity;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.VersionChecks;
import cn.zclabs.panova.infrastructure.persistence.repository.Repository;
import cn.zclabs.panova.infrastructure.transaction.BizTransactional;

import java.util.Collection;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * 提供基于仓储的通用查询和写入流程，供 AbstractController 调用
 * <p>
 * 基类不补充具体业务校验，创建和更新通过装配器转为领域实体，写入方法声明业务事务
 *
 * @param <ENTITY>     领域实体类型
 * @param <VO>         返回 VO
 * @param <QUERY>      分页查询 DTO
 * @param <CREATE>     创建 DTO
 * @param <UPDATE>     更新 DTO
 * @param <REPOSITORY> 仓储类型
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-11
 */
public abstract class AbstractService<ENTITY extends BaseEntity, VO, QUERY, CREATE, UPDATE, REPOSITORY extends Repository<ENTITY, VO, QUERY, Long>> {

    /**
     * 暴露 Repository 给基类使用，并供子类业务方法直接调用
     *
     * @return {@code REPOSITORY} 仓储实例
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    protected abstract REPOSITORY repository();

    /**
     * 暴露 Assembler 给基类使用，负责 DTO 与实体之间的转换
     *
     * @return {@link Assembler.Command} 装配器实例
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    protected abstract Assembler.Command<ENTITY, CREATE, UPDATE> assembler();

    /**
     * 将创建 DTO 转换为领域实体
     *
     * @param createDTO 创建请求对象
     * @return {@code ENTITY} 领域实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    protected ENTITY toCreateEntity(CREATE createDTO) {
        return assembler().toCreateEntity(createDTO);
    }

    /**
     * 将更新 DTO 转换为领域实体
     *
     * @param updateDTO 更新请求对象
     * @return {@code ENTITY} 领域实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    protected ENTITY toUpdateEntity(UPDATE updateDTO) {
        return assembler().toUpdateEntity(updateDTO);
    }

    /**
     * 分页查询
     *
     * @param queryDTO 分页查询条件
     * @return {@link RPage} 分页结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    public RPage<VO> page(QUERY queryDTO) {
        return repository().findPage(queryDTO);
    }

    /**
     * 委托仓储查询详情，未命中时的结果由仓储实现决定
     *
     * @param id 主键 ID
     * @return {@code VO} 返回对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    public VO getById(Long id) {
        return repository().findVOById(id);
    }

    /**
     * 新增
     *
     * @param createDTO 创建请求对象
     * @return {@link Long} 保存后的主键 ID（insert 完成后由仓储写入实体）
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    @BizTransactional
    public Long create(CREATE createDTO) {
        ENTITY entity = toCreateEntity(createDTO);
        repository().save(entity);
        return entity.getId();
    }

    /**
     * 校验版本后转换更新请求并提交仓储；未更新任何记录时在当前事务内按 WRITE 范围复核存在性，
     * 不存在或无权报不可操作，存在且有权报并发冲突
     *
     * @param updateDTO 更新请求对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    @BizTransactional
    public void update(UPDATE updateDTO) {
        ENTITY entity = toUpdateEntity(updateDTO);
        VersionChecks.requireVersion(entity.getVersion());
        if (!repository().update(entity)) {
            ENTITY current = DataScopeContextHolder.get() != null
                ? DataScopeContextHolder.callWithWriteRules(() -> repository().findById(entity.getId()))
                : repository().findById(entity.getId());
            if (current == null) {
                throw BizException.i18n("common.row.not-accessible");
            }
            throw BizException.of(ResultCode.CONCURRENT_UPDATE);
        }
    }

    /**
     * 非空 ID 集合交给仓储删除，空集合或空引用无需执行删除
     * 本方法不单独判断每个 ID 是否存在，删除语义由仓储实现决定
     *
     * @param ids 主键 ID 集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    @BizTransactional
    public void remove(Collection<Long> ids) {
        Optional.ofNullable(ids).filter(Predicate.not(Collection::isEmpty)).ifPresent(repository()::removeByIds);
    }
}
