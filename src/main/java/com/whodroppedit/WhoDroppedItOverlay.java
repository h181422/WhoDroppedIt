/*
 * Copyright (c) 2026, Who dropped it? contributors
 * SPDX-License-Identifier: BSD-2-Clause
 */
package com.whodroppedit;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.util.Map;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.Perspective;
import net.runelite.api.Point;
import net.runelite.api.Tile;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.game.ItemManager;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.plugins.PluginManager;
import net.runelite.client.plugins.grounditems.GroundItemsConfig;
import net.runelite.client.plugins.grounditems.GroundItemsPlugin;
import net.runelite.client.plugins.grounditems.config.ItemHighlightMode;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.OverlayUtil;

public final class WhoDroppedItOverlay extends Overlay
{
    private static final BasicStroke TILE_BORDER = new BasicStroke(2);
    private final Client client;
    private final WhoDroppedItPlugin plugin;
    private final WhoDroppedItConfig config;
    private final ItemManager items;
    private final PluginManager plugins;
    private final GroundItemsConfig groundItemsConfig;

    @Inject
    WhoDroppedItOverlay(Client client, WhoDroppedItPlugin plugin, WhoDroppedItConfig config, ItemManager items,
        PluginManager plugins, ConfigManager configs)
    {
        this.client = client; this.plugin = plugin; this.config = config; this.items = items;
        this.plugins = plugins;
        this.groundItemsConfig = configs.getConfig(GroundItemsConfig.class);
        setPosition(OverlayPosition.DYNAMIC);
        setLayer(OverlayLayer.ABOVE_SCENE);
    }

    @Override
    public Dimension render(Graphics2D graphics)
    {
        if (!plugin.displayEnabled()) return null;
        WorldView worldView = client.getTopLevelWorldView();
        if (worldView == null) return null;
        TileHighlightMode tileMode = config.tileHighlights();
        if (tileMode != TileHighlightMode.OFF) renderTiles(graphics, worldView, tileMode);
        if (!config.labels()) return null;
        boolean groundItemsShown = groundItemsShown();
        for (Map.Entry<WorldPoint, TileLabel> entry : plugin.groundLabels().entrySet())
        {
            WorldPoint tilePoint = entry.getKey();
            LocalPoint local = LocalPoint.fromWorld(worldView, tilePoint);
            if (local == null) continue;
            String text = entry.getValue().text(config.showItemNames(), id -> items.getItemComposition(id).getName());
            Tile tile = worldView.getScene().getTiles()[tilePoint.getPlane()][local.getSceneX()][local.getSceneY()];
            int height = tile == null || tile.getItemLayer() == null ? 0 : tile.getItemLayer().getHeight();
            // Match Ground Items' item-layer height and 20-unit lift, then place our one heading
            // above its stack. Reserving all visible item types is conservative with hidden filters.
            Point point = Perspective.getCanvasTextLocation(client, graphics, local, text, height + 20);
            if (point == null) continue;
            int itemLines = groundItemsShown ? plugin.groundItemLines(tilePoint) : 0;
            int offset = TileLabel.offsetAboveItems(itemLines, graphics.getFontMetrics().getHeight(), config.labelGap());
            Point position = new Point(point.getX(), point.getY() - offset);
            TileOwnership ownership = plugin.tileOwnership().get(tilePoint);
            Color color = ownership == TileOwnership.MIXED ? config.mixedColor()
                : ownership == TileOwnership.OWN ? config.ownColor() : config.partyColor();
            OverlayUtil.renderTextLocation(graphics, position, text, color);
        }
        return null;
    }

    private boolean groundItemsShown()
    {
        ItemHighlightMode mode = groundItemsConfig.itemHighlightMode();
        return mode != ItemHighlightMode.MENU && mode != ItemHighlightMode.NONE
            && plugins.getPlugins().stream().anyMatch(p -> p instanceof GroundItemsPlugin && plugins.isPluginEnabled(p));
    }

    private void renderTiles(Graphics2D graphics, WorldView worldView, TileHighlightMode mode)
    {
        Color originalColor = graphics.getColor();
        int opacity = Math.max(0, Math.min(255, config.tileFillOpacity()));
        try
        {
            for (Map.Entry<WorldPoint, TileOwnership> entry : plugin.tileOwnership().entrySet())
            {
                if (!mode.includes(entry.getValue())) continue;
                LocalPoint local = LocalPoint.fromWorld(worldView, entry.getKey());
                if (local == null) continue;
                Polygon polygon = Perspective.getCanvasTilePoly(client, local);
                if (polygon == null) continue;
                Color color = entry.getValue() == TileOwnership.MIXED ? config.mixedColor()
                    : entry.getValue() == TileOwnership.OWN ? config.ownColor() : config.partyColor();
                Color fill = new Color(color.getRed(), color.getGreen(), color.getBlue(), opacity);
                OverlayUtil.renderPolygon(graphics, polygon, color, fill, TILE_BORDER);
            }
        }
        finally
        {
            graphics.setColor(originalColor);
        }
    }
}
