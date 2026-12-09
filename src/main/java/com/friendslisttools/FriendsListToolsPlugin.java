package com.friendslisttools;

import com.google.inject.Provides;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.KeyCode;
import net.runelite.api.events.PostMenuSort;
import net.runelite.client.input.KeyManager;
import net.runelite.client.util.HotkeyListener;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.ProfileChanged;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.overlay.OverlayManager;

@PluginDescriptor(
    name = "Friends List Tools",
    description = "Search and group friends, see when they were online, and choose friend click actions",
    tags = {"friends", "search", "channel", "chat", "house", "poh"}
)
public class FriendsListToolsPlugin extends Plugin
{
    @Inject private FriendSearch search;
    @Inject private FriendChatJoin join;
    @Inject private FriendHouseVisit house;
    @Inject private FriendLastSeen lastSeen;
    @Inject private OverlayManager overlayManager;
    @Inject private EventBus eventBus;
    @Inject private ClientThread clientThread;
    @Inject private Client client;
    @Inject private FriendsListToolsConfig config;
    @Inject private FriendGroupMenu groupMenu;
    @Inject private KeyManager keyManager;
    @Inject private FriendWorldHop friendWorldHop;

    private volatile FriendsListToolsConfig.ClickAction leftClickAction = FriendsListToolsConfig.ClickAction.DEFAULT;
    private volatile FriendsListToolsConfig.ClickAction shiftClickAction = FriendsListToolsConfig.ClickAction.DEFAULT;

    private final HotkeyListener quickJoin1 = new HotkeyListener(() -> config.quickFriendsChat1Keybind())
    {
        @Override public void hotkeyPressed() { quickJoin(config.quickFriendsChat1Name()); }
    };
    private final HotkeyListener quickJoin2 = new HotkeyListener(() -> config.quickFriendsChat2Keybind())
    {
        @Override public void hotkeyPressed() { quickJoin(config.quickFriendsChat2Name()); }
    };
    private final HotkeyListener quickJoin3 = new HotkeyListener(() -> config.quickFriendsChat3Keybind())
    {
        @Override public void hotkeyPressed() { quickJoin(config.quickFriendsChat3Name()); }
    };

    private final HotkeyListener quickHop1 = new HotkeyListener(() -> config.quickHop1Keybind())
    {
        @Override public void hotkeyPressed() { quickHop(config.quickHop1Friend()); }
    };
    private final HotkeyListener quickHop2 = new HotkeyListener(() -> config.quickHop2Keybind())
    {
        @Override public void hotkeyPressed() { quickHop(config.quickHop2Friend()); }
    };
    private final HotkeyListener quickHop3 = new HotkeyListener(() -> config.quickHop3Keybind())
    {
        @Override public void hotkeyPressed() { quickHop(config.quickHop3Friend()); }
    };

    private void quickJoin(String owner)
    {
        if (config.enableFriendsChat() && owner != null && !owner.trim().isEmpty())
        {
            join.quickJoin(owner.trim());
        }
    }

    private void quickHop(String friendName)
    {
        if (friendName != null && !friendName.trim().isEmpty())
        {
            clientThread.invokeLater(() -> friendWorldHop.hopToFriend(friendName.trim()));
        }
    }

    @Provides
    FriendsListToolsConfig provideConfig(ConfigManager manager)
    {
        return manager.getConfig(FriendsListToolsConfig.class);
    }

    @Subscribe(priority = -1)
    public void onPostMenuSort(PostMenuSort event)
    {
        FriendsListToolsConfig.ClickAction left = leftClickAction;
        FriendsListToolsConfig.ClickAction shift = shiftClickAction;
        if (left == FriendsListToolsConfig.ClickAction.DEFAULT
            && shift == FriendsListToolsConfig.ClickAction.DEFAULT)
        {
            return;
        }

        FriendsListToolsConfig.ClickAction action = client.isKeyPressed(KeyCode.KC_SHIFT) ? shift : left;
        if (action != FriendsListToolsConfig.ClickAction.DEFAULT)
        {
            FriendListRow.prioritize(client.getMenu(), action);
        }
    }

