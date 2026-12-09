package com.friendslisttools;

import net.runelite.api.Client;
import net.runelite.api.KeyCode;
import net.runelite.api.Menu;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import net.runelite.api.events.PostMenuSort;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.events.ProfileChanged;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;

import static com.friendslisttools.FriendsListToolsConfig.ClickAction.*;
import static org.junit.Assert.assertArrayEquals;
import static org.mockito.Mockito.*;

@RunWith(MockitoJUnitRunner.Silent.class)
public class FriendClickActionTest
{
	@Mock private Client client;
	@Mock private Menu menu;
	@Mock private FriendsListToolsConfig config;
	@Mock private FriendSearch search;
	@Mock private FriendGroupMenu groupMenu;
	@Mock private FriendHouseVisit house;
	@Mock private FriendChatJoin join;
	@Mock private ClientThread clientThread;
	@InjectMocks private FriendsListToolsPlugin plugin;

	@Before
	public void enableFriendActions()
	{
		when(config.enablePohHost()).thenReturn(true);
		when(config.enableFriendsChat()).thenReturn(true);
	}

	private MenuEntry entry(String option, String name, MenuAction type, int widget)
	{
		MenuEntry entry = mock(MenuEntry.class);
		when(entry.getOption()).thenReturn(option);
		when(entry.getTarget()).thenReturn(name);
		when(entry.getParam1()).thenReturn(widget);
		when(entry.getType()).thenReturn(type);
		return entry;
	}

	@Test
	public void keyStateSelectsTheConfiguredActionAndPreservesOtherEntries()
	{
		MenuEntry message = entry("Message", "Alice", MenuAction.CC_OP, InterfaceID.Friends.LIST);
		MenuEntry join = entry("Join Friends Chat", "Alice", MenuAction.RUNELITE, 0);
		MenuEntry hop = entry("Hop-to", "Alice", MenuAction.RUNELITE, 0);
		MenuEntry[] normal = {hop, join, message};
		MenuEntry[] shifted = normal.clone();
		when(client.getMenu()).thenReturn(menu);
		when(menu.getMenuEntries()).thenReturn(normal, shifted);
		when(config.leftClick()).thenReturn(HOP_TO);
		when(config.shiftClick()).thenReturn(JOIN_FRIENDS_CHAT);
		when(client.isKeyPressed(KeyCode.KC_SHIFT)).thenReturn(false, true);
		plugin.refreshClickActions();

		plugin.onPostMenuSort(new PostMenuSort());
		assertArrayEquals(new MenuEntry[]{join, message, hop}, normal);
		plugin.onPostMenuSort(new PostMenuSort());
		assertArrayEquals(new MenuEntry[]{hop, message, join}, shifted);
		verify(menu).setMenuEntries(normal);
		verify(menu).setMenuEntries(shifted);
		verify(join).setForceLeftClick(true);
		verify(hop).setForceLeftClick(true);
	}

	@Test
	public void shiftDefaultKeepsUsualActionEvenWithLeftClickConfigured()
	{
		when(client.isKeyPressed(KeyCode.KC_SHIFT)).thenReturn(true);
		when(config.leftClick()).thenReturn(JOIN_FRIENDS_CHAT);
		when(config.shiftClick()).thenReturn(DEFAULT);
		plugin.refreshClickActions();
		plugin.onPostMenuSort(new PostMenuSort());
		verify(client, never()).getMenu();
		verify(client).isKeyPressed(KeyCode.KC_SHIFT);
	}

	@Test
	public void hostShortcutSurvivesProfileSwitchAndColoredTargets()
	{
		MenuEntry message = entry("Message", "<col=ffffff>Alice</col>", MenuAction.CC_OP, InterfaceID.Friends.LIST);
		MenuEntry clear = entry("Clear POH host", "Alice", MenuAction.RUNELITE, 0);
		MenuEntry set = entry("Set POH host", "Alice", MenuAction.RUNELITE, 0);
		MenuEntry join = entry("Join Friends Chat", "Alice", MenuAction.RUNELITE, 0);
		MenuEntry[] normal = {set, clear, join, message};
		MenuEntry[] shifted = normal.clone();
		when(menu.getMenuEntries()).thenReturn(normal, shifted);
		when(client.getMenu()).thenReturn(menu);
		when(client.isKeyPressed(KeyCode.KC_SHIFT)).thenReturn(false, true);
		when(config.leftClick()).thenReturn(SET_POH_HOST);
		when(config.shiftClick()).thenReturn(SET_POH_HOST);
		plugin.onProfileChanged(new ProfileChanged());
		plugin.onPostMenuSort(new PostMenuSort());
		plugin.onPostMenuSort(new PostMenuSort());
		assertArrayEquals(new MenuEntry[]{clear, join, message, set}, normal);
		assertArrayEquals(normal, shifted);
	}

