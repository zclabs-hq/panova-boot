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

package cn.zclabs.panova.plugins.file.storage.local;

import cn.zclabs.panova.plugins.file.storage.api.FileStorage;
import cn.zclabs.panova.plugins.file.storage.api.dto.FileObjectMetadataDTO;
import cn.zclabs.panova.plugins.file.storage.api.support.FileObjectKeys;
import org.apache.commons.lang3.StringUtils;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.channels.Channels;
import java.nio.channels.SeekableByteChannel;
import java.nio.file.*;
import java.util.Optional;

/**
 * 将文件保存在本地目录，拒绝符号链接和越界路径；先写入临时文件，全部写完后再生成正式文件
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-01
 */
public final class LocalFileStorage implements FileStorage {
    /**
     * 实例标识
     */
    private final String code;

    /**
     * 显示名称
     */
    private final String name;

    /**
     * 本实例使用的目录，可以是插件根目录或其子目录
     */
    private final Path root;

    /**
     * 在插件根目录下创建实例目录；目录只接受相对路径，拒绝绝对路径和上级目录
     *
     * @param code      存储配置的唯一标识
     * @param name      显示名称
     * @param baseRoot  插件根目录，由 YAML 配置
     * @param directory 根目录下的相对子目录，可为空
     * @throws IOException 目录无法创建或解析
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    public LocalFileStorage(String code, String name, Path baseRoot, String directory) throws IOException {
        this.code = code;
        this.name = name;
        Path base = baseRoot.toAbsolutePath().normalize();
        Path configured = StringUtils.isBlank(directory)
            ? base
            : Path.of(base.toString(), FileObjectKeys.check(directory)).normalize();
        Files.createDirectories(configured);
        this.root = configured.toRealPath();
        if (!this.root.startsWith(base.toRealPath())) {
            throw new IOException("存储目录超出插件根目录");
        }
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    @Override
    public String code() {
        return code;
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    @Override
    public String name() {
        return name;
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    @Override
    public String provider() {
        return "local";
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    @Override
    public String createKey(String key) {
        return FileObjectKeys.check(key);
    }

    /**
     * 从已验证相对键构造路径，逐级拒绝符号链接
     *
     * @param key    已登记的实际对象键
     * @param create 是否允许创建父目录
     * @return {@link Path} 位于根目录内且不经过符号链接的路径
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    private Path path(String key, boolean create) throws IOException {
        FileObjectKeys.check(key);
        Path target = Path.of(root.toString(), key).normalize();
        if (!target.startsWith(root)) {
            throw new IOException("文件路径超出存储目录");
        }
        Path parent = root;
        for (Path part : root.relativize(target.getParent())) {
            parent = Path.of(parent.toString(), part.toString());
            if (create && !Files.exists(parent, LinkOption.NOFOLLOW_LINKS)) {
                try {
                    Files.createDirectory(parent);
                } catch (FileAlreadyExistsException ignored) {
                    // 并发创建后仍检查实际目录
                }
            }
            if (Files.isSymbolicLink(parent) || (Files.exists(parent) && !Files.isDirectory(parent))) {
                throw new IOException("存储路径不能包含符号链接或普通文件");
            }
        }
        if (Files.isSymbolicLink(target)) {
            throw new IOException("文件不能是符号链接");
        }
        return target;
    }

    /**
     * {@inheritDoc}
     * <p>
     * 本地文件不保存响应头，内容类型和下载响应头由下载接口按文件记录设置
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    @Override
    public void write(String key, InputStream input, FileObjectMetadataDTO metadata) throws IOException {
        Path target = path(key, true);
        if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
            throw new FileAlreadyExistsException(key);
        }
        Path temp = Files.createTempFile(target.getParent(), ".upload-", ".tmp");
        try {
            try (OutputStream out = Files.newOutputStream(temp)) {
                input.transferTo(out);
            }
            if (Files.size(temp) != metadata.size()) {
                throw new IOException("文件长度不一致");
            }
            // 通过硬链接生成正式文件，避免读到未写完的内容，也不覆盖已有文件
            Files.createLink(target, temp);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    @Override
    public InputStream read(String key, long offset, long length) throws IOException {
        SeekableByteChannel channel = Files.newByteChannel(path(key, false), StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS);
        try {
            channel.position(offset);
            return Channels.newInputStream(channel);
        } catch (IOException ex) {
            channel.close();
            throw ex;
        }
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    @Override
    public Optional<FileObjectMetadataDTO> head(String key) throws IOException {
        Path target = path(key, false);
        if (!Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
            return Optional.empty();
        }
        if (!Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("原件不可读");
        }
        return Optional.of(new FileObjectMetadataDTO(Files.size(target), "application/octet-stream", null));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    @Override
    public void delete(String key) throws IOException {
        Files.deleteIfExists(path(key, false));
    }
}
