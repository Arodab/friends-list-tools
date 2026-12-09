package com.friendslisttools;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import javax.inject.Inject;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.Friend;
import net.runelite.api.FriendContainer;
import net.runelite.api.GameState;
import net.runelite.api.Menu;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import net.runelite.api.events.MenuOpened;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.RuneScapeProfileChanged;
import net.runelite.client.game.chatbox.ChatboxInput;
import net.runelite.client.game.chatbox.ChatboxPanelManager;
import net.runelite.client.game.chatbox.ChatboxTextInput;
import net.runelite.client.game.chatbox.ChatboxTextMenuInput;
import net.runelite.client.util.Text;

class FriendGroupMenu
{
	private static final int GROUPS_PER_PAGE = 2;
	private final Client client;
	private final ClientThread clientThread;
	private final ChatboxPanelManager panels;
	private final FriendGroups groups;
	private final FriendSearch search;
	private ChatboxInput ownedInput;
	private boolean enabled = true;

	@Inject
	FriendGroupMenu(Client client, ClientThread clientThread, ChatboxPanelManager panels, FriendGroups groups, FriendSearch search)
	{
		this.client = client;
		this.clientThread = clientThread;
		this.panels = panels;
		this.groups = groups;
		this.search = search;
	}

	@Subscribe
	public void onMenuOpened(MenuOpened event)
	{
		if (!enabled)
		{
			return;
		}
		for (MenuEntry entry : event.getMenuEntries())
		{
			Friend friend = FriendListRow.fromMessageOption(client, entry);
			if (friend == null)
			{
				continue;
			}
			groups.load();
			String profile = groups.profile();
			if (profile == null)
			{
				return;
			}
			Menu submenu = submenu("Friend groups", entry.getTarget());
			String name = friend.getName();
			if (groups.find("Alts") == null)
			{
				item(submenu, "Add to Alts", () -> setMember(profile, "Alts", name, true));
			}
			for (String group : groups.names())
			{
				boolean add = !groups.contains(group, friend);
				item(submenu, (add ? "Add to " : "Remove from ") + Text.escapeJagex(group),
					() -> setMember(profile, group, name, add));
			}
			item(submenu, "New group...", () -> openEditor(profile, group -> setMember(profile, group, name, true)));
			return;
		}
	}

	void openPicker()
	{
		if (!enabled || client.getGameState() != GameState.LOGGED_IN)
		{
			return;
		}
		groups.load();
		String profile = groups.profile();
		if (profile != null)
		{
			openPickerPage(profile, 0);
		}
	}

	private void openPickerPage(String profile, int requestedPage)
	{
		List<String> names = new ArrayList<>(groups.names());
		int lastPage = Math.max(0, (names.size() - 1) / GROUPS_PER_PAGE);
		int page = Math.min(requestedPage, lastPage);
		String title = lastPage == 0 ? "Friend groups" : "Friend groups (" + (page + 1) + "/" + (lastPage + 1) + ")";
		ChatboxTextMenuInput input = panels.openTextMenuInput(title);
		ownedInput = input;
		pickerOption(input, profile, "All friends", () -> search.selectGroup(null));
		int first = page * GROUPS_PER_PAGE;
		for (String group : names.subList(first, Math.min(first + GROUPS_PER_PAGE, names.size())))
		{
			pickerOption(input, profile, "Group: " + Text.escapeJagex(group), () -> search.selectGroup(groups.find(group)));
		}
		pickerOption(input, profile, "New group...", () -> openEditor(profile, group -> createGroup(profile, group)));
		if (lastPage > 0)
		{
			int nextPage = page == lastPage ? 0 : page + 1;
			pickerOption(input, profile, page == lastPage ? "First page" : "Next page",
				() -> openPickerPage(profile, nextPage));
		}
		input.build();
	}

	private void pickerOption(ChatboxTextMenuInput input, String profile, String label, Runnable action)
	{
		// The chatbox menu queues its close before invoking either a keyboard or mouse selection.
		input.option(label, () -> clientThread.invokeLater(() ->
		{
			if (ownedInput == input && panels.getCurrentInput() == null)
			{
				ownedInput = null;
				if (current(profile))
				{
					action.run();
				}
			}
		}));
	}

	private Menu submenu(String option, String target)
	{
		return client.getMenu().createMenuEntry(-2).setOption(option).setTarget(target)
			.setType(MenuAction.RUNELITE).createSubMenu();
	}

	private static void item(Menu menu, String label, Runnable action)
	{
		menu.createMenuEntry(0).setType(MenuAction.RUNELITE).setOption(label).onClick(e -> action.run());
	}

	private boolean current(String profile)
	{
		if (!enabled || client.getGameState() != GameState.LOGGED_IN || !profile.equals(groups.profile()))
		{
			return false;
		}
		groups.load();
		return profile.equals(groups.profile());
	}

	private void createGroup(String profile, String group)
	{
		if (current(profile))
		{
			String label = Text.escapeJagex(group);
			if (groups.create(group))
			{
				search.selectGroup(null);
				client.addChatMessage(ChatMessageType.GAMEMESSAGE, "", "Created friend group " + label + ".", null);
			}
			else if (profile.equals(groups.profile()) && groups.find(group) != null)
			{
				client.addChatMessage(ChatMessageType.GAMEMESSAGE, "", "Friend group " + label + " already exists.", null);
			}
		}
	}

	private void openEditor(String profile, Consumer<String> onDone)
	{
		if (!current(profile))
		{
			return;
		}
		ChatboxTextInput input = panels.openTextInput("Group name (1-20 characters)");
		ownedInput = input;
		input.addCharValidator(c -> c != '<' && c != '>')
			.onDone(value ->
			{
				String group = value.trim();
				if (!FriendGroups.validName(group))
				{
					return false;
				}
				clientThread.invokeLater(() ->
				{
					if (ownedInput == input && panels.getCurrentInput() == input)
					{
						ownedInput = null;
						onDone.accept(group);
					}
				});
				return true;
			})
			.onClose(() ->
			{
				if (ownedInput == input)
				{
					ownedInput = null;
				}
			}).build();
	}

	private void setMember(String profile, String group, String name, boolean add)
	{
		if (!current(profile))
		{
			return;
		}
		FriendContainer friends = client.getFriendContainer();
		Friend friend = friends == null ? null : friends.findByName(name);
		if (friend == null || !groups.setMember(group, friend, add))
		{
			return;
		}
		client.addChatMessage(ChatMessageType.GAMEMESSAGE, "", Text.escapeJagex(friend.getName())
			+ (add ? " added to " : " removed from ") + Text.escapeJagex(group) + ".", null);
		search.selectGroup(groups.find(search.selectedGroup()));
	}

	@Subscribe
	public void onRuneScapeProfileChanged(RuneScapeProfileChanged event)
	{
		clientThread.invokeLater(() ->
		{
			clearProfile();
			groups.load();
			search.resetGroupView();
		});
	}

	void reset()
	{
		clearProfile();
		search.resetGroupView();
	}

	private void clearProfile()
	{
		closeOwnedInput();
		groups.clear();
	}

	void setEnabled(boolean enabled)
	{
		this.enabled = enabled;
		if (!enabled)
		{
			closeOwnedInput();
		}
	}

	private void closeOwnedInput()
	{
		ChatboxInput input = ownedInput;
		ownedInput = null;
		if (input != null)
		{
			clientThread.invokeLater(() ->
			{
				if (panels.getCurrentInput() == input)
				{
					panels.close();
				}
			});
		}
	}
}