	@Test
	public void changingFooterOptionAppliesBothCurrentSettingsOnTheClientThread()
	{
		doAnswer(i -> { i.getArgument(0, Runnable.class).run(); return null; })
			.when(clientThread).invokeLater(any(Runnable.class));
		when(config.enableGroups()).thenReturn(true);
		ConfigChanged changed = new ConfigChanged();
		changed.setGroup("friendslisttools");
		changed.setKey("enableSearch");
		plugin.onConfigChanged(changed);
		verify(groupMenu).setEnabled(true);
		verify(search).setControlsEnabled(false, true);
		verify(config, never()).leftClick();
	}

	@Test
	public void disablingFriendActionsFallsBackForBothShortcuts()
	{
		when(config.leftClick()).thenReturn(SET_POH_HOST);
		when(config.shiftClick()).thenReturn(JOIN_FRIENDS_CHAT);
		when(config.enablePohHost()).thenReturn(false);
		when(config.enableFriendsChat()).thenReturn(false);
		doAnswer(i -> { i.getArgument(0, Runnable.class).run(); return null; })
			.when(clientThread).invokeLater(any(Runnable.class));
		ConfigChanged changed = new ConfigChanged();
		changed.setGroup("friendslisttools");
		changed.setKey("enableFriendsChat");
		plugin.onConfigChanged(changed);
		verify(join).setEnabled(false);
		verify(house).setEnabled(false);
		plugin.onPostMenuSort(new PostMenuSort());
		verifyNoInteractions(client);
	}

	@Test
	public void bothDefaultActionsAvoidKeyAndMenuReads()
	{
		when(config.leftClick()).thenReturn(DEFAULT);
		when(config.shiftClick()).thenReturn(DEFAULT);
		plugin.refreshClickActions();
		plugin.onPostMenuSort(new PostMenuSort());

		verify(client, never()).isKeyPressed(KeyCode.KC_SHIFT);
		verify(client, never()).getMenu();
	}

	@Test
	public void configuredActionsAreCachedUntilTheirConfigChanges()
	{
		when(config.leftClick()).thenReturn(HOP_TO, JOIN_FRIENDS_CHAT);
		when(config.shiftClick()).thenReturn(DEFAULT, DEFAULT);
		when(client.isKeyPressed(KeyCode.KC_SHIFT)).thenReturn(false);
		when(client.getMenu()).thenReturn(menu);
		when(menu.getMenuEntries()).thenReturn(new MenuEntry[0]);
		plugin.refreshClickActions();

		plugin.onPostMenuSort(new PostMenuSort());
		plugin.onPostMenuSort(new PostMenuSort());
		verify(config, times(1)).leftClick();
		verify(config, times(1)).shiftClick();

		ConfigChanged changed = new ConfigChanged();
		changed.setGroup("friendslisttools");
		changed.setKey("leftClick");
		plugin.onConfigChanged(changed);
		plugin.onPostMenuSort(new PostMenuSort());
		verify(config, times(2)).leftClick();
		verify(config, times(2)).shiftClick();
	}

	@Test
	public void unavailableActionAndOtherPlayerOrPanelAreIgnored()
	{
		MenuEntry message = entry("Message", "Alice", MenuAction.CC_OP, InterfaceID.Friends.LIST);
		MenuEntry otherHop = entry("Hop-to", "Bob", MenuAction.RUNELITE, 0);
		MenuEntry chatMessage = entry("Message", "Bob", MenuAction.CC_OP, InterfaceID.Chatbox.UNIVERSE);
		when(menu.getMenuEntries()).thenReturn(new MenuEntry[]{message},
			new MenuEntry[]{otherHop, message}, new MenuEntry[]{chatMessage, otherHop});
		for (int i = 0; i < 3; i++)
		{
			FriendListRow.prioritize(menu, HOP_TO);
		}
		verify(menu, never()).setMenuEntries(any());
		verify(otherHop, never()).setForceLeftClick(true);
	}
}
