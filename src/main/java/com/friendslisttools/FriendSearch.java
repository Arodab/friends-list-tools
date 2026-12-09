package com.friendslisttools;

import java.util.Arrays;
import java.util.Locale;
import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.api.Client;
import net.runelite.api.FontID;
import net.runelite.api.Friend;
import net.runelite.api.FriendContainer;
import net.runelite.api.GameState;
import net.runelite.api.ScriptID;
import net.runelite.api.events.ClientTick;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.WidgetLoaded;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.JavaScriptCallback;
import net.runelite.api.widgets.Widget;
import net.runelite.api.widgets.WidgetPositionMode;
import net.runelite.api.widgets.WidgetSizeMode;
import net.runelite.api.widgets.WidgetTextAlignment;
import net.runelite.api.widgets.WidgetType;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.game.chatbox.ChatboxPanelManager;
import net.runelite.client.game.chatbox.ChatboxTextInput;
import net.runelite.client.util.Text;

@Singleton
class FriendSearch
{
	private static final int SEARCH_HEIGHT = 20;
	private static final int ROW_SPACE = SEARCH_HEIGHT + 2;
	private final Client client;
	private final ClientThread clientThread;
	private final ChatboxPanelManager panels;
	private final FriendGroups groups;
	private final FriendGroupSections sections = new FriendGroupSections();
	private boolean searchEnabled = true;
	private boolean groupsEnabled = true;
	private boolean groupingEnabled;

	private boolean running;
	private String query = "";
	private String group;
	private Widget button;
	private Widget groupsButton;
	private Widget divider;
	private Runnable openGroups;
	private Widget background;
	private Widget buttonParent;
	private Widget listBorder;
	private int originalBorderHeight;
	private Widget firstFilteredRow;
	private int sectionLayout;
	private ChatboxTextInput editor;

	@Inject
	FriendSearch(Client client, ClientThread clientThread, ChatboxPanelManager panels, FriendGroups groups)
	{
		this.client = client;
		this.clientThread = clientThread;
		this.panels = panels;
		this.groups = groups;
	}

	void start(Runnable openGroups)
	{
		this.openGroups = openGroups;
		running = true;
		groups.load();
		groupingEnabled = groups.groupingEnabled();
		installFooter();
	}

	void setControlsEnabled(boolean searchEnabled, boolean groupsEnabled)
	{
		if (this.searchEnabled == searchEnabled && this.groupsEnabled == groupsEnabled)
		{
			return;
		}
		this.searchEnabled = searchEnabled;
		this.groupsEnabled = groupsEnabled;
		if (!searchEnabled)
		{
			query = "";
			closeEditor();
		}
		if (!groupsEnabled)
		{
			group = null;
		}
		if (running)
		{
			removeFooter();
			createFooter();
			refreshFilter();
		}
	}

	void stop()
	{
		running = false;
		openGroups = null;
		closeEditor();
		boolean redraw = buttonParent != null || filtering();
		query = "";
		group = null;
		firstFilteredRow = null;
		sections.reset();
		removeFooter();
		if (redraw)
		{
			rebuildList();
		}
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		if (event.getGameState() == GameState.LOGIN_SCREEN)
		{
			closeEditor();
			query = "";
			group = null;
			firstFilteredRow = null;
			sectionLayout++;
			sections.reset();
			removeFooter();
		}
	}

	@Subscribe
	public void onWidgetLoaded(WidgetLoaded event)
	{
		if (event.getGroupId() == InterfaceID.FRIENDS)
		{
			clientThread.invokeLater(this::installFooter);
		}
	}

	@Subscribe
	public void onClientTick(ClientTick event)
	{
		if (!running || !filtering())
		{
			return;
		}
		Widget list = client.getWidget(InterfaceID.Friends.LIST);
		// The game recreates all three widgets per friend whenever it redraws or sorts.
		if (list != null && list.getChild(0) != firstFilteredRow)
		{
			filterRows(list);
		}
	}

	private void installFooter()
	{
		if (createFooter())
		{
			refreshFilter();
		}
	}

