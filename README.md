# wallabag for Android, a personal fork

This is a fork of [wallabag/android-app](https://github.com/wallabag/android-app) with a new look: the same app underneath, made nicer to read in. It also adds gestures inspired by KOReader, and reading stats. It's based on version 2.6.0. The [original README](#original-readme) is below.

> [!NOTE]
> I made this for myself and share it as something to build on. There is no support, and I may not follow upstream. For the maintained app, use the original.

## Get it

Download the APK from the [releases page](https://github.com/cameronj86/wallabag-android-app/releases), or add this repository to [Obtainium](https://github.com/ImranR98/Obtainium) to get updates. It installs next to the original app and has its own data, so you have to log in again.

## What's different from upstream

<table>
<tr>
<td width="50%" valign="top"><img src="/readme/fork/home.webp" alt="Home page with a large featured article and rows of thumbnails"><br><b>A home page like a streaming app</b><br>A large featured article on top, then rows to browse: Continue reading, New, and picks for the day.</td>
<td width="50%" valign="top"><img src="/readme/fork/library.webp" alt="Library with a thumbnail and an excerpt for each article"><br><b>The library, restyled</b><br>The same lists in a calmer layout: large thumbnails, serif titles, excerpts, and progress drawn under what you've started.</td>
</tr>
<tr>
<td width="50%" valign="top"><img src="/readme/fork/article.webp" alt="An article with a picture on top and a footer with progress"><br><b>New gestures, in-article stats and more</b><br>Tap the sides to turn screens and swipe for another article. A quiet footer shows the time left and what you've read today.</td>
<td width="50%" valign="top"><img src="/readme/fork/stats.webp" alt="Stats for a year with a shelf of books, bars per month and a heat map"><br><b>Reading stats</b><br>All new: your week, month or year as books, streaks, a heat map, top sites, and what you save but skip.</td>
</tr>
</table>

**Reworked themes, layouts, fonts and more**

<table>
<tr>
<td width="280" valign="top"><img src="/readme/fork/themes.webp" width="270" alt="Eight day themes, eight night themes and six accent colors"><br><b>Themes</b><br>Eight for the day and eight for the night, with an optional accent color.</td>
<td width="280" valign="top"><img src="/readme/fork/layout.webp" width="270" alt="Panel with font, size, spacing, margins and theme"><br><b>Layout and fonts</b><br>Changes show on the spot. Ten fonts are included, and you can add your own.</td>
</tr>
</table>

The stats and themes are shown with made-up articles. The others are from my tablet, trimmed a little; the articles and their pictures belong to their publishers.

**Also different**

- **Bulk edit:** long press to select several articles, then mark, favorite, tag or delete them. Quick picks select the ones older than 6 months, from the same site, or never opened.
- **One kind of sync:** it sends your changes, gets new articles and removes the ones deleted on the server. Pulling down ends with a short line on what changed, or why it failed. A change that the server refuses is tried again later and doesn't hold back the rest. A full sync is now "Rebuild local library" in the settings.
- **Auto-delete:** read articles can be deleted after 7 to 180 days, on the server too. It's off by default. Favorites and articles with highlights stay.
- **Offline images** are on by default, and so are tap zones and swiping between articles.
- **Reading history** is kept on the device in its own database, so it survives deleted articles and rebuilds. It never goes to the wallabag server, and you can export it as JSON.
- **Android 17:** the app asks for permission to reach a server on the local network, without which logging in to one fails.

**Good to know**

- Without offline copies, thumbnails load from the address of the original image, so that site can see your IP address. Turning on `download_images_enabled` in wallabag's internal settings makes your server fetch them instead. It has to be able to write to `web/assets/images` for that, or deleting articles fails, and it answers changes more slowly.
- Stats start when you install this. Reading in a browser or another app isn't counted.
- The new texts are only in English.

**Not there yet**

- Importing an exported reading history

---

<a id="original-readme"></a>

# wallabag - Android App ![Build status](https://github.com/wallabag/android-app/workflows/CI/badge.svg?branch=master)

<img src="/readme/wallabag logo.png" align="left"
width="200" hspace="10" vspace="10">

wallabag is a self-hosted read-it-later app.  
Unlike other services, wallabag is free and open source.  
wallabag for Android is a companion app for [wallabag](https://www.wallabag.org). You need a wallabag account first, which you are going to use in this app.

wallabag is available on the Google Play Store and F-Droid.

<p align="left">
<a href="https://play.google.com/store/apps/details?id=fr.gaulupeau.apps.InThePoche">
    <img alt="Get it on Google Play"
        height="80"
        src="https://play.google.com/intl/en_us/badges/images/generic/en_badge_web_generic.png" />
</a>  
<a href="https://f-droid.org/app/fr.gaulupeau.apps.InThePoche">
    <img alt="Get it on F-Droid"
        height="80"
        src="https://f-droid.org/badge/get-it-on.png" />
        </a>
        </p>

## About

wallabag has been made for you to comfortably read and archive your articles.
You can download wallabag from wallabag.org and follow the instructions to install it on your own server.
Alternatively, you can directly sign up for [wallabag.it](https://wallabag.it).

This android application allows you to put a link in your wallabag instance, letting you read your wallabag links offline.

This application was originally created by Jonathan GAULUPEAU and released under the GNU GPLv3.
wallabag is a creation from Nicolas Lœuillet released under the MIT License (Expat License).

## Features

The android app lets you:
- Connect to your self-hosted wallabag instance or connect to your [wallabag.it](https://wallabag.it) account.
- Supports wallabag 2.0 and higher.
- Completely ad-free.
- Increase and decrease the size of the font and also switch between a serif or sans-serif font for a more comfortable reading experience.
- Switch between numerous themes.
- Possibility to cache images locally for offline reading.
- Get articles read via Text-to-Speech feature.
- Needs no special permissions on Android 6.0+.

## Screenshots

[<img src="/readme/Wallabag%20Reading%20List.png" align="left"
width="200"
    hspace="10" vspace="10">](/readme/Wallabag%20Reading%20List.png)
[<img src="/readme/Wallabag%20Article%20View.png" align="center"
width="200"
    hspace="10" vspace="10">](/readme/Wallabag%20Article%20View.png)

## Permissions

On Android versions prior to Android 6.0, wallabag requires the following permissions:
- Full Network Access.
- View Network Connections.
- Run at startup.
- Read and write access to external storage.

The "Run at startup" permission is only used if Auto-Sync feature is enabled and is not utilised otherwise. The network access permissions are made use of for downloading content. The external storage permission is used to cache article images for viewing offline.

## Contributing

wallabag app is a free and open source project developed by volunteers. Any contributions are welcome. Here are a few ways you can help:
 * [Report bugs and make suggestions.](https://github.com/wallabag/android-app/issues)
 * [Translate the app](https://hosted.weblate.org/projects/wallabag/android-app/) (you don't have to create an account).
 * Write some code. Please follow the code style used in the project to make a review process faster.

## License

This application is released under GNU GPLv3 (see [LICENSE](LICENSE)).
Some of the used libraries are released under different licenses.
