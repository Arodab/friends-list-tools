package com.friendslisttools;

import net.runelite.api.Client;
import net.runelite.api.FontID;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import net.runelite.api.widgets.WidgetPositionMode;
import net.runelite.api.widgets.WidgetSizeMode;
import net.runelite.api.widgets.WidgetTextAlignment;
import net.runelite.api.widgets.WidgetType;
import net.runelite.client.util.Text;

final class NameConfirmation
{
	private static final int CONFIRM_NAME_CLICK = 682; // meslayer_lastname_click

	private NameConfirmation() {}

	static void show(Client client, int mode, String action, String owner)
	{
		show(client, mode, action, owner, null);
	}

	static void show(Client client, int mode, String action, String owner, String alternate)
	{
		Widget layer = client.getWidget(InterfaceID.Chatbox.MES_LAYER);
		Widget prompt = client.getWidget(InterfaceID.Chatbox.MES_TEXT);
		if (layer == null || prompt == null)
		{
			return;
		}

		// Use the native "Last name" confirmation area even on a first-ever join.
		// The game receives the owner's name only when the player clicks the button.
		Widget button = layer.getChild(0);
		if (button == null)
		{
			button = layer.createChild(-1, WidgetType.TEXT);
		}
		boolean split = alternate != null && !alternate.equalsIgnoreCase(owner);
		style(button, mode, action, owner, split, false, prompt.getRelativeY());
		if (split)
		{
			style(layer.createChild(-1, WidgetType.TEXT), mode, action, alternate, true, true, prompt.getRelativeY());
		}
	}

	private static void style(Widget button, int mode, String action, String owner, boolean split, boolean right, int height)
	{
		button.setText(action + " " + Text.escapeJagex(owner));
		button.setFontId(FontID.PLAIN_12);
		button.setTextColor(0x0000ff);
		button.setXTextAlignment(WidgetTextAlignment.CENTER);
		button.setYTextAlignment(WidgetTextAlignment.CENTER);
		button.setSize(split ? 8192 : 0, height, split ? WidgetSizeMode.ABSOLUTE_16384THS : WidgetSizeMode.MINUS,
			WidgetSizeMode.ABSOLUTE);
		button.setPos(0, 0, right ? WidgetPositionMode.ABSOLUTE_RIGHT : WidgetPositionMode.ABSOLUTE_LEFT,
			WidgetPositionMode.ABSOLUTE_TOP);
		button.setOnClickListener(CONFIRM_NAME_CLICK, mode, owner);
		button.setHasListener(true);
		button.revalidate();
	}
}
