package com.friendslisttools;

import java.util.Arrays;
import java.util.List;
import net.runelite.api.Client;
import net.runelite.api.Friend;
import net.runelite.api.FriendContainer;
import net.runelite.api.ScriptEvent;
import net.runelite.api.ScriptID;
import net.runelite.api.events.ClientTick;
import net.runelite.api.events.WidgetLoaded;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import net.runelite.api.widgets.JavaScriptCallback;
import net.runelite.api.widgets.WidgetPositionMode;
import net.runelite.api.widgets.WidgetSizeMode;
import net.runelite.api.widgets.WidgetType;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.game.chatbox.ChatboxPanelManager;
import net.runelite.client.game.chatbox.ChatboxTextInput;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.mockito.Mockito.*;

public class FriendSearchTest
{
	private final Client client = mock(Client.class);
	private final Widget list = mock(Widget.class);
	private final Widget status = mock(Widget.class);
	private final FriendContainer friends = mock(FriendContainer.class);
	private final FriendGroups groups = mock(FriendGroups.class);
	private final Runnable openGroups = mock(Runnable.class);
	private final ClientThread clientThread = mock(ClientThread.class);
	private final ChatboxPanelManager panels = mock(ChatboxPanelManager.class);
	private final FriendSearch search = new FriendSearch(client, clientThread, panels, groups);
	private Widget[] cells;

	@Before
	public void setUp()
	{
		when(client.getWidget(InterfaceID.Friends.LIST)).thenReturn(list);
		when(client.getWidget(InterfaceID.Friends.LOADING)).thenReturn(status);
		when(client.getFriendContainer()).thenReturn(friends);
		when(list.getHeight()).thenReturn(15);
		when(list.getScrollY()).thenReturn(80);
		when(groups.groupingEnabled()).thenReturn(true);
		newRows();
		search.start(openGroups);
	}

	private void newRows()
	{
		cells = new Widget[9];
		for (int i = 0; i < cells.length; i++)
		{
			cells[i] = mock(Widget.class);
			when(cells[i].getOriginalY()).thenReturn(i / 3 * 15);
			when(cells[i].getOriginalHeight()).thenReturn(15);
		}
		addFriend(0, "Other", null);
		addFriend(3, "New Name", "Old\u00a0Pal");
		addFriend(6, "Paladin", null);
		when(list.getDynamicChildren()).thenReturn(cells);
		when(list.getChild(0)).thenReturn(cells[0]);
	}

	private void addFriend(int index, String name, String previous)
	{
		when(cells[index].getName()).thenReturn("<col=ff9040>" + name + "</col>");
		Friend friend = mock(Friend.class);
		when(friend.getName()).thenReturn(name);
		when(friend.getPrevName()).thenReturn(previous);
		when(friends.findByName(name)).thenReturn(friend);
	}

