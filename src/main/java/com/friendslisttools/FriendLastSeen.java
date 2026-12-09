package com.friendslisttools;

import java.awt.Dimension;
import java.awt.Graphics2D;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.Friend;
import net.runelite.api.FriendContainer;
import net.runelite.api.GameState;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.MenuEntry;
import net.runelite.api.widgets.Widget;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.RuneScapeProfileChanged;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.tooltip.Tooltip;
import net.runelite.client.ui.overlay.tooltip.TooltipManager;
import net.runelite.client.util.Text;

/** Tracks friend online observations in the active RuneScape profile and shows them on hover. */
public class FriendLastSeen extends Overlay
{
	private static final String CONFIG_GROUP = "friendsListToolsLastSeen";
	private static final String KEY_PREFIX = "seen_";
	static final long SAMPLE_INTERVAL_MS = 60_000L;
	static final long SCAN_INTERVAL_MS = 5_000L;

	private final Client client;
	private final ConfigManager configManager;
	private final TooltipManager tooltipManager;
	private Set<String> previouslyOnline = new HashSet<>();
	private Set<String> onlineNow = new HashSet<>();
	private final Map<String, Long> lastWrites = new HashMap<>();

	private String activeProfile;
	private long activeAccountHash;
	private long lastSampleTime;
	private long lastScanTime;
	private boolean running;

