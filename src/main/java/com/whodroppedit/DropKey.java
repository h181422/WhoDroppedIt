/*
 * Copyright (c) 2026, Who dropped it? contributors
 * SPDX-License-Identifier: BSD-2-Clause
 */
package com.whodroppedit;

import java.util.Objects;
import net.runelite.api.coords.WorldPoint;

/** Actual world coordinates, deliberately not instance template coordinates. */
final class DropKey
{
    final int itemId;
    final WorldPoint point;

    DropKey(int itemId, WorldPoint point)
    {
        this.itemId = itemId;
        this.point = point;
    }

    @Override
    public boolean equals(Object other)
    {
        if (!(other instanceof DropKey)) return false;
        DropKey key = (DropKey) other;
        return itemId == key.itemId && point.equals(key.point);
    }

    @Override
    public int hashCode()
    {
        return Objects.hash(itemId, point);
    }
}
