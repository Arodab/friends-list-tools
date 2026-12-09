package com.friendslisttools;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;
import net.runelite.client.config.Keybind;

@ConfigGroup("friendslisttools")
public interface FriendsListToolsConfig extends Config
{
	String QUICK_FRIENDS_CHAT_SECTION = "quickFriendsChat";

	@ConfigSection(name = "Quick Friends Chat", description = "Configure three Friends Chat quick-join slots.", position = 6)
	String quickFriendsChatSection = QUICK_FRIENDS_CHAT_SECTION;

	enum ClickAction
	{
		DEFAULT("Default"),
		MESSAGE("Message"),
		JOIN_FRIENDS_CHAT("Join Friends Chat"),
		SET_POH_HOST("Set POH host"),
		HOP_TO("Hop-to");

		private final String option;

		ClickAction(String option)
		{
			this.option = option;
		}

		@Override
		public String toString()
		{
			return option;
		}
	}

	@ConfigItem(position = 0, keyName = "leftClick", name = "Left-click",
		description = "Action to use when left-clicking a friend. Default keeps the usual menu action.")
	default ClickAction leftClick()
	{
		return ClickAction.DEFAULT;
	}

	@ConfigItem(position = 1, keyName = "shiftClick", name = "Shift-click",
		description = "Action to use when Shift-clicking a friend. Default keeps the usual menu action.")
	default ClickAction shiftClick()
	{
		return ClickAction.DEFAULT;
	}

	@ConfigItem(position = 2, keyName = "enableSearch", name = "Enable search",
		description = "Show the Search button and allow filtering friends by name.")
	default boolean enableSearch()
	{
		return true;
	}

	@ConfigItem(position = 3, keyName = "enableGroups", name = "Enable groups",
		description = "Show group controls and let you group friends in the list.")
	default boolean enableGroups()
	{
		return true;
	}

	@ConfigItem(position = 4, keyName = "enablePohHost", name = "Set POH host",
		description = "Choose a host from your friends list and offer that name in the house entry prompt.")
	default boolean enablePohHost()
	{
		return true;
	}

	@ConfigItem(position = 5, keyName = "enableFriendsChat", name = "Join Friends Chat",
		description = "Offer Join Friends Chat when clicking a friend.")
	default boolean enableFriendsChat()
	{
		return true;
	}

	@ConfigItem(position = 0, keyName = "quickFriendsChat1Name", name = "Quick join 1 name",
		description = "Friends Chat owner's name for quick join slot 1.", section = QUICK_FRIENDS_CHAT_SECTION)
	default String quickFriendsChat1Name()
	{
		return "";
	}

	@ConfigItem(position = 1, keyName = "quickFriendsChat1Keybind", name = "Quick join 1 shortcut",
		description = "Opens the join prompt for slot 1 and leaves your current Friends Chat first.", section = QUICK_FRIENDS_CHAT_SECTION)
	default Keybind quickFriendsChat1Keybind()
	{
		return Keybind.NOT_SET;
	}

	@ConfigItem(position = 2, keyName = "quickFriendsChat2Name", name = "Quick join 2 name",
		description = "Friends Chat owner's name for quick join slot 2.", section = QUICK_FRIENDS_CHAT_SECTION)
	default String quickFriendsChat2Name()
	{
		return "";
	}

	@ConfigItem(position = 3, keyName = "quickFriendsChat2Keybind", name = "Quick join 2 shortcut",
		description = "Opens the join prompt for slot 2 and leaves your current Friends Chat first.", section = QUICK_FRIENDS_CHAT_SECTION)
	default Keybind quickFriendsChat2Keybind()
	{
		return Keybind.NOT_SET;
	}

	@ConfigItem(position = 4, keyName = "quickFriendsChat3Name", name = "Quick join 3 name",
		description = "Friends Chat owner's name for quick join slot 3.", section = QUICK_FRIENDS_CHAT_SECTION)
	default String quickFriendsChat3Name()
	{
		return "";
	}

	@ConfigItem(position = 5, keyName = "quickFriendsChat3Keybind", name = "Quick join 3 shortcut",
		description = "Opens the join prompt for slot 3 and leaves your current Friends Chat first.", section = QUICK_FRIENDS_CHAT_SECTION)
	default Keybind quickFriendsChat3Keybind()
	{
		return Keybind.NOT_SET;
	}
}
