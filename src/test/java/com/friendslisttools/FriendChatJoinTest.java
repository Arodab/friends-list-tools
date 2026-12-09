package com.friendslisttools;

import net.runelite.api.Client;
import net.runelite.api.Friend;
import net.runelite.api.FriendContainer;
import net.runelite.api.FriendsChatManager;
import net.runelite.api.GameState;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import net.runelite.api.events.MenuEntryAdded;
import net.runelite.api.events.GameTick;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.VarClientID;
import net.runelite.api.widgets.Widget;
import net.runelite.api.widgets.WidgetType;
import net.runelite.client.callback.ClientThread;
import org.junit.Test;
import org.mockito.ArgumentCaptor;

import java.util.function.Consumer;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

public class FriendChatJoinTest
{
	@Test
	public void onlineAndOfflineFriendRowsEachOfferOneNonDefaultJoinEntry()
	{
		for (int world : new int[]{301, 0})
		{
			Fixture fixture = new Fixture(world);
			fixture.plugin.onMenuEntryAdded(fixture.friendRow());

			verify(fixture.client).createMenuEntry(-2);
			verify(fixture.addedEntry).setOption("Join Friends Chat");
			verify(fixture.addedEntry).setTarget("<col=ffffff>Alice Example</col>");
			verify(fixture.addedEntry).setType(MenuAction.RUNELITE);
			assertNotNull(fixture.menuCallback);
			verify(fixture.addedEntry).onClick(any());
		}
	}

	@Test
	public void clickingWhileAlreadyInFriendsChatDoesNotOpenJoinDialogOrLeave()
	{
		Fixture fixture = new Fixture(301);
		FriendsChatManager manager = mock(FriendsChatManager.class);
		when(manager.getName()).thenReturn("Existing Chat");
		when(fixture.client.getFriendsChatManager()).thenReturn(manager);
		fixture.plugin.onMenuEntryAdded(fixture.friendRow());
		fixture.menuCallback.accept(fixture.addedEntry);

		verify(fixture.client, never()).runScript(any(Object[].class));
		verify(fixture.client).addChatMessage(any(), any(),
			contains("Leave your current Friends Chat"), isNull());
		assertNull(fixture.dialogButton);
	}

	@Test
	public void quickJoinLeavesCurrentChatAndOpensSelectedJoinDialog()
	{
		Fixture fixture = new Fixture(301);
		FriendsChatManager manager = mock(FriendsChatManager.class);
		Widget chatRoot = mock(Widget.class);
		when(fixture.client.getFriendsChatManager()).thenReturn(manager, manager, null);
		when(fixture.client.getVarcIntValue(VarClientID.MESLAYERMODE)).thenReturn(0, 0, 10);
		when(fixture.client.getWidget(InterfaceID.ChatchannelCurrent.JOINLEAVE)).thenReturn(chatRoot);
		when(chatRoot.getActions()).thenReturn(new String[]{"Leave chat"});
		fixture.prepareDialog();

		fixture.plugin.quickJoin("Bob Example");

		verify(fixture.client).menuAction(chatRoot.getIndex(), chatRoot.getParentId(), MenuAction.CC_OP,
			1, 0, "Leave chat", "");
		verify(fixture.client, never()).runScript(111);
		fixture.plugin.onGameTick(new GameTick());
		verify(fixture.client, never()).runScript(111);
		fixture.plugin.onGameTick(new GameTick());
		verify(fixture.client).runScript(111);
		verify(fixture.dialogButton).setOnClickListener(682, 10, "Bob Example");
	}

	@Test
	public void quickJoinWithCurrentChatDoesNotGuessAtLeaveAction()
	{
		Fixture fixture = new Fixture(301);
		when(fixture.client.getFriendsChatManager()).thenReturn(mock(FriendsChatManager.class));
		when(fixture.client.getWidget(InterfaceID.ChatchannelCurrent.JOINLEAVE)).thenReturn(null);

		fixture.plugin.quickJoin("Bob Example");

		verify(fixture.client, never()).runScript(111);
		verify(fixture.client).addChatMessage(any(), any(), contains("Couldn't find the game's Leave Chat action"), isNull());
	}

	@Test
	public void eligibleClickOpensNativeInputAndInstallsVisibleNativeJoinButton()
	{
		Fixture fixture = new Fixture(301);
		fixture.prepareDialog();
		fixture.plugin.onMenuEntryAdded(fixture.friendRow());
		fixture.menuCallback.accept(fixture.addedEntry);

		verify(fixture.client, times(1)).runScript(111);
		verify(fixture.dialogButton).setOnClickListener(682, 10, "Alice Example");
		verify(fixture.dialogButton).setText("Join Alice Example");
		verify(fixture.dialogButton).setHasListener(true);
		verify(fixture.client, never()).runScript(682, 10, "Alice Example");
	}

	@Test
	public void existingNativeNameButtonIsReusedForSelectedFriend()
	{
		Fixture fixture = new Fixture(0);
		fixture.prepareDialog();
		when(fixture.layer.getChild(0)).thenReturn(fixture.dialogButton);
		fixture.plugin.onMenuEntryAdded(fixture.friendRow());
		fixture.menuCallback.accept(fixture.addedEntry);

		verify(fixture.layer, never()).createChild(-1, WidgetType.TEXT);
		verify(fixture.dialogButton).setOnClickListener(682, 10, "Alice Example");
	}

	@Test
	public void anUnrelatedChatPromptStaysOpen()
	{
		Fixture fixture = new Fixture(301);
		when(fixture.client.getVarcIntValue(VarClientID.MESLAYERMODE)).thenReturn(6);
		fixture.plugin.onMenuEntryAdded(fixture.friendRow());
		fixture.menuCallback.accept(fixture.addedEntry);

		verify(fixture.client, never()).runScript(111);
		verify(fixture.client).addChatMessage(any(), any(), contains("Close the current prompt"), isNull());
	}

