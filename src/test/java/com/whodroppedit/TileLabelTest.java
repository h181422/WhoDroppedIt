/*
 * Copyright (c) 2026, Who dropped it? contributors
 * SPDX-License-Identifier: BSD-2-Clause
 */
package com.whodroppedit;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import net.runelite.api.coords.WorldPoint;
import org.junit.Test;
import static org.junit.Assert.*;

public class TileLabelTest
{
    private final WorldPoint tile = new WorldPoint(3200, 3200, 0);

    @Test public void wholeInventoryStillProducesOneOwnerHeading()
    {
        Map<DropKey, DropLedger.Label> items = new LinkedHashMap<>();
        for (int i = 0; i < 28; i++) items.put(new DropKey(i, tile), new DropLedger.Label("Bob", true, false));
        Map<WorldPoint, TileLabel> grouped = TileLabel.group(items);
        assertEquals(1, grouped.size());
        assertEquals("Bob", grouped.get(tile).text(false, id -> { throw new AssertionError("Name-only mode should not fetch item names"); }));
    }

    @Test public void sharedTilesDeduplicateAndSortNamesWithoutMixedSuffix()
    {
        Map<DropKey, DropLedger.Label> items = new LinkedHashMap<>();
        items.put(new DropKey(1, tile), new DropLedger.Label("Bob", true, false));
        items.put(new DropKey(2, tile), new DropLedger.Label("unused",
            new LinkedHashSet<>(Arrays.asList("Bob", "Alice")), false, true));
        assertEquals("Alice | Bob", TileLabel.group(items).get(tile).text(false, id -> "Item"));
    }

    @Test public void unknownQuantityIsNotAppendedToNameOnlyHeading()
    {
        DropLedger.Label uncertain = new DropLedger.Label("Alice + unknown", Collections.singleton("Alice"), false, true);
        TileLabel label = TileLabel.group(Collections.singletonMap(new DropKey(1, tile), uncertain)).get(tile);
        assertEquals("Alice", label.text(false, id -> "Item"));
    }

    @Test public void optionalItemNamesRemainOnOneLine()
    {
        Map<DropKey, DropLedger.Label> items = new LinkedHashMap<>();
        items.put(new DropKey(1, tile), new DropLedger.Label("Alice", true, false));
        items.put(new DropKey(2, tile), new DropLedger.Label("Alice", true, false));
        assertEquals("Logs, Rope - Alice", TileLabel.group(items).get(tile).text(true, id -> id == 1 ? "Logs" : "Rope"));
    }

    @Test public void headingRisesAboveWholePileAndDoesNotReserveSpaceWithoutGroundItems()
    {
        assertEquals(19, TileLabel.offsetAboveItems(1, 12, 4));
        assertEquals(49, TileLabel.offsetAboveItems(3, 12, 4));
        assertEquals(424, TileLabel.offsetAboveItems(28, 12, 4));
        assertEquals(4, TileLabel.offsetAboveItems(0, 12, 4));
    }
}
