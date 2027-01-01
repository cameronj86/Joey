# Joey, a wallabag fork

A personal fork of [wallabag/android-app](https://github.com/wallabag/android-app), based on version 2.6.0. A joey is a baby wallaby. The app needs a [wallabag](https://www.wallabag.org) server or account.

The upstream app started to feel limited and dated. This fork is my attempt to make reading 'fresh' again while keeping the minimalist aesthetic of the original app, drawing inspiration from KOReader (simple gestures) and CalibreWebAutomated (stats). I'm not a DJ, so I don't take requests, and I'm not a maintainer so fork and build/maintain as you see fit or stick to [the original](https://github.com/wallabag/android-app).

## Get it

Download the APK from the [releases page](https://github.com/cameronj86/wallabag-android-app/releases). It installs next to the original app and has its own data, so you have to log in again.

## What's different from upstream

<table>
<tr>
<td width="50%" valign="top"><b>A home page like a streaming app</b><br>A large featured article on top, then rows to browse: Continue reading, New, and picks for the day.</td>
<td width="50%" valign="top"><b>The library, restyled</b><br>The same lists in a calmer layout: large thumbnails, serif titles, excerpts, and progress drawn under what you've started.</td>
</tr>
<tr>
<td width="50%" valign="top"><img src="/readme/fork/home.webp" alt="Home page with a large featured article and rows of thumbnails"></td>
<td width="50%" valign="top"><img src="/readme/fork/library.webp" alt="Library with a thumbnail and an excerpt for each article"></td>
</tr>
<tr>
<td width="50%" valign="top"><b>New gestures, in-article stats and more</b><br>Tap the sides to turn screens and swipe for another article. A quiet footer shows the time left and what you've read today.</td>
<td width="50%" valign="top"><b>Reading stats</b><br>All new: your week, month or year as books, streaks, a heat map, top sites, and what you save but skip.</td>
</tr>
<tr>
<td width="50%" valign="top"><img src="/readme/fork/article.webp" alt="An article with a picture on top and a footer with progress"></td>
<td width="50%" valign="top"><img src="/readme/fork/stats.webp" alt="Stats for a year with a shelf of books, bars per month and a heat map"></td>
</tr>
</table>

**Reworked themes, layouts, fonts and more**

<table>
<tr>
<td width="280" valign="top"><b>Themes</b><br>Eight for the day and eight for the night, with an optional accent color.</td>
<td width="280" valign="top"><b>Layout and fonts</b><br>Changes show on the spot. Ten fonts are included, and you can add your own.</td>
</tr>
<tr>
<td width="280" valign="top"><img src="/readme/fork/themes.webp" width="270" alt="Eight day themes, eight night themes and six accent colors"></td>
<td width="280" valign="top"><img src="/readme/fork/layout.webp" width="270" alt="Panel with font, size, spacing, margins and theme"></td>
</tr>
</table>

The stats and themes are shown with made-up articles. The others are from my tablet, trimmed a little; the articles and their pictures belong to their publishers.

**Also different**

- **Bulk edit:** long press to select several articles, then mark, favorite, tag or delete them. Quick picks select the ones older than 6 months, from the same site, or never opened.
- **Read articles in the order you read them:** the Read list is sorted by when an article was marked as read, not by when it was saved.
- **One kind of sync:** it sends your changes, gets new articles and removes the ones deleted on the server. Pulling down ends with a short line on what changed, or why it failed. A change that the server refuses is tried again later and doesn't hold back the rest. A full sync is now "Rebuild local library" in the settings.
- **Auto-delete:** read articles can be deleted after 7 to 180 days, on the server too. It's off by default. Favorites and articles with highlights stay.
- **Offline images** are on by default, and so are tap zones and swiping between articles.
- **Reading history** is kept on the device in its own database, so it survives deleted articles and rebuilds. It never goes to the wallabag server, and you can export it as JSON.
- **Shared stats:** choose a folder at the end of the stats page, and Joey keeps its history there as a file and counts the files of your other devices and of [FeedFlow](https://github.com/cameronj86/feed-flow). A switch shows Joey, FeedFlow or both. An article you read in both counts once, for the app where you finished it first. [How to set it up](#combining-stats-with-feedflow).
- **Links and saves:** the stats count how often you open a link from an article, and with a shared folder also how many articles you shared from FeedFlow with Joey. Both are compared with the articles you read since the app started counting them. The reading speed is a rough one: words that were on the screen long enough to be read, by the time spent in articles.

**Good to know**

- **Server on your local network:** from Android 17 on, the app needs the Nearby devices permission to reach it. The app asks for it. If you said no, turn it on in Android's settings under Apps > Joey > Permissions, or logging in and syncing fail.
- Without offline copies, thumbnails load from the address of the original image, so that site can see your IP address. Turning on `download_images_enabled` in wallabag's internal settings makes your server fetch them instead. It has to be able to write to `web/assets/images` for that, or deleting articles fails, and it answers changes more slowly.
- Stats start when you install this. Reading in a browser or another app isn't counted, apart from FeedFlow with a shared folder.
- The new texts are only in English.

## License

GNU GPLv3, like the original (see [LICENSE](LICENSE)). The app was created by Jonathan Gaulupeau and is developed by the [wallabag/android-app](https://github.com/wallabag/android-app) contributors. Some of the libraries have other licenses.

## Combining stats with FeedFlow

[My fork of FeedFlow](https://github.com/cameronj86/feed-flow) is an RSS reader for Android that keeps the same reading stats as Joey. The two can count each other's reading through a folder on your device. There is no account or server in between, and neither app opens a network connection for it.

Each app saves its reading history to that folder as a JSON file of its own, and only reads the files of the others. Nothing is merged on disk, so two apps never write to the same file.

**On one device**

1. In Joey, open the stats, scroll to the end and tap **Choose folder**. Make a new folder for it, such as `Documents/Reading`.
2. In FeedFlow, open **Reading stats** from the drawer, scroll to the end and choose the same folder.
3. Switch between Joey, FeedFlow and All at the top of the stats in either app.

That's all: both apps use the same local folder, so nothing has to be synced.

**On several devices**

Do the same on each device, then keep the folder the same on all of them with [Syncthing](https://syncthing.net) or something like it. Set it to send and receive everywhere, because every device adds its own files. Joey's switch then covers Joey on all your devices, and FeedFlow's covers FeedFlow on all of them. A device's reading shows up on the others once Syncthing has copied its files and you open the stats again.

**Good to know**

- An article you read in both apps counts once, for the app where you finished it first. The time and words count in both.
- The files list what you read and when, with titles and addresses. They aren't encrypted, so pick a folder that you don't share with anyone else.
- Only the stats are combined. Your articles, and what's read or unread, still sync through wallabag.
- **Stop sharing** leaves the file in the folder. If you reinstall an app, it starts a new file and the old one still counts, so keep it.
- A file you export by hand from Joey's settings counts too, if its name still starts with `joey`.