	@Test
	public void searchRowReservesSpaceAboveFooterAndRestoresListOnStop()
	{
		Widget root = mock(Widget.class);
		Widget border = mock(Widget.class);
		Widget footer = mock(Widget.class);
		Widget background = mock(Widget.class);
		Widget divider = mock(Widget.class);
		Widget button = mock(Widget.class);
		Widget groupButton = mock(Widget.class);
		when(client.getWidget(InterfaceID.Friends.UNIVERSE)).thenReturn(root);
		when(client.getWidget(InterfaceID.Friends.BORDER)).thenReturn(border);
		when(client.getWidget(InterfaceID.Friends.ADDFRIEND)).thenReturn(footer);
		when(border.getOriginalHeight()).thenReturn(56, 78);
		when(footer.getOriginalHeight()).thenReturn(36);
		when(root.createChild(-1, WidgetType.RECTANGLE)).thenReturn(background, divider);
		when(root.createChild(-1, WidgetType.TEXT)).thenReturn(button, groupButton);
		Widget[] children = {background, divider, button, groupButton};
		for (int i = 0; i < children.length; i++)
		{
			when(children[i].getIndex()).thenReturn(i);
			when(root.getChild(i)).thenReturn(children[i]);
		}
		when(root.getChildren()).thenReturn(children, new Widget[]{background, divider, button},
			new Widget[]{background, divider}, new Widget[]{background});
		doAnswer(invocation ->
		{
			invocation.getArgument(0, Runnable.class).run();
			return null;
		}).when(clientThread).invokeLater(any(Runnable.class));
		doAnswer(invocation ->
		{
			when(groups.groupingEnabled()).thenReturn(invocation.getArgument(0, Boolean.class));
			return null;
		}).when(groups).setGroupingEnabled(anyBoolean());

		search.start(openGroups);
		verify(border).setOriginalHeight(78);
		verify(button).setSize(8192, 20, WidgetSizeMode.ABSOLUTE_16384THS, WidgetSizeMode.ABSOLUTE);
		verify(groupButton).setSize(8192, 20, WidgetSizeMode.ABSOLUTE_16384THS, WidgetSizeMode.ABSOLUTE);
		verify(button).setPos(0, 37, WidgetPositionMode.ABSOLUTE_LEFT, WidgetPositionMode.ABSOLUTE_BOTTOM);
		verify(groupButton).setPos(0, 37, WidgetPositionMode.ABSOLUTE_RIGHT, WidgetPositionMode.ABSOLUTE_BOTTOM);
		verify(button).setText("Search");
		verify(groupButton).setText("Groups: on");
		ArgumentCaptor<JavaScriptCallback> click = ArgumentCaptor.forClass(JavaScriptCallback.class);
		verify(groupButton).setOnOpListener(click.capture());
		ScriptEvent toggle = mock(ScriptEvent.class);
		when(toggle.getOp()).thenReturn(1);
		click.getValue().run(toggle);
		verify(groups).setGroupingEnabled(false);
		verify(groupButton).setText("Groups: off");
		verifyNoInteractions(openGroups);
		ScriptEvent manage = mock(ScriptEvent.class);
		when(manage.getOp()).thenReturn(2);
		click.getValue().run(manage);
		verify(openGroups).run();
		click.getValue().run(toggle);
		verify(groups).setGroupingEnabled(true);
		verify(groupButton, times(2)).setText("Groups: on");
		search.selectGroup("Alts");
		verify(groupButton).setText("Groups: Alts");
		search.setQuery("Pal");
		verify(button).setText("Search: pal");
		verify(button).setAction(1, "Clear search");
		search.stop();
		verify(border).setOriginalHeight(56);
		verify(root).setChildren(argThat(remaining -> remaining != null && remaining.length == 0));
	}

	@Test
	public void groupAndNameFiltersIntersectAndClearingGroupKeepsQuery()
	{
		Friend member = friends.findByName("New Name");
		when(groups.contains("Alts", member)).thenReturn(true);
		when(cells[3].getName()).thenReturn("");
		when(cells[3].getText()).thenReturn("New Name");
		search.selectGroup("Alts");
		verify(cells[0]).setHidden(true);
		verify(cells[6]).setHidden(true);
		verify(cells[3]).setOriginalY(0);
		newRows();
		Friend renamedMember = friends.findByName("New Name");
		when(groups.contains("Alts", renamedMember)).thenReturn(true);
		search.setQuery("pal");
		verify(cells[6]).setHidden(true);
		verify(cells[3]).setOriginalY(0);
		newRows();
		search.selectGroup(null);
		verify(cells[0]).setHidden(true);
		verify(cells[6]).setOriginalY(15);
	}

	@Test
	public void partialCurrentAndPreviousNamesKeepAllThreeCellsTogether()
	{
		search.setQuery("PaL");
		for (int i = 0; i < 3; i++)
		{
			verify(cells[i]).setHidden(true);
			verify(cells[i + 3]).setOriginalY(0);
			verify(cells[i + 6]).setOriginalY(15);
			verify(cells[i + 3], never()).setHidden(anyBoolean());
		}
		verify(list).setScrollHeight(35);
		verify(client).runScript(ScriptID.UPDATE_SCROLLBAR, InterfaceID.Friends.SCROLLBAR,
			InterfaceID.Friends.LIST, 20);
	}

	@Test
	public void nativeRebuildAndPreviousNameWithSpaces()
	{
		search.setQuery("old_pal");
		newRows();
		search.onClientTick(new ClientTick());
		verify(cells[3]).setOriginalY(0);
		verify(cells[6]).setHidden(true);
	}

