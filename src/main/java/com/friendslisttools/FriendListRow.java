package com.friendslisttools;

import net.runelite.api.Client;
import net.runelite.api.Friend;
import net.runelite.api.FriendContainer;
import net.runelite.api.Menu;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import net.runelite.api.events.MenuEntryAdded;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.client.util.Text;

final class FriendListRow
{
	private FriendListRow() {}

	static void prioritize(Menu menu, FriendsListToolsConfig.ClickAction action)
	{
		MenuEntry[] entries = menu.getMenuEntries();
		if (entries.length == 0)
		{
			return;
		}
		int top = entries.length - 1;
		if (entries[top].getParam1() != InterfaceID.Friends.LIST && entries[top].getType() != MenuAction.RUNELITE)
		{
			return;
		}
		String target = entries[top].getTarget();
		// Plugin actions such as Hop-to only carry the target. Anchor them to the native friend row.
		MenuEntry row = null;
		for (MenuEntry entry : entries)
		{
			if (entry.getParam1() == InterfaceID.Friends.LIST && "Message".equals(entry.getOption())
				&& sameFriendTarget(entry.getTarget(), target))
			{
				row = entry;
				break;
			}
		}
		if (row == null)
		{
			return;
		}
		for (int i = top; i >= 0; i--)
		{
			MenuEntry entry = entries[i];
			if (!action.toString().equals(entry.getOption()) || !sameFriendTarget(target, entry.getTarget())
				|| (entry != row && entry.getType() != MenuAction.RUNELITE))
			{
				continue;
			}
			entry.setForceLeftClick(true);
			if (i != top)
			{
				System.arraycopy(entries, i + 1, entries, i, top - i);
				entries[top] = entry;
				menu.setMenuEntries(entries);
			}
			return;
		}
	}

	private static boolean sameFriendTarget(String a, String b)
	{
		// Other menu plugins may color the same friends-list target differently.
		return a != null && b != null && (a.equals(b) || Text.standardize(a).equals(Text.standardize(b)));
	}

	static Friend fromMessageOption(Client client, MenuEntryAdded event)
	{
		return fromMessageOption(client, event.getMenuEntry());
	}

	static Friend fromMessageOption(Client client, MenuEntry entry)
	{
		// Both online and offline rows have precisely one native Message option.
		if (entry.getParam1() != InterfaceID.Friends.LIST || !"Message".equals(entry.getOption()))
		{
			return null;
		}
		String name = Text.toJagexName(Text.removeTags(entry.getTarget()));
		FriendContainer friends = client.getFriendContainer();
		return friends == null ? null : friends.findByName(name);
	}
}
