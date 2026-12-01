package com.vmp.sharedemo

// KEEP YOUR EXISTING `package ...` LINE ABOVE THIS!

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Brand palette matched to VMP Messenger
private val VmpPurple = Color(0xFF5B43D6)
private val VmpPurpleLight = Color(0xFF9B7BFF)
private val VmpPurpleSoft = Color(0xFFEBE7FA)
private val VmpGold = Color(0xFFE5B63A)
private val VmpGoldSoft = Color(0x28E5B63A)
private val SurfaceBg = Color(0xFFF4F3F9)
private val CardBg = Color(0xFFFFFFFF)
private val LineColor = Color(0xFFE3E2EC)
private val TextMain = Color(0xFF1B1A22)
private val TextMuted = Color(0xFF6B6A78)
private val WaGreen = Color(0xFF25D366)
private val WaHeader = Color(0xFF128C7E)
private val WaChatBg = Color(0xFFEFE9DD)
private val WaBubble = Color(0xFFDCF8C6)

data class FeedPost(
    val id: String,
    val badge: String,
    val group: String,
    val author: String,
    val timeAgo: String,
    val body: String,
    val likes: Int,
    val views: Int,
    val url: String
)

data class ShareTarget(
    val label: String,
    val shortCode: String,
    val color: Color,
    val packageName: String? // null = Android system Sharesheet
)

data class TelemetryEvent(
    val time: String,
    val name: String,
    val details: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = VmpPurple,
                    background = SurfaceBg,
                    surface = CardBg
                )
            ) {
                VmpShareDemoApp()
            }
        }
    }
}

