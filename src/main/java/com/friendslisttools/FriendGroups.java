package com.friendslisttools;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.api.Friend;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.util.Text;

/** Profile-scoped groups, loaded outside the friend-list rendering path. */
@Singleton
class FriendGroups
{
	static final String CONFIG_GROUP = "friendsListToolsGroups";
	static final String CONFIG_KEY = "groups";
	static final String ENABLED_KEY = "groupingEnabled";
	private static final Gson GSON = new Gson();
	private final ConfigManager config;
	private String profile;
	private String cachedData;
	private Map<String, Set<String>> groups = Collections.emptyMap();
	private Map<String, GroupMatch> memberGroups = Collections.emptyMap();

	@Inject
	FriendGroups(ConfigManager config)
	{
		this.config = config;
	}

	void load()
	{
		String current = config.getRSProfileKey();
		if (current == null)
		{
			clear();
			return;
		}
		String data = config.getRSProfileConfiguration(CONFIG_GROUP, CONFIG_KEY);
		if (!current.equals(config.getRSProfileKey()))
		{
			clear();
			return;
		}
		if (!current.equals(profile) || !Objects.equals(data, cachedData))
		{
			groups = decode(data);
			indexMembers();
			profile = current;
			cachedData = data;
		}
	}

	void clear()
	{
		profile = null;
		cachedData = null;
		groups = Collections.emptyMap();
		memberGroups = Collections.emptyMap();
	}

	String profile()
	{
		return profile;
	}

	Collection<String> names()
	{
		return Collections.unmodifiableSet(groups.keySet());
	}

	boolean hasGroups()
	{
		return !groups.isEmpty();
	}

	boolean groupingEnabled()
	{
		Boolean enabled = config.getConfiguration(CONFIG_GROUP, ENABLED_KEY, Boolean.class);
		return enabled == null || enabled;
	}

	void setGroupingEnabled(boolean enabled)
	{
		config.setConfiguration(CONFIG_GROUP, ENABLED_KEY, enabled);
	}

	String firstGroup(Friend friend)
	{
		if (friend == null)
		{
			return null;
		}
		GroupMatch current = memberGroups.get(normalized(friend.getName()));
		GroupMatch previous = memberGroups.get(normalized(friend.getPrevName()));
		if (current == null)
		{
			return previous == null ? null : previous.name;
		}
		return previous != null && previous.order < current.order ? previous.name : current.name;
	}

	private void indexMembers()
	{
		Map<String, GroupMatch> index = new HashMap<>();
		int order = 0;
		for (Map.Entry<String, Set<String>> group : groups.entrySet())
		{
			GroupMatch match = new GroupMatch(group.getKey(), order++);
			for (String member : group.getValue())
			{
				index.putIfAbsent(member, match);
			}
		}
		memberGroups = index;
	}

	private static final class GroupMatch
	{
		private final String name;
		private final int order;

		private GroupMatch(String name, int order)
		{
			this.name = name;
			this.order = order;
		}
	}

	String find(String group)
	{
		if (group == null)
		{
			return null;
		}
		String candidate = group.trim();
		if (groups.containsKey(candidate))
		{
			return candidate;
		}
		for (String name : groups.keySet())
		{
			if (name.equalsIgnoreCase(candidate))
			{
				return name;
			}
		}
		return null;
	}

	boolean contains(String group, Friend friend)
	{
		String name = find(group);
		if (name == null || friend == null)
		{
			return false;
		}
		Set<String> members = groups.get(name);
		String current = normalized(friend.getName());
		return members.contains(current) || (friend.getPrevName() != null && members.contains(normalized(friend.getPrevName())));
	}

	/** Creates and saves an empty group in the current profile. */
	boolean create(String name)
	{
		if (!validName(name) || profile == null || !profile.equals(config.getRSProfileKey()))
		{
			return false;
		}
		String expectedProfile = profile;
		load();
		if (!expectedProfile.equals(profile) || find(name) != null)
		{
			return false;
		}
		Map<String, Set<String>> updated = new LinkedHashMap<>(groups);
		updated.put(name.trim(), new LinkedHashSet<>());
		return save(expectedProfile, updated);
	}

	/** Returns true when the requested membership change was saved. */
	boolean setMember(String group, Friend friend, boolean add)
	{
		if (!validName(group) || friend == null || profile == null || !profile.equals(config.getRSProfileKey()))
		{
			return false;
		}
		String current = normalized(friend.getName());
		String previous = normalized(friend.getPrevName());
		if (current.isEmpty())
		{
			return false;
		}
		String expectedProfile = profile;
		load(); // Merge edits made to this profile since the cache was loaded.
		if (!expectedProfile.equals(profile))
		{
			return false;
		}
		if (contains(group, friend) == add)
		{
			return false;
		}
		Map<String, Set<String>> updated = new LinkedHashMap<>(groups);
		String label = find(group);
		if (label == null)
		{
			label = group.trim();
		}
		Set<String> members = new LinkedHashSet<>(updated.getOrDefault(label, Collections.emptySet()));
		updated.put(label, members);
		if (!add)
		{
			members.remove(current);
			members.remove(previous);
			if (members.isEmpty())
			{
				updated.remove(label);
			}
		}
		else
		{
			members.add(current);
		}
		return save(expectedProfile, updated);
	}

	private boolean save(String expectedProfile, Map<String, Set<String>> updated)
	{
		if (!expectedProfile.equals(config.getRSProfileKey()))
		{
			clear();
			return false;
		}
		if (updated.isEmpty())
		{
			config.unsetRSProfileConfiguration(CONFIG_GROUP, CONFIG_KEY);
			cachedData = null;
		}
		else
		{
			String data = GSON.toJson(updated);
			config.setRSProfileConfiguration(CONFIG_GROUP, CONFIG_KEY, data);
			cachedData = data;
		}
		groups = updated;
		indexMembers();
		return true;
	}

	static boolean validName(String name)
	{
		if (name == null || name.trim().isEmpty() || name.trim().length() > 20)
		{
			return false;
		}
		for (int i = 0; i < name.length(); i++)
		{
			char c = name.charAt(i);
			if (Character.isISOControl(c) || c == '<' || c == '>')
			{
				return false;
			}
		}
		return true;
	}

	private static String normalized(String name)
	{
		return name == null ? "" : Text.toJagexName(name).trim().toLowerCase(Locale.ROOT);
	}

	private static Map<String, Set<String>> decode(String data)
	{
		Map<String, Set<String>> result = new LinkedHashMap<>();
		if (data == null || data.isEmpty())
		{
			return Collections.emptyMap();
		}
		try
		{
			JsonElement root = new JsonParser().parse(data);
			if (!root.isJsonObject())
			{
				return Collections.emptyMap();
			}
			JsonObject object = root.getAsJsonObject();
			for (Map.Entry<String, JsonElement> entry : object.entrySet())
			{
				if (!validName(entry.getKey()) || !entry.getValue().isJsonArray())
				{
					continue;
				}
				String label = entry.getKey().trim();
				for (String existing : result.keySet())
				{
					if (existing.equalsIgnoreCase(label))
					{
						label = existing;
						break;
					}
				}
				Set<String> members = result.computeIfAbsent(label, ignored -> new LinkedHashSet<>());
				for (JsonElement element : entry.getValue().getAsJsonArray())
				{
					if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString())
					{
						String member = normalized(element.getAsString());
						if (!member.isEmpty())
						{
							members.add(member);
						}
					}
				}
			}
		}
		catch (RuntimeException ex)
		{
			return Collections.emptyMap();
		}
		return result;
	}

}
