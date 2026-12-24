package io.github.dante3750.twominds

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.dante3750.twominds.screens.*
import io.github.dante3750.twominds.ui.*

val LocalApp = staticCompositionLocalOf<AppState> { error("no app state") }

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun App(s: AppState) {
    LaunchedEffect(Unit) { s.loadAll() }
    // ask once for permission to show notifications (Android 13+), after the person has an account
    val askNotify = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(s.profile != null) {
        if (s.profile != null && android.os.Build.VERSION.SDK_INT >= 33 &&
            androidx.core.content.ContextCompat.checkSelfPermission(s.app, android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED)
            askNotify.launch(android.Manifest.permission.POST_NOTIFICATIONS)
    }
    LaunchedEffect(s.profile?.card?.id) { if (s.profile != null && s.pendingCouple) { s.pendingCouple = false; s.go(Route.Couple) } }
    LaunchedEffect(s.profile?.card?.id) {
        val pr = s.profile ?: return@LaunchedEffect
        val sp = s.app.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE)
        if (!sp.getBoolean("tour_done", false)) { if (pr.played == 0) s.tour = true else sp.edit().putBoolean("tour_done", true).apply() }
    }
    LaunchedEffect(s.profile?.card?.id) { val c = s.pendingAdd; if (s.profile != null && c != null) { s.pendingAdd = null; s.addFromLink(c) } }
    LaunchedEffect(s.profile?.card?.id) { val id = s.pendingChallenge; if (s.profile != null && id != null) { s.pendingChallenge = null; s.go(Route.Challenge(id)) } }
    LaunchedEffect(s.showWhatsNew) { if (s.showWhatsNew) { s.showWhatsNew = false; s.sheet = { WhatsNewSheet() } } }
    val density = androidx.compose.ui.platform.LocalDensity.current
    CompositionLocalProvider(LocalApp provides s, LocalPalette provides s.palette,
        androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(density.density, density.fontScale * s.fontScale), LocalReduceMotion provides s.reduceMotion) {
        val p = pal
        // Android back: walk back through the app; let Android close it from Home
        val activity = LocalContext.current as? android.app.Activity
        BackHandler(enabled = true) { if (!s.back()) activity?.finish() }
        Box(Modifier.fillMaxSize().background(p.bg).semantics { testTagsAsResourceId = true }) {
            when {
                s.mustUpdate -> UpdateScreen()
                !s.ready -> Splash()
                !s.signedIn -> SignInScreen()
                s.offline && s.profile == null -> OfflineScreen()
                s.profile == null -> SetupScreen()
                else -> {
                    val r = s.route
                    AnimatedContent(r, transitionSpec = {
                        when {
                            s.reduceMotion -> fadeIn(tween(0)).togetherWith(fadeOut(tween(0)))
                            // opening a screen slides it in from the right; going back slides it away; tabs just cross-fade
                            s.navKind == "push" -> (slideInHorizontally(tween(260)) { it / 4 } + fadeIn(tween(200))).togetherWith(slideOutHorizontally(tween(260)) { -it / 10 } + fadeOut(tween(160)))
                            s.navKind == "pop" -> (slideInHorizontally(tween(260)) { -it / 10 } + fadeIn(tween(200))).togetherWith(slideOutHorizontally(tween(260)) { it / 4 } + fadeOut(tween(160)))
                            else -> fadeIn(tween(180)).togetherWith(fadeOut(tween(120)))
                        }
                    }, label = "screen", contentKey = { it.toString() }) { route -> Screen(route) }
                    if (r.isTab) TabBar(s)
                    InvitePopup()
                    RoomInvitePopup()
                    PlayInvitePopup()
                    if (s.tour) TourOverlay()
                }
            }
            UndoHost(s)
            SheetHost(s)
            ToastHost(s)
            NetBanner(s)
            // games: the screen stays awake while you play
            val view = androidx.compose.ui.platform.LocalView.current
            val awake = s.signedIn && when (s.route) { is Route.Play, is Route.Lobby, is Route.LiveDraw, is Route.CardGame, is Route.MathsRun, is Route.PlayRoom, is Route.MindGame, is Route.DrawGame -> true; else -> false }
            DisposableEffect(awake) { view.keepScreenOn = awake; onDispose { view.keepScreenOn = false } }
        }
    }
}