	@Test
	public void defaultListGroupsNativeRowsInSavedOrderWithUngroupedLast()
	{
		Widget alts = mock(Widget.class);
		Widget pvm = mock(Widget.class);
		Widget ungrouped = mock(Widget.class);
		when(groups.hasGroups()).thenReturn(true);
		when(groups.names()).thenReturn(List.of("Alts", "PvM"));
		when(groups.firstGroup(friends.findByName("Paladin"))).thenReturn("Alts");
		when(groups.firstGroup(friends.findByName("Other"))).thenReturn("PvM");
		when(list.createChild(-1, WidgetType.TEXT)).thenReturn(alts, pvm, ungrouped);

		search.onClientTick(new ClientTick());

		verify(alts).setText("- Alts");
		verify(pvm).setText("- PvM");
		verify(ungrouped).setText("- Ungrouped");
		for (int i = 0; i < 3; i++)
		{
			verify(cells[i + 6]).setOriginalY(15);
			verify(cells[i]).setOriginalY(45);
			verify(cells[i + 3]).setOriginalY(75);
		}
		verify(list).setScrollHeight(95);
		verify(client).runScript(ScriptID.UPDATE_SCROLLBAR, InterfaceID.Friends.SCROLLBAR,
			InterfaceID.Friends.LIST, 80);

		clearInvocations(list, alts, pvm, ungrouped);
		search.onClientTick(new ClientTick());
		verify(list, never()).createChild(anyInt(), anyInt());
		verify(list, never()).setScrollHeight(anyInt());
		verifyNoInteractions(alts, pvm, ungrouped);
	}

	@Test
	public void clickingHeadingCollapsesTheSectionAfterNativeRedraw()
	{
		Widget expanded = mock(Widget.class);
		Widget ungroupedBeforeRedraw = mock(Widget.class);
		Widget collapsed = mock(Widget.class);
		Widget ungroupedAfterRedraw = mock(Widget.class);
		when(groups.hasGroups()).thenReturn(true);
		when(groups.names()).thenReturn(List.of("Alts"));
		when(groups.firstGroup(friends.findByName("New Name"))).thenReturn("Alts");
		when(groups.firstGroup(friends.findByName("Paladin"))).thenReturn("Alts");
		when(list.createChild(-1, WidgetType.TEXT)).thenReturn(expanded, ungroupedBeforeRedraw, collapsed, ungroupedAfterRedraw);
		doAnswer(invocation ->
		{
			newRows();
			when(groups.firstGroup(friends.findByName("New Name"))).thenReturn("Alts");
			when(groups.firstGroup(friends.findByName("Paladin"))).thenReturn("Alts");
			return null;
		}).when(client).runScript(ScriptID.FRIENDS_UPDATE, InterfaceID.Friends.LIST_CONTAINER,
			InterfaceID.Friends.SORT_NAME, InterfaceID.Friends.SORT_RECENT, InterfaceID.Friends.SORT_WORLD,
			InterfaceID.Friends.SORT_LEGACY, InterfaceID.Friends.LIST, InterfaceID.Friends.SCROLLBAR,
			InterfaceID.Friends.LOADING, InterfaceID.Friends.TOOLTIP);

		search.onClientTick(new ClientTick());
		verify(cells[3], never()).setOriginalY(anyInt());
		verify(cells[6], never()).setOriginalY(anyInt());
		ArgumentCaptor<JavaScriptCallback> click = ArgumentCaptor.forClass(JavaScriptCallback.class);
		verify(expanded).setOnOpListener(click.capture());
		ScriptEvent collapse = mock(ScriptEvent.class);
		when(collapse.getOp()).thenReturn(1);
		click.getValue().run(collapse);
		ArgumentCaptor<Runnable> redraw = ArgumentCaptor.forClass(Runnable.class);
		verify(clientThread).invokeLater(redraw.capture());
		redraw.getValue().run();

		verify(collapsed).setText("+ Alts");
		for (int i = 0; i < 3; i++)
		{
			verify(cells[i]).setOriginalY(30);
			verify(cells[i + 3]).setHidden(true);
			verify(cells[i + 6]).setHidden(true);
		}
		verify(list).setScrollHeight(50);
		verify(client).runScript(ScriptID.UPDATE_SCROLLBAR, InterfaceID.Friends.SCROLLBAR,
			InterfaceID.Friends.LIST, 35);
	}

