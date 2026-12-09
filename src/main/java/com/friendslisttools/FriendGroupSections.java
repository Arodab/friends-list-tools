package com.friendslisttools;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import net.runelite.api.FontID;
import net.runelite.api.FriendContainer;
import net.runelite.api.widgets.JavaScriptCallback;
import net.runelite.api.widgets.Widget;
import net.runelite.api.widgets.WidgetSizeMode;
import net.runelite.api.widgets.WidgetTextAlignment;
import net.runelite.api.widgets.WidgetType;
import net.runelite.client.util.Text;

final class FriendGroupSections
{
	private static final int HEADER_HEIGHT = 15;
	private final Set<String> collapsed = new HashSet<>();
	private final List<Widget> headers = new ArrayList<>();
	private Widget parent;

	int layout(Widget list, Widget[] cells, FriendContainer friends, FriendGroups groups, Consumer<String> onToggle)
	{
		Map<String, List<Integer>> sections = new LinkedHashMap<>();
		for (String name : groups.names())
		{
			sections.put(name, new ArrayList<>());
		}
		sections.put(null, new ArrayList<>());
		for (int i = 0; i + 2 < cells.length; i += 3)
		{
			String group = groups.firstGroup(FriendSearch.rowFriend(cells[i], friends));
			sections.get(group).add(i);
		}
		parent = list;
		int y = 0;
		for (Map.Entry<String, List<Integer>> section : sections.entrySet())
		{
			String name = section.getKey();
			List<Integer> rows = section.getValue();
			if (name == null && rows.isEmpty())
			{
				continue;
			}
			boolean hidden = collapsed.contains(name);
			addHeader(name, y, hidden, onToggle);
			y += HEADER_HEIGHT;
			// The active in-game sort determines the original vertical order.
			rows.sort(Comparator.comparingInt(i -> cells[i].getOriginalY()));
			for (int index : rows)
			{
				if (hidden)
				{
					FriendSearch.hideRow(cells, index);
				}
				else
				{
					y += FriendSearch.moveRow(cells, index, y);
				}
			}
		}
		return y;
	}

	private void addHeader(String group, int y, boolean hidden, Consumer<String> onToggle)
	{
		String label = group == null ? "Ungrouped" : Text.escapeJagex(group);
		Widget header = parent.createChild(-1, WidgetType.TEXT);
		header.setSize(0, HEADER_HEIGHT, WidgetSizeMode.MINUS, WidgetSizeMode.ABSOLUTE);
		header.setOriginalY(y);
		header.setFontId(FontID.PLAIN_12);
		header.setTextColor(group == null ? 0xb0b0b0 : 0xffb750);
		header.setTextShadowed(true);
		header.setXTextAlignment(WidgetTextAlignment.CENTER);
		header.setYTextAlignment(WidgetTextAlignment.CENTER);
		header.setText((hidden ? "+ " : "- ") + label);
		header.setName(label);
		header.setAction(0, hidden ? "Expand" : "Collapse");
		header.setOnOpListener((JavaScriptCallback) e -> onToggle.accept(group));
		header.setHasListener(true);
		header.revalidate();
		headers.add(header);
	}

	void toggle(String name)
	{
		if (!collapsed.remove(name))
		{
			collapsed.add(name);
		}
	}

	void reset()
	{
		removeHeaders();
		collapsed.clear();
	}

	void removeHeaders()
	{
		if (parent == null)
		{
			return;
		}
		Widget[] children = parent.getChildren();
		if (children != null)
		{
			int end = children.length;
			for (int i = headers.size() - 1; i >= 0; i--)
			{
				Widget header = headers.get(i);
				int index = header.getIndex();
				if (index >= 0 && index < end && children[index] == header)
				{
					children[index] = null;
					if (index == end - 1)
					{
						end--;
					}
				}
			}
			if (end < children.length)
			{
				parent.setChildren(Arrays.copyOf(children, end));
			}
		}
		headers.clear();
		parent = null;
	}
}
