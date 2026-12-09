package com.friendslisttools;

import java.util.EnumSet;
import net.runelite.api.Client;
import net.runelite.api.Friend;
import net.runelite.api.FriendContainer;
import net.runelite.api.GameState;
import net.runelite.api.World;
import net.runelite.api.WorldType;
import net.runelite.api.events.GameTick;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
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

		verify(fixture.client).hopToWorld(fixture.target);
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
		when(fixture.target.getTypes()).thenReturn(EnumSet.of(WorldType.PVP));

		fixture.plugin.hopToFriend("Alice Example");

		verify(fixture.client, never()).hopToWorld(any());
	}

	@Test
	public void missingWorldDoesNotHop()
	{
		Fixture fixture = new Fixture();
		when(fixture.client.getWorldList()).thenReturn(new World[]{fixture.current});

		fixture.plugin.hopToFriend("Alice Example");

		verify(fixture.client, never()).hopToWorld(any());
		verify(fixture.client).addChatMessage(any(), anyString(), anyString(), any());
	}

	private static class Fixture
	{
		private final Client client = mock(Client.class);
		private final FriendContainer friends = mock(FriendContainer.class);
		private final Friend friend = mock(Friend.class);
		private final World current = mock(World.class);
		private final World target = mock(World.class);
		private final Widget worldSwitcher = mock(Widget.class);
		private final FriendWorldHop plugin = new FriendWorldHop(client);

		private Fixture()
		{
			when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
			when(client.getWidget(InterfaceID.Worldswitcher.BUTTONS)).thenReturn(worldSwitcher);
			when(client.getFriendContainer()).thenReturn(friends);
			when(friends.findByName("Alice Example")).thenReturn(friend);
			when(friend.getName()).thenReturn("Alice Example");
			when(friend.getWorld()).thenReturn(302);
			when(client.getWorld()).thenReturn(301);
			when(client.getWorldList()).thenReturn(new World[]{current, target});
			when(current.getId()).thenReturn(301);
			when(target.getId()).thenReturn(302);
			when(current.getTypes()).thenReturn(EnumSet.noneOf(WorldType.class));
			when(target.getTypes()).thenReturn(EnumSet.noneOf(WorldType.class));
		}
	}
}