	@Test
	public void emptyResultsShowFeedbackAndClearingRedrawsNativeList()
	{
		search.setQuery("unmatched");
		verify(status).setText("No matching friends");
		verify(list).setScrollHeight(0);

		clearInvocations(client, list);
		search.setQuery("");
		verify(client).runScript(ScriptID.FRIENDS_UPDATE, InterfaceID.Friends.LIST_CONTAINER,
			InterfaceID.Friends.SORT_NAME, InterfaceID.Friends.SORT_RECENT, InterfaceID.Friends.SORT_WORLD,
			InterfaceID.Friends.SORT_LEGACY, InterfaceID.Friends.LIST, InterfaceID.Friends.SCROLLBAR,
			InterfaceID.Friends.LOADING, InterfaceID.Friends.TOOLTIP);
		verify(list, never()).getDynamicChildren();
	}

	@Test
	public void footerUsesAvailableWidthAndRestoresBorderAcrossAllSettingsAndReloads()
	{
		search.stop();
		Footer first = new Footer();
		search.setControlsEnabled(false, false);
		search.start(openGroups);
		first.assertEmpty();

		search.setControlsEnabled(true, false);
		verify(first.singleControl()).setText("Search");
		search.setControlsEnabled(false, true);
		Widget oldControl = first.singleControl();
		verify(oldControl).setText("Groups: on");
		JavaScriptCallback oldCallback = callback(oldControl);

		Footer reloaded = new Footer();
		WidgetLoaded loaded = mock(WidgetLoaded.class);
		when(loaded.getGroupId()).thenReturn(InterfaceID.FRIENDS);
		search.onWidgetLoaded(loaded);
		ArgumentCaptor<Runnable> installation = ArgumentCaptor.forClass(Runnable.class);
		verify(clientThread).invokeLater(installation.capture());
		installation.getValue().run();
		first.assertEmpty();
		verify(reloaded.singleControl()).setText("Groups: on");
		oldCallback.run(operation(2));
		verifyNoInteractions(openGroups);

		search.setControlsEnabled(true, true);
		assertEquals(4, reloaded.children.length);
		assertEquals(78, reloaded.height);
		verify(reloaded.children[1]).setSize(1, 12, WidgetSizeMode.ABSOLUTE, WidgetSizeMode.ABSOLUTE);
		verify(reloaded.children[2]).setText("Search");
		verify(reloaded.children[3]).setText("Groups: on");
		search.setControlsEnabled(false, false);
		reloaded.assertEmpty();
		installation.getValue().run();
		reloaded.assertEmpty();
	}

	@Test
	public void disablingGroupsRemovesGroupFilterAndKeepsSearchAndSavedGrouping()
	{
		Friend member = friends.findByName("New Name");
		when(groups.contains("Alts", member)).thenReturn(true);
		search.selectGroup("Alts");
		search.setQuery("pal");
		newRows();

		search.setControlsEnabled(true, false);
		assertNull(search.selectedGroup());
		verify(cells[0]).setHidden(true);
		verify(cells[6], never()).setHidden(true);
		verify(cells[6]).setOriginalY(15);
		search.selectGroup("Alts");
		assertNull(search.selectedGroup());

		search.setControlsEnabled(true, true);
		assertNull(search.selectedGroup());
		verify(groups, never()).setGroupingEnabled(anyBoolean());
	}

