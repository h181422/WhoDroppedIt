/*
 * Copyright (c) 2026, Who dropped it? contributors
 * SPDX-License-Identifier: BSD-2-Clause
 */
package com.whodroppedit;

import net.runelite.api.coords.WorldPoint;
import org.junit.Test;
import static org.junit.Assert.*;

public class DropLedgerTest
{
    private final DropLedger ledger = new DropLedger();
    private final DropKey key = new DropKey(385, new WorldPoint(3200, 3200, 0));

    private DropLedger.Record record(String id, long member, String name, boolean local)
    {
        return new DropLedger.Record(id, member, name, key, 1, 200, local);
    }

    @Test public void mixedPileNeverNamesOneOwnerAsCertain()
    {
        ledger.add(record("a", 0, "Alice", true));
        ledger.add(record("b", 2, "Bob", false));
        DropLedger.Label label = ledger.describe(key, 2);
        assertEquals("Alice | Bob", label.text);
        assertTrue(label.uncertain);
        assertFalse(label.ownOnly);
        ledger.removeAt(key, 20);
        assertNull(ledger.describe(key, 1));
    }

    @Test public void unrelatedQuantityIsExplicitlyUnknown()
    {
        ledger.add(record("a", 0, "Alice", true));
        assertEquals("Alice + unknown", ledger.describe(key, 2).text);
        assertFalse(ledger.describe(key, 2).ownOnly);
    }

    @Test public void duplicateAndReorderedMessagesCannotResurrectRemovedDrop()
    {
        DropLedger.Record record = record("a", 2, "Bob", false);
        assertTrue(ledger.add(record));
        assertFalse(ledger.add(record));
        ledger.remove(2, "a", 20);
        assertFalse(ledger.add(record));
        assertNull(ledger.describe(key, 1));
    }

    @Test public void anotherSenderCannotRemoveSomeoneElsesRecord()
    {
        ledger.add(record("a", 2, "Bob", false));
        ledger.remove(3, "a", 20);
        assertEquals("Bob", ledger.describe(key, 1).text);
    }

    @Test public void partyChangeKeepsLocalDropsAndExpiryClearsThem()
    {
        ledger.add(record("a", 0, "Alice", true));
        ledger.add(record("b", 2, "Bob", false));
        ledger.removeRemote();
        assertEquals("Alice", ledger.describe(key, 1).text);
        ledger.expire(200);
        assertNull(ledger.describe(key, 1));
    }

    @Test public void physicallyDifferentInstancesDoNotMatch()
    {
        ledger.add(record("a", 0, "Alice", true));
        assertNull(ledger.describe(new DropKey(385, new WorldPoint(6400, 6400, 0)), 1));
        assertNull(ledger.describe(new DropKey(385, new WorldPoint(3200, 3200, 1)), 1));
    }
}
