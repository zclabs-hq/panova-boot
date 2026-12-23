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

package cn.zclabs.panova.modules.system.infrastructure.imports;

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.modules.system.api.imports.spi.ImportPurpose;
import cn.zclabs.panova.modules.system.api.imports.spi.Importer;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * 按业务模块和业务类型登记 {@link Importer} 及其支持的导入用途
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-19
 */
@Component
public class ImporterRegistry {

    /**
     * 按业务键（{@code businessModule:businessType}）索引的导入器，每个业务只能登记一个
     */
    private final Map<String, Importer> importers;

    /**
     * 按业务键缓存导入用途，保留各用途的声明顺序
     */
    private final Map<String, Map<String, ImportPurpose>> purposesByBusiness;

    /**
     * 启动时检查每个业务只注册一个导入器，且同一业务下的用途编码不重复
     *
     * @param declared Spring 容器内声明的全部导入器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-19
     */
    public ImporterRegistry(List<Importer> declared) {
        Map<String, Importer> registered = new HashMap<>();
        Map<String, Map<String, ImportPurpose>> registeredPurposes = new HashMap<>();
        for (Importer importer : Objects.requireNonNullElseGet(declared, List::<Importer>of)) {
            String key = businessKey(importer.businessModule(), importer.businessType());
            if (StringUtils.isBlank(importer.businessModule()) || StringUtils.isBlank(importer.businessType())) {
                throw new IllegalStateException("导入器未声明业务模块或业务类型: " + importer.getClass().getName());
            }
            if (registered.containsKey(key)) {
                throw new IllegalStateException("重复注册同一业务的导入器: " + key);
            }
            Map<String, ImportPurpose> purposeMap = indexPurposes(key, importer.purposes());
            registered.put(key, importer);
            registeredPurposes.put(key, purposeMap);
        }
        this.importers = Map.copyOf(registered);
        this.purposesByBusiness = Map.copyOf(registeredPurposes);
    }

    /**
     * 按业务模块和类型查找已登记的导入器
     *
     * @param businessModule 业务模块
     * @param businessType   业务类型
     * @return {@link Optional} 导入器，未登记时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public Optional<Importer> find(String businessModule, String businessType) {
        if (StringUtils.isBlank(businessModule) || StringUtils.isBlank(businessType)) {
            return Optional.empty();
        }
        return Optional.ofNullable(importers.get(businessKey(businessModule, businessType)));
    }

    /**
     * 要求指定业务已登记导入器，未登记时抛出业务异常
     *
     * @param businessModule 业务模块
     * @param businessType   业务类型
     * @return {@link Importer} 唯一导入器
     * @throws BizException 该业务未登记导入器时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public Importer require(String businessModule, String businessType) {
        return find(businessModule, businessType)
            .orElseThrow(() -> BizException.i18n("import.importer.invalid"));
    }

    /**
     * 列出指定业务声明的全部导入用途
     *
     * @param businessModule 业务模块
     * @param businessType   业务类型
     * @return {@link List} 导入用途清单，未登记时返回空列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public List<ImportPurpose> listPurposes(String businessModule, String businessType) {
        if (StringUtils.isBlank(businessModule) || StringUtils.isBlank(businessType)) {
            return List.of();
        }
        Map<String, ImportPurpose> map = purposesByBusiness.get(businessKey(businessModule, businessType));
        return map == null ? List.of() : List.copyOf(map.values());
    }

    /**
     * 查找指定业务下的单个导入用途定义
     *
     * @param businessModule 业务模块
     * @param businessType   业务类型
     * @param purposeCode    用途编码
     * @return {@link Optional} 导入用途，不存在时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public Optional<ImportPurpose> findPurpose(String businessModule, String businessType, String purposeCode) {
        if (StringUtils.isBlank(businessModule) || StringUtils.isBlank(businessType) || StringUtils.isBlank(purposeCode)) {
            return Optional.empty();
        }
        Map<String, ImportPurpose> map = purposesByBusiness.get(businessKey(businessModule, businessType));
        return map == null ? Optional.empty() : Optional.ofNullable(map.get(purposeCode.trim()));
    }

    /**
     * 按业务及用途编码查找支持该用途的导入器
     *
     * @param businessModule 业务模块
     * @param businessType   业务类型
     * @param purposeCode    用途编码
     * @return {@link Optional} 导入器，业务未登记或不支持该用途时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public Optional<Importer> findByPurpose(String businessModule, String businessType, String purposeCode) {
        if (findPurpose(businessModule, businessType, purposeCode).isEmpty()) {
            return Optional.empty();
        }
        return find(businessModule, businessType);
    }

    /**
     * 为同一业务的导入用途建立索引，拒绝空白或重复的用途编码
     *
     * @param businessKey 业务键
     * @param purposes    用途列表
     * @return {@link Map} 有序不可变用途映射
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static Map<String, ImportPurpose> indexPurposes(String businessKey, List<ImportPurpose> purposes) {
        Map<String, ImportPurpose> map = new LinkedHashMap<>();
        if (ObjectUtils.isEmpty(purposes)) {
            return Map.of();
        }
        for (ImportPurpose purpose : purposes) {
            if (purpose == null || StringUtils.isBlank(purpose.code())) {
                throw new IllegalStateException("导入器声明了空用途编码: " + businessKey);
            }
            String normalizedCode = purpose.code().trim();
            if (map.containsKey(normalizedCode)) {
                throw new IllegalStateException("导入器用途编码重复: " + businessKey + Chars.SLASH + normalizedCode);
            }
            map.put(normalizedCode, purpose);
        }
        return Collections.unmodifiableMap(map);
    }

    /**
     * 拼接唯一业务键
     *
     * @param businessModule 业务模块
     * @param businessType   业务类型
     * @return {@link String} 规范化业务键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static String businessKey(String businessModule, String businessType) {
        return StringUtils.trimToEmpty(businessModule) + Chars.COLON + StringUtils.trimToEmpty(businessType);
    }
}
