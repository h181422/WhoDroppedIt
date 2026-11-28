/*
 * Copyright (c) 2026, Who dropped it? contributors
 * SPDX-License-Identifier: BSD-2-Clause
 */
package com.whodroppedit;

import net.runelite.api.coords.WorldPoint;
import org.junit.Test;
import static org.junit.Assert.*;

public class DropDetectorTest
{
    private final DropDetector detector = new DropDetector();
    private final DropKey key = new DropKey(385, new WorldPoint(3200, 3200, 0));

    @Test public void failedClickDoesNotClaimGroundLoot()
    {
        detector.clicked(0, 385, 1, 10);
        detector.ground(key, 1, 200, 10, new Object());
        assertTrue(detector.confirm(11).isEmpty());
    }

    @Test public void inventoryLossAloneDoesNotClaimADrop()
    {
        detector.clicked(0, 385, 1, 10);
        detector.inventory(0, -1, 0);
        assertTrue(detector.confirm(11).isEmpty());
    }

    @Test public void supportsBothServerEventOrders()
    {
        for (boolean groundFirst : new boolean[]{true, false})
        {
            detector.clear();
            detector.clicked(0, 385, 1, 10);
            if (groundFirst) detector.ground(key, 1, 200, 10, new Object());
            detector.inventory(0, -1, 0);
            if (!groundFirst) detector.ground(key, 1, 200, 10, new Object());
            assertEquals(1, detector.confirm(11).size());
            assertTrue(detector.confirm(12).isEmpty());
        }
    }

    @Test public void repeatedClicksProduceOneClaim()
    {
        detector.clicked(0, 385, 1, 10);
        detector.clicked(0, 385, 1, 10);
        detector.inventory(0, -1, 0);
        detector.ground(key, 1, 200, 10, new Object());
        detector.ground(key, 1, 200, 10, new Object());
        assertEquals(1, detector.confirm(11).size());
    }

    @Test public void cancelledIntentCannotMatchLaterLoot()
    {
        detector.clicked(0, 385, 1, 10);
        detector.inventory(0, -1, 0);
        detector.ground(key, 1, 200, 15, new Object());
        assertTrue(detector.confirm(15).isEmpty());
    }

    @Test public void removalBeforeConfirmationCancelsClaim()
    {
        Object item = new Object();
        detector.clicked(0, 385, 1, 10);
        detector.inventory(0, -1, 0);
        detector.ground(key, 1, 200, 10, item);
        detector.removed(item);
        assertTrue(detector.confirm(11).isEmpty());
    }
}
