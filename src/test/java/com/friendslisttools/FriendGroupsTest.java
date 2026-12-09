package com.friendslisttools;

import java.util.HashMap;
import java.util.Map;
import com.google.gson.Gson;
import net.runelite.api.Friend;
import net.runelite.client.config.ConfigManager;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

public class FriendGroupsTest
{
	@Test
	public void groupingPreferenceDefaultsOnAndPersistsAcrossCharacters()
	{
		Fixture f = new Fixture();
		assertTrue(f.groups.groupingEnabled());
		f.groups.setGroupingEnabled(false);
		assertFalse(f.groups.groupingEnabled());
		f.profile = "two";
		assertFalse(new FriendGroups(f.config, new Gson()).groupingEnabled());
		f.groups.setGroupingEnabled(true);
		assertTrue(f.groups.groupingEnabled());
	}

	@Test
	public void firstGroupUsesSavedOrderAcrossCurrentAndPreviousNames()
	{
		Fixture f = new Fixture();
		f.data.put("one", "{\"Early\":[\"Old_Name\"],\"Later\":[\"New Name\",\"old name\"]}");
		f.groups.load();
		assertTrue(f.groups.hasGroups());
		assertEquals("Early", f.groups.firstGroup(friend("NEW_NAME", "old name")));
		assertEquals("Later", f.groups.firstGroup(friend("New Name", null)));
		assertNull(f.groups.firstGroup(friend("Unknown", null)));
		assertNull(f.groups.firstGroup(null));
	}

	@Test
	public void firstGroupIndexTracksWritesReloadsAndClears()
	{
		Fixture f = new Fixture();
		Friend alice = friend("Alice", null);
		f.groups.load();
		assertFalse(f.groups.hasGroups());
		assertTrue(f.groups.create("Empty"));
		assertTrue(f.groups.hasGroups());
		assertNull(f.groups.firstGroup(alice));
		assertTrue(f.groups.setMember("Empty", alice, true));
		assertEquals("Empty", f.groups.firstGroup(alice));
		assertTrue(f.groups.setMember("Empty", alice, false));
		assertFalse(f.groups.hasGroups());
		assertNull(f.groups.firstGroup(alice));
		f.data.put("one", "{\"Reloaded\":[\"alice\"]}");
		f.groups.load();
		assertEquals("Reloaded", f.groups.firstGroup(alice));
		f.profile = "two";
		f.groups.load();
		assertFalse(f.groups.hasGroups());
		assertNull(f.groups.firstGroup(alice));
		f.profile = null;
		f.groups.load();
		assertFalse(f.groups.hasGroups());
	}

	@Test
	public void createsEmptyGroupsAndReloadsThem()
	{
		Fixture f = new Fixture();
		assertFalse(f.groups.create("Before load"));
		f.groups.load();
		assertFalse(f.groups.create(" "));
		assertFalse(f.groups.create("<invalid>"));
		assertTrue(f.groups.create(" Raid team "));
		assertFalse(f.groups.create("raid TEAM"));
		FriendGroups reloaded = new FriendGroups(f.config, new Gson());
		reloaded.load();
		assertEquals("Raid team", reloaded.find("raid team"));
		assertTrue(reloaded.setMember("Raid team", friend("Alice", null), true));
		assertTrue(reloaded.contains("Raid team", friend("Alice", null)));
	}

	@Test
	public void createRefreshesStaleDataAndChecksProfile()
	{
		Fixture f = new Fixture();
		f.groups.load();
		FriendGroups other = new FriendGroups(f.config, new Gson());
		other.load();
		assertTrue(other.create("First"));
		assertFalse(f.groups.create("first"));
		assertTrue(f.groups.create("Second"));
		assertEquals(2, f.groups.names().size());
		f.profile = "two";
		assertFalse(f.groups.create("Wrong profile"));
		assertFalse(f.data.containsKey("two"));
	}

