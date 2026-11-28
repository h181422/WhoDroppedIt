/*
 * Copyright (c) 2026, Who dropped it? contributors
 * SPDX-License-Identifier: BSD-2-Clause
 */
package com.whodroppedit;

import com.google.inject.Provides;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.InventoryID;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import net.runelite.api.Player;
import net.runelite.api.Tile;
import net.runelite.api.TileItem;
import net.runelite.api.WorldView;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.ItemContainerChanged;
import net.runelite.api.events.ItemDespawned;
import net.runelite.api.events.ItemQuantityChanged;
import net.runelite.api.events.ItemSpawned;
import net.runelite.api.events.MenuEntryAdded;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.widgets.WidgetInfo;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.PartyChanged;
import net.runelite.client.events.ProfileChanged;
import net.runelite.client.party.PartyMember;
import net.runelite.client.party.PartyService;
import net.runelite.client.party.WSClient;
import net.runelite.client.party.events.UserPart;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.util.Text;

@PluginDescriptor(name = "Who dropped it?",
    description = "Shows who dropped ground items, locally and with RuneLite party members",
    tags = {"party", "drop", "ground", "items", "toa", "raid", "owner"})
public class WhoDroppedItPlugin extends Plugin
{
    @Inject private Client client;
    @Inject private ClientThread clientThread;
    @Inject private PartyService party;
    @Inject private WSClient wsClient;
    @Inject private OverlayManager overlayManager;
    @Inject private WhoDroppedItOverlay overlay;
    @Inject private WhoDroppedItConfig config;
    @Inject private ConfigManager configManager;

    private final DropDetector detector = new DropDetector();
    private final DropLedger ledger = new DropLedger();
    private final DropOutbox outbox = new DropOutbox();
    private final Map<TileItem, Ground> ground = new IdentityHashMap<>();
    private final Map<String, Boolean> received = new LinkedHashMap<>();
    private final AtomicInteger pendingReceives = new AtomicInteger();
    private Map<DropKey, DropLedger.Label> cachedLabels = Collections.emptyMap();
    private Map<WorldPoint, TileOwnership> cachedTiles = Collections.emptyMap();
    private Map<WorldPoint, TileLabel> cachedTileLabels = Collections.emptyMap();
    private Map<WorldPoint, Integer> cachedItemLines = Collections.emptyMap();
    private boolean labelsDirty = true;
    private final AtomicLong generation = new AtomicLong();
    private volatile boolean running;

    @Provides
    WhoDroppedItConfig provideConfig(ConfigManager manager)
    {
        return manager.getConfig(WhoDroppedItConfig.class);
    }

    @Override
    protected void startUp()
    {
        generation.incrementAndGet();
        running = true;
        clientThread.invokeLater(() ->
        {
            if (running)
            {
                clearScene();
                received.clear();
            }
        });
        migratePresentationDefaults();
        migrateOpacityDefault();
        wsClient.registerMessage(WhoDroppedItUpdate.class);
        overlayManager.add(overlay);
    }

    @Override
    protected void shutDown()
    {
        running = false;
        long expectedGeneration = generation.incrementAndGet();
        wsClient.unregisterMessage(WhoDroppedItUpdate.class);
        overlayManager.remove(overlay);
        clientThread.invokeLater(() ->
        {
            if (!running && generation.get() == expectedGeneration)
            {
                clearScene();
                received.clear();
            }
        });
    }

    @Subscribe
    public void onMenuOptionClicked(MenuOptionClicked event)
    {
        if (event.isConsumed() || !"Drop".equalsIgnoreCase(event.getMenuOption())
            || event.getParam1() != WidgetInfo.INVENTORY.getId() || !topLevelPlayer()) return;
        ItemContainer inventory = client.getItemContainer(InventoryID.INVENTORY);
        if (inventory == null) return;
        int slot = event.getParam0();
        Item item = inventory.getItem(slot);
        if (item == null || item.getId() != event.getItemId() || item.getQuantity() <= 0) return;
        detector.clicked(slot, item.getId(), item.getQuantity(), client.getTickCount());
    }

    @Subscribe
    public void onItemContainerChanged(ItemContainerChanged event)
    {
        if (event.getContainerId() != InventoryID.INVENTORY.getId()) return;
        ItemContainer inventory = event.getItemContainer();
        for (int slot = 0; slot < 28; slot++)
        {
            Item item = inventory.getItem(slot);
            detector.inventory(slot, item == null ? -1 : item.getId(), item == null ? 0 : item.getQuantity());
        }
    }

    @Subscribe
    public void onItemSpawned(ItemSpawned event)
    {
        observe(event.getTile(), event.getItem(), event.getItem().getQuantity());
    }

