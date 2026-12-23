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

package cn.zclabs.panova.modules.system.infrastructure.persistence.repository;

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.persistence.mybatis.QueryConditions;
import cn.zclabs.panova.modules.system.domain.entity.SysCodeSequence;
import cn.zclabs.panova.modules.system.domain.repository.SysCodeSequenceRepository;
import cn.zclabs.panova.modules.system.domain.valueobject.CodeSequenceKey;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysCodeSequenceDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysCodeSequenceMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Repository;

import java.util.*;

/**
 * 编码计数仓储实现
 * <p>
 * 维度键是存储格式，已有计数行依赖它，不能改动；计数表排除了统一租户条件，读取时显式限定租户
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-26
 */
@Repository
@RequiredArgsConstructor
public class SysCodeSequenceRepositoryImpl implements SysCodeSequenceRepository {

    /**
     * 维度键最大字符数，对应 {@code dim_key} 的 VARCHAR(512)
     */
    public static final int MAX_DIMENSION_KEY_LENGTH = 512;

    private final SysCodeSequenceMapper sysCodeSequenceMapper;

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @Override
    public long saveOrAdvance(CodeSequenceKey key, long initialValue, long delta) {
        Long value = sysCodeSequenceMapper.insertOrAdvance(IdWorker.getId(), key.tenantId(), key.ruleCode(),
            key.periodValue(), checkedDimensionKey(key.ruleCode(), key.dimensions()), initialValue, delta);
        if (value == null) {
            throw new IllegalStateException("编码计数没有返回当前值：ruleCode=%s".formatted(key.ruleCode()));
        }
        return value;
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @Override
    public List<SysCodeSequence> saveOrRaiseAll(Long tenantId, String ruleCode, List<SysCodeSequence> sequences) {
        if (sequences.isEmpty()) {
            return List.of();
        }

        // 1. 为各条计数生成主键并校验维度键，准备好整批数据后再写入
        List<SysCodeSequenceDO> items = new ArrayList<>(sequences.size());
        for (SysCodeSequence sequence : sequences) {
            SysCodeSequenceDO item = new SysCodeSequenceDO();
            item.setId(IdWorker.getId());
            item.setPeriodValue(sequence.getPeriodValue());
            item.setDimKey(checkedDimensionKey(ruleCode, sequence.getDimensions()));
            item.setCurrentValue(sequence.getCurrentValue());
            items.add(item);
        }

        // 2. 由数据库批量新增或调高流水值，返回实际保存的结果
        return sysCodeSequenceMapper.insertOrRaiseAll(tenantId, ruleCode, items).stream()
            .map(this::toEntity).toList();
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @Override
    public Map<CodeSequenceKey, Long> findCurrentValues(Long tenantId, String ruleCode, List<CodeSequenceKey> keys) {
        if (keys.isEmpty()) {
            return Map.of();
        }
        Map<String, List<String>> byPeriod = new LinkedHashMap<>();
        for (CodeSequenceKey key : keys) {
            byPeriod.computeIfAbsent(key.periodValue(), _ -> new ArrayList<>())
                .add(checkedDimensionKey(ruleCode, key.dimensions()));
        }
        LambdaQueryWrapper<SysCodeSequenceDO> wrapper = keyConditions(tenantId, ruleCode).build();
        wrapper.select(SysCodeSequenceDO::getPeriodValue, SysCodeSequenceDO::getDimKey, SysCodeSequenceDO::getCurrentValue)
            .and(batch -> byPeriod.forEach((period, dimensions) -> batch.or(row -> row
                .eq(SysCodeSequenceDO::getPeriodValue, period).in(SysCodeSequenceDO::getDimKey, dimensions))));
        Map<CodeSequenceKey, Long> values = new HashMap<>();
        for (SysCodeSequenceDO row : sysCodeSequenceMapper.selectList(wrapper)) {
            values.put(new CodeSequenceKey(tenantId, ruleCode, row.getPeriodValue(), parseDimensionKey(row.getDimKey())),
                row.getCurrentValue());
        }
        return values;
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @Override
    public List<SysCodeSequence> findRecentByRuleCode(Long tenantId, String ruleCode, int limit) {
        LambdaQueryWrapper<SysCodeSequenceDO> wrapper = keyConditions(tenantId, ruleCode)
            .orderByDesc(SysCodeSequenceDO::getUpdatedAt)
            .orderByDesc(SysCodeSequenceDO::getId)
            .build();
        return sysCodeSequenceMapper.selectPage(new Page<>(1, limit, false), wrapper).getRecords().stream()
            .map(this::toEntity).toList();
    }

    /**
     * 生成维度键并检查长度
     *
     * @param ruleCode   规则编码，用于错误信息
     * @param dimensions 各维度的输出值，键为变量编码
     * @return {@link String} 维度键，没有维度时为空字符串
     * @throws BizException 超过 {@link #MAX_DIMENSION_KEY_LENGTH} 个字符时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    static String checkedDimensionKey(String ruleCode, Map<String, String> dimensions) {
        String key = dimensionKey(dimensions);
        if (key.codePointCount(0, key.length()) > MAX_DIMENSION_KEY_LENGTH) {
            throw BizException.i18n("code.rule.dimension.too-long", ruleCode, MAX_DIMENSION_KEY_LENGTH);
        }
        return key;
    }

    /**
     * 生成维度键，按变量编码排序写成 {@code 编码=值}，用分号连接，值中的反斜杠、等号、分号用反斜杠转义
     *
     * @param dimensions 各维度的输出值，键为变量编码
     * @return {@link String} 维度键，没有维度时为空字符串
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    static String dimensionKey(Map<String, String> dimensions) {
        List<String> pairs = new ArrayList<>();
        new TreeMap<>(dimensions).forEach((code, value) -> pairs.add(code + Chars.EQUALS + escape(value)));
        return String.join(Chars.SEMICOLON, pairs);
    }

    /**
     * 还原维度键，与 {@link #dimensionKey(Map)} 互逆
     *
     * @param key 维度键
     * @return {@link Map} 变量编码到输出值，保持键中顺序，空串返回空映射
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    static Map<String, String> parseDimensionKey(String key) {
        // 1. 准备字段名和值的缓冲区，空键返回空映射
        Map<String, String> result = new LinkedHashMap<>();
        if (StringUtils.isEmpty(key)) {
            return result;
        }
        char escape = Chars.BACKSLASH.charAt(0);
        char valueSeparator = Chars.EQUALS.charAt(0);
        char pairSeparator = Chars.SEMICOLON.charAt(0);
        StringBuilder code = new StringBuilder();
        StringBuilder value = new StringBuilder();
        boolean inValue = false;

        // 2. 逐字解析，反斜杠后的字符作为普通值保存，未转义的分号结束当前键值对
        for (int i = 0; i < key.length(); i++) {
            char current = key.charAt(i);
            if (current == escape && i + 1 < key.length()) {
                value.append(key.charAt(++i));
            } else if (current == valueSeparator && !inValue) {
                inValue = true;
            } else if (current == pairSeparator) {
                result.put(code.toString(), value.toString());
                code.setLength(0);
                value.setLength(0);
                inValue = false;
            } else if (inValue) {
                value.append(current);
            } else {
                code.append(current);
            }
        }

        // 3. 补入末尾键值对，按原顺序返回
        result.put(code.toString(), value.toString());
        return result;
    }

    /**
     * 转义维度值中的反斜杠、等号和分号
     *
     * @param value 维度值
     * @return {@link String} 转义后的文本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private static String escape(String value) {
        return value.replace(Chars.BACKSLASH, Chars.BACKSLASH + Chars.BACKSLASH)
            .replace(Chars.EQUALS, Chars.BACKSLASH + Chars.EQUALS)
            .replace(Chars.SEMICOLON, Chars.BACKSLASH + Chars.SEMICOLON);
    }

    /**
     * 限定工作区和规则编码，平台匹配 tenant_id 为空
     *
     * @param tenantId 租户 ID，平台为 {@code null}
     * @param ruleCode 规则编码
     * @return {@link QueryConditions} 已带工作区和规则编码条件的查询构造器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private QueryConditions<SysCodeSequenceDO> keyConditions(Long tenantId, String ruleCode) {
        QueryConditions<SysCodeSequenceDO> conditions = QueryConditions.lambda(SysCodeSequenceDO.class)
            .eqAlways(SysCodeSequenceDO::getRuleCode, ruleCode);
        return tenantId == null
            ? conditions.isNull(SysCodeSequenceDO::getTenantId)
            : conditions.eqAlways(SysCodeSequenceDO::getTenantId, tenantId);
    }

    /**
     * 数据对象转计数实体，维度键还原为键值对
     *
     * @param dataObject 计数数据对象
     * @return {@link SysCodeSequence} 计数实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private SysCodeSequence toEntity(SysCodeSequenceDO dataObject) {
        return SysCodeSequence.builder()
            .periodValue(dataObject.getPeriodValue())
            .dimensions(parseDimensionKey(dataObject.getDimKey()))
            .currentValue(dataObject.getCurrentValue())
            .updatedAt(dataObject.getUpdatedAt())
            .build();
    }
}
