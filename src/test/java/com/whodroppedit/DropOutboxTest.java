/*
 * Copyright (c) 2026, Who dropped it? contributors
 * SPDX-License-Identifier: BSD-2-Clause
 */
package com.whodroppedit;

import com.google.gson.Gson;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import net.runelite.api.coords.WorldPoint;
import org.junit.Test;
import static org.junit.Assert.*;

public class DropOutboxTest
{
    private final DropOutbox outbox = new DropOutbox();
    private DropLedger.Record record()
    {
        return new DropLedger.Record(UUID.randomUUID().toString(), 0, "Alice",
            new DropKey(385, new WorldPoint(3200, 3200, 0)), 1, 200, true);
    }

    @Test public void idleNeverSends()
    {
        for (int tick = 0; tick < 10000; tick++) assertNull(outbox.poll(301, tick, tick * 600_000_000L));
    }

    @Test public void inventoryBurstIsBoundedAndRateLimited()
    {
        for (int i = 0; i < 28; i++) outbox.add(record(), 10);
        WhoDroppedItUpdate first = outbox.poll(301, 10, 0);
        assertEquals(16, first.changes.size());
        assertTrue(new Gson().toJson(first).getBytes(StandardCharsets.UTF_8).length < 3000);
        assertNull(outbox.poll(301, 11, 600_000_000));
        assertEquals(12, outbox.poll(301, 12, 1_200_000_000L).changes.size());
        assertNull(outbox.poll(301, 14, 2_400_000_000L));
    }

    @Test public void pickupBeforeSendCancelsNetworkWork()
    {
        DropLedger.Record record = record();
        outbox.add(record, 10);
        outbox.remove(record, 10);
        assertNull(outbox.poll(301, 10, 0));
    }

    @Test public void publishedDropGetsOneRemoval()
    {
        DropLedger.Record record = record();
        outbox.add(record, 10);
        outbox.poll(301, 10, 0);
        outbox.remove(record, 11);
        assertEquals(0, outbox.poll(301, 12, 1_200_000_000L).changes.get(0).quantity);
        assertNull(outbox.poll(301, 14, 2_400_000_000L));
    }

    @Test public void expiredQueueAndPartyChangeNeverReplayHistory()
    {
        outbox.add(record(), 10);
        assertNull(outbox.poll(301, 30, 0));
        outbox.add(record(), 30);
        outbox.clear();
        assertNull(outbox.poll(301, 30, 0));
    }

    @Test public void queueRemainsBoundedUnderOverload()
    {
        for (int i = 0; i < 1000; i++) outbox.add(record(), 10);
        int transmitted = 0;
        for (int i = 0; i < 8; i++)
        {
            WhoDroppedItUpdate message = outbox.poll(301, 10 + i, i * 1_200_000_000L);
            if (message != null) transmitted += message.changes.size();
        }
        assertEquals(64, transmitted);
    }
}