    private void observe(Tile tile, TileItem item, int increase)
    {
        if (tile.getLocalLocation().getWorldView() != WorldView.TOPLEVEL) return;
        DropKey key = new DropKey(item.getId(), tile.getWorldLocation());
        Ground previous = ground.get(item);
        if (ground.size() < 4096 || previous != null)
            ground.put(item, new Ground(key, item.getQuantity(), item.getDespawnTime(),
                previous == null ? client.getTickCount() : previous.spawnedTick, item.getOwnership()));
        labelsDirty = true;
        Player player = client.getLocalPlayer();
        // OWNERSHIP_SELF alone also includes PvM loot: never broadcast without a matching Drop intent.
        if (player != null && item.getOwnership() == TileItem.OWNERSHIP_SELF
            && key.point.equals(player.getWorldLocation()))
        {
            int tick = client.getTickCount();
            int expiry = Math.min(item.getDespawnTime(), tick + DropLedger.MAX_LIFETIME);
            detector.ground(key, increase, expiry, tick, item);
        }
    }

    @Subscribe
    public void onItemQuantityChanged(ItemQuantityChanged event)
    {
        if (event.getTile().getLocalLocation().getWorldView() != WorldView.TOPLEVEL) return;
        if (event.getNewQuantity() < event.getOldQuantity())
        {
            detector.removed(event.getItem());
            forget(new DropKey(event.getItem().getId(), event.getTile().getWorldLocation()));
        }
        observe(event.getTile(), event.getItem(), event.getNewQuantity() - event.getOldQuantity());
    }

    @Subscribe
    public void onItemDespawned(ItemDespawned event)
    {
        Ground removed = ground.remove(event.getItem());
        labelsDirty = true;
        detector.removed(event.getItem());
        // Identical items have no shared cross-client identity. On reduction, discard the whole
        // pile's attribution instead of guessing which owner's item was taken.
        if (removed != null) forget(removed.key);
    }

    private void forget(DropKey key)
    {
        int tick = client.getTickCount();
        for (DropLedger.Record record : ledger.removeAt(key, tick))
            if (record.local) outbox.remove(record, tick);
    }

    @Subscribe
    public void onGameTick(GameTick event)
    {
        int tick = client.getTickCount();
        labelsDirty = true;
        ledger.expire(tick);
        boolean sharing = canShare();
        if (!sharing) outbox.clear();
        for (DropDetector.Candidate candidate : detector.confirm(tick))
        {
            if (client.getLocalPlayer() == null || !ground.containsKey(candidate.identity)) continue;
            String name = cleanName(client.getLocalPlayer().getName());
            if (name == null) continue;
            DropLedger.Record record = new DropLedger.Record(UUID.randomUUID().toString(), 0,
                name, candidate.key, candidate.quantity, candidate.expiry, true, tick, candidate.identity);
            if (ledger.add(record) && sharing) outbox.add(record, tick);
        }
        if (sharing)
        {
            WhoDroppedItUpdate update = outbox.poll(client.getWorld(), tick, System.nanoTime());
            if (update != null)
            {
                try
                {
                    party.send(update);
                }
                catch (IllegalStateException ex)
                {
                    // The transport can close between membership checks and sending.
                    // Keep local attribution and the rate limit, but never retry this batch.
                    outbox.clear();
                }
            }
        }
    }

    private boolean canShare()
    {
        return running && config.share() && client.getGameState() == GameState.LOGGED_IN
            && party.isInParty()
            && party.getLocalMember() != null && party.getMembers().size() > 1;
    }

    @Subscribe
    public void onWhoDroppedItUpdate(WhoDroppedItUpdate message)
    {
        if (!running || !validEnvelope(message)) return;
        if (pendingReceives.incrementAndGet() > 64)
        {
            pendingReceives.decrementAndGet();
            return;
        }
        long expectedGeneration = generation.get();
        clientThread.invokeLater(() ->
        {
            try
            {
                if (running && expectedGeneration == generation.get()) receive(message);
            }
            finally { pendingReceives.decrementAndGet(); }
        });
    }

    static boolean validEnvelope(WhoDroppedItUpdate message)
    {
        return message != null && message.version == 1 && validId(message.messageId)
            && message.changes != null && !message.changes.isEmpty()
            && message.changes.size() <= DropOutbox.MAX_BATCH;
    }

    static boolean validChange(WhoDroppedItUpdate.Change change)
    {
        return change != null && validId(change.id) && change.itemId >= 0 && change.itemId <= 1_000_000
            && change.x >= 0 && change.x < 16384 && change.y >= 0 && change.y < 16384
            && change.plane >= 0 && change.plane <= 3 && change.quantity >= 0
            && (change.quantity == 0 || (change.remainingTicks > 0 && change.remainingTicks <= DropLedger.MAX_LIFETIME));
    }

