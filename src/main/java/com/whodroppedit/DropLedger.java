/*
 * Copyright (c) 2026, Who dropped it? contributors
 * SPDX-License-Identifier: BSD-2-Clause
 */
package com.whodroppedit;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/** All access occurs on RuneLite's client thread. */
final class DropLedger
{
    static final int MAX_RECORDS = 512;
    static final int MAX_LIFETIME = 18_000; // Three-hour ground-item lifetime in raid instances.
    private final Map<String, Record> records = new LinkedHashMap<>();
    private final Map<String, Integer> tombstones = new LinkedHashMap<>();

    boolean add(Record record)
    {
        String key = record.member + "/" + record.id;
        if (tombstones.containsKey(key) || records.containsKey(key) || records.size() >= MAX_RECORDS)
            return false;
        records.put(key, record);
        return true;
    }

    void remove(long member, String id, int tick)
    {
        String key = member + "/" + id;
        records.remove(key);
        tombstones.put(key, tick + MAX_LIFETIME);
        while (tombstones.size() > MAX_RECORDS * 2)
            tombstones.remove(tombstones.keySet().iterator().next());
    }

    List<Record> removeAt(DropKey key, int tick)
    {
        List<Record> removed = records.values().stream().filter(r -> r.key.equals(key)).collect(Collectors.toList());
        for (Record record : removed) remove(record.member, record.id, tick);
        return removed;
    }

    void removeMember(long member) { records.values().removeIf(r -> r.member == member && !r.local); }
    void removeRemote() { records.values().removeIf(r -> !r.local); }
    void expire(int tick)
    {
        records.values().removeIf(r -> r.expiry <= tick);
        tombstones.values().removeIf(expiry -> expiry <= tick);
    }
    void clear() { records.clear(); tombstones.clear(); }
    List<Record> records() { return new ArrayList<>(records.values()); }

    Label describe(DropKey key, long visibleQuantity)
    {
        return describe(key, visibleQuantity, record -> true);
    }

    Label describe(DropKey key, long visibleQuantity, Predicate<Record> visible)
    {
        if (visibleQuantity <= 0) return null;
        Set<String> names = new LinkedHashSet<>();
        long knownQuantity = 0;
        boolean ownOnly = true;
        for (Record record : records.values())
        {
            if (!record.key.equals(key) || !visible.test(record)) continue;
            names.add(record.owner);
            knownQuantity += record.quantity;
            ownOnly &= record.local;
        }
        if (names.isEmpty()) return null;
        String text = String.join(" | ", names);
        boolean uncertain = knownQuantity != visibleQuantity || names.size() > 1;
        if (knownQuantity < visibleQuantity) text += " + unknown";
        else if (knownQuantity > visibleQuantity) text += " (uncertain)";
        return new Label(text, names, ownOnly && !uncertain, uncertain);
    }

    static final class Record
    {
        final String id, owner;
        final long member;
        final DropKey key;
        final int quantity, expiry;
        final boolean local;
        final int observedTick;
        final Object identity;

        Record(String id, long member, String owner, DropKey key, int quantity, int expiry, boolean local)
        {
            this(id, member, owner, key, quantity, expiry, local, 0, null);
        }

        Record(String id, long member, String owner, DropKey key, int quantity, int expiry, boolean local,
            int observedTick, Object identity)
        {
            this.id = id; this.member = member; this.owner = owner; this.key = key;
            this.quantity = quantity; this.expiry = expiry; this.local = local;
            this.observedTick = observedTick; this.identity = identity;
        }
    }

    static final class Label
    {
        final String text;
        final Set<String> owners;
        final boolean ownOnly, uncertain;
        Label(String text, boolean ownOnly, boolean uncertain)
        {
            this(text, Collections.singleton(text), ownOnly, uncertain);
        }

        Label(String text, Set<String> owners, boolean ownOnly, boolean uncertain)
        {
            this.text = text; this.ownOnly = ownOnly; this.uncertain = uncertain;
            this.owners = Collections.unmodifiableSet(new LinkedHashSet<>(owners));
        }
    }
}
