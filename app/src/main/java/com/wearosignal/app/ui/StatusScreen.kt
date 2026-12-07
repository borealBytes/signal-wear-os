package com.wearosignal.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import com.wearosignal.app.account.AccountStore
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.view.WindowManager
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.foundation.lazy.ScalingLazyListState
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text
import com.wearosignal.app.AppDeps
import com.wearosignal.app.BuildConfig
import com.wearosignal.app.R
import com.wearosignal.app.poll.PollScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

/**
 * Liquid Glass Wear OS Settings screen: centered frosted glass cards with glowing cyan-blue
 * switches, circular interval pills (1m / 5m / 15m), Clear Chats card, and circular Unlink button.
 */
@Composable
fun StatusScreen(
  onChatsCleared: () -> Unit = {},
  onUnlinked: () -> Unit = {}
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val account = AppDeps.account
  var section by remember { mutableStateOf<SettingsSection?>(null) }
  androidx.activity.compose.BackHandler(enabled = section != null) { section = null }
  val listState = remember(section) { ScalingLazyListState() }
  var intervalMinutes by remember { mutableIntStateOf(account.pollIntervalMinutes) }
  var backgroundPolling by remember { mutableStateOf(account.backgroundPollingEnabled) }
  var readReceipts by remember { mutableStateOf(account.sendReadReceipts) }
  var lockscreenPrivacy by remember { mutableStateOf(account.lockscreenPrivacyEnabled) }
  var mainStyle by remember { mutableStateOf(account.mainButtonStyle) }
  var mainPosition by remember { mutableStateOf(account.orbPosition) }
  var notifPreview by remember { mutableStateOf(account.notificationPreview) }
  var receivePush by remember { mutableStateOf(account.receivePushEnabled) }
  var previewLines by remember { mutableStateOf(account.previewLines) }
  var screenshotProtection by remember { mutableStateOf(account.screenshotProtectionEnabled) }
  val dialSlots = remember { account.dialEmojis.toMutableStateList() }
  var editingSlot by remember { mutableStateOf<Int?>(null) }
  var override by remember { mutableStateOf(account.phoneConnectedOverride) }
  var confirmClearChats by remember { mutableStateOf(false) }
  var confirmUnlink by remember { mutableStateOf(false) }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Brush.radialGradient(colors = listOf(GlassColors.WindowTop, GlassColors.WindowBottom)))
  ) {
    ScalingLazyColumn(
      state = listState,
      contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 26.dp, bottom = 34.dp, start = 16.dp, end = 16.dp)
    ) {
      item {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 6.dp)
        ) {
          Text(
            text = section?.title ?: stringResource(R.string.conversations_settings),
            style = MaterialTheme.typography.title3.copy(fontWeight = FontWeight.Bold),
            color = GlassColors.Ink,
            textAlign = TextAlign.Center
          )
          if (section != null) {
            Text(
              text = "back · swipe from the left edge",
              style = MaterialTheme.typography.caption3,
              color = GlassColors.TextSecondary,
              textAlign = TextAlign.Center,
              modifier = Modifier.padding(top = 2.dp)
            )
          }
          Text(
            text = account.e164 ?: stringResource(R.string.status_not_linked),
            style = MaterialTheme.typography.caption2,
            color = GlassColors.AccentCyan,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 2.dp).shotBlur("phone:acct")
          )
          val last = account.lastPollAt
          Text(
            text = if (last == 0L) {
              stringResource(R.string.status_never_polled)
            } else {
              stringResource(R.string.status_last_poll, DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(last)))
            },
            style = MaterialTheme.typography.caption3,
            color = GlassColors.TextSecondary,
            textAlign = TextAlign.Center
          )
          if (account.demoModeEnabled) {
            Chip(
              label = { Text(stringResource(R.string.status_demo_exit)) },
              onClick = {
                scope.launch {
                  withContext(Dispatchers.IO) { AppDeps.clearAllLocalData(context) }
                  onUnlinked()
                }
              },
              colors = ChipDefaults.secondaryChipColors(),
              modifier = Modifier.padding(top = 6.dp)
            )
          }
        }
      }

      if (section == null) {
        item {
          Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            SettingsSection.entries.forEach { s ->
              Column(
                modifier = Modifier
                  .fillMaxWidth(0.94f)
                  .padding(vertical = 3.dp)
                  .liquidGlassSurface(shape = RoundedCornerShape(24.dp))
                  .clickable { section = s }
                  .padding(horizontal = 14.dp, vertical = 10.dp)
              ) {
                Text(
                  text = s.title,
                  style = MaterialTheme.typography.caption1.copy(fontWeight = FontWeight.Bold),
                  color = GlassColors.Ink
                )
                Text(text = s.sub + "   ›", style = MaterialTheme.typography.caption3, color = GlassColors.TextSecondary)
              }
            }
          }
        }
      }
      if (section == SettingsSection.STORAGE) {
      item {
        StorageCard()
      }
      }

      if (section == SettingsSection.PRIVACY) {
      item {
        PinCard()
      }
      }

      if (section == SettingsSection.ACCOUNT) {
        item {
                  // swo.34 (upstream W3 ported): Safety Numbers verification, one tap per 1:1
                  // chat — the 60 digits that prove the E2E keys match, rendered big for a wrist.
                  var safetyPeer by remember { mutableStateOf<String?>(null) }
                  Box(
                    modifier = Modifier
                      .fillMaxWidth()
                      .clip(RoundedCornerShape(22.dp))
                      .background(GlassColors.GlassBottom)
                      .border(1.dp, GlassColors.RimTop, RoundedCornerShape(22.dp))
                      .clickable { safetyPeer = "" }
                      .padding(horizontal = 16.dp, vertical = 12.dp)
                  ) {
                    Column {
                      Text("Safety numbers", style = MaterialTheme.typography.title3, color = GlassColors.Ink)
                      Text("verify encryption per chat", style = MaterialTheme.typography.caption3, color = GlassColors.InkMuted)
                    }
                  }
                  if (safetyPeer != null) {
                    val chats = AppDeps.messages.conversations().filter { !it.isGroup }
                    if (safetyPeer == "") {
                      Dialog(onDismissRequest = { safetyPeer = null }) {
                        Column(
                          modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xF0050709))
                            .verticalScroll(rememberScrollState())
                            .padding(top = 26.dp, bottom = 34.dp),
                          horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                          Text("Which chat?", style = MaterialTheme.typography.title3, color = GlassColors.Ink)
                          chats.forEach { c ->
                            Box(
                              modifier = Modifier
                                .padding(top = 8.dp)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(GlassColors.GlassBottom)
                                .clickable { safetyPeer = c.peer }
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                            ) { Text(c.title, style = MaterialTheme.typography.body2, color = GlassColors.Ink) }
                          }
                          if (chats.isEmpty()) Text("No 1:1 chats yet", style = MaterialTheme.typography.body2, color = GlassColors.InkMuted)
                        }
                      }
                    } else {
                      val digits = remember(safetyPeer) {
                        com.wearosignal.app.crypto.SafetyNumberHelper.computeFormattedSafetyNumber(safetyPeer!!)
                      }
                      Dialog(onDismissRequest = { safetyPeer = null }) {
                        Column(
                          modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xF0050709))
                            .padding(top = 26.dp, bottom = 34.dp),
                          horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                          Text(chats.firstOrNull { it.peer == safetyPeer }?.title ?: "Chat",
                            style = MaterialTheme.typography.title3, color = GlassColors.Ink)
                          if (digits == null) {
                            Text("Keys not exchanged yet — message each other first.",
                              style = MaterialTheme.typography.body2, color = GlassColors.InkMuted,
                              textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                          } else {
                            digits.forEach { row ->
                              Text(row, style = MaterialTheme.typography.title3, color = GlassColors.Ink,
                                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                                modifier = Modifier.padding(top = 6.dp))
                            }
                            Text("Match these with their device.", style = MaterialTheme.typography.caption3,
                              color = GlassColors.InkMuted, modifier = Modifier.padding(top = 8.dp))
                          }
                        }
                      }
                    }
                  }
                }
        }
      if (section == SettingsSection.DELIVERY) {
      item {
        GlassToggleCard(
          title = stringResource(R.string.status_notifications),
          subtitle = if (backgroundPolling) {
            stringResource(R.string.status_polls_every, intervalMinutes)
          } else {
            stringResource(R.string.status_phone_forwards)
          },
          checked = backgroundPolling,
          onCheckedChange = { checked ->
            backgroundPolling = checked
            account.backgroundPollingEnabled = checked
            PollScheduler.scheduleNext(context)
          }
        )
      }
      }

      if (section == SettingsSection.DELIVERY) {
      item {
        GlassToggleCard(
          title = "Instant receive",
          subtitle = if (receivePush) "Socket held open — pings land in seconds, uses more battery" else "Off — messages arrive on the poll schedule",
          checked = receivePush,
          onCheckedChange = { checked ->
            receivePush = checked
            account.receivePushEnabled = checked
            if (checked) com.wearosignal.app.receive.ReceiveService.start(context)
            else com.wearosignal.app.receive.ReceiveService.stop(context)
          }
        )
      }
      }

      if (section == SettingsSection.DELIVERY) {
      if (backgroundPolling) {
        item {
          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
          ) {
            listOf(1, 5, 15).forEach { mins ->
              val selected = intervalMinutes == mins
              Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                  .size(42.dp)
                  .then(if (selected) Modifier.liquidBlueGlowCircle() else Modifier.liquidGlassSurface(shape = CircleShape))
                  .clickable {
                    intervalMinutes = mins
                    account.pollIntervalMinutes = mins
                    PollScheduler.scheduleNext(context)
                  }
              ) {
                Text(
                  text = "${mins}m",
                  style = MaterialTheme.typography.caption1.copy(fontWeight = FontWeight.Bold),
                  color = GlassColors.Ink
                )
              }
            }
          }
        }
      }
      }

      if (section == SettingsSection.THEME) {
      // swo.35 (owner: "themes should be on a separate screen ... lots more options,
      // colors, all that sort of stuff that applies globally"): a dedicated page —
      // every scheme as a card with a live swatch, plus accent overrides that
      // recolour the glow/rim/selection of any scheme.
      item {
        val uiMode = androidx.compose.ui.platform.LocalContext.current.resources.configuration.uiMode
        Text(
          text = "Theme",
          style = MaterialTheme.typography.caption3,
          color = GlassColors.TextSecondary,
          modifier = Modifier.padding(top = 8.dp)
        )
        Column(
          verticalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier.padding(top = 4.dp)
        ) {
          ALL_THEMES.forEach { (mode, label) ->
            val selected = account.themeMode == mode.id
            val sw = schemeWithAccent(schemeFor(mode, uiMode), account.themeAccent)
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier
                .fillMaxWidth(0.94f)
                .clip(RoundedCornerShape(14.dp))
                .background(if (selected) sw.PinnedGlassTop else sw.GlassBottom)
                .border(1.dp, if (selected) sw.AccentCyan else sw.RimTop, RoundedCornerShape(14.dp))
                .clickable {
                  account.themeMode = mode.id
                  GlassColors.applyTheme(schemeWithAccent(schemeFor(mode, uiMode), account.themeAccent))
                  SwoThemeState.refresh()
                }
                .padding(horizontal = 10.dp, vertical = 7.dp)
            ) {
              Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                listOf(sw.GlassTop, sw.AccentCyan, sw.Ink).forEach { c ->
                  Box(
                    modifier = Modifier
                      .size(9.dp)
                      .clip(CircleShape)
                      .background(c)
                      .border(1.dp, sw.RimTop, CircleShape)
                  )
                }
              }
              Text(
                text = label,
                style = MaterialTheme.typography.caption1.copy(fontWeight = FontWeight.Bold),
                color = if (selected) sw.AccentCyan else sw.Ink,
                modifier = Modifier.weight(1f)
              )
              if (selected) Text("✓", style = MaterialTheme.typography.caption1, color = sw.AccentCyan)
            }
          }
        }
        Text(
          text = "Accent",
          style = MaterialTheme.typography.caption3,
          color = GlassColors.TextSecondary,
          modifier = Modifier.padding(top = 10.dp)
        )
        Row(
          horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
          modifier = Modifier.padding(top = 4.dp)
        ) {
          SwoAccent.entries.forEach { ac ->
            val sel = account.themeAccent == ac.id
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(ac.blue)
                .border(if (sel) 2.dp else 1.dp, if (sel) GlassColors.Ink else GlassColors.RimTop, CircleShape)
                .clickable {
                  account.themeAccent = ac.id
                  GlassColors.applyTheme(
                    schemeWithAccent(schemeFor(SwoThemeMode.fromId(account.themeMode), uiMode), ac.id)
                  )
                  SwoThemeState.refresh()
                }
            ) {
              if (sel) Text("✓", style = MaterialTheme.typography.caption1, color = Color.White)
            }
          }
        }
      }
      }

      if (section == SettingsSection.DELIVERY) {
      item {
        GlassToggleCard(
          title = stringResource(R.string.status_read_receipts),
          subtitle = stringResource(
            if (readReceipts) R.string.status_read_receipts_on_desc else R.string.status_read_receipts_off_desc
          ),
          checked = readReceipts,
          onCheckedChange = { checked ->
            readReceipts = checked
            account.sendReadReceipts = checked
          }
        )
      }
      }

      if (section == SettingsSection.PRIVACY) {
      item {
        GlassToggleCard(
          title = stringResource(R.string.status_lockscreen),
          subtitle = stringResource(
            if (lockscreenPrivacy) R.string.status_lockscreen_private_desc else R.string.status_lockscreen_show_desc
          ),
          checked = lockscreenPrivacy,
          onCheckedChange = { checked ->
            lockscreenPrivacy = checked
            account.lockscreenPrivacyEnabled = checked
          }
        )
      }
      }

      if (section == SettingsSection.PRIVACY) {
      item {
        GlassToggleCard(
          title = stringResource(R.string.status_screenshots),
          subtitle = stringResource(
            if (screenshotProtection) R.string.status_screenshots_on_desc else R.string.status_screenshots_off_desc
          ),
          checked = screenshotProtection,
          onCheckedChange = { checked ->
            screenshotProtection = checked
            account.screenshotProtectionEnabled = checked
            // Apply to the live window immediately (MainActivity.onResume re-reads it anyway).
            var ctx: android.content.Context = context
            while (ctx is android.content.ContextWrapper) {
              if (ctx is android.app.Activity) {
                if (checked) ctx.window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
                else ctx.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                break
              }
              ctx = ctx.baseContext
            }
          }
        )
      }
      }

      if (section == SettingsSection.THEME) {
      // ── Reaction dial (fork section, owner 2026-12-02: "in the settings you should be
      // able to set which emojis are built into the planets") ────────────────────────────
      item {
        val pool = (AccountStore.DEFAULT_DIAL_EMOJIS + AccountStore.DEFAULT_FAVORITE_EMOJIS).distinct()
        Column(
          modifier = Modifier
            .fillMaxWidth(0.94f)
            .padding(vertical = 3.dp)
            .liquidGlassSurface(shape = RoundedCornerShape(24.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
          Text(
            text = stringResource(R.string.status_dial_title),
            style = MaterialTheme.typography.caption1.copy(fontWeight = FontWeight.Bold),
            color = GlassColors.Ink
          )
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = stringResource(R.string.status_dial_desc),
            style = MaterialTheme.typography.caption3,
            color = GlassColors.TextSecondary
          )
          Spacer(modifier = Modifier.height(10.dp))
          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            dialSlots.forEachIndexed { i, e ->
              Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                  .size(38.dp)
                  .clip(CircleShape)
                  .background(if (i == editingSlot) GlassColors.PinnedGlassTop else GlassColors.RimTop, CircleShape)
                  .border(
                    if (i == editingSlot) 2.dp else 1.dp,
                    if (i == editingSlot) GlassColors.AccentCyan else GlassColors.RimTop, CircleShape
                  )
                  .clickable { editingSlot = i }
              ) { Text(text = e, fontSize = 18.sp) }
            }
          }
          Spacer(modifier = Modifier.height(8.dp))
          pool.chunked(7).forEach { rowE ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              rowE.forEach { e ->
                Box(
                  contentAlignment = Alignment.Center,
                  modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(if (e == pool.getOrNull(editingSlot ?: -1)) GlassColors.AccentGlow.copy(alpha = 0.45f) else GlassColors.RimBottom)
                    .clickable {
                      val slot = editingSlot ?: 0
                      dialSlots[slot] = e
                      account.dialEmojis = dialSlots
                    }
                ) { Text(text = e, fontSize = 14.sp) }
              }
            }
            Spacer(modifier = Modifier.height(6.dp))
          }
          Text(
            text = stringResource(R.string.status_dial_reset),
            style = MaterialTheme.typography.caption3.copy(fontWeight = FontWeight.Bold),
            color = GlassColors.AccentCyan,
            modifier = Modifier
              .align(Alignment.CenterHorizontally)
              .clickable {
                dialSlots.clear()
                dialSlots += AccountStore.DEFAULT_DIAL_EMOJIS
                account.dialEmojis = dialSlots
                editingSlot = null
              }
          )
        }
      }
      }

      if (section == SettingsSection.THEME) {
      // ── Main button (fork section, orb-redesign) ─────────────────────────────
      item {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier
            .fillMaxWidth(0.94f)
            .padding(vertical = 3.dp)
            .liquidGlassSurface(shape = RoundedCornerShape(24.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
          Text(
            text = stringResource(R.string.main_button_section),
            style = MaterialTheme.typography.caption1.copy(fontWeight = FontWeight.Bold),
            color = GlassColors.Ink,
            textAlign = TextAlign.Center
          )
          Spacer(modifier = Modifier.height(8.dp))
          Text(
            text = stringResource(R.string.main_button_style),
            style = MaterialTheme.typography.caption3,
            color = GlassColors.TextSecondary
          )
          Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            modifier = Modifier.padding(top = 4.dp)
          ) {
            MainButtonPreview(
              selected = mainStyle == "glass",
              onClick = { mainStyle = "glass"; account.mainButtonStyle = "glass" }
            ) {
              Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(38.dp).liquidBlueGlowCircle()
              ) {
                Icon(painterResource(R.drawable.ic_settings), null, tint = GlassColors.Ink, modifier = Modifier.size(18.dp))
              }
            }
            MainButtonPreview(
              selected = mainStyle == "orb",
              onClick = { mainStyle = "orb"; account.mainButtonStyle = "orb" }
            ) {
              OrbButton(glyphRes = R.drawable.ic_settings, contentDescription = null, onTap = { mainStyle = "orb"; account.mainButtonStyle = "orb" }, diameter = 38.dp)
            }
          }
          
        }
      }
      }

      if (section == SettingsSection.THEME) {
            // Orb position row (fork addition): where the single orb floats on the home pair.
      item {
        Text(
          text = stringResource(R.string.main_button_position),
          style = MaterialTheme.typography.caption3,
          color = GlassColors.TextSecondary,
          modifier = Modifier.padding(top = 8.dp)
        )
        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
          modifier = Modifier.padding(top = 4.dp)
        ) {
          listOf(
            "bottom-left" to R.string.orb_position_left,
            "bottom-center" to R.string.orb_position_center,
            "bottom-right" to R.string.orb_position_right
          ).forEach { (value, labelRes) ->
            MainButtonPreview(
              selected = mainPosition == value,
              onClick = { mainPosition = value; account.orbPosition = value }
            ) {
              Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                  .size(44.dp)
                  .clip(CircleShape)
                  .background(Color(0xFF10161F))
                  .border(1.dp, if (mainPosition == value) GlassColors.AccentCyan else GlassColors.RimTop, CircleShape)
              ) {
                Text(
                  text = stringResource(labelRes),
                  style = MaterialTheme.typography.caption3,
                  maxLines = 1,
                  softWrap = false,
                  color = if (mainPosition == value) GlassColors.AccentCyan else GlassColors.Ink
                )
              }
            }
          }
        }
        Text(
          text = stringResource(R.string.orb_hold_hint),
          style = MaterialTheme.typography.caption3,
          color = GlassColors.TextSecondary,
          textAlign = TextAlign.Center,
          modifier = Modifier.padding(top = 6.dp)
        )
      }
      }

      if (section == SettingsSection.THEME) {
      // ── Text zoom rescue (the Wear Kit's Settings read-out + reset; pinched yourself
      // illegible? double-tap anywhere, or reset here) ──────────────────────────────────
      item {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier.fillMaxWidth()
        ) {
          Text(
            text = "Text zoom — ${"%.2f".format(account.uiTextScale)}×",
            style = MaterialTheme.typography.caption3,
            color = GlassColors.TextSecondary
          )
          Spacer(modifier = Modifier.height(6.dp))
          Row(modifier = Modifier.padding(top = 2.dp)) {
            MainButtonPreview(
              selected = false,
              onClick = { account.uiTextScale = 1f }
            ) {
              Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                  .size(44.dp)
                  .clip(CircleShape)
                  .background(Color(0xFF10161F))
                  .border(1.dp, GlassColors.AccentCyan, CircleShape)
              ) { Text("1.0×", style = MaterialTheme.typography.caption2, color = GlassColors.AccentCyan) }
            }
          }
        }
      }
      }

      if (section == SettingsSection.NOTIF) {
      // ── Message preview lines (fork section, owner 2026-12-02: "I want to choose how
      // many lines of message preview I could have") ────────────────────────────────
      item {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier.fillMaxWidth()
        ) {
          Text(
            text = "Message preview lines",
            style = MaterialTheme.typography.caption3,
            color = GlassColors.TextSecondary
          )
          Spacer(modifier = Modifier.height(6.dp))
          Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            modifier = Modifier.padding(top = 2.dp)
          ) {
            (0..5).forEach { n ->
              MainButtonPreview(
                selected = previewLines == n,
                onClick = { previewLines = n; account.previewLines = n }
              ) {
                Box(
                  contentAlignment = Alignment.Center,
                  modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF10161F))
                    .border(1.dp, if (previewLines == n) GlassColors.AccentCyan else GlassColors.RimTop, CircleShape)
                ) {
                  Text(
                    text = n.toString(),
                    style = MaterialTheme.typography.caption2,
                    color = if (previewLines == n) GlassColors.AccentCyan else GlassColors.Ink
                  )
                }
              }
            }
          }
        }
      }
      }

      if (section == SettingsSection.NOTIF) {
      // ── Notification preview privacy (fork section) ───────────────────────────
      item {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier
            .fillMaxWidth(0.94f)
            .padding(vertical = 3.dp)
            .liquidGlassSurface(shape = RoundedCornerShape(24.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
          Text(
            text = stringResource(R.string.notif_preview_section),
            style = MaterialTheme.typography.caption1.copy(fontWeight = FontWeight.Bold),
            color = GlassColors.Ink,
            textAlign = TextAlign.Center
          )
          Spacer(modifier = Modifier.height(6.dp))
          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            modifier = Modifier.padding(top = 2.dp)
          ) {
            listOf(
              "full" to R.string.notif_preview_full,
              "sender" to R.string.notif_preview_who,
              "body" to R.string.notif_preview_text,
              "none" to R.string.notif_preview_none
            ).forEach { (value, labelRes) ->
              MainButtonPreview(
                selected = notifPreview == value,
                onClick = { notifPreview = value; account.notificationPreview = value }
              ) {
                Box(
                  contentAlignment = Alignment.Center,
                  modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF10161F))
                    .border(1.dp, if (notifPreview == value) GlassColors.AccentCyan else GlassColors.RimTop, CircleShape)
                ) {
                  Text(
                    text = stringResource(labelRes),
                    style = MaterialTheme.typography.caption3,
                    maxLines = 1,
                    softWrap = false,
                    color = if (notifPreview == value) GlassColors.AccentCyan else GlassColors.Ink
                  )
                }
              }
            }
          }
          Text(
            text = stringResource(R.string.notif_preview_hint),
            style = MaterialTheme.typography.caption3,
            color = GlassColors.TextSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 6.dp)
          )
        }
      }
      }

      if (section == SettingsSection.DELIVERY) {
      if (BuildConfig.DEBUG) {
        item {
          Chip(
            label = {
              Text(
                when (override) {
                  null -> stringResource(R.string.status_phone_auto)
                  true -> stringResource(R.string.status_phone_connected)
                  false -> stringResource(R.string.status_phone_away)
                }
              )
            },
            onClick = {
              override = when (override) {
                null -> true
                true -> false
                false -> null
              }
              account.phoneConnectedOverride = override
            },
            colors = ChipDefaults.secondaryChipColors(),
            modifier = Modifier.fillMaxWidth()
          )
        }
      }
      }

      if (section == SettingsSection.PRIVACY) {
      // Frosted Clear All Chats card
      item {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .liquidGlassSurface(shape = RoundedCornerShape(24.dp))
            .clickable {
              if (!confirmClearChats) {
                confirmClearChats = true
              } else {
                confirmClearChats = false
                scope.launch {
                  withContext(Dispatchers.IO) {
                    AppDeps.messages.clearAllChats()
                    AppDeps.account.pinnedPeers = emptyList()
                  }
                  onChatsCleared()
                }
              }
            }
            .padding(horizontal = 14.dp, vertical = 11.dp)
        ) {
          Text(
            text = stringResource(
              if (confirmClearChats) R.string.status_clear_chats_confirm else R.string.status_clear_chats
            ),
            style = MaterialTheme.typography.caption1.copy(fontWeight = FontWeight.Bold),
            color = if (confirmClearChats) Color(0xFFFF8A80) else GlassColors.Ink,
            textAlign = TextAlign.Center
          )
          Text(
            text = stringResource(R.string.status_clear_chats_desc),
            style = MaterialTheme.typography.caption3,
            color = GlassColors.TextSecondary,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
      }
      }

      if (section == SettingsSection.ACCOUNT) {
      // Circular Unlink Watch button
      item {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
        ) {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .size(50.dp)
              .clip(CircleShape)
              .background(
                Brush.radialGradient(
                  if (confirmUnlink) listOf(Color(0xFFEF4444), Color(0xFF991B1B))
                  else listOf(Color(0xFF7F1D1D), Color(0xFF450A0A))
                )
              )
              .clickable {
                if (!confirmUnlink) {
                  confirmUnlink = true
                } else {
                  scope.launch {
                    withContext(Dispatchers.IO) { AppDeps.clearAllLocalData(context) }
                    onUnlinked()
                  }
                }
              }
          ) {
            Icon(
              painter = painterResource(R.drawable.ic_logout),
              contentDescription = stringResource(R.string.status_unlink),
              tint = GlassColors.Ink,
              modifier = Modifier.size(22.dp)
            )
          }
          Text(
            text = stringResource(
              if (confirmUnlink) R.string.status_unlink_confirm else R.string.status_unlink
            ),
            style = MaterialTheme.typography.caption2,
            color = if (confirmUnlink) Color(0xFFFF8A80) else GlassColors.TextSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 4.dp)
          )
        }
      }
      }

      if (section == SettingsSection.ACCOUNT) {
      item {
        Text(
          text = "${stringResource(R.string.app_name)} v${BuildConfig.VERSION_NAME}\n${stringResource(R.string.status_about)}",
          style = MaterialTheme.typography.caption3,
          color = GlassColors.TextSecondary,
          textAlign = TextAlign.Center,
          modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 14.dp)
        )
      }
      }
    }
  }
}

