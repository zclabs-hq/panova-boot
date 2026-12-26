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
import cn.zclabs.panova.plugins.ip.region.api.dto.IpRegionDTO;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Collections;
import java.util.HexFormat;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 用实际 xdb 查 IPv4/IPv6，非法 IP 返回空结果；原始五段文本按约定解析成 {@link IpRegionDTO}
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-24
 */
class Ip2regionProviderTest {

    /**
     * 测试使用的 IPv4 离线数据文件路径
     */
    private static final String V4_PATH = "ip2region/v4.xdb";

    /**
     * 测试使用的 IPv6 离线数据文件路径
     */
    private static final String V6_PATH = "ip2region/v6.xdb";

    /**
     * 已核对的 IPv4 数据文件摘要，用于检测测试资源变化
     */
    private static final String AUDIT_V4_SHA256 =
        "cabf0493883e94015da95ce9ef22b514d9494eb47f66b22942c7710c5d6720be";

    /**
     * 已核对的 IPv6 数据文件摘要，用于检测测试资源变化
     */
    private static final String AUDIT_V6_SHA256 =
        "5859527ac7a44b9207d08e303b3d10634d01d0a5ced85dc3f17928c40829877c";

    /**
     * 使用测试离线库创建的 IP 归属地查询实现
     */
    private static Ip2regionProvider provider;

    @BeforeAll
    static void loadActualXdb() {
        provider = new Ip2regionProvider();
    }

    @Test
    void xdbComesFromPluginResourcesOnly() throws IOException, NoSuchAlgorithmException {
        assertPluginOnlyResource(V4_PATH, AUDIT_V4_SHA256);
        assertPluginOnlyResource(V6_PATH, AUDIT_V6_SHA256);
    }

    @Test
    void searchesIpv4FromActualXdb() {
        IpRegionDTO region = provider.search("223.5.5.5");
        assertEquals(new IpRegionDTO("中国", "CN", "浙江省", "杭州市", "阿里"), region);
        assertEquals("中国|浙江省|杭州市|阿里", region.display());
    }

    @Test
    void skipsMissingIspWithoutDisplayingCountryCode() {
        IpRegionDTO region = provider.search("1.1.1.1");
        assertEquals(new IpRegionDTO("Australia", "AU", "Queensland", "Brisbane", null), region);
        assertEquals("Australia|Queensland|Brisbane", region.display());
    }

    @Test
    void searchesIpv6FromActualXdb() {
        IpRegionDTO region = provider.search("2001:4860:4860::8888");
        assertEquals(new IpRegionDTO("United States", "US", "Florida", "Miami", "Google LLC"), region);
        assertEquals("United States|Florida|Miami|Google LLC", region.display());
    }

    @Test
    void illegalIpReturnsEmpty() {
        assertSame(IpRegionDTO.EMPTY, provider.search("hello world"));
        assertSame(IpRegionDTO.EMPTY, provider.search("gggg::1"));
        assertSame(IpRegionDTO.EMPTY, provider.search(":::"));
    }

    @Test
    void parsesRawSegmentsAndDropsPlaceholders() {
        IpRegionDTO region = Ip2regionProvider.parse("中国|江苏省|南京市|0| CN ");
        assertEquals(new IpRegionDTO("中国", "CN", "江苏省", "南京市", null), region);
        assertEquals("中国|江苏省|南京市", region.display());
    }

    @Test
    void handlesMissingFieldsAndBlankInput() {
        assertEquals(IpRegionDTO.EMPTY, Ip2regionProvider.parse("0|0|0|0|0"));
        assertEquals(Chars.EMPTY, Ip2regionProvider.parse("0|0|0|0|0").display());
        assertEquals("中国", Ip2regionProvider.parse("中国").country());
        assertNull(Ip2regionProvider.parse("中国").countryCode());
        assertNull(Ip2regionProvider.parse("中国").isp());
        assertSame(IpRegionDTO.EMPTY, Ip2regionProvider.parse(null));
        assertSame(IpRegionDTO.EMPTY, Ip2regionProvider.parse(" "));
    }

    /**
     * classpath 上只能有一份插件资源，哈希与 2026-09-15 审计快照相同
     *
     * @param path           classpath 路径
     * @param expectedSha256 审计 SHA256
     * @throws IOException              读资源失败
     * @throws NoSuchAlgorithmException 摘要算法不可用
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-24
     */
    private static void assertPluginOnlyResource(String path, String expectedSha256)
        throws IOException, NoSuchAlgorithmException {
        ClassLoader classLoader = Ip2regionProviderTest.class.getClassLoader();
        List<URL> locations = Collections.list(classLoader.getResources(path));
        assertEquals(1, locations.size(), () -> "xdb 必须只有插件一份: " + locations);
        String location = locations.get(0).toString();
        assertTrue(location.contains("ip-region-ip2region"), location);
        assertFalse(location.contains("panova-boot-infrastructure"), location);
        try (InputStream input = classLoader.getResourceAsStream(path)) {
            assertNotNull(input);
            DigestInputStream digestStream = new DigestInputStream(input, MessageDigest.getInstance("SHA-256"));
            digestStream.readAllBytes();
            assertEquals(expectedSha256, HexFormat.of().formatHex(digestStream.getMessageDigest().digest()));
        }
    }
}