@Composable
fun VmpShareDemoApp() {
    val context = LocalContext.current

    val samplePosts = remember {
        listOf(
            FeedPost(
                id = "1f9baa",
                badge = "O",
                group = "Old women in American",
                author = "Charlotte",
                timeAgo = "20 hours ago",
                body = "How are you all?",
                likes = 4,
                views = 341,
                url = "https://web.vmpmessenger.com/post/1f9baa?ref=suman"
            ),
            FeedPost(
                id = "8c2def",
                badge = "M",
                group = "Meet your match",
                author = "Charlotte",
                timeAgo = "20 hours ago",
                body = "Anyone up for a chat?",
                likes = 9,
                views = 504,
                url = "https://web.vmpmessenger.com/post/8c2def?ref=suman"
            )
        )
    }

    val externalTargets = remember {
        listOf(
            ShareTarget("WhatsApp", "WA", WaGreen, "com.whatsapp"),
            ShareTarget("Telegram", "TG", Color(0xFF2AABEE), "org.telegram.messenger"),
            ShareTarget("Messenger", "Ms", Color(0xFF7A5CFA), "com.facebook.orca"),
            ShareTarget("Facebook", "f", Color(0xFF1877F2), "com.facebook.katana"),
            ShareTarget("Copy link", "⧉", Color(0xFF4A4858), "COPY"),
            ShareTarget("More", "⋯", Color(0xFF4A4858), null)
        )
    }

    // Core App & Coin State (starts at 895 so demo hits 1,000 live)
    var selectedTab by remember { mutableStateOf(0) } // 0 = Feed, 1 = Rewards, 2 = Metrics
    var coins by remember { mutableStateOf(895) }
    var dailyShares by remember { mutableStateOf(0) }
    val maxDailyShares = 3
    var totalExternalShares by remember { mutableStateOf(0) }
    var verifiedSignups by remember { mutableStateOf(0) }
    var platinumActive by remember { mutableStateOf(false) }

    // Sheet & Preview State
    var sheetVisible by remember { mutableStateOf(false) }
    var activePost by remember { mutableStateOf<FeedPost?>(null) } // null = Invite mode
    var caption by remember { mutableStateOf("Check this out on VMP") }
    var useRealAndroidIntent by remember { mutableStateOf(true) }
    var previewVisible by remember { mutableStateOf(false) }
    var previewTargetApp by remember { mutableStateOf("WhatsApp") }
    var previewJoinClaimed by remember { mutableStateOf(false) }
    var showPlatinumModal by remember { mutableStateOf(false) }

    // Live Analytics Events
    val events = remember {
        mutableStateListOf(
            TelemetryEvent(nowTime(), "session_start", "baseline_share_rate=5% · goal=20% · user=suman")
        )
    }

    fun logEvent(name: String, details: String) {
        events.add(0, TelemetryEvent(nowTime(), name, details))
    }

    fun openShareSheet(post: FeedPost?) {
        activePost = post
        caption = if (post != null) {
            "Check this out on VMP"
        } else {
            "Add me on VMP Messenger so we can chat!"
        }
        sheetVisible = true
        logEvent(
            "share_sheet_opened",
            if (post != null) "type=post · post_id=${post.id}" else "type=friend_invite · ref=suman"
        )
    }

    fun awardPostShareCoins() {
        if (activePost == null) return
        if (dailyShares < maxDailyShares) {
            dailyShares += 1
            coins += 5
            logEvent("coins_credited", "+5 coins (external_share) · daily_cap=$dailyShares/$maxDailyShares")
            Toast.makeText(context, "+5 coins earned for external share!", Toast.LENGTH_SHORT).show()
        } else {
            logEvent("coin_cap_reached", "daily_limit=$maxDailyShares/$maxDailyShares · anti_spam_guard")
            Toast.makeText(context, "Shared! Daily post-share coin cap (3/3) reached", Toast.LENGTH_SHORT).show()
        }
    }

    fun simulateFriendSignup() {
        coins += 100
        verifiedSignups += 1
        logEvent("referral_signup_verified", "+100 coins · ref=suman · balance=$coins")
        Toast.makeText(context, "+100 coins! Invited friend joined VMP", Toast.LENGTH_SHORT).show()
    }

    fun resetDemo() {
        coins = 895
        dailyShares = 0
        totalExternalShares = 0
        verifiedSignups = 0
        platinumActive = false
        sheetVisible = false
        previewVisible = false
        showPlatinumModal = false
        selectedTab = 0
        events.clear()
        events.add(TelemetryEvent(nowTime(), "demo_reset", "coins=895 · daily_cap=0/3"))
        Toast.makeText(context, "Demo reset", Toast.LENGTH_SHORT).show()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SurfaceBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Scaffold(
            containerColor = SurfaceBg,
            topBar = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(CardBg)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("VMP", color = VmpPurple, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = when (selectedTab) {
                                0 -> "Feed"
                                1 -> "Rewards"
                                else -> "Metrics"
                            },
                            color = TextMuted,
                            fontSize = 14.sp
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(VmpGoldSoft)
                                .border(1.dp, VmpGold, RoundedCornerShape(20.dp))
                                .clickable { selectedTab = 1 }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("🪙 $coins", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = TextMain)
                            Text("/1000", fontSize = 11.sp, color = TextMuted)
                        }
                        IconButton(onClick = { resetDemo() }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.Refresh, contentDescription = "Reset demo", tint = TextMuted)
                        }
                    }
                }
            },
            bottomBar = {
                NavigationBar(containerColor = CardBg) {
                    NavigationBarItem(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        icon = { Icon(Icons.Default.Home, contentDescription = "Feed") },
                        label = { Text("Feed") }
                    )
                    NavigationBarItem(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        icon = { Icon(Icons.Default.Star, contentDescription = "Rewards") },
                        label = { Text("Rewards") }
                    )
                    NavigationBarItem(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        icon = { Icon(Icons.Default.Info, contentDescription = "Metrics") },
                        label = { Text("Metrics (${events.size})") }
                    )
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when (selectedTab) {
                    0 -> FeedScreen(
                        posts = samplePosts,
                        coins = coins,
                        platinumActive = platinumActive,
                        onOpenRewards = { selectedTab = 1 },
                        onShareClick = { post -> openShareSheet(post) }
                    )

                    1 -> RewardsScreen(
                        coins = coins,
                        dailyShares = dailyShares,
                        maxDailyShares = maxDailyShares,
                        platinumActive = platinumActive,
                        onCopyInvite = {
                            copyToClipboard(context, "https://vmp.me/suman")
                            logEvent("invite_link_copied", "url=https://vmp.me/suman")
                        },
                        onShareInvite = { openShareSheet(null) },
                        onClaimPlatinum = {
                            coins -= 1000
                            platinumActive = true
                            showPlatinumModal = true
                            logEvent("platinum_redeemed", "cost=1000_coins · reward=7_days_platinum")
                        },
                        onSimulateSignup = { simulateFriendSignup() }
                    )

                    2 -> MetricsScreen(
                        totalShares = totalExternalShares,
                        verifiedSignups = verifiedSignups,
                        dailyShares = dailyShares,
                        maxDailyShares = maxDailyShares,
                        coins = coins,
                        events = events
                    )
                }
            }
        }

        // Translucent Scrim
        AnimatedVisibility(
            visible = sheetVisible,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x880A0819))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { sheetVisible = false }
            )
        }

        // Quick-Share Bottom Sheet
        AnimatedVisibility(
            visible = sheetVisible,
            enter = slideInVertically(initialOffsetY = { it }),
            exit = slideOutVertically(targetOffsetY = { it }),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            QuickShareBottomSheet(
                post = activePost,
                caption = caption,
                onCaptionChange = { caption = it },
                dailyShares = dailyShares,
                maxDailyShares = maxDailyShares,
                useRealAndroidIntent = useRealAndroidIntent,
                onToggleMode = { useRealAndroidIntent = it },
                targets = externalTargets,
                onTargetClick = { target ->
                    val shareUrl = activePost?.url ?: "https://vmp.me/suman"
                    val shareText = "${caption.ifBlank { "Check this out on VMP" }}\n$shareUrl"

                    if (target.packageName == "COPY") {
                        copyToClipboard(context, shareUrl)
                        logEvent("external_link_copied", "url=$shareUrl")
                        sheetVisible = false
                        return@QuickShareBottomSheet
                    }

                    totalExternalShares += 1
                    awardPostShareCoins()
                    logEvent(
                        "external_share_triggered",
                        "target=${target.label} · mode=${if (useRealAndroidIntent) "android_intent" else "preview"}"
                    )
                    sheetVisible = false

                    if (useRealAndroidIntent) {
                        launchAndroidExternalShare(context, target.packageName, shareText)
                    } else {
                        previewTargetApp = target.label
                        previewJoinClaimed = false
                        previewVisible = true
                    }
                }
            )
        }

        // Simulated Recipient Preview Overlay (for clean video recording)
        if (previewVisible) {
            RecipientPreviewOverlay(
                appName = previewTargetApp,
                post = activePost,
                caption = caption,
                joinClaimed = previewJoinClaimed,
                coinsReady = !platinumActive && coins >= 1000,
                onSimulateJoin = {
                    if (!previewJoinClaimed) {
                        previewJoinClaimed = true
                        simulateFriendSignup()
                    } else {
                        previewVisible = false
                        selectedTab = 1
                    }
                },
                onClose = {
                    previewVisible = false
                    if (!platinumActive && coins >= 1000) selectedTab = 1
                }
            )
        }

        // VMP Platinum Unlocked Modal
        if (showPlatinumModal) {
            PlatinumUnlockedOverlay(onDismiss = { showPlatinumModal = false })
        }
    }
}

