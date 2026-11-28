/*
 * Copyright (c) 2026, Who dropped it? contributors
 * SPDX-License-Identifier: BSD-2-Clause
 */
package com.whodroppedit;

import java.util.ArrayList;
import java.util.List;

/** Requires a Drop click, inventory loss, and a matching self-owned ground increase. */
final class DropDetector
{
    private static final int WINDOW = 4;
    private final List<Intent> intents = new ArrayList<>();
    private final List<Candidate> candidates = new ArrayList<>();

    void clicked(int slot, int itemId, int quantity, int tick)
    {
        // Repeated clicks on the same slot must not produce several claims.
        if (intents.stream().noneMatch(i -> i.slot == slot) && intents.size() < 28)
            intents.add(new Intent(slot, itemId, quantity, tick));
    }

    void inventory(int slot, int itemId, int quantity)
    {
        for (Intent intent : intents)
        {
            if (intent.slot == slot)
                intent.lost = itemId == intent.itemId ? Math.max(0, intent.quantity - quantity) : intent.quantity;
        }
    }

    void ground(DropKey key, int quantity, int expiry, int tick, Object identity)
    {
        if (quantity > 0 && candidates.size() < 56
            && intents.stream().anyMatch(i -> i.itemId == key.itemId && tick - i.tick <= WINDOW))
            candidates.add(new Candidate(key, quantity, expiry, tick, identity));
    }

    List<Candidate> confirm(int tick)
    {
        List<Candidate> confirmed = new ArrayList<>();
        intents.removeIf(i -> tick - i.tick > WINDOW);
        candidates.removeIf(c -> tick - c.tick > WINDOW || c.expiry <= tick);
        for (Intent intent : new ArrayList<>(intents))
        {
            if (intent.lost <= 0) continue;
            Candidate match = candidates.stream().filter(c -> c.key.itemId == intent.itemId
                && c.quantity == intent.lost && c.tick >= intent.tick).findFirst().orElse(null);
            if (match != null)
            {
                confirmed.add(match);
                candidates.remove(match);
                intents.remove(intent);
            }
        }
        return confirmed;
    }

    void removed(Object identity) { candidates.removeIf(c -> c.identity == identity); }
    void clear() { intents.clear(); candidates.clear(); }

    private static final class Intent
    {
        final int slot, itemId, quantity, tick;
        int lost;
        Intent(int slot, int itemId, int quantity, int tick)
        {
            this.slot = slot; this.itemId = itemId; this.quantity = quantity; this.tick = tick;
        }
    }

    static final class Candidate
    {
        final DropKey key;
        final int quantity, expiry, tick;
        final Object identity;
        Candidate(DropKey key, int quantity, int expiry, int tick, Object identity)
        {
            this.key = key; this.quantity = quantity; this.expiry = expiry;
            this.tick = tick; this.identity = identity;
        }
    }
}