@Composable
private fun Screen(r: Route) = when (r) {
    Route.Home -> HomeScreen()
    Route.Topics -> TopicsScreen()
    Route.Friends -> FriendsScreen()
    Route.Me -> MeScreen()
    Route.History -> HistoryScreen()
    Route.Couple -> CoupleScreen()
    Route.Suggest -> SuggestScreen()
    Route.Admin -> AdminScreen()
    Route.Settings -> SettingsScreen()
    Route.Blocked -> BlockedScreen()
    Route.AdminInbox -> AdminInboxScreen()
    is Route.TopicPage -> TopicScreen(r.id)
    is Route.Play -> PlayScreen(r.match)
    is Route.Results -> ResultsScreen(r.id)
    is Route.Search -> SearchScreen(r.topic)
    is Route.Lobby -> LobbyScreen(r.match)
    is Route.Detail -> DetailScreen(r.id)
    is Route.Player -> PlayerScreen(r.id)
    is Route.Chat -> ChatScreen(r.id, r.name)
    is Route.Challenge -> ChallengeScreen(r.id)
    is Route.CoupleGame -> CoupleGameScreen(r.kind, r.partner)
    Route.Draw -> DrawHomeScreen()
    is Route.DrawGame -> DrawGameScreen(r.id)
    is Route.LiveDraw -> LiveDrawScreen(r.id)
    is Route.Hum -> HumHomeScreen()
    is Route.Words -> WordsHomeScreen(r.kind)
    is Route.PlayRoom -> PlayRoomScreen(r.id)
    is Route.Mind -> MindHomeScreen()
    is Route.Privacy -> PrivacyScreen()
    is Route.Rules -> PrivacyScreen(rules = true)
    is Route.MindGame -> MindGameScreen(r.id)
    is Route.HumRecord -> HumRecordScreen(r.friend)
    is Route.HumGuess -> HumGuessScreen(r.id)
    Route.League -> LeagueScreen()
    Route.Inbox -> InboxScreen()
    Route.FriendRequests -> FriendRequestsScreen()
    Route.Streak -> StreakScreen()
    Route.Maths -> MathsHomeScreen()
    Route.Cards -> CardsHomeScreen()
    Route.Solitaire -> SolitaireScreen()
    Route.Saved -> SavedScreen()
    is Route.CardGame -> CardGameScreen(r.id)
    is Route.MathsRun -> MathsRunScreen(r.run)
}

@Composable
private fun Splash() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Logo(big = true) }
}

@Composable
fun Logo(big: Boolean = false) {
    // the app icon (same art as the Play Store icon) and the name
    val sz = if (big) 40.sp else 24.sp; val dot = if (big) 44.dp else 30.dp
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (big) 12.dp else 8.dp)) {
        androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(R.drawable.ic_art), contentDescription = null,
            modifier = Modifier.size(dot).clip(androidx.compose.foundation.shape.RoundedCornerShape(dot * 0.26f)))
        SerifTxt("Two Minds", size = sz, heavy = true, raw = true, lines = 1)
    }
}

@Composable
private fun TabBar(s: AppState) {
    val p = pal
    // Home = what's happening now · Play = every game · Friends = people · Profile = you
    val items = listOf(Triple(Route.Home, "home", "Home"), Triple(Route.Topics, "gamepad", "Play"), Triple(Route.Friends, "users", "Friends"), Triple(Route.Me, "user", "Profile"))
    val note = (s.inbox?.requests ?: 0) > 0
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        // a flat bar across the bottom with a hairline on top, like X / Instagram
        Column(Modifier.fillMaxWidth().background(p.bg).windowInsetsPadding(WindowInsets.navigationBars)) {
            Box(Modifier.fillMaxWidth().height(OUTLINE).background(p.line))
            Row(Modifier.widthIn(max = 560.dp).fillMaxWidth().align(Alignment.CenterHorizontally).padding(horizontal = 6.dp, vertical = 4.dp)) {
                items.forEach { (route, icon, label) ->
                    val on = s.route == route
                    Box(Modifier.weight(1f).press(label = label) { s.go(route) }.heightIn(min = 54.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Icon(icon, 25.dp, if (on) p.ink else p.muted, if (on) 2.6f else 1.8f)
                            Txt(label, size = 10.5.sp, weight = if (on) FontWeight.Bold else FontWeight.Medium, color = if (on) p.ink else p.muted)
                        }
                        if (route == Route.Friends && note) Box(Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 22.dp).size(9.dp).clip(CircleShape).background(p.gold))
                    }
                }
            }
        }
    }
}