@Composable
private fun FeedScreen(
    posts: List<FeedPost>,
    coins: Int,
    platinumActive: Boolean,
    onOpenRewards: () -> Unit,
    onShareClick: (FeedPost) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 16.dp)
    ) {
        item {
            val left = (1000 - coins).coerceAtLeast(0)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.horizontalGradient(listOf(Color(0x1F5B43D6), Color(0x28E5B63A)))
                    )
                    .border(1.dp, Color(0x335B43D6), RoundedCornerShape(14.dp))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (platinumActive) "VMP Platinum Active (7 Days)" else "Earn 7 days of VMP Platinum",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = TextMain
                    )
                    Text(
                        text = when {
                            platinumActive -> "Unlocked free using 1,000 VMP Coins!"
                            left == 0 -> "1,000 coins ready! Tap View to redeem."
                            else -> "$left more coins · Share (+5) or invite (+100)"
                        },
                        fontSize = 11.sp,
                        color = TextMuted
                    )
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = onOpenRewards,
                    colors = ButtonDefaults.buttonColors(containerColor = VmpPurple),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(if (left == 0 && !platinumActive) "Claim" else "View", fontSize = 12.sp)
                }
            }
        }

        items(posts) { post ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CardBg)
                    .padding(14.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(VmpPurpleSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(post.badge, color = VmpPurple, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(post.group, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextMain)
                            Spacer(Modifier.width(6.dp))
                            Text("Join", color = VmpPurple, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        }
                        Text("${post.author} · ${post.timeAgo}", color = TextMuted, fontSize = 12.sp)
                    }
                }

                Spacer(Modifier.height(14.dp))
                Text(post.body, fontSize = 23.sp, color = TextMain)
                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("♥ ${post.likes}", fontSize = 12.sp, color = TextMuted)
                    Text("${post.views} views", fontSize = 12.sp, color = TextMuted)
                }

                Spacer(Modifier.height(8.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(LineColor))
                Spacer(Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(6.dp)) {
                        Icon(Icons.Default.FavoriteBorder, contentDescription = "Like", tint = TextMuted, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("${post.likes}", color = TextMuted, fontSize = 13.sp)
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(6.dp)) {
                        Icon(Icons.Default.Send, contentDescription = "Comment", tint = TextMuted, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("2", color = TextMuted, fontSize = 13.sp)
                    }

                    // Highlighted External Share CTA with Coin Incentive
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(VmpPurpleSoft)
                            .clickable { onShareClick(post) }
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Share, contentDescription = "Share", tint = VmpPurple, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Share", color = VmpPurple, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "+5 🪙",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextMain,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(VmpGoldSoft)
                                .padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun RewardsScreen(
    coins: Int,
    dailyShares: Int,
    maxDailyShares: Int,
    platinumActive: Boolean,
    onCopyInvite: () -> Unit,
    onShareInvite: () -> Unit,
    onClaimPlatinum: () -> Unit,
    onSimulateSignup: () -> Unit
) {
    val progress = (coins.toFloat() / 1000f).coerceIn(0f, 1f)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 20.dp)
    ) {
        // Profile Row (Matches VMP Profile/Settings)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(CardBg)
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(TextMain)
                    .border(
                        width = if (platinumActive) 3.dp else 1.dp,
                        color = if (platinumActive) VmpGold else LineColor,
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text("S", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("Suman", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextMain)
                Text("1 friend · 1 follower", fontSize = 12.sp, color = TextMuted)
            }
            if (platinumActive) {
                Text(
                    text = "PLATINUM",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = TextMain,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(VmpGold)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        Box(Modifier.fillMaxWidth().height(1.dp).background(LineColor))

        // External Invite Link Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(CardBg)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("Your VMP external invite link", fontSize = 11.sp, color = TextMuted)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("vmp.me/suman", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextMain)
                    Spacer(Modifier.width(6.dp))
                    Text("+100 🪙/friend", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = VmpPurple)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onCopyInvite,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Copy", fontSize = 12.sp)
                }
                Button(
                    onClick = onShareInvite,
                    colors = ButtonDefaults.buttonColors(containerColor = VmpPurple),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Invite", fontSize = 12.sp)
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // VMP Platinum Coin Progress Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF4732B5), Color(0xFF23175E))))
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column {
                    Text("VMP Platinum via Coins", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text("Get seen first · Reach more people", color = Color(0xFFD5D1EE), fontSize = 12.sp)
                }
                Text(
                    text = "$coins/1000 🪙",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0x26FFFFFF))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            Spacer(Modifier.height(14.dp))

            // Custom Progress Bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(9.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(Color(0x33FFFFFF))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(99.dp))
                        .background(VmpGold)
                )
            }

            Spacer(Modifier.height(12.dp))
            Text("• External post share: +5 🪙 (capped at $dailyShares/$maxDailyShares today)", color = Color.White, fontSize = 12.sp)
            Spacer(Modifier.height(4.dp))
            Text("• External friend joins via link: +100 🪙 (verified signup)", color = Color.White, fontSize = 12.sp)
            Spacer(Modifier.height(14.dp))

            Button(
                onClick = {
                    if (!platinumActive && coins >= 1000) onClaimPlatinum() else onShareInvite()
                },
                colors = ButtonDefaults.buttonColors(containerColor = VmpGold, contentColor = TextMain),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = when {
                        platinumActive -> "Platinum Active · Invite More (+100 🪙)"
                        coins >= 1000 -> "💎 Claim 7 Days VMP Platinum (1,000 🪙)"
                        else -> "Invite a Friend Externally (+100 🪙)"
                    },
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        // Demo Helper Card (For smooth screen recording)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(CardBg)
                .border(1.dp, LineColor, RoundedCornerShape(14.dp))
                .padding(14.dp)
        ) {
            Text("Demo Controls (Anti-Abuse & Referral Test)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextMain)
            Spacer(Modifier.height(4.dp))
            Text(
                "In production, +100 coins trigger server-side via ?ref=suman once the invited user completes signup. Tap below to simulate a verified signup live:",
                fontSize = 11.sp,
                color = TextMuted
            )
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = onSimulateSignup,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("✨ Simulate Invited Friend Joins VMP (+100 🪙)", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun MetricsScreen(
    totalShares: Int,
    verifiedSignups: Int,
    dailyShares: Int,
    maxDailyShares: Int,
    coins: Int,
    events: List<TelemetryEvent>
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp)
    ) {
        Text("Live Android Measurement Log", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextMain)
        Text(
            "Tracks funnel from 5% baseline toward 20% external sharing goal.",
            fontSize = 12.sp,
            color = TextMuted
        )
        Spacer(Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StatTile("External Shares", "$totalShares", Modifier.weight(1f))
            StatTile("Ref Signups", "$verifiedSignups", Modifier.weight(1f))
            StatTile("Daily Cap", "$dailyShares/$maxDailyShares", Modifier.weight(1f))
            StatTile("Coins", "$coins", Modifier.weight(1f))
        }

        Spacer(Modifier.height(12.dp))

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF17161E))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(events) { ev ->
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(ev.time, color = Color(0xFF8C8AA0), fontSize = 10.sp)
                        Spacer(Modifier.width(8.dp))
                        Text(ev.name, color = VmpGold, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    Text(ev.details, color = Color(0xFFE7E6F0), fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(CardBg)
            .border(1.dp, LineColor, RoundedCornerShape(12.dp))
            .padding(vertical = 10.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = VmpPurple)
        Text(label, fontSize = 10.sp, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun QuickShareBottomSheet(
    post: FeedPost?,
    caption: String,
    onCaptionChange: (String) -> Unit,
    dailyShares: Int,
    maxDailyShares: Int,
    useRealAndroidIntent: Boolean,
    onToggleMode: (Boolean) -> Unit,
    targets: List<ShareTarget>,
    onTargetClick: (ShareTarget) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
            .background(CardBg)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        // Drag handle
        Box(
            modifier = Modifier
                .width(42.dp)
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(LineColor)
                .align(Alignment.CenterHorizontally)
        )
        Spacer(Modifier.height(10.dp))

        // Coin Reward Strip
        Text(
            text = if (post != null) {
                "🪙 Earn +5 coins on external share ($dailyShares/$maxDailyShares today) · +100 if friend joins"
            } else {
                "🪙 Earn +100 coins when your friend installs & signs up via your link"
            },
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = TextMain,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(VmpGoldSoft)
                .padding(8.dp)
        )
        Spacer(Modifier.height(10.dp))

        // Rich Visual Preview Card (replaces raw URL)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(SurfaceBg)
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Brush.linearGradient(listOf(VmpPurple, VmpPurpleLight))),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (post != null) "VMP\nPost" else "Join\nSuman",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center,
                    lineHeight = 13.sp
                )
            }
            Spacer(Modifier.width(10.dp))
            Column {
                Text(
                    text = if (post != null) "“${post.body}”" else "Join me on VMP Messenger",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = TextMain
                )
                Text(
                    text = if (post != null) "${post.author} · ${post.group}" else "Personal invite · Open in browser or app",
                    fontSize = 11.sp,
                    color = TextMuted
                )
                Text(
                    text = post?.url ?: "https://vmp.me/suman",
                    fontSize = 10.sp,
                    color = VmpPurple,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // Editable Pre-Filled Caption
        OutlinedTextField(
            value = caption,
            onValueChange = onCaptionChange,
            singleLine = true,
            label = { Text("Add a quick note", fontSize = 12.sp) },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(8.dp))

        // Mode Switch: Real Android Intent vs In-App WhatsApp Preview
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (useRealAndroidIntent) "Mode: Real Android Share Intent" else "Mode: In-App Recipient Preview",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextMuted
            )
            Switch(checked = useRealAndroidIntent, onCheckedChange = onToggleMode)
        }

        Spacer(Modifier.height(8.dp))

        // 3x2 External-Only Android Targets Grid
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            targets.chunked(3).forEach { rowTargets ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    rowTargets.forEach { target ->
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onTargetClick(target) }
                                .padding(vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .background(target.color),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(target.shortCode, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            }
                            Spacer(Modifier.height(5.dp))
                            Text(target.label, fontSize = 11.sp, color = TextMain)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
    }
}

@Composable
private fun RecipientPreviewOverlay(
    appName: String,
    post: FeedPost?,
    caption: String,
    joinClaimed: Boolean,
    coinsReady: Boolean,
    onSimulateJoin: () -> Unit,
    onClose: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(WaChatBg)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(WaHeader)
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
            }
            Spacer(Modifier.width(10.dp))
            Text("Alex", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Spacer(Modifier.weight(1f))
            Text(
                text = "$appName Preview",
                color = Color.White,
                fontSize = 11.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0x33FFFFFF))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.Bottom
        ) {
            Column(
                modifier = Modifier
                    .align(Alignment.End)
                    .fillMaxWidth(0.86f)
                    .clip(RoundedCornerShape(14.dp, 14.dp, 2.dp, 14.dp))
                    .background(WaBubble)
                    .padding(8.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0x14000000))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(82.dp)
                            .background(Brush.linearGradient(listOf(VmpPurple, VmpPurpleLight))),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = post?.body ?: "Join Suman on VMP",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp
                        )
                    }
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = if (post != null) "${post.author} on VMP Messenger" else "Suman invited you to VMP",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = TextMain
                        )
                        Text(post?.url ?: "https://vmp.me/suman", fontSize = 11.sp, color = TextMuted)
                        Text("Tap to view with rich Open Graph preview.", fontSize = 11.sp, color = TextMain)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(caption.ifBlank { "Check this out on VMP" }, fontSize = 14.sp, color = TextMain)
                Text("7:08 PM ✓✓", fontSize = 10.sp, color = TextMuted, modifier = Modifier.align(Alignment.End))
            }

            Spacer(Modifier.height(14.dp))

            Button(
                onClick = onSimulateJoin,
                colors = ButtonDefaults.buttonColors(containerColor = VmpGold, contentColor = TextMain),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = when {
                        joinClaimed && coinsReady -> "🎉 1,000 Coins Ready! Go Claim Platinum →"
                        joinClaimed -> "✓ +100 🪙 Credited — View Rewards →"
                        else -> "✨ Simulate Alex Installs & Joins VMP (+100 🪙)"
                    },
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )
            }

            Spacer(Modifier.height(8.dp))

            Button(
                onClick = onClose,
                colors = ButtonDefaults.buttonColors(containerColor = VmpPurple),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Done · Back to VMP", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun PlatinumUnlockedOverlay(onDismiss: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xDD0A090F))
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xFF14131B))
                .border(1.5.dp, VmpGold, RoundedCornerShape(22.dp))
                .padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("💎", fontSize = 38.sp)
            Spacer(Modifier.height(8.dp))
            Text("7 Days VMP Platinum Unlocked!", color = VmpGold, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(6.dp))
            Text("Redeemed with 1,000 VMP Coins — no card required.", color = Color(0xFFC7C5D6), fontSize = 12.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(16.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF1E1C28))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Check, contentDescription = null, tint = VmpGold, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Get seen first in Discover & People You May Know", color = Color.White, fontSize = 12.sp)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Check, contentDescription = null, tint = VmpGold, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Reach more people with higher feed visibility", color = Color.White, fontSize = 12.sp)
                }
            }

            Spacer(Modifier.height(18.dp))
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = VmpGold, contentColor = TextMain),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Start Using Platinum", fontWeight = FontWeight.Bold)
            }
        }
    }
}

private fun launchAndroidExternalShare(context: Context, targetPackage: String?, text: String) {
    val baseIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }

    if (targetPackage != null) {
        val targeted = Intent(baseIntent).apply { setPackage(targetPackage) }
        try {
            context.startActivity(targeted)
            return
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "App not installed — opening Android Sharesheet", Toast.LENGTH_SHORT).show()
        }
    }
    // Production analytics note: pass a PendingIntent.intentSender here to read Intent.EXTRA_CHOSEN_COMPONENT
    val chooser = Intent.createChooser(baseIntent, "Share via VMP Messenger")
    context.startActivity(chooser)
}

private fun copyToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("VMP Link", text))
    Toast.makeText(context, "Copied: $text", Toast.LENGTH_SHORT).show()
}

private fun nowTime(): String = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())