	@Inject
	public FriendLastSeen(Client client, ConfigManager configManager, TooltipManager tooltipManager)
	{
		this.client = client;
		this.configManager = configManager;
		this.tooltipManager = tooltipManager;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.ABOVE_WIDGETS);
	}

	public void start()
	{
		running = true;
		if (client.getGameState() == GameState.LOGGED_IN && client.getLocalPlayer() != null)
		{
			beginProfile(configManager.getRSProfileKey(), client.getAccountHash());
		}
	}

	public void stop()
	{
		running = false;
		activeProfile = null;
		previouslyOnline.clear();
		onlineNow.clear();
		lastWrites.clear();
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		if (event.getGameState() == GameState.LOGGED_IN)
		{
			beginProfile(configManager.getRSProfileKey(), client.getAccountHash());
		}
		else if (event.getGameState() == GameState.LOGIN_SCREEN || event.getGameState() == GameState.HOPPING)
		{
			activeProfile = null;
			previouslyOnline.clear();
			onlineNow.clear();
			lastWrites.clear();
		}
	}

	@Subscribe
	public void onRuneScapeProfileChanged(RuneScapeProfileChanged event)
	{
		if (event.getNewProfile() == null || client.getGameState() != GameState.LOGGED_IN || client.getLocalPlayer() == null)
		{
			activeProfile = null;
			previouslyOnline.clear();
			onlineNow.clear();
			lastWrites.clear();
			return;
		}
		beginProfile(event.getNewProfile(), client.getAccountHash());
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		if (!running || client.getGameState() != GameState.LOGGED_IN || client.getLocalPlayer() == null)
		{
			return;
		}
		String profile = configManager.getRSProfileKey();
		if (profile == null)
		{
			return;
		}
		if (!profile.equals(activeProfile) || client.getAccountHash() != activeAccountHash)
		{
			beginProfile(profile, client.getAccountHash());
		}
		long now = System.currentTimeMillis();
		if (now - lastScanTime < SCAN_INTERVAL_MS)
		{
			return;
		}
		FriendContainer friends = client.getFriendContainer();
		if (friends == null)
		{
			return;
		}
		sample(friends, now);
	}

	void sample(FriendContainer friends, long now)
	{
		long previousScan = lastScanTime;
		lastScanTime = now;
		boolean periodicSample = now - lastSampleTime >= SAMPLE_INTERVAL_MS;
		onlineNow.clear();
		for (Friend friend : friends.getMembers())
		{
			if (friend.getWorld() <= 0)
			{
				continue;
			}
			String name = normalized(friend.getName());
			if (name.isEmpty())
			{
				continue;
			}
			Long lastWrite = lastWrites.get(name);
			if (lastWrite == null || periodicSample && now - lastWrite >= SAMPLE_INTERVAL_MS)
			{
				configManager.setRSProfileConfiguration(CONFIG_GROUP, keyForName(name), now);
				lastWrites.put(name, now);
			}
			onlineNow.add(name);
		}
		for (String name : previouslyOnline)
		{
			if (!onlineNow.contains(name))
			{
				Friend friend = friends.findByName(name);
				if (friend != null && friend.getWorld() <= 0)
				{
					configManager.setRSProfileConfiguration(CONFIG_GROUP, keyForName(name), previousScan);
				}
				lastWrites.remove(name);
			}
		}
		Set<String> oldSample = previouslyOnline;
		previouslyOnline = onlineNow;
		onlineNow = oldSample;
		if (periodicSample)
		{
			lastSampleTime = now;
		}
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		if (!running || client.isMenuOpen())
		{
			return null;
		}
		Friend friend = getHoveredFriend();
		if (friend == null || !hasCurrentProfile())
		{
			return null;
		}
		boolean online = friend.getWorld() > 0;
		long timestamp = 0;
		if (!online)
		{
			String stored = configManager.getRSProfileConfiguration(CONFIG_GROUP,
				keyForName(normalized(friend.getName())));
			if (stored == null && friend.getPrevName() != null)
			{
				String previousName = normalized(friend.getPrevName());
				if (!previousName.isEmpty())
				{
					stored = configManager.getRSProfileConfiguration(CONFIG_GROUP, keyForName(previousName));
				}
			}
			timestamp = parseTimestamp(stored);
		}
		tooltipManager.add(new Tooltip(tooltipText(online, timestamp, online ? 0 : System.currentTimeMillis())));
		return null;
	}

	private Friend getHoveredFriend()
	{
		Widget list = client.getWidget(InterfaceID.Friends.LIST);
		if (list == null || list.isHidden())
		{
			return null;
		}
		for (MenuEntry entry : client.getMenuEntries())
		{
			Friend friend = FriendListRow.fromMessageOption(client, entry);
			if (friend != null)
			{
				return friend;
			}
		}
		return null;
	}

	private void beginProfile(String profile, long accountHash)
	{
		if (profile != null && profile.equals(activeProfile) && accountHash == activeAccountHash)
		{
			return;
		}
		activeProfile = profile;
		activeAccountHash = accountHash;
		lastSampleTime = 0;
		lastScanTime = 0;
		previouslyOnline.clear();
		onlineNow.clear();
		lastWrites.clear();
	}

	private boolean hasCurrentProfile()
	{
		if (client.getGameState() != GameState.LOGGED_IN || client.getLocalPlayer() == null || activeProfile == null)
		{
			return false;
		}
		if (client.getAccountHash() != activeAccountHash || !activeProfile.equals(configManager.getRSProfileKey()))
		{
			activeProfile = null;
			previouslyOnline.clear();
			onlineNow.clear();
			lastWrites.clear();
			return false;
		}
		return true;
	}

	static String formatLastSeen(long timestamp, long now)
	{
		long seconds = Math.max(0, (now - timestamp) / 1000);
		if (seconds < 60)
		{
			return "Last seen just now";
		}
		if (seconds < 3600)
		{
			return "Last seen " + seconds / 60 + " minute" + (seconds / 60 == 1 ? "" : "s") + " ago";
		}
		if (seconds < 86_400)
		{
			return "Last seen " + seconds / 3600 + " hour" + (seconds / 3600 == 1 ? "" : "s") + " ago";
		}
		return "Last seen " + seconds / 86_400 + " day" + (seconds / 86_400 == 1 ? "" : "s") + " ago";
	}

	static String tooltipText(boolean online, long timestamp, long now)
	{
		return online ? "Online now" : timestamp <= 0 ? "No observations yet" : formatLastSeen(timestamp, now);
	}

	private static long parseTimestamp(String value)
	{
		if (value == null)
		{
			return 0;
		}
		try
		{
			return Long.parseLong(value);
		}
		catch (NumberFormatException ex)
		{
			return 0;
		}
	}

	private static String normalized(String name)
	{
		return name == null ? "" : Text.toJagexName(name).toLowerCase(Locale.ROOT);
	}

	private static String keyForName(String name)
	{
		return KEY_PREFIX + name.replace(' ', '_');
	}
}
