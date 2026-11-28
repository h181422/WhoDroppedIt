/*
 * Copyright (c) 2026, Who dropped it? contributors
 * SPDX-License-Identifier: BSD-2-Clause
 */
package com.whodroppedit;

import java.awt.Color;
import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.Range;

@ConfigGroup(WhoDroppedItConfig.GROUP)
public interface WhoDroppedItConfig extends Config
{
    String GROUP = "whodroppedit";

    @ConfigItem(keyName = "share", name = "Share with party", position = 0,
        description = "Send your confirmed drops to your current RuneLite party and receive theirs")
    default boolean share() { return true; }

    @ConfigItem(keyName = "labels", name = "Ground labels", position = 1,
        description = "Show one line of dropper names above each tile's item pile")
    default boolean labels() { return true; }

    @ConfigItem(keyName = "menu", name = "Menu labels", position = 2,
        description = "Append dropper names to ground-item menu entries")
    default boolean menu() { return true; }

    @ConfigItem(keyName = "ownColor", name = "My drops", position = 3,
        description = "Label and tile color for items dropped only by you")
    default Color ownColor() { return new Color(100, 235, 160); }

    @ConfigItem(keyName = "partyColor", name = "Party drops", position = 4,
        description = "Label and tile color for drops reported by your party")
    default Color partyColor() { return new Color(110, 190, 255); }

    @Range(min = 0, max = 100)
    @ConfigItem(keyName = "labelGap", name = "Label gap", position = 5,
        description = "Extra space above the item pile; the heading automatically rises with the number of item types")
    default int labelGap() { return 4; }

    @ConfigItem(keyName = "tileHighlights", name = "Tile highlights", position = 6,
        description = "Color ground tiles independently of text labels. Only my drops excludes mixed or uncertain tiles.")
    default TileHighlightMode tileHighlights() { return TileHighlightMode.OWN_ONLY; }

    @Range(min = 0, max = 255)
    @ConfigItem(keyName = "tileFillOpacity", name = "Tile fill opacity", position = 7,
        description = "Transparency of the colored tile fill: 0 for outline only, 255 for solid fill")
    default int tileFillOpacity() { return 20; }

    @ConfigItem(keyName = "mixedColor", name = "Mixed or uncertain drops", position = 8,
        description = "Label and tile color when a pile or tile has mixed or uncertain ownership")
    default Color mixedColor() { return Color.ORANGE; }

    @ConfigItem(keyName = "showItemNames", name = "Include item names", position = 9,
        description = "Add item names before the owners; the whole tile still uses only one line")
    default boolean showItemNames() { return false; }

    @ConfigItem(keyName = "onlyInParty", name = "Only show in party", position = 10,
        description = "Show ground names, tile highlights, and menu labels only while you are in a RuneLite party")
    default boolean onlyInParty() { return false; }
}
