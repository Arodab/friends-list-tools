package com.friendslisttools;

import javax.inject.Inject;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.Friend;
import net.runelite.api.GameState;
import net.runelite.api.MenuAction;
import net.runelite.api.events.MenuEntryAdded;
import net.runelite.api.events.GameTick;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.VarClientID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.eventbus.Subscribe;

class FriendChatJoin
{
	// Native cache script meslayer_mode10.
	private static final int OPEN_FRIENDS_CHAT_DIALOG = 111;

	private static final int FRIENDS_CHAT_MODE = 10;
	private static final String[] LEAVE_ACTIONS = {"Leave chat", "Leave Friends Chat", "Leave channel", "Leave"};

	private final Client client;
	private final ClientThread clientThread;
	private final FriendSearch search;
	private boolean running;
	private boolean enabled = true;
	// A menu entry and its queued work belong to the same enabled period.
	private volatile Object activeSession;
	private PendingQuickJoin pendingQuickJoin;

	@Inject
	FriendChatJoin(Client client, ClientThread clientThread, FriendSearch search)
	{
		this.client = client;
		this.clientThread = clientThread;
		this.search = search;
	}

	synchronized void start()
	{
		running = true;
		updateActiveSession();
	}

	synchronized void stop()
	{
		running = false;
		pendingQuickJoin = null;
		updateActiveSession();
	}

	synchronized void setEnabled(boolean enabled)
	{
		this.enabled = enabled;
		if (!enabled)
		{
			pendingQuickJoin = null;
		}
		updateActiveSession();
	}

	private void updateActiveSession()
	{
		if (!running || !enabled)
		{
			activeSession = null;
		}
		else if (activeSession == null)
		{
			activeSession = new Object();
		}
	}

	@Subscribe
	public void onMenuEntryAdded(MenuEntryAdded event)
	{
		Object session = activeSession;
		if (session == null)
		{
			return;
		}

		Friend friend = FriendListRow.fromMessageOption(client, event);
		if (friend != null)
		{
			String owner = friend.getName();
			client.createMenuEntry(-2)
				.setOption("Join Friends Chat")
				.setTarget(event.getTarget())
				.setType(MenuAction.RUNELITE)
				.onClick(entry -> requestJoin(owner, session));
		}
	}

	private void requestJoin(String owner, Object session)
	{
		if (activeSession == session)
		{
			search.closeEditor();
			// The panel manager queues its close on the client thread. Open after it.
			clientThread.invokeLater(() -> openDialog(owner, session));
		}
	}

	void quickJoin(String owner)
	{
		Object session = activeSession;
		if (session == null || owner == null || owner.trim().isEmpty())
		{
			return;
		}

		search.closeEditor();
		clientThread.invokeLater(() -> openQuickJoin(owner.trim(), session));
	}

	private void openQuickJoin(String owner, Object session)
	{
		if (activeSession != session || client.getGameState() != GameState.LOGGED_IN)
		{
			return;
		}
		if (client.getVarbitValue(VarbitID.CHATCHANNEL_BLOCKED) != 0)
		{
			message("Friends Chat is unavailable here.");
			return;
		}
		if (client.getVarcIntValue(VarClientID.MESLAYERMODE) != 0 || client.getVarcIntValue(VarClientID.SNAPSHOT_OPEN) != 0)
		{
			message("Close the current prompt before joining a Friends Chat.");
			return;
		}

		if (client.getFriendsChatManager() != null)
		{
			if (pendingQuickJoin != null && pendingQuickJoin.session == session)
			{
				pendingQuickJoin.owner = owner;
				return;
			}
			if (!leaveCurrentFriendsChat())
			{
				message("Couldn't find the game's Leave Chat action. Leave the current Friends Chat manually, then try again.");
				return;
			}
			pendingQuickJoin = new PendingQuickJoin(owner, session, client.getTickCount());
			return;
		}
		openDialog(owner, session);
	}

	private void openDialog(String owner, Object session)
	{
		if (activeSession != session || client.getGameState() != GameState.LOGGED_IN)
		{
			return;
		}
		if (client.getFriendsChatManager() != null)
		{
			message("Leave your current Friends Chat before joining " + owner + "'s channel.");
			return;
		}
		if (client.getVarbitValue(VarbitID.CHATCHANNEL_BLOCKED) != 0)
		{
			message("Friends Chat is unavailable here.");
			return;
		}
		if (client.getVarcIntValue(VarClientID.MESLAYERMODE) != 0
			|| client.getVarcIntValue(VarClientID.SNAPSHOT_OPEN) != 0)
		{
			message("Close the current prompt before joining a Friends Chat.");
			return;
		}

		client.runScript(OPEN_FRIENDS_CHAT_DIALOG);
		if (client.getVarcIntValue(VarClientID.MESLAYERMODE) != FRIENDS_CHAT_MODE)
		{
			return; // The native dialog checks eligibility and supplies its own message.
		}
		NameConfirmation.show(client, FRIENDS_CHAT_MODE, "Join", owner);
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		PendingQuickJoin pending = pendingQuickJoin;
		if (pending == null)
		{
			return;
		}
		if (activeSession != pending.session || client.getGameState() != GameState.LOGGED_IN)
		{
			pendingQuickJoin = null;
			return;
		}
		if (client.getFriendsChatManager() == null)
		{
			pendingQuickJoin = null;
			openDialog(pending.owner, pending.session);
		}
		else if (client.getTickCount() - pending.startedAtTick > 50)
		{
			pendingQuickJoin = null;
			message("The game hasn't left your current Friends Chat yet. Try again after the leave message appears.");
		}
	}

	private boolean leaveCurrentFriendsChat()
	{
		Widget leaveButton = client.getWidget(InterfaceID.ChatchannelCurrent.JOINLEAVE);
		return leaveButton != null && leaveAction(leaveButton);
	}

	private boolean leaveAction(Widget widget)
	{
		String[] actions = widget.getActions();
		if (actions != null)
		{
			for (int i = 0; i < actions.length; i++)
			{
				for (String leaveAction : LEAVE_ACTIONS)
				{
					if (leaveAction.equalsIgnoreCase(actions[i]))
					{
						client.menuAction(widget.getIndex(), widget.getParentId(), MenuAction.CC_OP,
							i + 1, 0, actions[i], "");
						return true;
					}
				}
			}
		}
		return false;
	}

	private void message(String text)
	{
		client.addChatMessage(ChatMessageType.GAMEMESSAGE, "", text, null);
	}

	private static final class PendingQuickJoin
	{
		private String owner;
		private final Object session;
		private final int startedAtTick;

		private PendingQuickJoin(String owner, Object session, int startedAtTick)
		{
			this.owner = owner;
			this.session = session;
			this.startedAtTick = startedAtTick;
		}
	}
}
