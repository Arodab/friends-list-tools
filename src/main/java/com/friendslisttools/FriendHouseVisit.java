package com.friendslisttools;

import javax.inject.Inject;
import java.util.EnumSet;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.Friend;
import net.runelite.api.FriendContainer;
import net.runelite.api.GameState;
import net.runelite.api.MenuAction;
import net.runelite.api.events.MenuEntryAdded;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.events.ScriptPostFired;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.VarClientID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.util.Text;

class FriendHouseVisit
{
	private static final String GROUP = "friendslisttools";
	private static final String HOST = "pohHost";
	private static final int NAME_DIALOG = 109; // meslayer_mode8
	private static final int NAME_MODE = 8;
	private static final EnumSet<MenuAction> OBJECT_ACTIONS = EnumSet.of(MenuAction.GAME_OBJECT_FIRST_OPTION,
		MenuAction.GAME_OBJECT_SECOND_OPTION, MenuAction.GAME_OBJECT_THIRD_OPTION,
		MenuAction.GAME_OBJECT_FOURTH_OPTION, MenuAction.GAME_OBJECT_FIFTH_OPTION);

	private final Client client;
	private final ConfigManager config;
	private boolean enabled = true;
	private Object activeSession = new Object();
	private String portalProfile;
	private int portalTick;
	private boolean awaitingPrompt;

	@Inject
	FriendHouseVisit(Client client, ConfigManager config)
	{
		this.client = client;
		this.config = config;
	}

	void setEnabled(boolean enabled)
	{
		this.enabled = enabled;
		activeSession = enabled ? new Object() : null;
		if (!enabled)
		{
			clearPending();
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
		if (friend == null)
		{
			return;
		}
		String profile = config.getRSProfileKey();
		if (profile == null)
		{
			return;
		}
		String target = event.getTarget();
		if (friend == pinnedFriend())
		{
			addHostOption(profile, friend, target, true, session);
		}
		addHostOption(profile, friend, target, false, session);
	}

	private void addHostOption(String profile, Friend friend, String target, boolean clear, Object session)
	{
		String owner = friend.getName();
		client.createMenuEntry(-2)
			.setOption(clear ? "Clear POH host" : "Set POH host")
			.setTarget(target)
			.setType(MenuAction.RUNELITE)
			.onClick(entry ->
			{
				if (activeSession != session || !profile.equals(config.getRSProfileKey())
					|| client.getGameState() != GameState.LOGGED_IN || !owner.equals(friend.getName())
					|| findFriend(owner) != friend)
				{
					return;
				}
				boolean pinned = friend == pinnedFriend();
				if (clear)
				{
					if (pinned)
					{
						config.unsetRSProfileConfiguration(GROUP, HOST);
						client.addChatMessage(ChatMessageType.GAMEMESSAGE, "", "POH host cleared.", null);
					}
				}
				else if (pinned)
				{
					client.addChatMessage(ChatMessageType.GAMEMESSAGE, "", "POH host is already set to " + owner + ".", null);
				}
				else
				{
					config.setRSProfileConfiguration(GROUP, HOST, owner);
					client.addChatMessage(ChatMessageType.GAMEMESSAGE, "",
						"POH host set to " + owner + ". Choose Friend's house on the house portal.", null);
				}
			});
	}

	private Friend pinnedFriend()
	{
		String saved = config.getRSProfileConfiguration(GROUP, HOST);
		return saved == null ? null : findFriend(saved);
	}

	private Friend findFriend(String name)
	{
		FriendContainer friends = client.getFriendContainer();
		return friends == null ? null : friends.findByName(name);
	}

	@Subscribe(priority = -1)
	public void onMenuOptionClicked(MenuOptionClicked event)
	{
		if (!enabled || event.isConsumed() || event.getMenuAction() == MenuAction.CANCEL)
		{
			return;
		}

		String option = event.getMenuOption();
		if (isPortal(event) && ("Friend's house".equalsIgnoreCase(option) || "Enter".equalsIgnoreCase(option)))
		{
			clearPending();
			portalProfile = config.getRSProfileKey();
			portalTick = client.getTickCount();
			awaitingPrompt = portalProfile != null;
		}
		else if (event.getWidget() == null)
		{
			clearPending();
		}
	}

	private boolean isPortal(MenuOptionClicked event)
	{
	return OBJECT_ACTIONS.contains(event.getMenuAction())
			&& "Portal".equalsIgnoreCase(Text.removeTags(event.getMenuTarget()));
	}

	@Subscribe
	public void onScriptPostFired(ScriptPostFired event)
	{
		if (event.getScriptId() != NAME_DIALOG || !awaitingPrompt)
		{
			return;
		}
		awaitingPrompt = false;
		if (activeSession == null || !sameProfile() || client.getGameState() != GameState.LOGGED_IN
			|| client.getTickCount() - portalTick > 50 || client.getVarcIntValue(VarClientID.MESLAYERMODE) != NAME_MODE)
		{
			return;
		}
		Widget title = client.getWidget(InterfaceID.Chatbox.MES_TEXT);
		if (title == null || !"Enter name:".equalsIgnoreCase(Text.removeTags(title.getText()).trim()))
		{
			return;
		}
		Friend friend = pinnedFriend();
		if (friend != null)
		{
			NameConfirmation.show(client, NAME_MODE, "Visit", friend.getName());
		}
	}

	private boolean sameProfile()
	{
		return portalProfile != null && portalProfile.equals(config.getRSProfileKey());
	}

	@Subscribe
	public void onGameStateChanged(net.runelite.api.events.GameStateChanged event)
	{
		if (event.getGameState() != GameState.LOGGED_IN && event.getGameState() != GameState.LOADING)
		{
			clearPending();
		}
	}

	void clearPending()
	{
		portalProfile = null;
		awaitingPrompt = false;
	}
}
