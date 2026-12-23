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

package cn.zclabs.panova.modules.system.api.file;

import cn.zclabs.panova.modules.system.api.file.dto.FileContentDTO;
import cn.zclabs.panova.modules.system.api.file.dto.FileRecordDTO;
import cn.zclabs.panova.modules.system.api.file.spi.FileBusinessType;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;

/**
 * 跨模块文件接口，由 system-core 实现
 * 先通过 {@link #module(FileBusinessType)} 绑定业务类型，存储位置由平台和租户配置决定
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-08
 */
public interface SysFileApi {

    /**
     * 绑定业务类型，返回的新实例可作为字段长期复用，当前实例不受影响
     *
     * @param type 业务模块定义的文件业务类型
     * @return {@link SysFileApi} 绑定该类型的新实例
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-08
     */
    SysFileApi module(FileBusinessType type);

    /**
     * 指定本次上传对应的业务记录，原实例可继续用于其他记录
     *
     * @param id     业务记录 ID，不是文件 ID
     * @param number 业务单号，用于展示和搜索，可为空
     * @return {@link SysFileApi} 带本次业务信息的新实例
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-08
     */
    SysFileApi business(Long id, String number);

    /**
     * 保存本地生成的文件，自动取得文件名并关闭本次打开的流
     *
     * @param file 待存档的本地文件
     * @return {@link FileRecordDTO} 已保存的文件记录
     * @throws IOException 本地文件打开或关闭失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-08
     */
    FileRecordDTO create(Path file) throws IOException;

    /**
     * 保存已有字节内容，文件大小由读取结果确定
     *
     * @param name    原始文件名
     * @param content 文件内容
     * @return {@link FileRecordDTO} 已保存的文件记录
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-08
     */
    FileRecordDTO create(String name, byte[] content);

    /**
     * 保存内容流，不要求调用方预先计算长度
     *
     * @param name  原始文件名
     * @param input 内容流，由调用方关闭
     * @return {@link FileRecordDTO} 已保存的文件记录
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-08
     */
    FileRecordDTO create(String name, InputStream input);

    /**
     * 读取当前工作区的文件，业务访问权限由调用方先行检查
     *
     * @param id 文件 ID
     * @return {@link FileRecordDTO} 供所属业务展示的公开文件信息
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-08
     */
    FileRecordDTO getById(Long id);

    /**
     * 在授权范围内打开原件，返回的流必须由调用方关闭
     *
     * @param id    文件 ID
     * @param range 可选单段字节范围
     * @return {@link FileContentDTO} 已打开的原件流及范围；调用方必须关闭
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-15
     */
    FileContentDTO getContent(Long id, String range);

    /**
     * 校验文件租户与状态后逻辑删除，调用方须先检查业务权限
     *
     * @param ids 文件 ID 集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-08
     */
    void remove(List<Long> ids);

    /**
     * 按版本解除文件的业务关联，文件保留为独立文件；调用方须确认文件可操作
     *
     * @param id      文件 ID
     * @param version 调用方读取时的文件版本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-15
     */
    void unbind(Long id, Integer version);

    /**
     * 解除指定业务记录不再引用的附件并保留原文件，按记录版本号条件更新
     *
     * @param businessId 业务记录 ID
     * @param keepIds    仍然引用、保留关联的文件 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-15
     */
    void unbindExcept(Long businessId, Collection<Long> keepIds);

    /**
     * 读取已绑定类型下某条业务记录的有效附件，业务访问权限由调用方先行检查
     *
     * @param businessId 业务记录 ID
     * @return {@link List} 属于该业务且仍有效的附件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-08
     */
    List<FileRecordDTO> list(Long businessId);

    /**
     * 一次读取已绑定类型下多条业务记录的有效附件，业务访问权限由调用方先行检查
     *
     * @param businessIds 业务记录 ID，为空时返回空列表
     * @return {@link List} 属于这些业务且仍有效的附件，调用方按 {@link FileRecordDTO#businessId()} 分组
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-15
     */
    List<FileRecordDTO> listByBusinessIds(Collection<Long> businessIds);

    /**
     * 按版本将文件关联到已绑定类型下的业务记录，调用方须确认文件和目标业务均可操作
     *
     * @param id         文件 ID
     * @param businessId 业务记录 ID
     * @param businessNo 业务单号，可为空
     * @param version    文件版本号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-15
     */
    void bind(Long id, Long businessId, String businessNo, Integer version);

    /**
     * 通知文件模块业务记录已删除，按 {@link FileBusinessType#removePolicy()} 处理附件
     * 须在业务删除的同一事务中调用，业务权限由所属模块校验
     *
     * @param businessIds 已删除的业务记录 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-08
     */
    void onBusinessRemoved(List<Long> businessIds);
}