	@Test
	public void disablingHidesTheMenuAndReenablingRequiresAFreshEntry()
	{
		Fixture fixture = new Fixture(301);
		fixture.onFriendRow();
		Consumer<MenuEntry> staleEntry = fixture.menuCallback;

		fixture.plugin.setEnabled(false);
		staleEntry.accept(fixture.addedEntry);
		fixture.onFriendRow();
		verify(fixture.client, times(1)).createMenuEntry(-2);

		fixture.plugin.setEnabled(true);
		staleEntry.accept(fixture.addedEntry);
		verifyNoInteractions(fixture.search, fixture.clientThread);
		fixture.onFriendRow();
		fixture.menuCallback.accept(fixture.addedEntry);
		verify(fixture.client, times(2)).createMenuEntry(-2);
		verify(fixture.client).runScript(111);
	}

	@Test
	public void disablingInvalidatesAQueuedJoinEvenAfterReenabling()
	{
		Fixture fixture = new Fixture(301);
		doNothing().when(fixture.clientThread).invokeLater(any(Runnable.class));
		fixture.onFriendRow();
		fixture.menuCallback.accept(fixture.addedEntry);
		ArgumentCaptor<Runnable> callback = ArgumentCaptor.forClass(Runnable.class);
		verify(fixture.clientThread).invokeLater(callback.capture());

		fixture.plugin.setEnabled(false);
		callback.getValue().run();
		fixture.plugin.setEnabled(true);
		callback.getValue().run();

		verify(fixture.client, never()).runScript(any(Object[].class));
	}

	@Test
	public void stoppingInvalidatesAnExistingEntryAcrossRestart()
	{
		Fixture fixture = new Fixture(301);
		fixture.onFriendRow();
		fixture.plugin.stop();
		fixture.plugin.start();
		fixture.menuCallback.accept(fixture.addedEntry);

		verifyNoInteractions(fixture.search, fixture.clientThread);
		verify(fixture.client, never()).runScript(any(Object[].class));
	}

	@Test
	public void disablingLeavesAnOpenNativeConfirmationIntact()
	{
		Fixture fixture = new Fixture(301);
		fixture.prepareDialog();
		fixture.onFriendRow();
		fixture.menuCallback.accept(fixture.addedEntry);
		verify(fixture.dialogButton).setOnClickListener(682, 10, "Alice Example");
		clearInvocations(fixture.client, fixture.layer, fixture.dialogButton);

		fixture.plugin.setEnabled(false);
		fixture.plugin.stop();

		verifyNoInteractions(fixture.client, fixture.layer, fixture.dialogButton);
	}

	private static class Fixture
	{
		private final Client client = mock(Client.class);
		private final ClientThread clientThread = mock(ClientThread.class);
		private final FriendSearch search = mock(FriendSearch.class);
		private final Friend friend = mock(Friend.class);
		private final MenuEntry nativeEntry = mock(MenuEntry.class);
		private final MenuEntry addedEntry = mock(MenuEntry.class);
		private final FriendChatJoin plugin = new FriendChatJoin(client, clientThread, search);
		private Consumer<MenuEntry> menuCallback;
		private Widget dialogButton;
		private Widget layer;

		private Fixture(int world)
		{
			FriendContainer container = mock(FriendContainer.class);
			when(friend.getName()).thenReturn("Alice Example");
			when(friend.getWorld()).thenReturn(world);
			when(container.findByName(anyString())).thenReturn(friend);
			when(client.getFriendContainer()).thenReturn(container);
			when(client.createMenuEntry(-2)).thenReturn(addedEntry);
			when(addedEntry.setOption(any())).thenReturn(addedEntry);
			when(addedEntry.setTarget(any())).thenReturn(addedEntry);
			when(addedEntry.setType(any())).thenReturn(addedEntry);
			doAnswer(invocation ->
			{
				menuCallback = invocation.getArgument(0);
				return addedEntry;
			}).when(addedEntry).onClick(any());
			when(nativeEntry.getTarget()).thenReturn("<col=ffffff>Alice Example</col>");
			when(nativeEntry.getOption()).thenReturn("Message");
			when(nativeEntry.getIdentifier()).thenReturn(world == 0 ? 2 : 1);
			when(nativeEntry.getParam1()).thenReturn(InterfaceID.Friends.LIST);
			when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
			when(client.getVarcIntValue(VarClientID.MESLAYERMODE)).thenReturn(0, 10);
			doAnswer(invocation ->
			{
				((Runnable) invocation.getArgument(0)).run();
				return null;
			}).when(clientThread).invokeLater(any(Runnable.class));
			plugin.start();
		}

		private MenuEntryAdded friendRow()
		{
			return new MenuEntryAdded(nativeEntry);
		}

		private void onFriendRow()
		{
			plugin.onMenuEntryAdded(friendRow());
		}

		private void prepareDialog()
		{
			layer = mock(Widget.class);
			Widget label = mock(Widget.class);
			dialogButton = mock(Widget.class);
			when(client.getWidget(InterfaceID.Chatbox.MES_LAYER)).thenReturn(layer);
			when(client.getWidget(InterfaceID.Chatbox.MES_TEXT)).thenReturn(label);
			when(label.getRelativeY()).thenReturn(100);
			when(layer.getChild(0)).thenReturn(null);
			when(layer.createChild(-1, WidgetType.TEXT)).thenReturn(dialogButton);
		}

	}
}
