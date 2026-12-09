package com.friendslisttools;

import java.util.EnumSet;
import javax.inject.Inject;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.Friend;
import net.runelite.api.FriendContainer;
import net.runelite.api.GameState;
import net.runelite.client.game.WorldService;
import net.runelite.http.api.worlds.WorldResult;

/** Opens the native World Hopper and tells the user which friend's world to select. */
class FriendWorldHop
{
	private final Client client;
	private final WorldService worldService;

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

		client.openWorldHopper();
		message(friend.getName() + " is on World " + worldId + ". Select it in the World Hopper to continue.");
	}

	private void message(String text)
	{
		client.addChatMessage(ChatMessageType.GAMEMESSAGE, "", text, null);
	}
}
