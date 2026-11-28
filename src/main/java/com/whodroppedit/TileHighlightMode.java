/*
 * Copyright (c) 2026, Who dropped it? contributors
 * SPDX-License-Identifier: BSD-2-Clause
 */
package com.whodroppedit;

public enum TileHighlightMode
{
    OFF("Off"),
    OWN_ONLY("Only my drops"),
    ALL("Mine and party");

    private final String name;

    TileHighlightMode(String name)
    {
        this.name = name;
    }

    boolean includes(TileOwnership ownership)
    {
        return this == ALL || (this == OWN_ONLY && ownership == TileOwnership.OWN);
    }

    @Override
    public String toString()
    {
        return name;
    }
}
