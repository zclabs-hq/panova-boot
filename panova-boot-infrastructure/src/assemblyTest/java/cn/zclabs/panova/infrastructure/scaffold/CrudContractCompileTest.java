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

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.common.entity.BaseEntity;
import cn.zclabs.panova.infrastructure.persistence.dataobject.BaseDO;
import cn.zclabs.panova.infrastructure.persistence.repository.AbstractRepositoryImpl;
import org.junit.jupiter.api.Test;

import java.io.Serial;

import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * 按当前 AbstractService / AbstractRepositoryImpl 的接口编译示例代码，避免文档引用旧方法名
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-11
 */
class CrudContractCompileTest {

    @Test
    void currentServiceAndRepositorySignaturesCompile() {
        FixtureAssembler assembler = new FixtureAssembler();
        FixtureService service = new FixtureService(new FixtureRepository(), assembler);
        assertNotNull(service);
        assertNotNull(assembler.toCreateEntity(new FixtureCreate()));
        assertNotNull(assembler.toUpdateEntity(new FixtureUpdate()));
    }

    /**
     * 只实现当前基类要求的 assembler() / repository()
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    private static final class FixtureService extends AbstractService<
        FixtureEntity, FixtureVo, FixtureQuery, FixtureCreate, FixtureUpdate, FixtureRepository> {

        /**
         * 编译对照用仓储
         */
        private final FixtureRepository repository;

        /**
         * 编译对照用装配器
         */
        private final FixtureAssembler assembler;

        private FixtureService(FixtureRepository repository, FixtureAssembler assembler) {
            this.repository = repository;
            this.assembler = assembler;
        }

        @Override
        protected FixtureRepository repository() {
            return repository;
        }

        @Override
        protected FixtureAssembler assembler() {
            return assembler;
        }
    }

    /**
     * 仓储分页方法是 findPage，辅助方法也是 findPage
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    private static final class FixtureRepository
        extends AbstractRepositoryImpl<FixtureEntity, FixtureVo, FixtureQuery, FixtureDo, FixtureMapper> {

        @Override
        protected FixtureMapper mapper() {
            return null;
        }

        @Override
        protected FixtureAssembler assembler() {
            return new FixtureAssembler();
        }

        @Override
        public RPage<FixtureVo> findPage(FixtureQuery queryDTO) {
            LambdaQueryWrapper<FixtureDo> wrapper = new LambdaQueryWrapper<>();
            return findPage(queryDTO, wrapper);
        }
    }

    /**
     * 写命令走 Assembler.Command
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    private static final class FixtureAssembler implements Assembler<FixtureEntity, FixtureVo, FixtureDo>,
        Assembler.Command<FixtureEntity, FixtureCreate, FixtureUpdate> {

        @Override
        public FixtureVo toVO(FixtureDo dataObject) {
            return new FixtureVo();
        }

        @Override
        public FixtureEntity toEntity(FixtureDo dataObject) {
            return new FixtureEntity();
        }

        @Override
        public FixtureDo toDO(FixtureEntity entity) {
            return new FixtureDo();
        }

        @Override
        public java.util.List<FixtureVo> toVOList(java.util.List<FixtureDo> dataObjects) {
            return java.util.List.of();
        }

        @Override
        public java.util.List<FixtureEntity> toEntityList(java.util.List<FixtureDo> dataObjects) {
            return java.util.List.of();
        }

        @Override
        public java.util.List<FixtureDo> toDOList(java.util.List<FixtureEntity> entities) {
            return java.util.List.of();
        }

        @Override
        public FixtureEntity toCreateEntity(FixtureCreate createDTO) {
            return new FixtureEntity();
        }

        @Override
        public FixtureEntity toUpdateEntity(FixtureUpdate updateDTO) {
            return new FixtureEntity();
        }
    }

    /**
     * 编译对照用 Mapper，测试不执行 SQL
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    private interface FixtureMapper extends com.baomidou.mybatisplus.core.mapper.BaseMapper<FixtureDo> {
    }

    private static final class FixtureEntity extends BaseEntity {

            @Serial
        private static final long serialVersionUID = -8823539006176596117L;
    }

    private static final class FixtureDo extends BaseDO {

            @Serial
        private static final long serialVersionUID = 2813415215484160529L;
    }

    private static final class FixtureVo {
    }

    private static final class FixtureQuery extends cn.zclabs.panova.common.core.PageQuery {

            @Serial
        private static final long serialVersionUID = -5075689898704740678L;
    }

    private static final class FixtureCreate {
    }

    private static final class FixtureUpdate {
    }
}
