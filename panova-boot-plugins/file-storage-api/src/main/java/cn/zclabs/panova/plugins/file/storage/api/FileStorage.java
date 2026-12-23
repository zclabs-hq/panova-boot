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

package cn.zclabs.panova.plugins.file.storage.api;

import cn.zclabs.panova.plugins.file.storage.api.dto.FileObjectMetadataDTO;
import cn.zclabs.panova.plugins.file.storage.api.dto.FilePresignedPutDTO;
import cn.zclabs.panova.plugins.file.storage.api.dto.FileShareLinkDTO;

import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.util.Optional;

/**
 * 文件存储接口，调用方负责租户及业务权限校验
 * 实例由 {@link FileStorageDriver} 创建，配置变更后由注册表关闭并重建
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-01
 */
public interface FileStorage extends AutoCloseable {

    /**
     * 存储配置的唯一标识，文件记录通过此标识找到对应存储
     *
     * @return {@link String} 全局唯一的配置标识
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    String code();

    /**
     * 可向用户展示的配置名称
     *
     * @return {@link String} 显示名称，不包含路径或凭据
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    String name();

    /**
     * 存储驱动标识，例如 local、s3；同一驱动可以有多份存储配置
     *
     * @return {@link String} 驱动标识
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    String provider();

    /**
     * 为新文件路径加上配置前缀；返回值保存到文件记录，后续读写不再追加前缀
     *
     * @param relativeKey 服务端生成的相对路径，尚未加前缀，不接受客户端路径
     * @return {@link String} 文件在存储内的完整相对路径，即对象键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    String createKey(String relativeKey);

    /**
     * 保存新对象，完整写入后返回，禁止覆盖已有对象
     * 输入流由调用方关闭，失败时由实现清理临时文件或未完成上传
     * 支持元数据的存储同时保存内容类型和下载响应头
     *
     * @param objectKey 已生成的完整对象键，不再加入前缀
     * @param input     内容流
     * @param metadata  已验证的实际长度、服务端识别的内容类型和下载响应头；缩略图等无需下载文件名的对象响应头为 null
     * @throws IOException 存储不可用或实际长度不匹配
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    void write(String objectKey, InputStream input, FileObjectMetadataDTO metadata) throws IOException;

    /**
     * 从指定位置打开对象，调用方最多读取 length 字节并负责关闭流
     * 关闭时应释放文件句柄，未读完的远端请求应中止
     *
     * @param objectKey 登记的实际对象键
     * @param offset    起始字节位置，不得为负
     * @param length    本次读取的长度，为 0 时读到对象末尾
     * @return {@link InputStream} 由调用方持有的读取流
     * @throws java.nio.file.NoSuchFileException 对象不存在
     * @throws IOException                       无法读取
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    InputStream read(String objectKey, long offset, long length) throws IOException;

    /**
     * 核对对象是否存在；权限错误、网络错误不能伪装为不存在
     *
     * @param objectKey 登记的实际对象键
     * @return {@link Optional} 元数据；仅对象确定不存在时为空
     * @throws IOException 无法确定对象状态
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    Optional<FileObjectMetadataDTO> head(String objectKey) throws IOException;

    /**
     * 删除文件，文件已不存在时也视为成功；正常返回表示文件已确认不存在
     *
     * @param objectKey 登记的实际对象键
     * @throws IOException 删除失败或不能确认对象状态
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    void delete(String objectKey) throws IOException;

    /**
     * 返回当前存储允许的最长分享时长
     *
     * @return {@code long} 秒数上限；零表示不支持分享或未配置对外地址
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    default long maxShareSeconds() {
        return 0;
    }

    /**
     * 使用预先配置的外部地址生成只读链接，不保存或输出完整链接到日志
     * 请求时长超出驱动上限时直接拒绝，不自动缩短；不保证能提前撤销单个链接
     * 下载文件名使用写入对象时保存的 Content-Disposition，链接不带 response-* 参数
     *
     * @param objectKey 登记的实际对象键
     * @param duration  本次分享时长，必须为正
     * @return {@link FileShareLinkDTO} 本次链接和签名器确认的实际到期时刻
     * @throws IOException 签名失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    default FileShareLinkDTO share(String objectKey, Duration duration) throws IOException {
        throw new IllegalStateException("当前存储未启用分享");
    }

    /**
     * 是否开启浏览器直传；开启时 {@link #presignPut} 可用，上传内容不经过 Panova
     *
     * @return {@code boolean} 默认 false，由后端接收上传
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-08
     */
    default boolean directUpload() {
        return false;
    }

    /**
     * 为新对象生成浏览器直传的预签名 PUT 请求，完整链接不得保存或写入日志
     * 签名必须包含 {@code If-None-Match: *}、Content-Length、Content-Type 和 Content-Disposition
     *
     * @param objectKey 已生成的完整对象键
     * @param metadata  声明的字节数、服务端按扩展名确定的内容类型和下载响应头，浏览器实际发送的长度必须一致
     * @param duration  链接有效期，必须为正
     * @return {@link FilePresignedPutDTO} 预签名地址和浏览器需要携带的请求头
     * @throws IOException 签名失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    default FilePresignedPutDTO presignPut(String objectKey, FileObjectMetadataDTO metadata, Duration duration)
        throws IOException {
        throw new IllegalStateException("当前存储未开启直传");
    }

    /**
     * 释放客户端连接等资源；本地存储等无资源的实现无需覆盖
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    @Override
    default void close() {
    }
}