/**
 * Selectable circular preview slot for the Main button section: renders [content] and rings it
 * with the Signal cyan rim when selected.
 */
@Composable
private fun MainButtonPreview(
  selected: Boolean,
  onClick: () -> Unit,
  content: @Composable () -> Unit
) {
  Box(
    contentAlignment = Alignment.Center,
    modifier = Modifier
      .size(46.dp)
      .clip(CircleShape)
      .border(
        width = if (selected) 2.dp else 0.dp,
        color = GlassColors.AccentCyan,
        shape = CircleShape
      )
      .clickable(onClick = onClick),
  ) {
    content()
  }
}

/**
 * Media-cache settings: live per-bucket usage plus −/+ steppers for the four budgets
 * (images, full-res window, video, files). Saving runs the cache policy immediately.
 */
/** Optional Signal-style app-lock PIN: PBKDF2 verifier in prefs, keypad entry, change/remove. */
@Composable
private fun PinCard() {
  val account = AppDeps.account
  var hasPin by remember { mutableStateOf(account.hasPin) }
  var stage by remember { mutableStateOf("idle") } // idle | enter | confirm | verify | verify-then-remove
  var first by remember { mutableStateOf("") }
  var error by remember { mutableStateOf<String?>(null) }
  Column(
    modifier = Modifier
      .fillMaxWidth(0.94f)
      .clip(RoundedCornerShape(18.dp))
      .background(GlassColors.PinnedGlassTop)
      .padding(horizontal = 16.dp, vertical = 12.dp)
  ) {
    Text(
      text = stringResource(R.string.conversations_settings) + " \u00b7 App lock",
      style = MaterialTheme.typography.title3,
      color = GlassColors.AccentCyan
    )
    if (stage == "idle") {
      Text(
        text = if (hasPin) "PIN protects this app on every opening."
        else "Optional 4\u20138 digit PIN, like Signal. The app re-locks whenever it goes to the background.",
        style = MaterialTheme.typography.caption2,
        color = GlassColors.TextSecondary
      )
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
      ) {
        Chip(
          label = { Text(if (hasPin) "Change" else "Set PIN") },
          onClick = { stage = if (hasPin) "verify" else "enter"; first = ""; error = null },
          colors = ChipDefaults.secondaryChipColors()
        )
        if (hasPin) {
          Chip(
            label = { Text("Remove") },
            onClick = { stage = "verify-then-remove"; first = ""; error = null },
            colors = ChipDefaults.secondaryChipColors()
          )
        }
      }
    } else {
      PinPad(
        prompt = when (stage) {
          "enter" -> "Choose a PIN"
          "confirm" -> "Repeat the PIN"
          "verify", "verify-then-remove" -> "Enter current PIN"
          else -> ""
        },
        error = error,
        onSubmit = { pin ->
          when (stage) {
            "enter" -> { first = pin; stage = "confirm"; error = null }
            "confirm" -> {
              if (pin == first) {
                account.setPin(pin); hasPin = true; stage = "idle"; error = null
              } else { error = "Didn\u2019t match \u2014 start again"; stage = "enter"; first = "" }
            }
            "verify", "verify-then-remove" -> {
              if (account.checkPin(pin)) {
                if (stage == "verify-then-remove") { account.clearPin(); hasPin = false }
                else account.setPin(pin)
                stage = "idle"; error = null
              } else error = "Wrong PIN"
            }
          }
        }
      )
      Chip(
        label = { Text("Cancel") },
        onClick = { stage = "idle"; error = null },
        colors = ChipDefaults.secondaryChipColors(),
        modifier = Modifier.padding(top = 4.dp)
      )
    }
  }
}