	private boolean createFooter()
	{
		if (!running || !searchEnabled && !groupsEnabled)
		{
			return false;
		}
		Widget root = client.getWidget(InterfaceID.Friends.UNIVERSE);
		if (root == null || root == buttonParent)
		{
			return false;
		}
		removeFooter();
		Widget border = client.getWidget(InterfaceID.Friends.BORDER);
		Widget footerButton = client.getWidget(InterfaceID.Friends.ADDFRIEND);
		if (border == null || footerButton == null)
		{
			return false;
		}
		listBorder = border;
		originalBorderHeight = border.getOriginalHeight();
		// BORDER uses minus-height sizing. Reserve one row above the bottom buttons.
		resizeBorder(originalBorderHeight + ROW_SPACE);
		int footerHeight = footerButton.getOriginalHeight() + footerButton.getOriginalY();
		buttonParent = root;
		background = root.createChild(-1, WidgetType.RECTANGLE);
		int rowBottom = footerHeight + 1;
		background.setSize(8, SEARCH_HEIGHT, WidgetSizeMode.MINUS, WidgetSizeMode.ABSOLUTE);
		background.setPos(0, rowBottom, WidgetPositionMode.ABSOLUTE_CENTER, WidgetPositionMode.ABSOLUTE_BOTTOM);
		background.setFilled(true);
		background.setTextColor(0x362e25);
		background.revalidate();
		boolean split = searchEnabled && groupsEnabled;
		if (split)
		{
			divider = root.createChild(-1, WidgetType.RECTANGLE);
			divider.setSize(1, SEARCH_HEIGHT - 8, WidgetSizeMode.ABSOLUTE, WidgetSizeMode.ABSOLUTE);
			divider.setPos(0, rowBottom + 4, WidgetPositionMode.ABSOLUTE_CENTER, WidgetPositionMode.ABSOLUTE_BOTTOM);
			divider.setFilled(true);
			divider.setTextColor(0x9c825b);
			divider.revalidate();
		}
		if (searchEnabled)
		{
			installSearchControl(root, rowBottom, split);
		}
		if (groupsEnabled)
		{
			installGroupsControl(root, rowBottom, split);
		}
		return true;
	}

	private void installSearchControl(Widget root, int rowBottom, boolean split)
	{
		Widget searchControl = footerButton(root, rowBottom, split, WidgetPositionMode.ABSOLUTE_LEFT, "Search");
		button = searchControl;
		searchControl.setOnOpListener((JavaScriptCallback) event ->
		{
			if (!activeControl(root, button, searchControl))
			{
				return;
			}
			if (event.getOp() == 2)
			{
				closeEditor();
				clientThread.invokeLater(() ->
				{
					if (activeControl(root, button, searchControl))
					{
						setQuery("");
					}
				});
			}
			else
			{
				openEditor();
			}
		});
	}

	private void installGroupsControl(Widget root, int rowBottom, boolean split)
	{
		Widget groupControl = footerButton(root, rowBottom, split, WidgetPositionMode.ABSOLUTE_RIGHT, "Groups");
		groupsButton = groupControl;
		groupControl.setAction(1, "Manage groups");
		groupControl.setOnOpListener((JavaScriptCallback) event ->
		{
			if (!activeControl(root, groupsButton, groupControl))
			{
				return;
			}
			if (event.getOp() == 2)
			{
				openGroups.run();
			}
			else
			{
				clientThread.invokeLater(() ->
				{
					if (activeControl(root, groupsButton, groupControl))
					{
						toggleGrouping();
					}
				});
			}
		});
	}

	private boolean activeControl(Widget root, Widget current, Widget source)
	{
		return running && current == source && client.getWidget(InterfaceID.Friends.UNIVERSE) == root;
	}

	private static Widget footerButton(Widget root, int bottom, boolean split, int splitAlignment, String action)
	{
		Widget widget = root.createChild(-1, WidgetType.TEXT);
		widget.setSize(split ? 8192 : 8, SEARCH_HEIGHT,
			split ? WidgetSizeMode.ABSOLUTE_16384THS : WidgetSizeMode.MINUS, WidgetSizeMode.ABSOLUTE);
		widget.setPos(0, bottom, split ? splitAlignment : WidgetPositionMode.ABSOLUTE_CENTER, WidgetPositionMode.ABSOLUTE_BOTTOM);
		widget.setFontId(FontID.BOLD_12);
		widget.setTextColor(0xffcf70);
		widget.setTextShadowed(true);
		widget.setXTextAlignment(WidgetTextAlignment.CENTER);
		widget.setYTextAlignment(WidgetTextAlignment.CENTER);
		widget.setName("Friends list");
		widget.setAction(0, action);
		widget.setHasListener(true);
		widget.revalidate();
		return widget;
	}

