package com.appname.onehand.core.actions

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.House
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Mail
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Message
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Mouse
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Photo
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StickyNote2
import androidx.compose.material.icons.rounded.Tablet
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.VerticalSplit
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.ui.graphics.vector.ImageVector

/** Icons a slice, ring button or custom action can use instead of its default one. */
object IconLibrary {
    val all: List<Pair<String, ImageVector>> = listOf(
        "home" to Icons.Rounded.Home,
        "back" to Icons.Rounded.ArrowBack,
        "menu" to Icons.Rounded.Menu,
        "apps" to Icons.Rounded.Apps,
        "search" to Icons.Rounded.Search,
        "settings" to Icons.Rounded.Settings,
        "tune" to Icons.Rounded.Tune,
        "notifications" to Icons.Rounded.Notifications,
        "notificationsactive" to Icons.Rounded.NotificationsActive,
        "lock" to Icons.Rounded.Lock,
        "lockopen" to Icons.Rounded.LockOpen,
        "flashlight" to Icons.Rounded.FlashlightOn,
        "wifi" to Icons.Rounded.Wifi,
        "bluetooth" to Icons.Rounded.Bluetooth,
        "battery" to Icons.Rounded.BatteryFull,
        "brightness" to Icons.Rounded.Brightness6,
        "sun" to Icons.Rounded.WbSunny,
        "moon" to Icons.Rounded.NightsStay,
        "volume" to Icons.Rounded.VolumeUp,
        "mute" to Icons.Rounded.VolumeOff,
        "music" to Icons.Rounded.MusicNote,
        "play" to Icons.Rounded.PlayArrow,
        "pause" to Icons.Rounded.Pause,
        "skipnext" to Icons.Rounded.SkipNext,
        "skipprevious" to Icons.Rounded.SkipPrevious,
        "camera" to Icons.Rounded.CameraAlt,
        "photo" to Icons.Rounded.Photo,
        "video" to Icons.Rounded.Videocam,
        "mic" to Icons.Rounded.Mic,
        "phone" to Icons.Rounded.Call,
        "message" to Icons.Rounded.Message,
        "mail" to Icons.Rounded.Mail,
        "chat" to Icons.Rounded.Chat,
        "calendar" to Icons.Rounded.CalendarMonth,
        "alarm" to Icons.Rounded.Alarm,
        "timer" to Icons.Rounded.Timer,
        "clock" to Icons.Rounded.Schedule,
        "map" to Icons.Rounded.Map,
        "place" to Icons.Rounded.Place,
        "navigation" to Icons.Rounded.Navigation,
        "car" to Icons.Rounded.DirectionsCar,
        "bus" to Icons.Rounded.DirectionsBus,
        "shopping" to Icons.Rounded.ShoppingCart,
        "wallet" to Icons.Rounded.AccountBalanceWallet,
        "payment" to Icons.Rounded.CreditCard,
        "person" to Icons.Rounded.Person,
        "group" to Icons.Rounded.Group,
        "favorite" to Icons.Rounded.Favorite,
        "star" to Icons.Rounded.Star,
        "bookmark" to Icons.Rounded.Bookmark,
        "folder" to Icons.Rounded.Folder,
        "download" to Icons.Rounded.Download,
        "file" to Icons.Rounded.Description,
        "note" to Icons.Rounded.StickyNote2,
        "edit" to Icons.Rounded.Edit,
        "link" to Icons.Rounded.Link,
        "share" to Icons.Rounded.Share,
        "public" to Icons.Rounded.Public,
        "language" to Icons.Rounded.Language,
        "translate" to Icons.Rounded.Translate,
        "cloud" to Icons.Rounded.Cloud,
        "code" to Icons.Rounded.Code,
        "terminal" to Icons.Rounded.Terminal,
        "bug" to Icons.Rounded.BugReport,
        "game" to Icons.Rounded.SportsEsports,
        "gift" to Icons.Rounded.CardGiftcard,
        "fitness" to Icons.Rounded.FitnessCenter,
        "health" to Icons.Rounded.MonitorHeart,
        "food" to Icons.Rounded.Restaurant,
        "coffee" to Icons.Rounded.LocalCafe,
        "home2" to Icons.Rounded.House,
        "work" to Icons.Rounded.Work,
        "school" to Icons.Rounded.School,
        "book" to Icons.Rounded.MenuBook,
        "news" to Icons.Rounded.Newspaper,
        "tv" to Icons.Rounded.Tv,
        "cast" to Icons.Rounded.Cast,
        "rocket" to Icons.Rounded.RocketLaunch,
        "bolt" to Icons.Rounded.FlashOn,
        "power" to Icons.Rounded.PowerSettingsNew,
        "refresh" to Icons.Rounded.Refresh,
        "add" to Icons.Rounded.Add,
        "close" to Icons.Rounded.Close,
        "check" to Icons.Rounded.Check,
        "info" to Icons.Rounded.Info,
        "help" to Icons.Rounded.HelpOutline,
        "warning" to Icons.Rounded.Warning,
        "visibility" to Icons.Rounded.Visibility,
        "security" to Icons.Rounded.Security,
        "fingerprint" to Icons.Rounded.Fingerprint,
        "key" to Icons.Rounded.VpnKey,
        "shield" to Icons.Rounded.Shield,
        "delete" to Icons.Rounded.Delete,
        "archive" to Icons.Rounded.Archive,
        "print" to Icons.Rounded.Print,
        "scanner" to Icons.Rounded.DocumentScanner,
        "qrcode" to Icons.Rounded.QrCodeScanner,
        "dashboard" to Icons.Rounded.Dashboard,
        "widgets" to Icons.Rounded.Widgets,
        "extension" to Icons.Rounded.Extension,
        "grid" to Icons.Rounded.GridView,
        "dots" to Icons.Rounded.MoreHoriz,
        "dots9" to Icons.Rounded.Apps,
        "draghandle" to Icons.Rounded.DragHandle,
        "layers" to Icons.Rounded.Layers,
        "palette" to Icons.Rounded.Palette,
        "brush" to Icons.Rounded.Brush,
        "image" to Icons.Rounded.Image,
        "wallpaper" to Icons.Rounded.Wallpaper,
        "tablet" to Icons.Rounded.Tablet,
        "phone2" to Icons.Rounded.PhoneAndroid,
        "watch" to Icons.Rounded.Watch,
        "headphones" to Icons.Rounded.Headphones,
        "speaker" to Icons.Rounded.Speaker,
        "keyboard" to Icons.Rounded.Keyboard,
        "mouse" to Icons.Rounded.Mouse,
        "gamepad" to Icons.Rounded.Gamepad,
        "rotate" to Icons.Rounded.ScreenRotation,
        "screenshot" to Icons.Rounded.Screenshot,
        "split" to Icons.Rounded.VerticalSplit,
        "fullscreen" to Icons.Rounded.Fullscreen,
        "zoom" to Icons.Rounded.ZoomIn,
        "flip" to Icons.Rounded.Flip,
    )

    private val byName: Map<String, ImageVector> = all.toMap()

    operator fun get(name: String?): ImageVector? = name?.let { byName[it.lowercase()] }
}