@Composable
private fun StorageCard() {
  val scope = rememberCoroutineScope()
  val account = AppDeps.account
  var images by remember { mutableIntStateOf(account.cacheImageMb) }
  var fullres by remember { mutableIntStateOf(account.cacheFullResMb) }
  var video by remember { mutableIntStateOf(account.cacheVideoMb) }
  var audio by remember { mutableIntStateOf(account.cacheAudioMb) }
  var files by remember { mutableIntStateOf(account.cacheFileMb) }
  var total by remember { mutableIntStateOf(account.cacheGlobalMb) }
  var usage by remember { mutableStateOf(AppDeps.attachments.usage()) }
  var caps by remember { mutableStateOf(AppDeps.attachments.effectiveCaps(account)) }
  fun apply(budgets: () -> Unit) {
    scope.launch {
      budgets()
      withContext(Dispatchers.IO) {
        AppDeps.attachments.maintenance()
        usage = AppDeps.attachments.usage()
        caps = AppDeps.attachments.effectiveCaps(account)
      }
    }
  }
  fun fmt(bytes: Long): String = when {
    bytes >= 1_048_576 -> "%.1f MB".format(bytes / 1_048_576.0)
    bytes >= 1024 -> "%d KB".format(bytes / 1024)
    else -> "%d B".format(bytes)
  }
  @Composable
  fun bucketBar(label: String, used: Long, capMb: Int) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(text = label, style = MaterialTheme.typography.caption1, color = GlassColors.Ink, maxLines = 1, modifier = Modifier.weight(1f))
        Text(
          text = fmt(used) + " / " + capMb + " MB",
          style = MaterialTheme.typography.caption1,
          color = GlassColors.TextSecondary
        )
      }
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(6.dp)
          .clip(RoundedCornerShape(3.dp))
          .background(GlassColors.RimTop)
      ) {
        Box(
          modifier = Modifier
            .fillMaxWidth((used.toFloat() / (capMb * 1_048_576L)).coerceIn(0f, 1f))
            .fillMaxHeight()
            .clip(RoundedCornerShape(3.dp))
            .background(GlassColors.AccentCyan)
        )
      }
    }
  }
  @Composable
  fun stepper(title: String, value: Int, onChange: (Int) -> Unit) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
      modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
    ) {
      Text(text = title, style = MaterialTheme.typography.caption1, color = GlassColors.Ink, maxLines = 2, modifier = Modifier.weight(1f))
      Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier.size(36.dp).clip(CircleShape).background(GlassColors.BubbleIncoming)
            .border(1.dp, GlassColors.RimTop, CircleShape)
            .clickable { val v = (value - 10).coerceIn(10, 2000); onChange(v); apply { } }
        ) { Text("\u2212", color = GlassColors.Ink, style = MaterialTheme.typography.title3) }
        Text(
          text = " $value MB ",
          style = MaterialTheme.typography.caption1,
          color = GlassColors.AccentCyan,
          modifier = Modifier.padding(horizontal = 4.dp)
        )
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier.size(36.dp).clip(CircleShape).background(GlassColors.BubbleIncoming)
            .border(1.dp, GlassColors.RimTop, CircleShape)
            .clickable { val v = (value + 10).coerceIn(10, 2000); onChange(v); apply { } }
        ) { Text("+", color = GlassColors.Ink, style = MaterialTheme.typography.title3) }
      }
    }
  }
  Column(
    modifier = Modifier
      .fillMaxWidth(0.94f)
      .clip(RoundedCornerShape(18.dp))
      .background(GlassColors.PinnedGlassTop)
      .padding(horizontal = 16.dp, vertical = 12.dp)
  ) {
    Text(
      text = stringResource(R.string.conversations_settings) + " \u00b7 Storage",
      style = MaterialTheme.typography.title3,
      color = GlassColors.AccentCyan
    )
    bucketBar("Total (all media)", usage.totalBytes, caps.globalMb)
    bucketBar("Images", usage.imagesBytes, caps.imagesMb)
    bucketBar("\u2514 full-res newest", usage.fullResImagesBytes, caps.fullResMb)
    bucketBar("Video", usage.videosBytes, caps.videoMb)
    bucketBar("Voice notes", usage.audioBytes, caps.audioMb)
    bucketBar("Files & stickers", usage.filesBytes, caps.filesMb)
    if (caps.scale < 0.999f) {
      Text(
        text = "Total budget tight \u2014 caps scaled to ${(caps.scale * 100).toInt()}%",
        style = MaterialTheme.typography.caption3,
        color = GlassColors.TextSecondary
      )
    }
    stepper("Total cap", total) { v -> total = v; apply { account.cacheGlobalMb = v } }
    stepper("Images cap", images) { v -> images = v; apply { account.cacheImageMb = v } }
    stepper("Full-res window", fullres) { v -> fullres = v; apply { account.cacheFullResMb = v } }
    stepper("Video cap", video) { v -> video = v; apply { account.cacheVideoMb = v } }
    stepper("Voice cap", audio) { v -> audio = v; apply { account.cacheAudioMb = v } }
    stepper("Files cap", files) { v -> files = v; apply { account.cacheFileMb = v } }
    Chip(
      label = { Text("Reclaim space now") },
      onClick = { apply { } },
      colors = ChipDefaults.secondaryChipColors(),
      modifier = Modifier.padding(top = 6.dp)
    )
  }
}

/** swo.29 (owner: "settings is quite getting long to scroll... make it a tree you
 * dig down into"): the six settings sections behind the drill-down cards. */
enum class SettingsSection(val title: String, val sub: String) {
  DELIVERY("Delivery", "polling, instant receive, receipts"),
  NOTIF("Notifications", "preview style and lines"),
  THEME("Theme", "styles, accents, orb, dial, zoom"),
  PRIVACY("Privacy", "app lock, screenshots, chats"),
  STORAGE("Storage", "media cache budgets"),
  ACCOUNT("Account", "unlink, version")
}
