/*
 * Copyright (c) 2026, Who dropped it? contributors
 * SPDX-License-Identifier: BSD-2-Clause
 */
package com.whodroppedit;

import com.google.gson.Gson;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import net.runelite.api.*;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.*;
import net.runelite.api.widgets.WidgetInfo;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.events.ProfileChanged;
import net.runelite.client.party.PartyMember;
import net.runelite.client.party.PartyService;
import net.runelite.client.party.WSClient;
import net.runelite.client.ui.overlay.OverlayManager;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class WhoDroppedItPluginTest
{
    private final Client client = mock(Client.class);
    private final PartyService party = mock(PartyService.class);
    private final ClientThread thread = mock(ClientThread.class);
    private final WSClient wsClient = mock(WSClient.class);
    private final WhoDroppedItConfig config = mock(WhoDroppedItConfig.class);
    private final ConfigManager configs = mock(ConfigManager.class);
    private final WhoDroppedItPlugin plugin = new WhoDroppedItPlugin();
    private final WorldView world = mock(WorldView.class);
    private final Player player = mock(Player.class);
    private final WorldPoint point = new WorldPoint(3200, 3200, 0);
    private final Tile tile = mock(Tile.class);
    private final PartyMember local = mock(PartyMember.class);
    private final PartyMember remote = mock(PartyMember.class);

    @Before public void setUp() throws Exception
    {
        inject("client", client); inject("party", party); inject("clientThread", thread);
        inject("config", config); inject("wsClient", wsClient);
        inject("configManager", configs);
        inject("overlayManager", mock(OverlayManager.class));
        when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
        when(client.getLocalPlayer()).thenReturn(player);
        when(client.getTopLevelWorldView()).thenReturn(world);
        when(client.getTickCount()).thenReturn(10);
        when(client.getWorld()).thenReturn(301);
        when(client.getItemCount()).thenReturn(40000);
        when(world.getId()).thenReturn(WorldView.TOPLEVEL);
        when(world.getBaseX()).thenReturn(3150); when(world.getBaseY()).thenReturn(3150);
        when(world.getSizeX()).thenReturn(104); when(world.getSizeY()).thenReturn(104);
        when(player.getName()).thenReturn("Alice");
        when(player.getWorldView()).thenReturn(world);
        when(player.getWorldLocation()).thenReturn(point);
        when(tile.getWorldLocation()).thenReturn(point);
        LocalPoint localPoint = new LocalPoint(6400, 6400, world);
        when(tile.getLocalLocation()).thenReturn(localPoint);
        when(config.share()).thenReturn(true);
        when(remote.getMemberId()).thenReturn(2L);
        when(remote.getDisplayName()).thenReturn("Bob");
        when(party.getMemberById(2)).thenReturn(remote);
        doAnswer(invocation -> { ((Runnable) invocation.getArgument(0)).run(); return null; })
            .when(thread).invokeLater(any(Runnable.class));
        plugin.startUp();
    }

    private void inject(String name, Object value) throws Exception
    {
        Field field = WhoDroppedItPlugin.class.getDeclaredField(name);
        field.setAccessible(true); field.set(plugin, value);
    }

    private void inParty()
    {
        when(party.isInParty()).thenReturn(true);
        when(party.getLocalMember()).thenReturn(local);
        when(party.getMembers()).thenReturn(Arrays.asList(local, remote));
    }

    private TileItem spawn(int ownership, int expiry)
    {
        TileItem item = mock(TileItem.class);
        when(item.getId()).thenReturn(385); when(item.getQuantity()).thenReturn(1);
        when(item.getOwnership()).thenReturn(ownership); when(item.getDespawnTime()).thenReturn(expiry);
        plugin.onItemSpawned(new ItemSpawned(tile, item));
        return item;
    }

    private void drop()
    {
        ItemContainer inventory = mock(ItemContainer.class);
        when(client.getItemContainer(InventoryID.INVENTORY)).thenReturn(inventory);
        when(inventory.getItem(0)).thenReturn(new Item(385, 1));
        MenuOptionClicked click = mock(MenuOptionClicked.class);
        when(click.getMenuOption()).thenReturn("Drop");
        when(click.getParam1()).thenReturn(WidgetInfo.INVENTORY.getId());
        when(click.getItemId()).thenReturn(385);
        plugin.onMenuOptionClicked(click);
        when(inventory.getItem(0)).thenReturn(null);
        plugin.onItemContainerChanged(new ItemContainerChanged(InventoryID.INVENTORY.getId(), inventory));
        spawn(TileItem.OWNERSHIP_SELF, 200);
        plugin.onGameTick(new GameTick());
    }

    private WhoDroppedItUpdate report()
    {
        WhoDroppedItUpdate message = new WhoDroppedItUpdate();
        message.setMemberId(2); message.world = 301; message.messageId = UUID.randomUUID().toString();
        WhoDroppedItUpdate.Change change = new WhoDroppedItUpdate.Change();
        change.id = UUID.randomUUID().toString(); change.itemId = 385;
        change.x = 3200; change.y = 3200; change.quantity = 1; change.remainingTicks = 190;
        message.changes = Collections.singletonList(change);
        return message;
    }

    @Test public void soloDropIsLabelledWithZeroPartyTraffic()
    {
        drop();
        assertEquals("Alice", plugin.labels().get(new DropKey(385, point)).text);
        verify(party, never()).send(any());
    }

    @Test public void partyOfOneAlsoSendsNothing()
    {
        inParty();
        when(party.getMembers()).thenReturn(Collections.singletonList(local));
        drop();
        verify(party, never()).send(any());
    }

    @Test public void partyDropSendsOneBatchAndLootSendsNothing()
    {
        inParty();
        spawn(TileItem.OWNERSHIP_SELF, 200);
        plugin.onGameTick(new GameTick());
        verify(party, never()).send(any());
        drop();
        verify(party, times(1)).send(any(WhoDroppedItUpdate.class));
        plugin.onGameTick(new GameTick());
        verify(party, times(1)).send(any(WhoDroppedItUpdate.class));
    }

    @Test public void hiddenPartyDropCannotLabelOlderOrSelfOwnedItem()
    {
        inParty();
        spawn(TileItem.OWNERSHIP_OTHER, 100);
        spawn(TileItem.OWNERSHIP_SELF, 200);
        plugin.onWhoDroppedItUpdate(report());
        assertTrue(plugin.labels().isEmpty());
    }

    @Test public void visiblePartyDropUsesMemberIdentityAndDeduplicates()
    {
        inParty();
        spawn(TileItem.OWNERSHIP_OTHER, 200);
        WhoDroppedItUpdate message = report();
        plugin.onWhoDroppedItUpdate(message);
        plugin.onWhoDroppedItUpdate(message);
        assertEquals("Bob", plugin.labels().get(new DropKey(385, point)).text);
    }

    @Test public void partyReportMayArriveBeforeGroundItemBecomesPublic()
    {
        inParty();
        plugin.onWhoDroppedItUpdate(report());
        assertTrue(plugin.labels().isEmpty());
        when(client.getTickCount()).thenReturn(110);
        spawn(TileItem.OWNERSHIP_OTHER, 200);
        assertEquals("Bob", plugin.labels().get(new DropKey(385, point)).text);
    }

    @Test public void wrongWorldAndUnknownSenderAreIgnored()
    {
        inParty();
        spawn(TileItem.OWNERSHIP_OTHER, 200);
        WhoDroppedItUpdate wrongWorld = report(); wrongWorld.world = 302;
        plugin.onWhoDroppedItUpdate(wrongWorld);
        WhoDroppedItUpdate unknown = report(); unknown.setMemberId(99);
        plugin.onWhoDroppedItUpdate(unknown);
        assertTrue(plugin.labels().isEmpty());
    }

    @Test public void malformedOrOversizeMessagesAreRejected()
    {
        WhoDroppedItUpdate message = report();
        assertTrue(WhoDroppedItPlugin.validEnvelope(message));
        message.changes = Collections.nCopies(17, message.changes.get(0));
        assertFalse(WhoDroppedItPlugin.validEnvelope(message));
        WhoDroppedItUpdate.Change change = report().changes.get(0);
        change.quantity = -1;
        assertFalse(WhoDroppedItPlugin.validChange(change));
        change.quantity = 1; change.remainingTicks = Integer.MAX_VALUE;
        assertFalse(WhoDroppedItPlugin.validChange(change));
    }

    @Test public void gsonRoundTripPreservesPayloadButCannotForgeTransportSender()
    {
        WhoDroppedItUpdate message = report();
        Gson gson = new Gson();
        String json = gson.toJson(message);
        assertFalse(json.contains("memberId"));
        WhoDroppedItUpdate copy = gson.fromJson(json, WhoDroppedItUpdate.class);
        assertTrue(WhoDroppedItPlugin.validEnvelope(copy));
        assertEquals(message.changes.get(0).id, copy.changes.get(0).id);
    }

    @Test public void presentationDefaultsApplyOnceAndLaterChoicesArePreserved()
    {
        verify(configs).setConfiguration(WhoDroppedItConfig.GROUP, "labels", true);
        verify(configs).setConfiguration(WhoDroppedItConfig.GROUP, "showItemNames", false);
        verify(configs).setConfiguration(WhoDroppedItConfig.GROUP, "tileHighlights", TileHighlightMode.OWN_ONLY);
        when(configs.getConfiguration(WhoDroppedItConfig.GROUP, "presentationVersion")).thenReturn("1");
        when(configs.getConfiguration(WhoDroppedItConfig.GROUP, "opacityVersion")).thenReturn("1");
        clearInvocations(configs);
        plugin.onProfileChanged(mock(ProfileChanged.class));
        verify(configs, never()).setConfiguration(anyString(), anyString(), any());
    }

    @Test public void partyOnlyToggleHidesAllCachedDisplayDataAndRestoresSoloDisplay()
    {
        drop();
        assertFalse(plugin.labels().isEmpty());
        assertFalse(plugin.groundLabels().isEmpty());
        assertFalse(plugin.tileOwnership().isEmpty());
        when(config.onlyInParty()).thenReturn(true);
        assertTrue(plugin.labels().isEmpty());
        assertTrue(plugin.groundLabels().isEmpty());
        assertTrue(plugin.tileOwnership().isEmpty());
        when(config.menu()).thenReturn(true);
        MenuEntry entry = mock(MenuEntry.class);
        plugin.onMenuEntryAdded(new MenuEntryAdded(entry));
        verifyNoInteractions(entry);
        when(config.onlyInParty()).thenReturn(false);
        assertEquals("Alice", plugin.labels().get(new DropKey(385, point)).text);
        assertFalse(plugin.groundLabels().isEmpty());
        assertFalse(plugin.tileOwnership().isEmpty());
        verify(party, never()).send(any());
    }

    @Test public void partyOnlyDisplayRespondsImmediatelyToJoiningAndLeaving()
    {
        when(config.onlyInParty()).thenReturn(true);
        drop();
        assertTrue(plugin.groundLabels().isEmpty());
        // Being in a party counts even if no other member has joined it yet.
        when(party.isInParty()).thenReturn(true);
        assertFalse(plugin.groundLabels().isEmpty());
        assertFalse(plugin.tileOwnership().isEmpty());
        when(party.isInParty()).thenReturn(false);
        assertTrue(plugin.groundLabels().isEmpty());
        assertTrue(plugin.tileOwnership().isEmpty());
        verify(party, never()).send(any());
    }

    @Test public void oldDefaultOpacityIsUpdatedWhileCustomOpacityIsPreserved()
    {
        when(configs.getConfiguration(WhoDroppedItConfig.GROUP, "presentationVersion")).thenReturn("1");
        when(configs.getConfiguration(WhoDroppedItConfig.GROUP, "tileFillOpacity")).thenReturn("40");
        clearInvocations(configs);
        plugin.onProfileChanged(mock(ProfileChanged.class));
        verify(configs).setConfiguration(WhoDroppedItConfig.GROUP, "tileFillOpacity", 20);
        when(configs.getConfiguration(WhoDroppedItConfig.GROUP, "tileFillOpacity")).thenReturn("70");
        clearInvocations(configs);
        plugin.onProfileChanged(mock(ProfileChanged.class));
        verify(configs, never()).setConfiguration(eq(WhoDroppedItConfig.GROUP), eq("tileFillOpacity"), any());
    }

    @Test public void transportFailureKeepsLocalLabelWithoutRetryingBatch()
    {
        inParty();
        doThrow(new IllegalStateException("not connected")).when(party).send(any());
        drop();
        assertEquals("Alice", plugin.labels().get(new DropKey(385, point)).text);
        plugin.onGameTick(new GameTick());
        verify(party, times(1)).send(any());
    }

    @Test public void queuedPacketFromPreviousPluginRunIsDiscarded() throws Exception
    {
        inParty();
        drop();
        List<Runnable> queued = new ArrayList<>();
        doAnswer(invocation -> { queued.add(invocation.getArgument(0)); return null; })
            .when(thread).invokeLater(any(Runnable.class));
        plugin.onWhoDroppedItUpdate(report());
        plugin.shutDown();
        assertTrue(plugin.groundLabels().isEmpty());
        plugin.startUp();
        queued.forEach(Runnable::run);
        spawn(TileItem.OWNERSHIP_OTHER, 200);
        assertTrue(plugin.labels().isEmpty());
    }

    @Test public void repeatedMenuEventDoesNotDuplicateAttribution()
    {
        drop();
        when(config.menu()).thenReturn(true);
        MenuEntry entry = mock(MenuEntry.class);
        when(entry.getType()).thenReturn(MenuAction.GROUND_ITEM_THIRD_OPTION);
        when(entry.getWorldViewId()).thenReturn(WorldView.TOPLEVEL);
        when(entry.getParam0()).thenReturn(50);
        when(entry.getParam1()).thenReturn(50);
        when(entry.getIdentifier()).thenReturn(385);
        when(entry.getTarget()).thenReturn("Shark");
        doAnswer(invocation ->
        {
            when(entry.getTarget()).thenReturn(invocation.getArgument(0));
            return entry;
        }).when(entry).setTarget(anyString());
        plugin.onMenuEntryAdded(new MenuEntryAdded(entry));
        plugin.onMenuEntryAdded(new MenuEntryAdded(entry));
        verify(entry, times(1)).setTarget("Shark <col=aaaaaa>[Dropped: Alice]</col>");
    }

    @Test public void partyNamesCannotInjectMarkupOrControlCharacters()
    {
        assertEquals("Alice", WhoDroppedItPlugin.cleanName("<col=ffffff>Alice</col>"));
        assertNull(WhoDroppedItPlugin.cleanName("Alice\nBob"));
        assertNull(WhoDroppedItPlugin.cleanName("Alice<"));
        assertNull(WhoDroppedItPlugin.cleanName("<unknown>"));
    }
}