    @Subscribe
    public void onConfigChanged(ConfigChanged event)
    {
        if (!"friendslisttools".equals(event.getGroup()))
        {
            return;
        }
        if ("enableSearch".equals(event.getKey()) || "enableGroups".equals(event.getKey()))
        {
            clientThread.invokeLater(this::refreshControls);
        }
        else if ("enablePohHost".equals(event.getKey()) || "enableFriendsChat".equals(event.getKey()))
        {
            boolean enableHost = config.enablePohHost();
            boolean enableChat = config.enableFriendsChat();
            refreshClickActions();
            clientThread.invokeLater(() -> setFriendActionsEnabled(enableHost, enableChat));
        }
        else if ("leftClick".equals(event.getKey()) || "shiftClick".equals(event.getKey()))
        {
            refreshClickActions();
        }
    }

    @Subscribe
    public void onProfileChanged(ProfileChanged event)
    {
        refreshClickActions();
        clientThread.invokeLater(this::refreshFeatures);
    }

    private void setFriendActionsEnabled(boolean enableHost, boolean enableChat)
    {
        house.setEnabled(enableHost);
        join.setEnabled(enableChat);
    }

    private void refreshFeatures()
    {
        setFriendActionsEnabled(config.enablePohHost(), config.enableFriendsChat());
        refreshControls();
    }

    private void refreshControls()
    {
        boolean enableGroups = config.enableGroups();
        groupMenu.setEnabled(enableGroups);
        search.setControlsEnabled(config.enableSearch(), enableGroups);
    }

    void refreshClickActions()
    {
        leftClickAction = enabledAction(config.leftClick());
        shiftClickAction = enabledAction(config.shiftClick());
    }

    private FriendsListToolsConfig.ClickAction enabledAction(FriendsListToolsConfig.ClickAction action)
    {
        if ((action == FriendsListToolsConfig.ClickAction.SET_POH_HOST && !config.enablePohHost())
            || (action == FriendsListToolsConfig.ClickAction.JOIN_FRIENDS_CHAT && !config.enableFriendsChat()))
        {
            return FriendsListToolsConfig.ClickAction.DEFAULT;
        }
        return action;
    }

    @Override
    protected void startUp()
    {
        refreshClickActions();
        eventBus.register(search);
        eventBus.register(groupMenu);
        eventBus.register(friendWorldHop);
        eventBus.register(join);
        eventBus.register(house);
        eventBus.register(lastSeen);
        keyManager.registerKeyListener(quickJoin1);
        keyManager.registerKeyListener(quickJoin2);
        keyManager.registerKeyListener(quickJoin3);
        keyManager.registerKeyListener(quickHop1);
        keyManager.registerKeyListener(quickHop2);
        keyManager.registerKeyListener(quickHop3);
        overlayManager.add(lastSeen);
        clientThread.invokeLater(() ->
        {
            refreshFeatures();
            search.start(groupMenu::openPicker);
            join.start();
            lastSeen.start();
        });
    }

    @Override
    protected void shutDown()
    {
        eventBus.unregister(join);
        eventBus.unregister(house);
        eventBus.unregister(lastSeen);
        keyManager.unregisterKeyListener(quickJoin1);
        keyManager.unregisterKeyListener(quickJoin2);
        keyManager.unregisterKeyListener(quickJoin3);
        keyManager.unregisterKeyListener(quickHop1);
        keyManager.unregisterKeyListener(quickHop2);
        keyManager.unregisterKeyListener(quickHop3);
        overlayManager.remove(lastSeen);
        eventBus.unregister(search);
        eventBus.unregister(groupMenu);
        eventBus.unregister(friendWorldHop);
        clientThread.invokeLater(() ->
        {
            join.stop();
            house.setEnabled(false);
            lastSeen.stop();
            search.stop();
            groupMenu.reset();
        });
    }
}
