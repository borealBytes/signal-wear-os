package com.wearosignal.app.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.hypot
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import kotlinx.coroutines.delay
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.rotary.RotaryScrollableDefaults
import androidx.wear.compose.foundation.rotary.rotaryScrollable
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.CircularProgressIndicator
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text
import com.wearosignal.app.BuildConfig
import com.wearosignal.app.R
import com.wearosignal.app.messages.ConversationRow

/**
 * The home LIST page (page 0 of the HomeScreen pair): frosted glass chat cards (pinned chats first
 * with 📌, relative age in cyan, long-press to pin/unpin or delete). All actions live on the single
 * orb owned by HomeScreen — this page is content only.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ConversationsScreen(
  conversations: List<ConversationRow>,
  pinnedPeers: List<String>,
  hasMore: Boolean,
  polling: Boolean,
  pollProgress: String?,
  pollStatus: String?,
  onLoadMore: () -> Unit,
  onOpen: (ConversationRow) -> Unit,
  onTogglePin: (ConversationRow) -> Boolean,
  onDeleteConversation: (ConversationRow) -> Unit,
  onCall: (ConversationRow) -> Unit
) {
  val listState = rememberScalingLazyListState()
  var selectedForMenu by remember { mutableStateOf<ConversationRow?>(null) }
  var infoFor by remember { mutableStateOf<ConversationRow?>(null) }   // swo.23 info orb → chat info
  androidx.compose.runtime.LaunchedEffect(selectedForMenu, infoFor) {
    com.wearosignal.app.AppDeps.chatMenuOpen.value = selectedForMenu != null || infoFor != null
  }
  var confirmDelete by remember { mutableStateOf(false) }
  var pinLimitNotice by remember { mutableStateOf(false) }
  // 'Hold to call' feedback for too-short taps on the call key (buttons never silent).

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(
        Brush.radialGradient(
          colors = listOf(GlassColors.WindowTop, GlassColors.WindowBottom)
        )
      )
  ) {
    val pinch = remember { mutableFloatStateOf(com.wearosignal.app.AppDeps.account.uiTextScale) }
    LaunchedEffect(pinch.floatValue) { com.wearosignal.app.AppDeps.account.uiTextScale = pinch.floatValue }
    val rotaryBehavior = RotaryScrollableDefaults.snapBehavior(listState)
    val rotFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { rotFocus.requestFocus() } }
    ScaledUi(pinch.floatValue) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .pinchTextScale { f -> pinch.floatValue = UiFontScale.apply(pinch.floatValue, f) }
        .rawDoubleTap { pinch.floatValue = UiFontScale.DEFAULT }
    ) {
      ScalingLazyColumn(
      state = listState,
      // swo.36: round-safe scroll insets — edge rows clear the circular chord (owner:
      // 'make sure we don't have that overlapping text'); the first/last rows used to
      // sit on the extreme chords where the day header / timestamps clipped.
      contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 30.dp, bottom = 46.dp, start = 16.dp, end = 16.dp),
      modifier = Modifier
        .focusRequester(rotFocus).focusable().rotaryScrollable(rotaryBehavior, rotFocus, false)
    ) {
      item {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp)
        ) {
          Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.title3.copy(fontWeight = FontWeight.Bold),
            color = GlassColors.Ink,
            textAlign = TextAlign.Center
          )
          Text(
            text = "v${BuildConfig.VERSION_NAME}",
            style = MaterialTheme.typography.caption3,
            color = GlassColors.TextSecondary,
            textAlign = TextAlign.Center
          )
        }
      }

      if (polling) {
        item {
          Text(
            text = pollProgress ?: stringResource(R.string.conversations_checking),
            style = MaterialTheme.typography.caption3,
            color = GlassColors.AccentCyan,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)
          )
        }
      } else if (pollStatus != null) {
        item {
          Text(
            text = "⚠ $pollStatus",
            style = MaterialTheme.typography.caption3,
            color = Color(0xFFFFAB91),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)
          )
        }
      }

      if (conversations.isEmpty()) {
        item {
          Text(
            text = stringResource(R.string.conversations_empty),
            style = MaterialTheme.typography.caption1,
            color = GlassColors.TextSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp)
          )
        }
      } else {
        items(conversations.size) { i ->
          val conversation = conversations[i]
          val isPinned = conversation.peer in pinnedPeers
          val isSelfRow = conversation.peer == com.wearosignal.app.AppDeps.account.aci?.toString()
          Column(
            modifier = Modifier
              .fillMaxWidth(0.94f)
              .padding(vertical = 3.dp)
              .liquidGlassSurface(shape = RoundedCornerShape(22.dp), pinned = isPinned)
              .combinedClickable(
                onClick = { onOpen(conversation) },
                onLongClick = {
                  selectedForMenu = conversation
                  confirmDelete = false
                  pinLimitNotice = false
                  com.wearosignal.app.AppDeps.chatMenuOpen.value = true
                }
              )
              .padding(horizontal = 11.dp, vertical = 9.dp)
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
              Avatar(
                name = conversation.title,
                colorKey = conversation.peer,
                avatarKey = conversation.peer,
                size = 34.dp,
                modifier = Modifier.shotBlur("av:${conversation.peer}", active = !isSelfRow)
              )
              Column(modifier = Modifier.padding(start = 8.dp).weight(1f)) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  modifier = Modifier.fillMaxWidth()
                ) {
                  val prefix = if (isPinned) "📌 " else ""
                  val suffix = if (conversation.isGroup) " 👥" else ""
                  Text(
                    text = "$prefix${conversation.title}$suffix",
                    style = MaterialTheme.typography.caption1.copy(fontWeight = FontWeight.Bold),
                    color = GlassColors.Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = if (isSelfRow) Modifier.weight(1f)
                    else Modifier.weight(1f).shotBlur("name:${conversation.peer}")
                  )
                  Text(
                    text = formatShortAge(conversation.lastAt),
                    style = MaterialTheme.typography.caption3.copy(fontWeight = FontWeight.SemiBold),
                    color = GlassColors.AccentCyan,
                    modifier = Modifier.padding(start = 4.dp)
                  )
                }
                Text(
                  text = if (conversation.isGroup || conversation.lastFromSelf) {
                    "${conversation.lastSender}: ${conversation.lastBody}"
                  } else {
                    conversation.lastBody
                  },
                  style = MaterialTheme.typography.body2,
                  color = GlassColors.InkMuted,
                  // swo.26 (owner: "I want to choose how many lines of message preview I
                  // could have... as I zoom out... show more message preview"): settings
                  // pick 0-5; each zoom-out tier buys a bonus line — small text = more
                  // context, which is the whole point of zooming out.
                  maxLines = (com.wearosignal.app.AppDeps.account.previewLines +
                    when { pinch.floatValue < 0.78f -> 2; pinch.floatValue < 0.9f -> 1; else -> 0 }
                  ).coerceIn(0, 5),
                  overflow = TextOverflow.Ellipsis,
                  modifier = if (isSelfRow) Modifier.padding(top = 1.dp).shotBlur("ownprev:${conversation.peer}")
                  else Modifier.padding(top = 1.dp).shotBlur("prev:${conversation.peer}")
                )
              }
            }
          }
        }
      }

      if (hasMore) {
        item {
          Chip(
            label = { Text(stringResource(R.string.conversations_load_more)) },
            onClick = onLoadMore,
            colors = ChipDefaults.secondaryChipColors(),
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
          )
        }
      }

      // Clearance so scrolled content never hides behind the floating orb
      item { Spacer(modifier = Modifier.height(52.dp)) }
    }
      }
    }

    selectedForMenu?.let { target ->
      val isPinned = target.peer in pinnedPeers
      val isSelfRow = target.peer == com.wearosignal.app.AppDeps.account.aci?.toString()
      val canCall = !target.isGroup && !isSelfRow
      // swo.23 (owner: "planets too far away... an option to call... one of the 3 planets...
      // get rid of the phone button on the contact... a little info thing"): the orbit tightens
      // to 44dp and the menu is a 4-planet CROSS — ℹ️ up, 📞 right, 🗑 down, 📌 left — around the
      // chat's initial. The row phone button is retired; tap opens the chat, hold opens the orb.
      // Destructive stays at the bottom. 📞 only shows when a call is actually possible.
      // swo.24 (owner: "do the planets get bigger as you go towards them... because we want
      // that to happen too"): the cross inherits the reaction dial's MAGNETIC FOCUS. Touch
      // anywhere and slide — the planet nearest the finger swells to 1.35x, the others shrink
      // toward 0.55x (same distance law, same 140ms animation, same cyan lit ring). Release
      // over a planet fires it; release over nothing (or the initial) dismisses. One gesture
      // path, exactly like the dial — planets carry no separate clickables.
      // Seat map: 📞 top (1:1 only), 📌 right when a call seat exists else TOP, 🗑 bottom
      // (destructive keeps the bottom seat), ℹ️ left. No two planets ever share a seat.
      val seats: List<Triple<String, Offset, String>> = buildList {
        if (canCall) add(Triple("call", Offset(0f, -44f), "📞"))
        add(Triple("pin", Offset(if (canCall) 44f else 0f, if (canCall) 0f else -44f), "📌"))
        add(Triple("trash", Offset(0f, 44f), if (confirmDelete) "❗" else "🗑"))
        add(Triple("info", Offset(-44f, 0f), "ℹ️"))
      }
      var crossFocus by remember { mutableStateOf<Offset?>(null) }   // finger, dp from center
      val fire: (String) -> Unit = { id ->
        when (id) {
          "call" -> { selectedForMenu = null; onCall(target) }
          "info" -> { selectedForMenu = null; infoFor = target }
          "pin" -> { val ok = onTogglePin(target); if (ok) selectedForMenu = null else pinLimitNotice = true }
          "trash" -> if (!confirmDelete) confirmDelete = true
                     else { selectedForMenu = null
 onDeleteConversation(target) }
          else -> selectedForMenu = null
        }
      }
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(Color(0xEE050810))
          .pointerInput(target) {
            awaitEachGesture {
              val down = awaitFirstDown(requireUnconsumed = false)
              fun rel(p: Offset) = Offset((p.x - size.width / 2f) / density,
                                         (p.y - size.height / 2f) / density)
              crossFocus = rel(down.position)
              while (true) {
                val ev = awaitPointerEvent()
                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                if (!ch.pressed) break
                crossFocus = rel(ch.position); ch.consume()
              }
              val f = crossFocus
              val hit = f?.let { o ->
                seats.minByOrNull { hypot(o.x - it.second.x, o.y - it.second.y) }
                  ?.takeIf { hypot(o.x - it.second.x, o.y - it.second.y) < 20f }?.first
              }
              crossFocus = null
              fire(hit ?: "dismiss")
            }
          }
      ) {
        if (pinLimitNotice) {
          Text(
            text = stringResource(R.string.conversations_pin_limit),
            style = MaterialTheme.typography.caption3,
            color = Color(0xFFFFAB91),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter).padding(top = 10.dp)
          )
        }
        Box(modifier = Modifier.align(Alignment.Center), contentAlignment = Alignment.Center) {
          @Composable
          fun planet(id: String, at: Offset, glyph: String, bg: Color, ring: Color) {
            val f = crossFocus
            val d = if (f == null) Float.MAX_VALUE
                    else hypot(f.x - at.x, f.y - at.y)
            val hot = f != null && d < 20f
            // dial's law in flat space: 1.35 at the finger, floor .55 by 56dp out
            val target1 = if (f == null) 1f else (1.35f - 0.8f * (d / 56f)).coerceIn(0.55f, 1.35f)
            val scale by animateFloatAsState(target1, animationSpec = androidx.compose.animation.core.tween(140), label = "crossplanet")
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .offset(x = at.x.dp, y = at.y.dp)
                .graphicsLayer { scaleX = scale; scaleY = scale }
                .size(22.dp)
                .clip(CircleShape)
                .background(bg)
                .border(2.dp, if (hot) GlassColors.AccentCyan else ring, CircleShape)
            ) { Text(glyph, style = MaterialTheme.typography.title3) }
          }
          // center: chat initial — release here (or off-planet) = done
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .size(26.dp)
              .clip(CircleShape)
              .background(GlassColors.GlassTop)
              .border(2.dp, GlassColors.AccentCyan.copy(alpha = 0.8f), CircleShape)
          ) {
            Text(target.title.trim().take(1).uppercase(),
              style = MaterialTheme.typography.title3, color = GlassColors.Ink)
          }
          seats.forEach { (id, at, glyph) ->
            val bg = when {
              id == "call" -> Color(0xFF143024)
              id == "trash" && confirmDelete -> Color(0xFFD32F2F)
              id == "trash" -> Color(0xE62A1A24)
              id == "pin" && isPinned -> Color(0xFF1E2A44)
              else -> Color(0xE6141A24)
            }
            val ring = when {
              id == "call" -> Color(0x6666E0A8)
              id == "trash" && confirmDelete -> Color(0xFFFF8A80)
              id == "pin" && isPinned -> GlassColors.AccentCyan
              else -> Color(0x33FFFFFF)
            }
            planet(id, at, glyph, bg, ring)
          }
          Text(
            text = target.title,
            style = MaterialTheme.typography.caption3,
            color = GlassColors.TextSecondary,
            maxLines = 1,
            modifier = Modifier.offset(y = 82.dp)
          )
        }
      }
    }

    // swo.23: CHAT INFO — who this chat is: identity, and for groups every member by name.
    // Reached only from the ℹ️ planet, so the list itself stays two gestures deep.
    infoFor?.let { target ->
      val selfAci = com.wearosignal.app.AppDeps.account.aci?.toString()
      val memberAcis = if (target.isGroup)
        com.wearosignal.app.messages.GroupStateResolver.cachedMembers(target.peer) ?: emptyList()
      else emptyList()
      // member names: the contacts table (synced profile names), then any name seen
      // speaking in this thread; UUID-short only for true strangers.
      val nameByAci = HashMap<String, String>()
      com.wearosignal.app.AppDeps.messages.thread(target.peer, selfAci)
        .forEach { nameByAci.putIfAbsent(it.senderAci, it.sender) }
      if (memberAcis.isNotEmpty()) {
        com.wearosignal.app.AppDeps.database.readableDatabase.rawQuery(
          "SELECT aci, name FROM contacts WHERE aci IN (" +
            memberAcis.joinToString(",") { "?" } + ")", memberAcis.toTypedArray()
        ).use { c -> while (c.moveToNext()) nameByAci[c.getString(0)] = c.getString(1) }
      }
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(Color(0xFF050810))
          .clickable { infoFor = null }
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.Center,
          modifier = Modifier
            .align(Alignment.Center)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 24.dp)
        ) {
          Avatar(name = target.title, colorKey = target.peer, avatarKey = target.peer, size = 44.dp)
          Text(target.title, style = MaterialTheme.typography.title2, color = GlassColors.Ink,
            textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
          Text(
            if (target.isGroup) "${memberAcis.size + 1} members · group" else "Direct chat",
            style = MaterialTheme.typography.caption3, color = GlassColors.TextSecondary,
            modifier = Modifier.padding(top = 2.dp))
          if (target.isGroup && memberAcis.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            memberAcis.forEach { aci ->
              Text(nameByAci[aci] ?: aci.take(8) + "…",
                style = MaterialTheme.typography.body2, color = GlassColors.InkMuted,
                modifier = Modifier.padding(vertical = 2.dp))
            }
          } else if (!target.isGroup) {
            Spacer(modifier = Modifier.height(8.dp))
            Text("id " + target.peer.take(10) + "…",
              style = MaterialTheme.typography.caption3, color = GlassColors.TextSecondary)
          }
          if (target.isGroup && memberAcis.isEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text("members not synced yet",
              style = MaterialTheme.typography.caption3, color = GlassColors.TextSecondary)
          }
        }
        Text("✕", style = MaterialTheme.typography.title3, color = Color.White,
          textAlign = TextAlign.Center,
          modifier = Modifier
            .align(Alignment.TopCenter)
            .padding(top = 14.dp)
            .size(28.dp)
            .clip(CircleShape)
            .background(Color(0xE6141A24))
            .border(1.dp, Color(0x33FFFFFF), CircleShape)
            .clickable { infoFor = null })
      }
    }
  }
}
