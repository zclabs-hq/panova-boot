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

package cn.zclabs.panova.bootstrap.persistence;

import cn.zclabs.panova.bootstrap.ModuleSources;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilderFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 核对全部 Mapper XML 中 {@code FOR UPDATE} 与 {@code RETURNING} 查询的缓存防脏读属性，
 * 以及条件更新禁止实例化空 DO 防止误覆写 {@code FieldStrategy.ALWAYS} 字段
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
class MapperXmlSafetyTest {

    /**
     * 匹配 {@code mapper.update(new XxxDO(), ...)} 写法
     */
    private static final Pattern EMPTY_DO_UPDATE_PATTERN = Pattern.compile(
        "Mapper\\s*\\.\\s*update\\s*\\(\\s*new\\s+([A-Z]\\w*DO)\\s*\\(\\s*\\)"
    );

    /**
     * 需要扫描 Mapper XML 的子仓目录
     */
    private static final List<Path> ROOTS = ModuleSources.roots(Path.of("../panova-boot-infrastructure")
    );

    @Test
    void conditionalUpdateDoesNotInstantiateEmptyDataObject() throws Exception {
        Map<String, Boolean> doUsesAlwaysStrategy = new HashMap<>();
        List<Path> javaFiles = new ArrayList<>();
        for (Path root : ROOTS) {
            if (!Files.exists(root)) {
                continue;
            }
            try (Stream<Path> walk = Files.walk(root)) {
                walk.filter(Files::isRegularFile)
                    .filter(path -> path.toString().contains("/src/main/java/"))
                    .filter(path -> path.toString().endsWith(".java"))
                    .sorted()
                    .forEach(javaFiles::add);
            }
        }
        for (Path file : javaFiles) {
            String name = file.getFileName().toString();
            if (name.endsWith("DO.java")) {
                String txt = Files.readString(file);
                doUsesAlwaysStrategy.put(name.substring(0, name.length() - 5), txt.contains("FieldStrategy.ALWAYS"));
            }
        }

        List<String> violations = new ArrayList<>();
        for (Path file : javaFiles) {
            String txt = Files.readString(file);
            Matcher matcher = EMPTY_DO_UPDATE_PATTERN.matcher(txt);
            while (matcher.find()) {
                String doName = matcher.group(1);
                boolean hasAlways = Boolean.TRUE.equals(doUsesAlwaysStrategy.get(doName));
                violations.add("%s 调用 update(new %s(), ...)，请改为 mapper.update(null, conditions)%s"
                    .formatted(file, doName, hasAlways ? "（该 DO 含 FieldStrategy.ALWAYS 字段，传入空实例会把对应列清空为 NULL）" : ""));
            }
        }
        assertThat(violations).isEmpty();
    }

    @Test
    void lockAndReturningSelectStatementsDisableMyBatisCache() throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
        factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        List<String> violations = new ArrayList<>();

        for (Path root : ROOTS) {
            if (!Files.exists(root)) {
                continue;
            }
            try (Stream<Path> walk = Files.walk(root)) {
                List<Path> xmlFiles = walk
                    .filter(Files::isRegularFile)
                    .filter(path -> path.toString().contains("/mapper/") && path.toString().endsWith(".xml"))
                    .sorted()
                    .toList();
                for (Path xmlFile : xmlFiles) {
                    Document doc = factory.newDocumentBuilder().parse(xmlFile.toFile());
                    NodeList selects = doc.getElementsByTagName("select");
                    for (int i = 0; i < selects.getLength(); i++) {
                        Element select = (Element) selects.item(i);
                        String id = select.getAttribute("id");
                        String upperSql = select.getTextContent().toUpperCase(Locale.ROOT);
                        boolean hasForUpdate = upperSql.contains("FOR UPDATE");
                        boolean hasReturning = upperSql.contains("RETURNING");
                        if (!hasForUpdate && !hasReturning) {
                            continue;
                        }
                        if (!"true".equals(select.getAttribute("flushCache"))
                            || !"false".equals(select.getAttribute("useCache"))) {
                            violations.add("%s#%s 含 FOR UPDATE / RETURNING 但未同时声明 flushCache=\"true\" useCache=\"false\""
                                .formatted(xmlFile, id));
                        }
                        if (hasReturning && !"true".equals(select.getAttribute("affectData"))) {
                            violations.add("%s#%s 含 RETURNING 但未声明 affectData=\"true\""
                                .formatted(xmlFile, id));
                        }
                    }
                }
            }
        }
        assertThat(violations).isEmpty();
    }
}