	private void updateFooterLabels()
	{
		if (button != null)
		{
			button.setText(footerLabel("Search", query));
			button.setAction(1, query.isEmpty() ? null : "Clear search");
		}
		if (groupsButton != null)
		{
			groupsButton.setText(footerLabel("Groups", group != null ? group : groupingEnabled ? "on" : "off"));
			groupsButton.setAction(0, groupingEnabled ? "Turn grouping off" : "Turn grouping on");
		}
	}

	private static String footerLabel(String action, String value)
	{
		if (value == null || value.isEmpty())
		{
			return action;
		}
		return action + ": " + Text.escapeJagex(value.length() > 5 ? value.substring(0, 4) + "…" : value);
	}

	private void resizeBorder(int height)
	{
		listBorder.setOriginalHeight(height);
		listBorder.revalidate();
		listBorder.revalidateScroll();
	}

	private void removeFooter()
	{
		removeChild(groupsButton);
		removeChild(button);
		removeChild(divider);
		removeChild(background);
		if (listBorder != null && listBorder.getOriginalHeight() == originalBorderHeight + ROW_SPACE)
		{
			resizeBorder(originalBorderHeight);
		}
		listBorder = null;
		button = null;
		groupsButton = null;
		divider = null;
		background = null;
		buttonParent = null;
	}

	private void removeChild(Widget child)
	{
		if (child != null && buttonParent.getChild(child.getIndex()) == child)
		{
			Widget[] children = buttonParent.getChildren();
			int index = child.getIndex();
			children[index] = null;
			// Preserve any siblings added by other plugins and their child indices.
			if (index == children.length - 1)
			{
				buttonParent.setChildren(Arrays.copyOf(children, index));
			}
		}
	}

	private void openEditor()
	{
		if (!running || !searchEnabled || editor != null)
		{
			return;
		}
		ChatboxTextInput input = panels.openTextInput("Search friends");
		editor = input;
		input.value(query)
			.onChanged(value -> clientThread.invokeLater(() ->
			{
				if (editor == input)
				{
					setQuery(value);
				}
			}))
			.onClose(() ->
			{
				if (editor == input)
				{
					editor = null;
				}
			})
			.build();
	}

	void closeEditor()
	{
		ChatboxTextInput input = editor;
		if (input != null)
		{
			editor = null;
			// Wait for any queued open, then close within the same ownership check.
			clientThread.invokeLater(() ->
			{
				if (panels.getCurrentInput() == input)
				{
					client.runScript(ScriptID.MESSAGE_LAYER_CLOSE, 0, 1, 0);
				}
			});
		}
	}

	void setQuery(String value)
	{
		String normalized = Text.toJagexName(value).toLowerCase(Locale.ROOT);
		if (!running || !searchEnabled || normalized.equals(query))
		{
			return;
		}
		query = normalized;
		refreshFilter();
	}

	String selectedGroup()
	{
		return group;
	}

	void selectGroup(String value)
	{
		if (!running || !groupsEnabled)
		{
			return;
		}
		if (value != null && !groupingEnabled)
		{
			groupingEnabled = true;
			groups.setGroupingEnabled(true);
		}
		group = value;
		refreshFilter();
	}

	private boolean filtering()
	{
		return !query.isEmpty() || groupsEnabled && (group != null || groupingEnabled && groups.hasGroups());
	}

	private void toggleGrouping()
	{
		groupingEnabled = !groupingEnabled;
		groups.setGroupingEnabled(groupingEnabled);
		selectGroup(null);
	}

	void resetGroupView()
	{
		sections.reset();
		if (running)
		{
			groupingEnabled = groups.groupingEnabled();
		}
		selectGroup(null);
	}

