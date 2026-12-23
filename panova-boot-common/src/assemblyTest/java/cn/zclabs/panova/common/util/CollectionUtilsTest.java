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

package cn.zclabs.panova.common.util;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CollectionUtilsTest {

    @Test
    void shouldReturnImmutableEmptyCollectionsForNullInput() {
        List<Object> list = CollectionUtils.copyList(null);
        Map<Object, Object> map = CollectionUtils.copyMap(null);

        assertEquals(List.of(), list);
        assertEquals(Map.of(), map);
        assertThrows(UnsupportedOperationException.class, () -> list.add(new Object()));
        assertThrows(UnsupportedOperationException.class, () -> map.put(new Object(), new Object()));
    }

    @Test
    void shouldCreateDefensiveCopies() {
        List<String> sourceList = new ArrayList<>(List.of("alpha"));
        Map<String, Integer> sourceMap = new HashMap<>(Map.of("alpha", 1));

        List<String> copiedList = CollectionUtils.copyList(sourceList);
        Map<String, Integer> copiedMap = CollectionUtils.copyMap(sourceMap);
        sourceList.add("beta");
        sourceMap.put("beta", 2);

        assertEquals(List.of("alpha"), copiedList);
        assertEquals(Map.of("alpha", 1), copiedMap);
        assertThrows(UnsupportedOperationException.class, () -> copiedList.add("beta"));
        assertThrows(UnsupportedOperationException.class, () -> copiedMap.put("beta", 2));
    }

    @Test
    void copyNonNullListDropsNullElements() {
        List<String> source = new ArrayList<>(Arrays.asList("alpha", null, "beta"));

        List<String> copied = CollectionUtils.copyNonNullList(source);
        source.add("gamma");

        assertEquals(List.of("alpha", "beta"), copied);
        assertEquals(List.of(), CollectionUtils.copyNonNullList(null));
        assertThrows(UnsupportedOperationException.class, () -> copied.add("delta"));
    }

    @Test
    void copyOrderedMapKeepsOrderAndNullValues() {
        Map<String, Integer> source = new LinkedHashMap<>();
        source.put("b", 2);
        source.put("a", null);

        Map<String, Integer> copied = CollectionUtils.copyOrderedMap(source);
        source.put("c", 3);

        assertEquals(List.of("b", "a"), List.copyOf(copied.keySet()));
        assertNull(copied.get("a"));
        assertEquals(Map.of(), CollectionUtils.copyOrderedMap(null));
        assertThrows(UnsupportedOperationException.class, () -> copied.put("d", 4));
    }
}