/** the "Removed · Undo" bar, just above the tab bar */
@Composable
private fun UndoHost(s: AppState) {
    val p = pal; val bar = s.undoBar
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(bar != null, enter = fadeIn() + slideInVertically { it }, exit = fadeOut()) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 76.dp).widthIn(max = 560.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.ink)
                .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Txt(bar?.text ?: "", Modifier.weight(1f), 14.sp, color = p.bg, raw = true, lines = 2)
                Box(Modifier.press(label = "Undo") { bar?.undo?.invoke() }.padding(horizontal = 12.dp, vertical = 10.dp)) {
                    Txt("Undo", size = 14.sp, weight = FontWeight.Bold, color = BLUE)
                }
            }
        }
    }
}

@Composable
private fun ToastHost(s: AppState) {
    val p = pal; val text = s.toastText; val top = s.signedIn && s.profile != null && !s.route.isTab
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars), contentAlignment = if (top) Alignment.TopCenter else Alignment.BottomCenter) {
        AnimatedVisibility(text != null, enter = fadeIn() + slideInVertically { if (top) -it else it }, exit = fadeOut()) {
            Box(Modifier.padding(horizontal = 24.dp, vertical = if (top) 12.dp else 84.dp).clip(RoundedCornerShape(12.dp)).background(p.gold).padding(horizontal = 18.dp, vertical = 12.dp)) {
                Txt(text ?: "", size = 14.sp, weight = FontWeight.Medium, color = Color.White, align = TextAlign.Center)
            }
        }
    }
}

/** a slim banner while the phone has no internet; when it comes back, everything refreshes by itself */
@Composable
private fun NetBanner(s: AppState) {
    val ctx = LocalContext.current; val p = pal
    var online by remember { mutableStateOf(true) }
    DisposableEffect(Unit) {
        val cm = ctx.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        fun now() = cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        online = now()
        val cb = object : android.net.ConnectivityManager.NetworkCallback() {
            override fun onAvailable(n: android.net.Network) { if (!online) { online = true; if (s.offline) s.retry() else s.launch { try { s.refreshProfile(); s.refreshInbox() } catch (_: Exception) { } } } }
            override fun onLost(n: android.net.Network) { online = now() }
        }
        try { cm.registerDefaultNetworkCallback(cb) } catch (_: Exception) { }
        onDispose { try { cm.unregisterNetworkCallback(cb) } catch (_: Exception) { } }
    }
    // sits low, above the tab bar, so it never covers a screen's title
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(!online, enter = fadeIn() + slideInVertically { it }, exit = fadeOut()) {
            Row(Modifier.padding(bottom = 84.dp).clip(RoundedCornerShape(50)).background(p.ink).padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon("wifi-off", 16.dp, p.bg)
                Txt("You're offline. We'll reconnect by ourselves.", size = 13.sp, weight = FontWeight.Medium, color = p.bg)
            }
        }
    }
}

@Composable
private fun SheetHost(s: AppState) {
    val p = pal; val content = s.sheet
    AnimatedVisibility(content != null, enter = fadeIn(), exit = fadeOut()) {
        Box(Modifier.fillMaxSize().background(p.scrim).clickable(remember { MutableInteractionSource() }, null) { s.sheet = null })
    }
    AnimatedVisibility(content != null, enter = slideInVertically(spring(dampingRatio = 0.82f, stiffness = 420f)) { it }, exit = slideOutVertically(tween(200)) { it }) {
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.ime)), contentAlignment = Alignment.BottomCenter) {
            val shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
            // pull the sheet down by its top to close it
            var drag by remember { mutableFloatStateOf(0f) }
            Column(Modifier.offset { androidx.compose.ui.unit.IntOffset(0, drag.toInt()) }
                .pointerInput(Unit) { detectVerticalDragGestures(onDragEnd = { if (drag > 160f) s.sheet = null; drag = 0f }, onDragCancel = { drag = 0f }) { _, d -> drag = (drag + d).coerceAtLeast(0f) } }
                .widthIn(max = 560.dp).fillMaxWidth().heightIn(max = 660.dp).clip(shape).background(if (p.dark) p.s2 else p.bg)
                .clickable(remember { MutableInteractionSource() }, null) {}.verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(Modifier.align(Alignment.CenterHorizontally).size(36.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(p.line2))
                (content ?: remember { { } })()
            }
        }
    }
}

