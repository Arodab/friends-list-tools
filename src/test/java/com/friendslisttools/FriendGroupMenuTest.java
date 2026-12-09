package com.friendslisttools;

import com.google.gson.Gson;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Queue;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.Friend;
import net.runelite.api.FriendContainer;
import net.runelite.api.GameState;
import net.runelite.api.Menu;
import net.runelite.api.MenuEntry;
import net.runelite.api.events.MenuOpened;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.events.RuneScapeProfileChanged;
import net.runelite.client.game.chatbox.ChatboxPanelManager;
import net.runelite.client.game.chatbox.ChatboxTextInput;
import net.runelite.client.game.chatbox.ChatboxTextMenuInput;
import org.junit.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class FriendGroupMenuTest
{
	@Test
	public void addAltFromRowAndRemoveLastMember()
	{
		Fixture fixture = new Fixture();
		Friend friend = mock(Friend.class);
		FriendContainer friends = mock(FriendContainer.class);
		when(fixture.client.getFriendContainer()).thenReturn(friends);
		when(friends.findByName("Alice")).thenReturn(friend);
		when(friend.getName()).thenReturn("Alice");

		Menu root = mock(Menu.class);
		MenuEntry parent = mock(MenuEntry.class, RETURNS_SELF);
		Menu submenu = mock(Menu.class);
		when(fixture.client.getMenu()).thenReturn(root);
		when(root.createMenuEntry(-2)).thenReturn(parent);
		when(parent.createSubMenu()).thenReturn(submenu);
		MenuEntry add = mock(MenuEntry.class, RETURNS_SELF);
		MenuEntry newGroup = mock(MenuEntry.class, RETURNS_SELF);
		MenuEntry remove = mock(MenuEntry.class, RETURNS_SELF);
		when(submenu.createMenuEntry(0)).thenReturn(add, newGroup, remove, newGroup);

		MenuEntry message = mock(MenuEntry.class);
		when(message.getParam1()).thenReturn(InterfaceID.Friends.LIST);
		when(message.getTarget()).thenReturn("Alice");
		when(message.getOption()).thenReturn("Message");
		MenuOpened row = new MenuOpened();
		row.setMenuEntries(new MenuEntry[]{message});
		fixture.groupMenu.onMenuOpened(row);
		verify(add).setOption("Add to Alts");
		click(add);
		assertTrue(fixture.groups.contains("Alts", friend));
		verify(fixture.search).selectGroup(null);

		when(fixture.search.selectedGroup()).thenReturn("Alts");
		fixture.groupMenu.onMenuOpened(row);
		verify(remove).setOption("Remove from Alts");
		click(remove);
		assertTrue(fixture.groups.names().isEmpty());
		verify(fixture.search, times(2)).selectGroup(null);
	}

	@Test
	public void pickerPaginatesAndQueuesSelection()
	{
		Fixture fixture = new Fixture();
		fixture.stored = "{\"Alts\":[\"alice\"],\"Raid\":[\"bob\"],\"Clan\":[\"charlie\"]}";
		ChatboxTextMenuInput next = mock(ChatboxTextMenuInput.class, RETURNS_SELF);
		when(fixture.panels.openTextMenuInput("Friend groups (2/2)")).thenReturn(next);
		fixture.groupMenu.openPicker();
		verify(fixture.panels).openTextMenuInput("Friend groups (1/2)");
		verify(fixture.picker).option(eq("Group: Alts"), any(Runnable.class));
		verify(fixture.picker).option(eq("Group: Raid"), any(Runnable.class));
		verify(fixture.picker, never()).option(eq("Group: Clan"), any(Runnable.class));

		choose(fixture.picker, "Next page");
		verify(fixture.panels, never()).openTextMenuInput("Friend groups (2/2)");
		fixture.runQueuedActions();
		verify(next).option(eq("First page"), any(Runnable.class));
		choose(next, "Group: Clan");
		verifyNoInteractions(fixture.search);
		fixture.runQueuedActions();
		verify(fixture.search).selectGroup("Clan");

		ChatboxTextMenuInput first = mock(ChatboxTextMenuInput.class, RETURNS_SELF);
		when(fixture.panels.openTextMenuInput("Friend groups (1/2)")).thenReturn(first);
		fixture.groupMenu.openPicker();
		choose(first, "All friends");
		fixture.runQueuedActions();
		verify(fixture.search).selectGroup(null);
	}

	@Test
	public void newGroupFromEmptyPickerSavesAnEmptyGroupAndClearsGroupFilter()
	{
		Fixture fixture = new Fixture();
		fixture.groupMenu.openPicker();
		verify(fixture.picker).option(eq("All friends"), any(Runnable.class));
		verify(fixture.picker).build();
		choose(fixture.picker, "New group...");
		fixture.runQueuedActions();

		Predicate<String> submit = editorSubmit(fixture.editor);
		assertFalse(submit.test("  "));
		assertTrue(submit.test(" Pals "));
		assertNull(fixture.groups.find("Pals"));
		fixture.runQueuedActions();

		assertEquals("{\"Pals\":[]}", fixture.stored);
		verify(fixture.search).selectGroup(null);
		verify(fixture.client).addChatMessage(ChatMessageType.GAMEMESSAGE, "", "Created friend group Pals.", null);
	}

	@Test
	public void duplicateGroupKeepsCurrentMembers()
	{
		Fixture fixture = new Fixture();
		String original = "{\"Pals\":[\"alice\"]}";
		fixture.stored = original;
		fixture.groupMenu.openPicker();
		choose(fixture.picker, "New group...");
		fixture.runQueuedActions();
		assertTrue(editorSubmit(fixture.editor).test("PALS"));
		fixture.runQueuedActions();

		assertEquals(original, fixture.stored);
		verify(fixture.config, never()).setRSProfileConfiguration(anyString(), anyString(), anyString());
		verifyNoInteractions(fixture.search);
		verify(fixture.client).addChatMessage(ChatMessageType.GAMEMESSAGE, "", "Friend group PALS already exists.", null);
	}

	@Test
	public void queuedChoicesAndEditorSubmissionsCheckTheProfile()
	{
		Fixture fixture = new Fixture();
		fixture.groupMenu.openPicker();
		choose(fixture.picker, "All friends");
		when(fixture.config.getRSProfileKey()).thenReturn("other");
		fixture.runQueuedActions();
		verifyNoInteractions(fixture.search);

		ChatboxTextMenuInput second = mock(ChatboxTextMenuInput.class, RETURNS_SELF);
		when(fixture.panels.openTextMenuInput("Friend groups")).thenReturn(second);
		fixture.groupMenu.openPicker();
		choose(second, "New group...");
		fixture.runQueuedActions();
		assertTrue(editorSubmit(fixture.editor).test("Pals"));
		when(fixture.config.getRSProfileKey()).thenReturn("profile");
		fixture.runQueuedActions();
		assertNull(fixture.stored);
	}

	@Test
	public void profileChangeLoadsGroupsBeforeRefreshingTheView()
	{
		Fixture fixture = new Fixture();
		fixture.stored = "{\"Alts\":[\"alice\"]}";
		fixture.groupMenu.openPicker();
		when(fixture.panels.getCurrentInput()).thenReturn(fixture.picker);
		when(fixture.config.getRSProfileKey()).thenReturn("other");
		fixture.stored = "{\"Raid\":[\"bob\"]}";
		doAnswer(i ->
		{
			assertEquals("other", fixture.groups.profile());
			assertEquals(Collections.singleton("Raid"), fixture.groups.names());
			return null;
		}).when(fixture.search).resetGroupView();

		fixture.groupMenu.onRuneScapeProfileChanged(new RuneScapeProfileChanged("profile", "other"));
		assertEquals("profile", fixture.groups.profile());
		verifyNoInteractions(fixture.search);
		fixture.runQueuedActions();

		verify(fixture.search).resetGroupView();
		verify(fixture.panels).close();
	}

	@Test
	public void disablingGroupsClosesItsPickerAndPreservesMemberships()
	{
		Fixture fixture = new Fixture();
		fixture.stored = "{\"Alts\":[\"alice\"]}";
		fixture.groupMenu.openPicker();
		when(fixture.panels.getCurrentInput()).thenReturn(fixture.picker);
		fixture.groupMenu.setEnabled(false);
		choose(fixture.picker, "Group: Alts");
		fixture.groupMenu.openPicker();
		fixture.groupMenu.onMenuOpened(new MenuOpened());
		fixture.runQueuedActions();
		verify(fixture.panels).close();
		verify(fixture.panels, times(1)).openTextMenuInput("Friend groups");
		verifyNoInteractions(fixture.search);
		assertEquals("Alts", fixture.groups.find("Alts"));
		fixture.groupMenu.setEnabled(true);
		fixture.groupMenu.openPicker();
		verify(fixture.panels, times(2)).openTextMenuInput("Friend groups");
	}

	@Test
	public void resetClosesOnlyAnOwnedPanelAndInvalidatesItsOptions()
	{
		Fixture fixture = new Fixture();
		fixture.groupMenu.openPicker();
		when(fixture.panels.getCurrentInput()).thenReturn(fixture.picker);
		fixture.groupMenu.reset();
		assertNull(fixture.groups.profile());
		verify(fixture.search).resetGroupView();
		fixture.runQueuedActions();
		verify(fixture.panels).close();
		when(fixture.panels.getCurrentInput()).thenReturn(null);
		choose(fixture.picker, "All friends");
		fixture.runQueuedActions();
		verify(fixture.search, never()).selectGroup(any());

		when(fixture.panels.getCurrentInput()).thenReturn(fixture.editor);
		fixture.groupMenu.openPicker();
		fixture.groupMenu.reset();
		fixture.runQueuedActions();
		verify(fixture.panels, times(1)).close();
	}

	private static void choose(ChatboxTextMenuInput input, String label)
	{
		ArgumentCaptor<Runnable> callback = ArgumentCaptor.forClass(Runnable.class);
		verify(input).option(eq(label), callback.capture());
		callback.getValue().run();
	}

	@SuppressWarnings("unchecked")
	private static Predicate<String> editorSubmit(ChatboxTextInput input)
	{
		ArgumentCaptor<Predicate<String>> callback = ArgumentCaptor.forClass(Predicate.class);
		verify(input).onDone(callback.capture());
		return callback.getValue();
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
		private final ClientThread clientThread = mock(ClientThread.class);
		private final ConfigManager config = mock(ConfigManager.class);
		private final FriendGroups groups = new FriendGroups(config, new Gson());
		private final FriendSearch search = mock(FriendSearch.class);
		private final ChatboxPanelManager panels = mock(ChatboxPanelManager.class);
		private final ChatboxTextMenuInput picker = mock(ChatboxTextMenuInput.class, RETURNS_SELF);
		private final ChatboxTextInput editor = mock(ChatboxTextInput.class, RETURNS_SELF);
		private final Queue<Runnable> queuedActions = new ArrayDeque<>();
		private final FriendGroupMenu groupMenu = new FriendGroupMenu(client, clientThread, panels, groups, search);
		private String stored;

		private Fixture()
		{
			when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
			when(config.getRSProfileKey()).thenReturn("profile");
			when(config.getRSProfileConfiguration(FriendGroups.CONFIG_GROUP, FriendGroups.CONFIG_KEY))
				.thenAnswer(i -> stored);
			doAnswer(i ->
			{
				stored = i.getArgument(2);
				return null;
			}).when(config).setRSProfileConfiguration(eq(FriendGroups.CONFIG_GROUP), eq(FriendGroups.CONFIG_KEY), anyString());
			when(panels.openTextMenuInput(anyString())).thenReturn(picker);
			when(panels.openTextInput("Group name (1-20 characters)")).thenReturn(editor);
			when(editor.build()).thenAnswer(i ->
			{
				when(panels.getCurrentInput()).thenReturn(editor);
				return editor;
			});
			doAnswer(i ->
			{
				queuedActions.add(i.getArgument(0));
				return null;
			}).when(clientThread).invokeLater(any(Runnable.class));
		}

		private void runQueuedActions()
		{
			while (!queuedActions.isEmpty())
			{
				queuedActions.remove().run();
			}
		}
	}
}