	private void refreshFilter()
	{
		firstFilteredRow = null;
		updateFooterLabels();
		// Rebuild before filtering so widening or clearing the query restores native rows.
		rebuildList();
		Widget list = client.getWidget(InterfaceID.Friends.LIST);
		if (filtering() && list != null)
		{
			filterRows(list);
		}
	}

	private void rebuildList()
	{
		sectionLayout++;
		sections.removeHeaders();
		if (client.getWidget(InterfaceID.Friends.LIST) != null)
		{
			client.runScript(ScriptID.FRIENDS_UPDATE, InterfaceID.Friends.LIST_CONTAINER,
				InterfaceID.Friends.SORT_NAME, InterfaceID.Friends.SORT_RECENT, InterfaceID.Friends.SORT_WORLD,
				InterfaceID.Friends.SORT_LEGACY, InterfaceID.Friends.LIST, InterfaceID.Friends.SCROLLBAR,
				InterfaceID.Friends.LOADING, InterfaceID.Friends.TOOLTIP);
		}
	}

	private void filterRows(Widget list)
	{
		int layout = ++sectionLayout;
		sections.removeHeaders();
		Widget[] children = list.getDynamicChildren();
		firstFilteredRow = list.getChild(0);
		FriendContainer friends = client.getFriendContainer();
		if (children.length == 0 || friends == null)
		{
			return;
		}

		int nextY;
		if (group == null && query.isEmpty() && groupsEnabled && groupingEnabled && groups.hasGroups())
		{
			nextY = sections.layout(list, children, friends, groups, name -> clientThread.invokeLater(() ->
			{
				if (running && groupsEnabled && layout == sectionLayout
					&& client.getWidget(InterfaceID.Friends.LIST) == list && list.getChild(0) == firstFilteredRow)
				{
					sections.toggle(name);
					refreshFilter();
				}
			}));
		}
		else
		{
			nextY = layoutMatches(children, friends);
		}

		int contentHeight = nextY == 0 ? 0 : nextY + 5;
		list.setScrollHeight(contentHeight > list.getHeight() ? contentHeight : 0);
		int scrollY = Math.min(list.getScrollY(), Math.max(0, contentHeight - list.getHeight()));
		client.runScript(ScriptID.UPDATE_SCROLLBAR, InterfaceID.Friends.SCROLLBAR, InterfaceID.Friends.LIST, scrollY);
		Widget status = client.getWidget(InterfaceID.Friends.LOADING);
		if (nextY == 0 && status != null)
		{
			status.setText("No matching friends");
			status.setHidden(false);
		}
	}

	private int layoutMatches(Widget[] children, FriendContainer friends)
	{
		int nextY = 0;
		// friend_update draws the name, rename icon and world at consecutive indices.
		for (int i = 0; i + 2 < children.length; i += 3)
		{
			Friend friend = rowFriend(children[i], friends);
			if (friend != null && (group == null || groups.contains(group, friend))
				&& (query.isEmpty() || matchesName(friend.getName(), query) || matchesName(friend.getPrevName(), query)))
			{
				nextY += moveRow(children, i, nextY);
			}
			else
			{
				hideRow(children, i);
			}
		}

		return nextY;
	}

	static Friend rowFriend(Widget row, FriendContainer friends)
	{
		String name = row.getName();
		if (name == null || name.isEmpty())
		{
			name = row.getText();
		}
		return name == null ? null : friends.findByName(Text.toJagexName(Text.removeTags(name)));
	}

	static int moveRow(Widget[] children, int i, int y)
	{
		int offset = y - children[i].getOriginalY();
		if (offset != 0)
		{
			for (int j = i; j < i + 3; j++)
			{
				Widget cell = children[j];
				cell.setOriginalY(cell.getOriginalY() + offset);
				cell.revalidate();
			}
		}
		return children[i].getOriginalHeight();
	}

	static void hideRow(Widget[] children, int i)
	{
		for (int j = i; j < i + 3; j++)
		{
			children[j].setHidden(true);
		}
	}

	private static boolean matchesName(String name, String query)
	{
		return name != null && Text.toJagexName(name).toLowerCase(Locale.ROOT).contains(query);
	}
}
