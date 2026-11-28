/*
 * Copyright (c) 2026, Who dropped it? contributors
 * SPDX-License-Identifier: BSD-2-Clause
 */
package com.whodroppedit;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.IntFunction;
import java.util.stream.Collectors;
import net.runelite.api.coords.WorldPoint;

/** A single owner heading for all tracked items on one tile. */
final class TileLabel
{
    // RuneLite Ground Items 1.13.8 stacks distinct item IDs 15 pixels apart.
    private static final int GROUND_ITEM_LINE_GAP = 15;
    private final Set<String> owners = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
    private final Set<Integer> itemIds = new LinkedHashSet<>();

    static Map<WorldPoint, TileLabel> group(Map<DropKey, DropLedger.Label> labels)
    {
        Map<WorldPoint, TileLabel> tiles = new LinkedHashMap<>();
        for (Map.Entry<DropKey, DropLedger.Label> entry : labels.entrySet())
        {
            TileLabel tile = tiles.computeIfAbsent(entry.getKey().point, point -> new TileLabel());
            tile.owners.addAll(entry.getValue().owners);
            tile.itemIds.add(entry.getKey().itemId);
        }
        return tiles;
    }

    String text(boolean showItemNames, IntFunction<String> itemName)
    {
        String names = String.join(" | ", owners);
        if (!showItemNames) return names;
        String items = itemIds.stream().map(itemName::apply).distinct().sorted().collect(Collectors.joining(", "));
        return items + " - " + names;
    }

    static int offsetAboveItems(int groundItemLines, int fontHeight, int gap)
    {
        if (groundItemLines <= 0) return Math.max(0, gap);
        return (groundItemLines - 1) * GROUND_ITEM_LINE_GAP
            + Math.max(GROUND_ITEM_LINE_GAP, fontHeight) + Math.max(0, gap);
    }
}
