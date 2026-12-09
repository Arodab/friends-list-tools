package com.friendslisttools;

import java.util.EnumSet;
import javax.inject.Inject;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.Friend;
import net.runelite.api.FriendContainer;
import net.runelite.api.GameState;
import net.runelite.api.World;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.game.WorldService;
import net.runelite.client.util.WorldUtil;
import net.runelite.http.api.worlds.WorldResult;

class FriendWorldHop
{
	private static final int MAX_SWITCHER_ATTEMPTS = 3;

	private final Client client;
	private final WorldService worldService;
	private World pendingWorld;
	private int switcherAttempts;

	@Inject
	FriendWorldHop(Client client, WorldService worldService)
	{
		this.client = client;
		this.worldService = worldService;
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

		WorldResult worldResult = worldService.getWorlds();
		if (worldResult == null)
		{
			message("RuneLite's world list isn't ready yet. Try again in a moment.");
			return;
		}
		net.runelite.http.api.worlds.World currentWorld = worldResult.findWorld(client.getWorld());
		net.runelite.http.api.worlds.World targetWorld = worldResult.findWorld(worldId);
		if (currentWorld == null || targetWorld == null)
		{
			message("Couldn't find a world entry for " + friend.getName() + ". Try again in a moment.");
			return;
		}

		EnumSet<net.runelite.http.api.worlds.WorldType> currentTypes = currentWorld.getTypes();
		EnumSet<net.runelite.http.api.worlds.WorldType> targetTypes = targetWorld.getTypes();
		if (currentTypes == null || targetTypes == null
			|| (!currentTypes.contains(net.runelite.http.api.worlds.WorldType.PVP)
			&& targetTypes.contains(net.runelite.http.api.worlds.WorldType.PVP)))
		{
			message("World Hopper won't hop from a regular world to a PvP world.");
			return;
		}

		World apiWorld = client.createWorld();
		apiWorld.setActivity(targetWorld.getActivity());
		apiWorld.setAddress(targetWorld.getAddress());
		apiWorld.setId(targetWorld.getId());
		apiWorld.setPlayerCount(targetWorld.getPlayers());
		apiWorld.setLocation(targetWorld.getRegion().getId());
		apiWorld.setTypes(WorldUtil.toWorldTypes(targetWorld.getTypes()));
		pendingWorld = apiWorld;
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

	private void message(String text)
	{
		client.addChatMessage(ChatMessageType.GAMEMESSAGE, "", text, null);
	}
}