    private static boolean validId(String id)
    {
        if (id == null || id.length() != 36) return false;
        try { return UUID.fromString(id).toString().equals(id); }
        catch (IllegalArgumentException ex) { return false; }
    }

    private void receive(WhoDroppedItUpdate message)
    {
        if (!canShare() || message.world != client.getWorld()) return;
        PartyMember member = party.getMemberById(message.getMemberId());
        if (member == null || member == party.getLocalMember()) return;
        String name = cleanName(member.getDisplayName());
        if (name == null) return;
        String receipt = member.getMemberId() + "/" + message.messageId;
        if (received.put(receipt, Boolean.TRUE) != null) return;
        while (received.size() > 1024) received.remove(received.keySet().iterator().next());
        int tick = client.getTickCount();
        labelsDirty = true;
        WorldView worldView = client.getTopLevelWorldView();
        if (worldView == null) return;
        for (WhoDroppedItUpdate.Change change : message.changes)
        {
            if (!validChange(change)) continue;
            if (change.quantity == 0) ledger.remove(member.getMemberId(), change.id, tick);
            else if (change.itemId < client.getItemCount()
                && WorldPoint.isInScene(worldView, change.x, change.y))
                ledger.add(new DropLedger.Record(change.id, member.getMemberId(), name, change.key(),
                    change.quantity, tick + change.remainingTicks, false, tick, null));
        }
    }

    static String cleanName(String name)
    {
        if (name == null || name.length() > 80 || name.equals("<unknown>")) return null;
        String clean = Text.removeTags(name).replace('\u00a0', ' ').trim();
        return clean.isEmpty() || clean.length() > 12
            || clean.chars().anyMatch(c -> Character.isISOControl(c) || c == '<' || c == '>') ? null : clean;
    }

    @Subscribe
    public void onPartyChanged(PartyChanged event)
    {
        long expectedGeneration = generation.incrementAndGet();
        clientThread.invokeLater(() ->
        {
            if (running && generation.get() == expectedGeneration)
            {
                ledger.removeRemote(); outbox.clear(); received.clear(); labelsDirty = true;
            }
        });
    }

    @Subscribe
    public void onUserPart(UserPart event)
    {
        long expectedGeneration = generation.get();
        clientThread.invokeLater(() ->
        {
            if (running && generation.get() == expectedGeneration)
            {
                ledger.removeMember(event.getMemberId()); labelsDirty = true;
            }
        });
    }

    @Subscribe
    public void onConfigChanged(ConfigChanged event)
    {
        if (WhoDroppedItConfig.GROUP.equals(event.getGroup()) && "share".equals(event.getKey()))
        {
            long expectedGeneration = generation.incrementAndGet();
            clientThread.invokeLater(() ->
            {
                if (running && generation.get() == expectedGeneration)
                {
                    ledger.removeRemote(); outbox.clear(); received.clear(); labelsDirty = true;
                }
            });
        }
    }

    @Subscribe
    public void onProfileChanged(ProfileChanged event)
    {
        migratePresentationDefaults();
        migrateOpacityDefault();
    }

    private void migratePresentationDefaults()
    {
        // Apply the requested new defaults once to profiles saved by the initial prototype.
        // Subsequent user choices remain intact, including across account/profile switches.
        if ("1".equals(configManager.getConfiguration(WhoDroppedItConfig.GROUP, "presentationVersion"))) return;
        configManager.setConfiguration(WhoDroppedItConfig.GROUP, "labels", true);
        configManager.setConfiguration(WhoDroppedItConfig.GROUP, "showItemNames", false);
        configManager.setConfiguration(WhoDroppedItConfig.GROUP, "tileHighlights", TileHighlightMode.OWN_ONLY);
        configManager.setConfiguration(WhoDroppedItConfig.GROUP, "presentationVersion", 1);
    }

    private void migrateOpacityDefault()
    {
        if ("1".equals(configManager.getConfiguration(WhoDroppedItConfig.GROUP, "opacityVersion"))) return;
        String opacity = configManager.getConfiguration(WhoDroppedItConfig.GROUP, "tileFillOpacity");
        if (opacity == null || "40".equals(opacity))
            configManager.setConfiguration(WhoDroppedItConfig.GROUP, "tileFillOpacity", 20);
        configManager.setConfiguration(WhoDroppedItConfig.GROUP, "opacityVersion", 1);
    }

