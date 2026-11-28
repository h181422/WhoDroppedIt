/*
 * Copyright (c) 2026, Who dropped it? contributors
 * SPDX-License-Identifier: BSD-2-Clause
 */
package com.whodroppedit;

import java.util.List;
import net.runelite.client.party.messages.PartyMemberMessage;

/** One bounded batch, carried over RuneLite's existing party connection. */
public final class WhoDroppedItUpdate extends PartyMemberMessage
{
    int version = 1;
    int world;
    String messageId;
    List<Change> changes;

    public WhoDroppedItUpdate() { }

    static final class Change
    {
        String id;
        int itemId;
        int x;
        int y;
        int plane;
        int quantity; // Zero is removal, only for this sender's record.
        int remainingTicks;

        DropKey key() { return new DropKey(itemId, new net.runelite.api.coords.WorldPoint(x, y, plane)); }
    }
}