	@Test
	public void disablingSearchClosesItsEditorAndRestoresGroupSections()
	{
		Footer footer = new Footer();
		search.start(openGroups);
		ChatboxTextInput editor = mock(ChatboxTextInput.class, RETURNS_SELF);
		when(panels.openTextInput("Search friends")).thenReturn(editor);
		JavaScriptCallback oldSearch = callback(footer.children[2]);
		search.setQuery("pal");
		oldSearch.run(operation(1));
		verify(editor).value("pal");

		newRows();
		Widget alts = mock(Widget.class);
		Widget ungrouped = mock(Widget.class);
		when(groups.hasGroups()).thenReturn(true);
		when(groups.names()).thenReturn(List.of("Alts"));
		when(groups.firstGroup(friends.findByName("Paladin"))).thenReturn("Alts");
		when(list.createChild(-1, WidgetType.TEXT)).thenReturn(alts, ungrouped);
		search.setControlsEnabled(false, true);
		ArgumentCaptor<Runnable> close = ArgumentCaptor.forClass(Runnable.class);
		verify(clientThread).invokeLater(close.capture());
		when(panels.getCurrentInput()).thenReturn(editor);
		close.getValue().run();
		verify(client).runScript(ScriptID.MESSAGE_LAYER_CLOSE, 0, 1, 0);
		when(panels.getCurrentInput()).thenReturn(mock(ChatboxTextInput.class));
		close.getValue().run();
		verify(client, times(1)).runScript(ScriptID.MESSAGE_LAYER_CLOSE, 0, 1, 0);
		verify(alts).setText("- Alts");
		verify(ungrouped).setText("- Ungrouped");
		search.setQuery("disabled");
		oldSearch.run(operation(1));
		verify(panels).openTextInput("Search friends");

		search.setControlsEnabled(true, true);
		verify(footer.children[2]).setText("Search");
	}

	@Test
	public void queuedFooterActionCannotChangeGroupingAfterTheControlIsReplaced()
	{
		Footer footer = new Footer();
		search.start(openGroups);
		callback(footer.children[3]).run(operation(1));
		ArgumentCaptor<Runnable> action = ArgumentCaptor.forClass(Runnable.class);
		verify(clientThread).invokeLater(action.capture());

		search.setControlsEnabled(true, false);
		search.setControlsEnabled(true, true);
		action.getValue().run();

		verify(groups, never()).setGroupingEnabled(anyBoolean());
		verify(footer.children[3]).setText("Groups: on");
	}

	private static JavaScriptCallback callback(Widget control)
	{
		ArgumentCaptor<JavaScriptCallback> click = ArgumentCaptor.forClass(JavaScriptCallback.class);
		verify(control).setOnOpListener(click.capture());
		return click.getValue();
	}

	private static ScriptEvent operation(int op)
	{
		ScriptEvent event = mock(ScriptEvent.class);
		when(event.getOp()).thenReturn(op);
		return event;
	}

	private final class Footer
	{
		private Widget[] children = new Widget[0];
		private int height = 56;

		private Footer()
		{
			Widget root = mock(Widget.class);
			Widget border = mock(Widget.class);
			Widget addFriend = mock(Widget.class);
			when(client.getWidget(InterfaceID.Friends.UNIVERSE)).thenReturn(root);
			when(client.getWidget(InterfaceID.Friends.BORDER)).thenReturn(border);
			when(client.getWidget(InterfaceID.Friends.ADDFRIEND)).thenReturn(addFriend);
			when(addFriend.getOriginalHeight()).thenReturn(36);
			when(border.getOriginalHeight()).thenAnswer(invocation -> height);
			doAnswer(invocation ->
			{
				height = invocation.getArgument(0);
				return null;
			}).when(border).setOriginalHeight(anyInt());
			when(root.getChildren()).thenAnswer(invocation -> children);
			when(root.getChild(anyInt())).thenAnswer(invocation -> children[invocation.getArgument(0, Integer.class)]);
			doAnswer(invocation ->
			{
				children = invocation.getArgument(0);
				return null;
			}).when(root).setChildren(any(Widget[].class));
			when(root.createChild(eq(-1), anyInt())).thenAnswer(invocation ->
			{
				int index = children.length;
				Widget child = mock(Widget.class);
				when(child.getIndex()).thenReturn(index);
				children = Arrays.copyOf(children, index + 1);
				children[index] = child;
				return child;
			});
		}

		private void assertEmpty()
		{
			assertEquals(0, children.length);
			assertEquals(56, height);
		}

		private Widget singleControl()
		{
			assertEquals(2, children.length);
			assertEquals(78, height);
			Widget control = children[1];
			verify(control).setSize(8, 20, WidgetSizeMode.MINUS, WidgetSizeMode.ABSOLUTE);
			verify(control).setPos(0, 37, WidgetPositionMode.ABSOLUTE_CENTER, WidgetPositionMode.ABSOLUTE_BOTTOM);
			return control;
		}
	}
}
