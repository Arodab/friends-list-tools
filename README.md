# Friends List Tools

A RuneLite plugin for searching and grouping friends in the in-game Friends List, seeing when they were online, and choosing left-click and Shift-click actions.

## Set a POH host

Enable **Set POH host** in the plugin settings. Right-click a friend and choose **Set POH host**, then use the game's **Friend's house** portal option. The game portal menu stays unchanged. In the native name prompt, click **Visit** followed by the pinned name. Choose **Clear POH host** on the friend to remove the pin. The plugin remembers the pin per character.

## Last seen

Hover over a friend in the list or search results to see **Online now** or how long ago this character last saw them online. **No observations yet** means the plugin has no saved sighting. Observations start while you're logged in with the plugin enabled.

## Search

In **Friends List Tools** settings, **Enable search** and **Enable groups** control the two features independently. Both start enabled. Turning both off restores the space above **Add Friend** and **Del Friend**. You can turn groups back on to see your saved memberships.

Open the Friends List and click **Search** on the left side of the footer, above **Add Friend**. Type part of a current or previous display name. Matches appear in the list as you type. Online and offline friends are both included. Previous names are searchable while the game exposes them.

Press Enter to close the editor and keep the results. The search button shows the active query. To clear the name filter, right-click it and select **Clear search**, or erase the query in the editor.

## Friend groups

Left-click **Groups** above **Add Friend** and **Del Friend** to toggle between grouped and flat views. Grouping starts enabled and the toggle is saved in your RuneLite settings profile. Saved groups appear in creation order with **Ungrouped** at the bottom. Click a heading to collapse or expand it. Each section follows the in-game sort. A friend in several groups appears once under their earliest saved group.

Right-click **Groups → Manage groups** to open the picker. Choose **New group...**, enter a name and press Enter. Right-click a friend and choose **Friend groups → Add to** followed by the group name. The picker can also filter to any single group, including secondary memberships. Choose **All friends** to return to the overview. Groups are saved per RuneScape character. Removing the last member removes the group.

## Friend click actions

In **Friends List Tools** settings, choose **Left-click** and **Shift-click** independently. For example, set left-click to **Message** and Shift-click to **Join Friends Chat**. Both start on **Default**. Shortcuts also work on search results. If the selected action is missing for that friend, the usual click action applies. **Hop-to** uses the entry supplied by World Hopper. **Set POH host** also works on the already-pinned friend. To unpin that friend, right-click and choose **Clear POH host**.

## Join a Friends Chat

Enable **Join Friends Chat** in the plugin settings. Select it from a friend's menu or use a quick-join slot. Configure up to three owner names and shortcuts under **Quick Friends Chat**. A shortcut leaves your current Friends Chat using the game's Leave Chat action, waits for the game to confirm you're out, then opens the native join prompt with that slot's name. Click **Join** to confirm. Selecting **Join Friends Chat** from a friend's menu keeps the current chat and asks you to leave it first. The game handles channel availability and rank restrictions.

## Quick-hop to friends

Under **Quick Hop to Friend**, set up to three friend names and shortcuts. Each shortcut looks up the friend's current world when pressed, then uses the game's World Switcher. The friend must be online and their world must be visible. World Hopper's rule against hopping from a regular world directly to a PvP world is preserved.

## Run locally

With JDK 11, run `./gradlew build` to build and test the plugin, or `./gradlew run` to open the RuneLite development client with the plugin loaded. On Windows, use `.\gradlew.bat` in place of `./gradlew`.