	@Test
	public void persistsRenamesAndRemovesEmptyGroups()
	{
		Fixture f = new Fixture();
		Friend alice = friend("Alice Example", null);
		f.groups.load();
		assertTrue(f.groups.setMember("Raid team", alice, true));
		assertFalse(f.groups.setMember("Raid team", alice, true));
		Friend renamed = friend("New Name", "alice_example");
		assertTrue(f.groups.contains("RAID TEAM", renamed));
		FriendGroups reloaded = new FriendGroups(f.config, new Gson());
		reloaded.load();
		assertEquals("Raid team", reloaded.find("raid team"));
		assertTrue(reloaded.setMember("raid team", renamed, false));
		assertTrue(reloaded.names().isEmpty());
		assertFalse(f.data.containsKey("one"));
	}

	@Test
	public void isolatesProfilesAndRejectsWritesAfterSwitch()
	{
		Fixture f = new Fixture();
		Friend alice = friend("Alice", null);
		f.groups.load();
		assertTrue(f.groups.setMember("Friends", alice, true));
		f.profile = "two";
		assertFalse(f.groups.setMember("Friends", alice, true));
		f.groups.load();
		assertFalse(f.groups.contains("Friends", alice));
		assertTrue(f.groups.setMember("Other", alice, true));
		f.profile = "one";
		f.groups.load();
		assertTrue(f.groups.contains("Friends", alice));
		assertNull(f.groups.find("Other"));
		f.profile = null;
		f.groups.load();
		assertNull(f.groups.profile());
		assertTrue(f.groups.names().isEmpty());
	}

	@Test
	public void refreshesBeforeMutationAndProvidesReadOnlyNames()
	{
		Fixture f = new Fixture();
		f.groups.load();
		FriendGroups other = new FriendGroups(f.config, new Gson());
		other.load();
		assertTrue(other.setMember("First", friend("Alice", null), true));
		assertTrue(f.groups.setMember("Second", friend("Bob", null), true));
		assertEquals(2, f.groups.names().size());
		try
		{
			f.groups.names().clear();
			fail("names must be read-only");
		}
		catch (UnsupportedOperationException expected)
		{
			// expected
		}
	}

	@Test
	public void rejectsInvalidNamesAndHandlesInvalidStorage()
	{
		Fixture f = new Fixture();
		f.data.put("one", "not json");
		f.groups.load();
		assertTrue(f.groups.names().isEmpty());
		assertFalse(FriendGroups.validName("<col=red>"));
		assertFalse(FriendGroups.validName("a\nb"));
		assertFalse(FriendGroups.validName("123456789012345678901"));
		assertFalse(f.groups.setMember(" ", friend("Alice", null), true));
		assertFalse(f.groups.setMember("Valid", friend(null, null), true));
	}

	private static Friend friend(String name, String previous)
	{
		Friend friend = mock(Friend.class);
		when(friend.getName()).thenReturn(name);
		when(friend.getPrevName()).thenReturn(previous);
		return friend;
	}

	private static final class Fixture
	{
		String profile = "one";
		Boolean groupingEnabled;
		final Map<String, String> data = new HashMap<>();
		final ConfigManager config = mock(ConfigManager.class);
		final FriendGroups groups = new FriendGroups(config, new Gson());

		Fixture()
		{
			when(config.getConfiguration(FriendGroups.CONFIG_GROUP, FriendGroups.ENABLED_KEY, Boolean.class))
				.thenAnswer(invocation -> groupingEnabled);
			doAnswer(invocation -> { groupingEnabled = invocation.getArgument(2); return null; })
				.when(config).setConfiguration(eq(FriendGroups.CONFIG_GROUP), eq(FriendGroups.ENABLED_KEY), anyBoolean());
			when(config.getRSProfileKey()).thenAnswer(invocation -> profile);
			when(config.getRSProfileConfiguration(FriendGroups.CONFIG_GROUP, FriendGroups.CONFIG_KEY))
				.thenAnswer(invocation -> data.get(profile));
			doAnswer(invocation -> { data.put(profile, invocation.getArgument(2).toString()); return null; })
				.when(config).setRSProfileConfiguration(eq(FriendGroups.CONFIG_GROUP), eq(FriendGroups.CONFIG_KEY), any());
			doAnswer(invocation -> { data.remove(profile); return null; })
				.when(config).unsetRSProfileConfiguration(FriendGroups.CONFIG_GROUP, FriendGroups.CONFIG_KEY);
		}
	}
}
