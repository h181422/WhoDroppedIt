/*
 * Copyright (c) 2026, Who dropped it? contributors
 * SPDX-License-Identifier: BSD-2-Clause
 */
package com.whodroppedit;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import net.runelite.api.coords.WorldPoint;
import org.junit.Test;
import static org.junit.Assert.*;

public class TileOwnershipTest
{
    private final WorldPoint point = new WorldPoint(3200, 3200, 0);
    private final DropKey shark = new DropKey(385, point);
    private final DropKey potion = new DropKey(2434, point);
    private final DropLedger.Label own = new DropLedger.Label("Alice", true, false);
    private final DropLedger.Label party = new DropLedger.Label("Bob", false, false);

    @Test public void differentOwnersAndItemTypesOnOneTileAreMixedRegardlessOfOrder()
    {
        Map<DropKey, DropLedger.Label> labels = new LinkedHashMap<>();
        labels.put(shark, own); labels.put(potion, party);
        Map<WorldPoint, TileOwnership> tiles = TileOwnership.classify(labels, labels.keySet());
        assertEquals(1, tiles.size());
        assertEquals(TileOwnership.MIXED, tiles.get(point));
        assertFalse(TileHighlightMode.OWN_ONLY.includes(tiles.get(point)));
        labels.clear(); labels.put(potion, party); labels.put(shark, own);
        assertEquals(tiles, TileOwnership.classify(labels, labels.keySet()));
    }

    @Test public void unknownItemTypePreventsExclusiveOwnColor()
    {
        Map<WorldPoint, TileOwnership> tiles = TileOwnership.classify(
            Collections.singletonMap(shark, own), Arrays.asList(shark, potion));
        assertEquals(TileOwnership.MIXED, tiles.get(point));
        assertFalse(TileHighlightMode.OWN_ONLY.includes(tiles.get(point)));
    }

    @Test public void ownOnlyModeIncludesOwnTileAndExcludesPartyTile()
    {
        DropKey elsewhere = new DropKey(2434, new WorldPoint(3201, 3200, 0));
        Map<DropKey, DropLedger.Label> labels = new LinkedHashMap<>();
        labels.put(shark, own); labels.put(elsewhere, party);
        Map<WorldPoint, TileOwnership> tiles = TileOwnership.classify(labels, labels.keySet());
        assertTrue(TileHighlightMode.OWN_ONLY.includes(tiles.get(point)));
        assertFalse(TileHighlightMode.OWN_ONLY.includes(tiles.get(elsewhere.point)));
        assertTrue(TileHighlightMode.ALL.includes(tiles.get(elsewhere.point)));
    }

    @Test public void multipleOwnItemsProduceOneOwnTile()
    {
        Map<DropKey, DropLedger.Label> labels = new LinkedHashMap<>();
        labels.put(shark, own); labels.put(potion, own);
        assertEquals(Collections.singletonMap(point, TileOwnership.OWN),
            TileOwnership.classify(labels, labels.keySet()));
    }

    @Test public void uncertainPileAndEntirelyUnknownTilesAreNeverShownAsOurs()
    {
        DropLedger.Label uncertain = new DropLedger.Label("Alice + unknown", false, true);
        Map<WorldPoint, TileOwnership> tiles = TileOwnership.classify(
            Collections.singletonMap(shark, uncertain), Collections.singleton(shark));
        assertEquals(TileOwnership.MIXED, tiles.get(point));
        assertTrue(TileOwnership.classify(Collections.emptyMap(), Collections.singleton(shark)).isEmpty());
        for (TileOwnership ownership : TileOwnership.values()) assertFalse(TileHighlightMode.OFF.includes(ownership));
    }
}
