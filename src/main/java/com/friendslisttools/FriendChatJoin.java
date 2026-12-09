package com.friendslisttools;

import javax.inject.Inject;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.Friend;
import net.runelite.api.GameState;
import net.runelite.api.MenuAction;
import net.runelite.api.widgets.Widget;
import net.runelite.api.widgets.WidgetInfo;
import net.runelite.api.events.MenuEntryAdded;
import net.runelite.api.gameval.VarClientID;
import net.runelite.api.gameval.VarbitID;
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
		updateActiveSession();
	}

	synchronized void setEnabled(boolean enabled)
	{
		this.enabled = enabled;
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

		if (client.getFriendsChatManager() != null && !leaveCurrentFriendsChat())
		{
			message("Couldn't find the game's Leave Chat action. Leave the current Friends Chat manually, then try again.");
			return;
		}
		openDialog(owner, session, true);
	}

	private void openDialog(String owner, Object session)
	{
		openDialog(owner, session, false);
	}

	private void openDialog(String owner, Object session, boolean replacingChat)
	{
		if (activeSession != session || client.getGameState() != GameState.LOGGED_IN)
		{
			return;
		}
		if (!replacingChat && client.getFriendsChatManager() != null)
		{
			message("Leave your current Friends Chat before joining " + owner + "'s channel.");
			return;
		}
		if (!replacingChat && client.getVarbitValue(VarbitID.CHATCHANNEL_BLOCKED) != 0)
		{
			message("Friends Chat is unavailable here.");
			return;
		}
		if (!replacingChat && (client.getVarcIntValue(VarClientID.MESLAYERMODE) != 0
			|| client.getVarcIntValue(VarClientID.SNAPSHOT_OPEN) != 0))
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

	private boolean leaveCurrentFriendsChat()
	{
		Widget root = client.getWidget(WidgetInfo.FRIENDS_CHAT_ROOT);
		return root != null && leaveAction(root);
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

		for (Widget[] children : new Widget[][]{widget.getChildren(), widget.getDynamicChildren(), widget.getStaticChildren()})
		{
			if (children != null)
			{
				for (Widget child : children)
				{
					if (child != null && leaveAction(child))
					{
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
}
