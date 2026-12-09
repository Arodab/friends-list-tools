package com.friendslisttools;

import java.util.function.Consumer;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.Friend;
import net.runelite.api.FriendContainer;
import net.runelite.api.GameState;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import net.runelite.api.events.MenuEntryAdded;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.events.ScriptPostFired;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.VarClientID;
import net.runelite.api.widgets.Widget;
import net.runelite.api.widgets.WidgetType;
import net.runelite.client.config.ConfigManager;
import org.junit.Test;
import org.mockito.ArgumentCaptor;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class FriendHouseVisitTest
{
	private static final String GROUP = "friendslisttools";
	private static final String POH_HOST = "pohHost";

	@Test
	public void pinnedRowOffersSetAndClearAndCanClearThePin()
	{
		Fixture fixture = new Fixture();
		MenuEntry clear = mock(MenuEntry.class, RETURNS_SELF);
		MenuEntry set = mock(MenuEntry.class, RETURNS_SELF);
		fixture.offerHostOptions("Pinned Owner", clear, set);

		verify(fixture.client, times(2)).createMenuEntry(-2);
		verify(clear).setOption("Clear POH host");
		verify(set).setOption("Set POH host");
		fixture.click(clear);
		verify(fixture.config).unsetRSProfileConfiguration(GROUP, POH_HOST);
	}

	@Test
	public void anotherFriendCanBePinnedOnce()
	{
		Fixture fixture = new Fixture();
		MenuEntry set = mock(MenuEntry.class, RETURNS_SELF);
		fixture.offerHostOptions("Other Owner", set);

		fixture.click(set);

		verify(fixture.config).setRSProfileConfiguration(GROUP, POH_HOST, "Other Owner");
		verify(fixture.client).addChatMessage(ChatMessageType.GAMEMESSAGE, "",
			"POH host set to Other Owner. Choose Friend's house on the house portal.", null);
	}

	@Test
	public void disablingPohActionsHidesOptionsAndInvalidatesStaleEntries()
	{
		Fixture fixture = new Fixture();
		MenuEntry set = mock(MenuEntry.class, RETURNS_SELF);
		fixture.offerHostOptions("Other Owner", set);
		fixture.plugin.setEnabled(false);

		fixture.click(set);
		fixture.offerHostOptions("Other Owner", mock(MenuEntry.class, RETURNS_SELF));

		verify(fixture.config, never()).setRSProfileConfiguration(eq(GROUP), eq(POH_HOST), anyString());
		verify(fixture.client, times(1)).createMenuEntry(-2);
	}

	@Test
	public void nativePortalMenuIsUnchangedAndPinnedHostButtonAppearsForNativePrompt()
	{
		Fixture fixture = new Fixture();
		fixture.prepareConfirmation("Pinned Owner");
		MenuEntry nativePortalEntry = fixture.portalEntry("Friend's house", "Portal");

		fixture.plugin.onMenuOptionClicked(new MenuOptionClicked(nativePortalEntry));
		fixture.plugin.onScriptPostFired(new ScriptPostFired(109));

		verify(nativePortalEntry, never()).setOption(anyString());
		verify(fixture.button).setText("Visit Pinned Owner");
		verify(fixture.button).setOnClickListener(682, 8, "Pinned Owner");
	}

	@Test
	public void unrelatedPromptDoesNotGetPinnedHostButton()
	{
		Fixture fixture = new Fixture();
		fixture.prepareConfirmation("Pinned Owner");
		MenuEntry unrelated = fixture.portalEntry("Friend's house", "House");

		fixture.plugin.onMenuOptionClicked(new MenuOptionClicked(unrelated));
		fixture.plugin.onScriptPostFired(new ScriptPostFired(109));

		verify(fixture.button, never()).setOnClickListener(any(Object[].class));
	}

	@SuppressWarnings("unchecked")
	private static void click(MenuEntry entry)
	{
		ArgumentCaptor<Consumer<MenuEntry>> callback = ArgumentCaptor.forClass(Consumer.class);
		verify(entry).onClick(callback.capture());
		callback.getValue().accept(entry);
	}

	private static class Fixture
	{
		private final Client client = mock(Client.class);
		private final ConfigManager config = mock(ConfigManager.class);
		private final FriendContainer friends = mock(FriendContainer.class);
		private final FriendHouseVisit plugin = new FriendHouseVisit(client, config);
		private Widget button;

		private Fixture()
		{
			when(config.getRSProfileKey()).thenReturn("profile-a");
			when(config.getRSProfileConfiguration(GROUP, POH_HOST)).thenReturn("Pinned Owner");
			when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
			when(client.getTickCount()).thenReturn(100);
			when(client.getVarcIntValue(VarClientID.MESLAYERMODE)).thenReturn(8);
			when(client.getFriendContainer()).thenReturn(friends);
			Friend pinnedFriend = mock(Friend.class);
			when(friends.findByName("Pinned Owner")).thenReturn(pinnedFriend);
			when(pinnedFriend.getName()).thenReturn("Pinned Owner");
			Friend otherFriend = mock(Friend.class);
			when(friends.findByName("Other Owner")).thenReturn(otherFriend);
			when(otherFriend.getName()).thenReturn("Other Owner");
		}

		private void offerHostOptions(String name, MenuEntry first, MenuEntry... more)
		{
			MenuEntry row = mock(MenuEntry.class);
			when(row.getOption()).thenReturn("Message");
			when(row.getTarget()).thenReturn("<col=ffffff>" + name + "</col>");
			when(row.getParam1()).thenReturn(InterfaceID.Friends.LIST);
			when(client.createMenuEntry(-2)).thenReturn(first, more);
			plugin.onMenuEntryAdded(new MenuEntryAdded(row));
		}

		private MenuEntry portalEntry(String option, String target)
		{
			MenuEntry entry = mock(MenuEntry.class);
			when(entry.getOption()).thenReturn(option);
			when(entry.getTarget()).thenReturn(target);
			when(entry.getType()).thenReturn(MenuAction.GAME_OBJECT_FIRST_OPTION);
			return entry;
		}

		private void prepareConfirmation(String pinnedOwner)
		{
			Widget prompt = mock(Widget.class);
			when(prompt.getText()).thenReturn("Enter name:");
			when(prompt.getRelativeY()).thenReturn(50);
			when(client.getWidget(InterfaceID.Chatbox.MES_TEXT)).thenReturn(prompt);
			Widget layer = mock(Widget.class);
			when(client.getWidget(InterfaceID.Chatbox.MES_LAYER)).thenReturn(layer);
			button = mock(Widget.class);
			when(layer.getChild(0)).thenReturn(null);
			when(layer.createChild(-1, WidgetType.TEXT)).thenReturn(button);
		}

		private void click(MenuEntry entry)
		{
			FriendHouseVisitTest.click(entry);
		}
	}
}