    @Subscribe
    public void onGameStateChanged(GameStateChanged event)
    {
        switch (event.getGameState())
        {
            case LOADING:
            case HOPPING:
            case LOGIN_SCREEN:
            case CONNECTION_LOST:
                generation.incrementAndGet();
                clearScene();
                break;
            default:
                break;
        }
    }

    private void clearScene()
    {
        detector.clear(); ledger.clear(); ground.clear(); outbox.clear();
        cachedLabels = Collections.emptyMap(); cachedTiles = Collections.emptyMap(); labelsDirty = true;
        cachedTileLabels = Collections.emptyMap(); cachedItemLines = Collections.emptyMap();
    }

    private boolean topLevelPlayer()
    {
        return client.getGameState() == GameState.LOGGED_IN && client.getLocalPlayer() != null
            && client.getLocalPlayer().getWorldView() == client.getTopLevelWorldView();
    }

    boolean displayEnabled()
    {
        return running && (!config.onlyInParty() || party.isInParty());
    }

    Map<DropKey, DropLedger.Label> labels()
    {
        if (!topLevelPlayer() || !displayEnabled()) return Collections.emptyMap();
        if (!labelsDirty) return cachedLabels;
        Map<DropKey, Long> quantities = new HashMap<>();
        for (Ground item : ground.values()) quantities.merge(item.key, (long) item.quantity, Long::sum);
        Map<DropKey, DropLedger.Label> labels = new LinkedHashMap<>();
        for (DropLedger.Record record : ledger.records())
        {
            if (labels.containsKey(record.key)) continue;
            DropLedger.Label label = ledger.describe(record.key, quantities.getOrDefault(record.key, 0L), this::visible);
            if (label != null) labels.put(record.key, label);
        }
        labelsDirty = false;
        cachedLabels = labels;
        cachedTiles = TileOwnership.classify(labels, quantities.keySet());
        cachedTileLabels = TileLabel.group(labels);
        cachedItemLines = new HashMap<>();
        for (DropKey key : quantities.keySet()) cachedItemLines.merge(key.point, 1, Integer::sum);
        return cachedLabels;
    }

    Map<WorldPoint, TileLabel> groundLabels()
    {
        if (!topLevelPlayer() || !displayEnabled()) return Collections.emptyMap();
        labels();
        return cachedTileLabels;
    }

    int groundItemLines(WorldPoint point)
    {
        return cachedItemLines.getOrDefault(point, 0);
    }

    Map<WorldPoint, TileOwnership> tileOwnership()
    {
        if (!topLevelPlayer() || !displayEnabled()) return Collections.emptyMap();
        labels();
        return cachedTiles;
    }

    private boolean visible(DropLedger.Record record)
    {
        if (record.local) return ground.containsKey(record.identity);
        // A party report must not label an older, unrelated pile while the new drop is still private.
        // Match physical coordinates AND remaining lifetime, allowing a few ticks of network delay.
        return ground.values().stream().anyMatch(item -> item.key.equals(record.key)
            && item.ownership != TileItem.OWNERSHIP_SELF
            && item.spawnedTick >= record.observedTick - 4
            && Math.abs((long) item.expiry - record.expiry) <= 5);
    }

    @Subscribe
    public void onMenuEntryAdded(MenuEntryAdded event)
    {
        if (!config.menu() || !topLevelPlayer() || !displayEnabled()) return;
        MenuEntry entry = event.getMenuEntry();
        MenuAction action = entry.getType();
        if (action != MenuAction.GROUND_ITEM_FIRST_OPTION && action != MenuAction.GROUND_ITEM_SECOND_OPTION
            && action != MenuAction.GROUND_ITEM_THIRD_OPTION && action != MenuAction.GROUND_ITEM_FOURTH_OPTION
            && action != MenuAction.GROUND_ITEM_FIFTH_OPTION) return;
        WorldView worldView = client.getTopLevelWorldView();
        if (entry.getWorldViewId() != worldView.getId()) return;
        WorldPoint point = new WorldPoint(worldView.getBaseX() + entry.getParam0(),
            worldView.getBaseY() + entry.getParam1(), worldView.getPlane());
        DropLedger.Label label = labels().get(new DropKey(entry.getIdentifier(), point));
        if (label != null && !Text.removeTags(entry.getTarget()).contains(" [Dropped: "))
            entry.setTarget(entry.getTarget() + " <col=aaaaaa>[Dropped: " + label.text + "]</col>");
    }

    private static final class Ground
    {
        final DropKey key;
        final int quantity;
        final int expiry, spawnedTick, ownership;
        Ground(DropKey key, int quantity, int expiry, int spawnedTick, int ownership)
        {
            this.key = key; this.quantity = quantity; this.expiry = expiry;
            this.spawnedTick = spawnedTick; this.ownership = ownership;
        }
    }
}
