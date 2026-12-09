package com.friendslisttools;

import java.util.EnumSet;
import net.runelite.api.Client;
import net.runelite.api.Friend;
import net.runelite.api.FriendContainer;
import net.runelite.api.GameState;
import net.runelite.api.World;
import net.runelite.api.events.GameTick;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.game.WorldService;
import net.runelite.http.api.worlds.WorldRegion;
import net.runelite.http.api.worlds.WorldResult;
import org.junit.Test;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class FriendWorldHopTest
{
	@Test
	public void hopsToTheFriendsCurrentWorld()
	{
		Fixture fixture = new Fixture();

		fixture.plugin.hopToFriend("Alice Example");
		verify(fixture.client, never()).hopToWorld(any());
		fixture.plugin.onGameTick(new GameTick());

		verify(fixture.client).hopToWorld(fixture.targetApiWorld);
	}

	@Test
	public void offlineFriendDoesNotHop()
	{
		Fixture fixture = new Fixture();
		when(fixture.friend.getWorld()).thenReturn(0);

		fixture.plugin.hopToFriend("Alice Example");

		verify(fixture.client, never()).hopToWorld(any());
	}

	@Test
	public void normalWorldDoesNotHopToPvpWorld()
	{
		Fixture fixture = new Fixture();
		fixture.target = net.runelite.http.api.worlds.World.builder()
			.id(302)
			.types(EnumSet.of(net.runelite.http.api.worlds.WorldType.PVP))
			.region(WorldRegion.UNITED_STATES_OF_AMERICA)
			.build();
		when(fixture.worldResult.findWorld(302)).thenReturn(fixture.target);

		fixture.plugin.hopToFriend("Alice Example");

		verify(fixture.client, never()).hopToWorld(any());
	}

	@Test
	public void missingWorldDoesNotHop()
	{
		Fixture fixture = new Fixture();
		when(fixture.worldResult.findWorld(302)).thenReturn(null);

		fixture.plugin.hopToFriend("Alice Example");

		verify(fixture.client, never()).hopToWorld(any());
		verify(fixture.client).addChatMessage(any(), anyString(), anyString(), any());
	}

	private static class Fixture
	{
		private final Client client = mock(Client.class);
		private final WorldService worldService = mock(WorldService.class);
		private final WorldResult worldResult = mock(WorldResult.class);
		private final FriendContainer friends = mock(FriendContainer.class);
		private final Friend friend = mock(Friend.class);
		private final net.runelite.http.api.worlds.World current = net.runelite.http.api.worlds.World.builder()
			.id(301)
			.types(EnumSet.noneOf(net.runelite.http.api.worlds.WorldType.class))
			.region(WorldRegion.UNITED_STATES_OF_AMERICA)
			.build();
		private net.runelite.http.api.worlds.World target = net.runelite.http.api.worlds.World.builder()
			.id(302)
			.types(EnumSet.noneOf(net.runelite.http.api.worlds.WorldType.class))
			.region(WorldRegion.UNITED_STATES_OF_AMERICA)
			.build();
		private final World targetApiWorld = mock(World.class);
		private final Widget worldSwitcher = mock(Widget.class);
		private final FriendWorldHop plugin = new FriendWorldHop(client, worldService);

		private Fixture()
		{
			when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
			when(client.getWidget(InterfaceID.Worldswitcher.BUTTONS)).thenReturn(worldSwitcher);
			when(client.getFriendContainer()).thenReturn(friends);
			when(friends.findByName("Alice Example")).thenReturn(friend);
			when(friend.getName()).thenReturn("Alice Example");
			when(friend.getWorld()).thenReturn(302);
			when(client.getWorld()).thenReturn(301);
			when(worldService.getWorlds()).thenReturn(worldResult);
			when(worldResult.findWorld(301)).thenReturn(current);
			when(worldResult.findWorld(302)).thenReturn(target);
			when(client.createWorld()).thenReturn(targetApiWorld);
		}
	}
}
