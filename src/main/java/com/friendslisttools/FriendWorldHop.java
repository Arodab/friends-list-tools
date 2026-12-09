package com.friendslisttools;

import java.util.EnumSet;
import javax.inject.Inject;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.Friend;
import net.runelite.api.FriendContainer;
import net.runelite.api.GameState;
import net.runelite.api.World;
import net.runelite.api.WorldType;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.client.eventbus.Subscribe;

class FriendWorldHop
{
	private static final int MAX_SWITCHER_ATTEMPTS = 3;

	private final Client client;
	private World pendingWorld;
	private int switcherAttempts;

	@Inject
	FriendWorldHop(Client client)
	{
		this.client = client;
	}

	void hopToFriend(String friendName)
	{
		if (friendName == null || friendName.trim().isEmpty() || client.getGameState() != GameState.LOGGED_IN)
		{
			return;
		}

		FriendContainer friends = client.getFriendContainer();
		Friend friend = friends == null ? null : friends.findByName(friendName.trim());
		if (friend == null)
		{
			message("Quick hop friend '" + friendName.trim() + "' isn't in your Friends List.");
			return;
		}

		int worldId = friend.getWorld();
		if (worldId == 0)
		{
			message(friend.getName() + " is offline or their world isn't visible to you.");
			return;
		}
		if (worldId == client.getWorld())
		{
			message(friend.getName() + " is already on your world.");
			return;
		}

		World currentWorld = findWorld(client.getWorld());
		World targetWorld = findWorld(worldId);
		if (currentWorld == null || targetWorld == null)
		{
			message("Couldn't find a world entry for " + friend.getName() + ". Try again in a moment.");
			return;
		}

		EnumSet<WorldType> currentTypes = currentWorld.getTypes();
		EnumSet<WorldType> targetTypes = targetWorld.getTypes();
		if (currentTypes == null || targetTypes == null
			|| (!currentTypes.contains(WorldType.PVP) && targetTypes.contains(WorldType.PVP)))
		{
			message("World Hopper won't hop from a regular world to a PvP world.");
			return;
		}

		pendingWorld = targetWorld;
		switcherAttempts = 0;
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		World target = pendingWorld;
		if (target == null)
		{
			return;
		}

		if (client.getGameState() != GameState.LOGGED_IN)
		{
			clearPending();
			return;
		}

		if (client.getWidget(InterfaceID.Worldswitcher.BUTTONS) == null)
		{
			client.openWorldHopper();
			if (++switcherAttempts >= MAX_SWITCHER_ATTEMPTS)
			{
				clearPending();
				message("Couldn't open the World Switcher to hop to " + target.getId() + ".");
			}
			return;
		}

		clearPending();
		client.hopToWorld(target);
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		if (event.getGameState() != GameState.LOGGED_IN)
		{
			clearPending();
		}
	}

	private void clearPending()
	{
		pendingWorld = null;
		switcherAttempts = 0;
	}

	private World findWorld(int worldId)
	{
		World[] worlds = client.getWorldList();
		if (worlds != null)
		{
			for (World world : worlds)
			{
				if (world != null && world.getId() == worldId)
				{
					return world;
				}
			}
		}
		return null;
	}

	private void message(String text)
	{
		client.addChatMessage(ChatMessageType.GAMEMESSAGE, "", text, null);
	}
}
