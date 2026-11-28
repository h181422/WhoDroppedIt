/*
 * Copyright (c) 2026, Who dropped it? contributors
 * SPDX-License-Identifier: BSD-2-Clause
 */
package com.whodroppedit;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import net.runelite.api.coords.WorldPoint;

/** One classification for the entire visible tile, including different item types. */
enum TileOwnership
{
    OWN,
    PARTY,
    MIXED;

    static Map<WorldPoint, TileOwnership> classify(Map<DropKey, DropLedger.Label> labels,
        Collection<DropKey> visibleItems)
    {
        Map<WorldPoint, TileOwnership> tiles = new LinkedHashMap<>();
        for (Map.Entry<DropKey, DropLedger.Label> entry : labels.entrySet())
        {
            DropLedger.Label label = entry.getValue();
            TileOwnership ownership = label.uncertain ? MIXED : label.ownOnly ? OWN : PARTY;
            tiles.merge(entry.getKey().point, ownership, (first, second) -> first == second ? first : MIXED);
        }
        // An untracked item on an otherwise highlighted tile must not make the tile look entirely ours.
        for (DropKey item : visibleItems)
        {
            if (!labels.containsKey(item) && tiles.containsKey(item.point)) tiles.put(item.point, MIXED);
        }
        return tiles;
    }
}
