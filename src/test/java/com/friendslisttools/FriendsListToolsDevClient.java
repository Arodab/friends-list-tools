package com.friendslisttools;

import net.runelite.client.RuneLite;
import net.runelite.client.externalplugins.ExternalPluginManager;

public class FriendsListToolsDevClient
{
    public static void main(String[] args) throws Exception
    {
        ExternalPluginManager.loadBuiltin(FriendsListToolsPlugin.class);
        RuneLite.main(args);
    }
}
