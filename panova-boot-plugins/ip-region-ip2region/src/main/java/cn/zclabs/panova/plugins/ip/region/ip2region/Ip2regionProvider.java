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

package cn.zclabs.panova.plugins.ip.region.ip2region;

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.plugins.ip.region.api.IpRegionProvider;
import cn.zclabs.panova.plugins.ip.region.api.dto.IpRegionDTO;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.lionsoul.ip2region.xdb.LongByteArray;
import org.lionsoul.ip2region.xdb.Searcher;
import org.lionsoul.ip2region.xdb.Util;
import org.lionsoul.ip2region.xdb.Version;

import java.io.IOException;
import java.io.InputStream;

/**
 * 使用 ip2region 离线库查询 IPv4 和 IPv6 归属地，返回 {@link IpRegionDTO}
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-23
 */
@Slf4j
public class Ip2regionProvider implements IpRegionProvider {

    /**
     * 离线库每条归属地记录的字段数
     */
    private static final int RAW_SEGMENTS = 5;

    /**
     * 原始文本中国家段下标
     */
    private static final int COUNTRY_INDEX = 0;

    /**
     * 原始文本中省份段下标
     */
    private static final int PROVINCE_INDEX = 1;

    /**
     * 原始文本中城市段下标
     */
    private static final int CITY_INDEX = 2;

    /**
     * 原始文本中运营商段下标
     */
    private static final int ISP_INDEX = 3;

    /**
     * 原始文本中国家编码段下标
     */
    private static final int COUNTRY_CODE_INDEX = 4;

    /**
     * IPv4 离线库的类路径，固定为 {@code ip2region/v4.xdb}
     */
    private static final String XDB_V4_PATH = "ip2region/v4.xdb";

    /**
     * IPv6 离线库的类路径，固定为 {@code ip2region/v6.xdb}
     */
    private static final String XDB_V6_PATH = "ip2region/v6.xdb";

    /**
     * 按 1024 字节换算为 1 KiB；日志沿用 KB 标签，实际仍按 1024 换算
     */
    private static final int BYTES_PER_KIBIBYTE = 1024;

    /**
     * IPv4 Searcher；资源缺失或 {@link IOException} 时为 null，{@link #search} 返回 {@link IpRegionDTO#EMPTY}
     */
    private final Searcher v4Searcher;

    /**
     * IPv6 Searcher；资源缺失或 {@link IOException} 时为 null，{@link #search} 返回 {@link IpRegionDTO#EMPTY}
     */
    private final Searcher v6Searcher;

    /**
     * 分别加载 IPv4 与 IPv6；单库资源缺失或 {@link IOException} 只让该库不可用，未捕获的 RuntimeException 仍从构造方法抛出
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-23
     */
    public Ip2regionProvider() {
        this.v4Searcher = loadSearcher(Version.IPv4, XDB_V4_PATH);
        this.v6Searcher = loadSearcher(Version.IPv6, XDB_V6_PATH);
    }

    /**
     * 查询 IP 归属地；解析或查询抛出 {@link Exception}，或对应地址版本的查询器为空时，返回 {@link IpRegionDTO#EMPTY}
     * 空 IP 由公共 {@code IpRegionLookup} 入口拦截，本方法不加空值校验
     *
     * @param ip 文本地址；空值不在本方法处理
     * @return {@link IpRegionDTO} 结构化归属地；失败为 {@link IpRegionDTO#EMPTY}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-23
     */
    @Override
    public IpRegionDTO search(String ip) {
        byte[] ipBytes;
        try {
            ipBytes = Util.parseIP(ip);
        } catch (Exception ex) {
            log.debug("ip2region IP 解析失败: ip={}", ip, ex);
            return IpRegionDTO.EMPTY;
        }

        // 解析后的字节长度决定使用哪份离线库，两份库的可用状态相互独立
        Searcher searcher = (ipBytes.length == Version.IPv4.bytes) ? v4Searcher : v6Searcher;
        if (searcher == null) {
            return IpRegionDTO.EMPTY;
        }

        try {
            return parse(searcher.search(ipBytes));
        } catch (Exception ex) {
            log.debug("ip2region 查询失败: ip={}, version={}", ip, searcher.getIPVersion().name, ex);
            return IpRegionDTO.EMPTY;
        }
    }

    /**
     * 按 {@code 国家|省份|城市|运营商|国家编码} 解析归属地，缺失、空白或值为 {@code 0} 的字段留空
     *
     * @param raw 库内原始文本，允许空
     * @return {@link IpRegionDTO} 结构化归属地
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-23
     */
    public static IpRegionDTO parse(String raw) {
        if (StringUtils.isBlank(raw)) {
            return IpRegionDTO.EMPTY;
        }
        String[] segments = raw.split("\\|", RAW_SEGMENTS);
        return IpRegionDTO.builder()
            .country(segment(segments, COUNTRY_INDEX))
            .province(segment(segments, PROVINCE_INDEX))
            .city(segment(segments, CITY_INDEX))
            .isp(segment(segments, ISP_INDEX))
            .countryCode(segment(segments, COUNTRY_CODE_INDEX))
            .build();
    }

    /**
     * 取指定段；越界、空白或占位 {@code 0} 返回 {@code null}
     *
     * @param segments 已切分的原始段
     * @param index    段下标
     * @return {@link String} 段内容；缺失为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-23
     */
    private static String segment(String[] segments, int index) {
        if (index >= segments.length) {
            return null;
        }
        String value = segments[index].trim();
        if (value.isEmpty() || Chars.ZERO.equals(value)) {
            return null;
        }
        return value;
    }

    /**
     * 加载指定版本的 xdb；资源缺失或 {@link IOException} 返回 {@code null}，其余异常仍从本方法抛出
     *
     * @param version      IP 版本
     * @param resourcePath classpath 资源
     * @return {@link Searcher} 查询器；该库不可用时为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-23
     */
    private Searcher loadSearcher(Version version, String resourcePath) {
        try (InputStream inputStream = getClass().getClassLoader().getResourceAsStream(resourcePath)) {
            if (inputStream == null) {
                log.warn("ip2region xdb 文件未找到: path={}, version={}", resourcePath, version.name);
                return null;
            }

            // 将资源完整读入内存，关闭输入流后查询器仍可使用该缓冲区
            LongByteArray buffer = Searcher.loadContentFromInputStream(inputStream);
            Searcher searcher = Searcher.newWithBuffer(version, buffer);
            log.info("ip2region 加载完成: version={}, size={}KB", version.name, buffer.length() / BYTES_PER_KIBIBYTE);
            return searcher;
        } catch (IOException ex) {
            log.error("ip2region 加载失败: path={}, version={}", resourcePath, version.name, ex);
            return null;
        }
    }
}
