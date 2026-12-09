package com.friendslisttools;

import net.runelite.api.Client;
import net.runelite.api.Friend;
import net.runelite.api.FriendContainer;
import net.runelite.api.GameState;
import net.runelite.api.MenuEntry;
import net.runelite.api.Player;
import net.runelite.api.events.GameTick;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.events.RuneScapeProfileChanged;
import net.runelite.client.ui.overlay.tooltip.Tooltip;
import net.runelite.client.ui.overlay.tooltip.TooltipManager;
import org.junit.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class FriendLastSeenTest
{
	@Test
	public void profileChangeHandlerRegistersAndPersistsOnlineObservation()
	{
		Client client = mock(Client.class);
		ConfigManager config = mock(ConfigManager.class);
		TooltipManager tooltipManager = mock(TooltipManager.class);
		Player localPlayer = mock(Player.class);
		FriendContainer friends = mock(FriendContainer.class);
		Friend friend = mock(Friend.class);
		when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
		when(client.getLocalPlayer()).thenReturn(localPlayer);
		when(client.getAccountHash()).thenReturn(123L);
		when(client.getFriendContainer()).thenReturn(friends);
		when(config.getRSProfileKey()).thenReturn("profile-123");
		when(friends.getMembers()).thenReturn(new Friend[]{friend});
		when(friend.getName()).thenReturn("Alice Example");
		when(friend.getWorld()).thenReturn(301);

		FriendLastSeen lastSeen = new FriendLastSeen(client, config, tooltipManager);
		lastSeen.start();
		EventBus eventBus = new EventBus();
		eventBus.register(lastSeen);
		eventBus.post(new RuneScapeProfileChanged("old-profile", "profile-123"));
		eventBus.post(new GameTick());

		verify(config).setRSProfileConfiguration(eq("friendsListToolsLastSeen"), eq("seen_alice_example"), anyLong());
	}

	@Test
	public void hoverShowsStoredLastSeenAndUnknownWhenNoObservationExists()
	{
		Fixture fixture = new Fixture();
		fixture.lastSeen.start();
		fixture.lastSeen.render(null);
		ArgumentCaptor<Tooltip> tooltip = ArgumentCaptor.forClass(Tooltip.class);
		verify(fixture.tooltipManager).add(tooltip.capture());
		assertEquals("No observations yet", tooltip.getValue().getText());

		when(fixture.config.getRSProfileConfiguration("friendsListToolsLastSeen", "seen_alice")).thenReturn("1000");
		fixture.lastSeen.render(null);
		verify(fixture.tooltipManager, org.mockito.Mockito.times(2)).add(tooltip.capture());
		assertTrue(tooltip.getValue().getText().startsWith("Last seen "));
	}

	@Test
	public void hiddenFriendsListSkipsHoverAndProfileWork()
	{
		Fixture fixture = new Fixture();
		fixture.lastSeen.start();
		clearInvocations(fixture.client, fixture.config, fixture.tooltipManager);
		when(fixture.widget.isHidden()).thenReturn(true);

		assertNull(fixture.lastSeen.render(null));
		verify(fixture.client).getWidget(InterfaceID.Friends.LIST);
		verify(fixture.client, never()).getMenuEntries();
		verify(fixture.config, never()).getRSProfileKey();
		verify(fixture.tooltipManager, never()).add(org.mockito.ArgumentMatchers.any(Tooltip.class));
	}

	@Test
	public void onlineTooltipAndSampleThrottleAreCorrect()
	{
		assertEquals("Online now", FriendLastSeen.tooltipText(true, 0, 10_000));
		Fixture f = new Fixture();
		Friend offline = mock(Friend.class);
		when(f.friends.getMembers()).thenReturn(new Friend[]{f.friend, offline});
		when(f.friend.getWorld()).thenReturn(301);
		f.lastSeen.sample(f.friends, 60_000);
		f.lastSeen.sample(f.friends, 65_000);
		f.lastSeen.sample(f.friends, 120_000);
		verify(f.config).setRSProfileConfiguration("friendsListToolsLastSeen", "seen_alice", 60_000L);
		verify(f.config, never()).setRSProfileConfiguration("friendsListToolsLastSeen", "seen_alice", 65_000L);
		verify(f.config).setRSProfileConfiguration("friendsListToolsLastSeen", "seen_alice", 120_000L);
		f.lastSeen.sample(f.friends, 125_000);
		when(f.friend.getWorld()).thenReturn(0);
		when(f.friends.findByName("alice")).thenReturn(f.friend);
		f.lastSeen.sample(f.friends, 130_000);
		verify(f.config).setRSProfileConfiguration("friendsListToolsLastSeen", "seen_alice", 125_000L);
		verify(offline, never()).getName();
	}

	@Test
	public void formatsHumanDurationsWithSingularAndPluralUnits()
	{
		long now = 2_000_000L;
		assertEquals("Last seen just now", FriendLastSeen.formatLastSeen(now - 10_000, now));
		assertEquals("Last seen 1 minute ago", FriendLastSeen.formatLastSeen(now - 60_000, now));
		assertEquals("Last seen 2 hours ago", FriendLastSeen.formatLastSeen(now - 7_200_000, now));
		assertEquals("Last seen 3 days ago", FriendLastSeen.formatLastSeen(now - 259_200_000, now));
	}

	private static final class Fixture
	{
		private final Client client = mock(Client.class);
		private final ConfigManager config = mock(ConfigManager.class);
		private final TooltipManager tooltipManager = mock(TooltipManager.class);
		private final FriendContainer friends = mock(FriendContainer.class);
		private final Friend friend = mock(Friend.class);
		private final MenuEntry menuEntry = mock(MenuEntry.class);
		private final Widget widget = mock(Widget.class);
		private final FriendLastSeen lastSeen = new FriendLastSeen(client, config, tooltipManager);

		private Fixture()
		{
			when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
			when(client.getLocalPlayer()).thenReturn(mock(Player.class));
			when(client.getAccountHash()).thenReturn(1L);
			when(client.getFriendContainer()).thenReturn(friends);
			when(client.getMenuEntries()).thenReturn(new MenuEntry[]{menuEntry});
			when(client.isMenuOpen()).thenReturn(false);
			when(config.getRSProfileKey()).thenReturn("profile");
			when(config.getRSProfileConfiguration("friendsListToolsLastSeen", "seen_alice")).thenReturn(null);
			when(client.getWidget(InterfaceID.Friends.LIST)).thenReturn(widget);
			when(menuEntry.getOption()).thenReturn("Message");
			when(menuEntry.getTarget()).thenReturn("<col=ffffff>Alice</col>");
			when(menuEntry.getParam1()).thenReturn(InterfaceID.Friends.LIST);
			when(friends.findByName("Alice")).thenReturn(friend);
			when(friend.getName()).thenReturn("Alice");
			when(friend.getWorld()).thenReturn(0);
		}
	}
}