/** a friend wants to play Word Chain or One-Line Story live, right now */
@Composable
private fun PlayInvitePopup() {
    val s = LocalApp.current; val p = pal; val inv = s.playInvite ?: return
    if (s.route is Route.Play || s.route is Route.LiveDraw || s.route is Route.PlayRoom) return
    Box(Modifier.fillMaxSize().background(p.scrim).windowInsetsPadding(WindowInsets.systemBars).padding(12.dp), contentAlignment = Alignment.BottomCenter) {
        CardBox(Modifier.widthIn(max = 560.dp), pad = 22.dp) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                CardAvatar(inv.from, 72.dp)
                H2((if (inv.kind == "chain") tr("{0} wants to play Word Chain") else tr("{0} wants to write a story with you")).replace("{0}", inv.from.name), align = TextAlign.Center)
                Btn("Join", Modifier.fillMaxWidth(), kind = "cta", icon = if (inv.kind == "chain") "link" else "book") {
                    s.playInvite = null
                    s.launch { val r = s.game.playJoin(inv.id); s.go(Route.PlayRoom(r.id)) }
                }
                Btn("Not now", Modifier.fillMaxWidth()) { s.playInvite = null; s.launch { s.game.playDecline(inv.id) } }
            }
        }
    }
}

@Composable
private fun RoomInvitePopup() {
    val s = LocalApp.current; val p = pal; val inv = s.roomInvite ?: return
    if (s.route is Route.Play || s.route is Route.LiveDraw) return
    Box(Modifier.fillMaxSize().background(p.scrim).windowInsetsPadding(WindowInsets.systemBars).padding(12.dp), contentAlignment = Alignment.BottomCenter) {
        CardBox(Modifier.widthIn(max = 560.dp), pad = 22.dp) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                CardAvatar(inv.from, 72.dp)
                H2(tr("{0} wants to draw live with you").replace("{0}", inv.from.name), align = TextAlign.Center)
                Small("One draws, the other guesses as fast as they can. Then you swap.", align = TextAlign.Center)
                Btn("Join", Modifier.fillMaxWidth(), kind = "cta", icon = "pen") {
                    s.roomInvite = null
                    s.launch { val r = s.game.roomJoin(inv.id); s.go(Route.LiveDraw(r.id)) }
                }
                Btn("Not now", Modifier.fillMaxWidth()) { s.roomInvite = null }
            }
        }
    }
}

@Composable
private fun InvitePopup() {
    val s = LocalApp.current; val p = pal; val inv = s.invite ?: return
    if (s.route is Route.Play || s.route is Route.Lobby || s.route is Route.Search) return
    val host = inv.player(inv.host); val t = s.topic(inv.topic)
    Box(Modifier.fillMaxSize().background(p.scrim).windowInsetsPadding(WindowInsets.systemBars).padding(12.dp), contentAlignment = Alignment.BottomCenter) {
        CardBox(Modifier.widthIn(max = 560.dp), pad = 22.dp) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (host != null) CardAvatar(host.card, 72.dp)
                H2("${host?.card?.name ?: "A friend"} wants to play live", align = TextAlign.Center)
                Pill(t.name, t.icon, hex(t.color))
                Small(tr("{0} seconds per question").replace("{0}", "${inv.timeMs / 1000}"))
                Btn("Join now", Modifier.fillMaxWidth(), kind = "cta", icon = "zap") {
                    s.invite = null
                    s.launch { val m = s.game.join(inv.id); Sfx.play("vs"); Sfx.buzz("success"); s.go(Route.Play(m)) }
                }
                Btn("Not now", Modifier.fillMaxWidth()) { s.invite = null; s.launch { s.game.leave(inv.id) } }
            }
        }
    }
}

@Suppress("unused") private val keepDispatcher = LocalOnBackPressedDispatcherOwner
