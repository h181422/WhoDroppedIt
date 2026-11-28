/*
 * Copyright (c) 2026, Who dropped it? contributors
 * SPDX-License-Identifier: BSD-2-Clause
 */
package com.whodroppedit;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** No heartbeats, retries, snapshots, or sends when idle. Hard-bounded work and traffic. */
final class DropOutbox
{
    static final int MAX_BATCH = 16;
    static final int MAX_PENDING = 64;
    static final long INTERVAL_NANOS = 1_200_000_000L;
    private final Map<String, Pending> pending = new LinkedHashMap<>();
    private final Map<String, Integer> published = new LinkedHashMap<>();
    private long lastSend;
    private boolean hasSent;

    void add(DropLedger.Record record, int tick)
    {
        if (pending.size() < MAX_PENDING) pending.put(record.id, new Pending(record, false, tick));
    }

    void remove(DropLedger.Record record, int tick)
    {
        pending.remove(record.id);
        if (published.containsKey(record.id) && pending.size() < MAX_PENDING)
            pending.put(record.id, new Pending(record, true, tick));
    }

    WhoDroppedItUpdate poll(int world, int tick, long now)
    {
        published.values().removeIf(expiry -> expiry <= tick);
        pending.values().removeIf(p -> tick - p.queued > 16 || (!p.removal && p.record.expiry <= tick));
        if (pending.isEmpty() || (hasSent && now - lastSend < INTERVAL_NANOS)) return null;
        List<WhoDroppedItUpdate.Change> changes = new ArrayList<>();
        Iterator<Pending> iterator = pending.values().iterator();
        while (iterator.hasNext() && changes.size() < MAX_BATCH)
        {
            Pending next = iterator.next();
            iterator.remove();
            DropLedger.Record record = next.record;
            WhoDroppedItUpdate.Change change = new WhoDroppedItUpdate.Change();
            change.id = record.id;
            change.itemId = record.key.itemId;
            change.x = record.key.point.getX();
            change.y = record.key.point.getY();
            change.plane = record.key.point.getPlane();
            change.quantity = next.removal ? 0 : record.quantity;
            change.remainingTicks = next.removal ? 0 : Math.min(DropLedger.MAX_LIFETIME, record.expiry - tick);
            changes.add(change);
            if (next.removal) published.remove(record.id);
            else if (published.size() < DropLedger.MAX_RECORDS) published.put(record.id, record.expiry);
        }
        WhoDroppedItUpdate message = new WhoDroppedItUpdate();
        message.world = world;
        message.messageId = UUID.randomUUID().toString();
        message.changes = changes;
        hasSent = true;
        lastSend = now;
        return message;
    }

    void clear() { pending.clear(); published.clear(); }

    private static final class Pending
    {
        final DropLedger.Record record;
        final boolean removal;
        final int queued;
        Pending(DropLedger.Record record, boolean removal, int queued)
        {
            this.record = record; this.removal = removal; this.queued = queued;
        }
    }
}
