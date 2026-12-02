package com.wearosignal.app.ui
import android.Manifest
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import com.wearosignal.app.AppDeps
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.focusable
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.onClick
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable

import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.delay
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.ui.layout.positionInRoot
import androidx.activity.compose.BackHandler
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.Button
import androidx.wear.compose.material.ButtonDefaults
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.CircularProgressIndicator
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.foundation.rotary.RotaryScrollableDefaults
import androidx.wear.compose.foundation.rotary.rotaryScrollable
import androidx.wear.compose.material.Text
import com.wearosignal.app.R
import com.wearosignal.app.messages.MessageRow
import com.wearosignal.app.messages.attachmentPlaceholder
import java.io.File
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
// Hermes Wear OS chat tokens (docs/SPEC.md shipped palette): both pills sit on the
// launcher-dark slate; the owner's timestamps ride the app accent blue.
private val INCOMING_BUBBLE = Color(0xFF1A1D22)
private val HERMES_SELF = Color(0xFF1E2A44)
private val HERMES_STAMP = Color(0xFF7A9CC6)
/** The fixed reaction palette (Signal's defaults) — a full emoji picker is unusable at watch size. */
// Owner ruling 2026-12-02: thumbs-up is the default reply (it is where the finger lands);
// the ring carries the rest of Signal’s six, the delete pair and the “+” — full 360°.
private val CENTER_REACTION = "👍"
private val REACTION_EMOJIS = listOf("❤️", "👎", "😂", "😮", "😢")
/**
 * One conversation as a chat: own messages right in the accent colour, incoming left;
 * group messages carry the sender's avatar and colour. Opens scrolled to the latest.
 * Long-pressing a bubble opens the reaction palette.
 */
@Composable
fun ThreadScreen(
  peer: String,
  title: String,
  isGroup: Boolean,
  messages: List<MessageRow>,
  favoriteEmojis: List<String>,
  polling: Boolean,
  pollProgress: String?,
  pollStatus: String?,
  sendingVoice: Boolean = false,
  voiceRequest: Int = 0,
  onPoll: () -> Unit,
  onReply: () -> Unit,
  onSendEmoji: (String) -> Unit,
  onReplaceFavoriteEmoji: (Int) -> Unit,
  onSendVoiceNote: (File) -> Unit,
  onReact: (MessageRow, String) -> Unit,
  onReactCustom: (MessageRow) -> Unit,
  onDeleteForMe: (MessageRow) -> Unit = {},
  onDeleteForEveryone: (MessageRow) -> Unit = {}
) {
  val context = LocalContext.current
  // items: title + messages + reply bar; messages load asynchronously,
  // so scroll to the latest when they arrive rather than at creation
  val listState = rememberScalingLazyListState()
  LaunchedEffect(messages.size) {
    if (messages.isNotEmpty()) {
      listState.scrollToItem(messages.size + 1)
    }
  }
  var reactingTo by remember { mutableStateOf<MessageRow?>(null) }
  var dialOrigin by remember { mutableStateOf(Offset.Zero) }
  var dialPointer by remember { mutableStateOf(Offset.Zero) }
  var dialHover by remember { mutableStateOf<String?>(null) }
  var dialHoverAt by remember { mutableLongStateOf(0L) }
  var dialFill by remember { mutableFloatStateOf(0f) }
  // SPIN lane (owner 2026-12-02, same contract as the Hermes orb dial's DialSpin): lateral
  // travel detents the ring one slot per step and the icons TRAVEL under the finger; a
  // release while engaged commits whatever is lit. 34dp ref step, 130ms snap.
  var dialSpinAccum by remember { mutableFloatStateOf(0f) }
  var dialPhase by remember { mutableFloatStateOf(0f) }
  var dialEngaged by remember { mutableStateOf(false) }
  val dialPhaseAnim by androidx.compose.animation.core.animateFloatAsState(
    dialPhase, androidx.compose.animation.core.tween(130), label = "dialspin")
  val densityPx = LocalDensity.current.density
  fun fireDial(msg: MessageRow, id: String?) {
    when {
      id == null -> {}
      id.startsWith("e:") -> onReact(msg, id.substring(2))
      id == "plus" -> onReactCustom(msg)
      id == "delMe" -> onDeleteForMe(msg)
      id == "delAll" -> onDeleteForEveryone(msg)
    }
  }
  fun dialMove(pos: Offset, canDelAll: Boolean) {
    val last = dialPointer
    dialPointer = pos
    val dx = pos.x - last.x
    dialSpinAccum += dx
    val step = 34f * densityPx   // DialSpin.SPIN_STEP_REF equivalent
    val n = if (canDelAll) 7 else 6   // plus + five reactions + delMe (+delAll on own msgs)
    while (dialSpinAccum >= step) { dialSpinAccum -= step; dialPhase += 360f / n; dialEngaged = true }
    while (dialSpinAccum <= -step) { dialSpinAccum += step; dialPhase -= 360f / n; dialEngaged = true }
    val id = dialHitTest(dialOrigin, pos, densityPx, canDelAll, dialPhaseAnim)
    if (id != dialHover) { dialHover = id; dialHoverAt = android.os.SystemClock.uptimeMillis() }
  }
  // Rim-fill ticker for the hovered planet: same half-second contract as hold-to-call.
  LaunchedEffect(dialHover) {
    while (dialHover != null) {
      dialFill = ((android.os.SystemClock.uptimeMillis() - dialHoverAt) / 500f).coerceIn(0f, 1f)
      delay(30)
    }
    dialFill = 0f
  }
  var showVoiceRecorder by remember { mutableStateOf(false) }
  var showChatSettings by remember { mutableStateOf(false) }
  var playingVideoPath by remember { mutableStateOf<String?>(null) }
  var fullImagePath by remember { mutableStateOf<String?>(null) }
  var localError by remember { mutableStateOf<String?>(null) }
  val checkingText = stringResource(R.string.conversations_checking)
  val sendingVoiceText = stringResource(R.string.thread_voice_sending)
  val micPermissionLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.RequestPermission()
  ) { granted ->
    if (granted) {
      localError = null
      showVoiceRecorder = true
    } else {
      localError = context.getString(R.string.thread_voice_mic_needed)
    }
  }
  fun startVoiceRecording() {
    if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
      localError = null
      showVoiceRecorder = true
    } else {
      micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }
  }
  // The home orb's 'talk' action bumps this counter; >0 opens the recorder here.
  LaunchedEffect(voiceRequest) { if (voiceRequest > 0) startVoiceRecording() }
  Box(modifier = Modifier.fillMaxSize().onPreviewKeyEvent { e ->
    android.util.Log.d("SwoKeys", "thread key: ${e.key} type=${e.type}")
    false
  }) {
    val pinch = remember { mutableFloatStateOf(AppDeps.account.uiTextScale) }
    LaunchedEffect(pinch.floatValue) { AppDeps.account.uiTextScale = pinch.floatValue }
    val rotaryBehavior = RotaryScrollableDefaults.behavior(scrollableState = listState)
    val rotFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) { runCatching { rotFocus.requestFocus() } }
    ScaledUi(pinch.floatValue) {
    ScalingLazyColumn(
      state = listState,
      modifier = Modifier
        .pinchTextScale { f -> pinch.floatValue = (pinch.floatValue * f).coerceIn(0.75f, 1.5f) }
        .focusRequester(rotFocus).focusable().rotaryScrollable(rotaryBehavior, rotFocus, false)
    ) {
      item {
        val selfChat = peer == com.wearosignal.app.AppDeps.account.aci?.toString()
        Text(
          text = (if (isGroup) "$title 👥" else title) + " ⚙",
          style = MaterialTheme.typography.title3,
          textAlign = TextAlign.Center,
          modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
            .clickable { showChatSettings = true }
            .shotBlur(if (selfChat) "ownname:$peer" else "name:$peer")
        )
      }
      items(messages.size) { i ->
        val message = messages[i]
        // Collapse repeated sender chrome when the same person sends several in a row.
        val firstOfRun = i == 0 || messages[i - 1].senderAci != message.senderAci
        Column {
          if (i == 0 || !sameDay(messages[i - 1].sentAt, message.sentAt)) {
            DayDivider(message.sentAt)
          }
          MessageBubble(
            message = message,
            isGroup = isGroup,
            showSender = firstOfRun,
            onLongPress = { origin ->
              reactingTo = message
              dialOrigin = origin
              dialPointer = origin
              dialHover = "e:$CENTER_REACTION"   // the finger lands ON the thumbs-up
              dialHoverAt = android.os.SystemClock.uptimeMillis()
            },
            onDialDrag = { pos -> dialMove(pos, message.fromSelf) },
            onDialRelease = {
              val msg = reactingTo
              val id = dialHover
              val held = id != null && android.os.SystemClock.uptimeMillis() - dialHoverAt >= 500L
              // Fire on a completed fill OR on any release once the spin engaged (lit planet
              // commits, Hermes-orb law). Otherwise the dial stays OPEN for tap-mode.
              if (id != null && (held || dialEngaged)) { reactingTo = null; fireDial(msg!!, id) }
            },
            onPlayVideo = { path -> playingVideoPath = path },
            onPlayImage = { path -> fullImagePath = path }
          )
        }
      }
      // One status line above the buttons: live progress while checking/sending, else the last failure.
      val statusLine = when {
        sendingVoice -> sendingVoiceText
        polling -> pollProgress ?: checkingText
        localError != null -> "⚠ $localError"
        pollStatus != null -> "⚠ $pollStatus"
        else -> null
      }
      if (statusLine != null) {
        item {
          Text(
            text = statusLine,
            style = MaterialTheme.typography.caption3,
            color = if (polling || sendingVoice) Color(0xFF9E9E9E) else Color(0xFFFFAB91),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
          )
        }
      }
    }
    if (showVoiceRecorder) {
      VoiceRecorderOverlay(
        onSend = { file ->
          showVoiceRecorder = false
          onSendVoiceNote(file)
        },
        onCancel = { showVoiceRecorder = false }
      )
    }
    if (showChatSettings) {
      ChatSettingsOverlay(
        peer = peer,
        chatTitle = title,
        onDismiss = { showChatSettings = false }
      )
    }
    }

    fullImagePath?.let { path ->
      val bmp = remember(path) { AppDeps.attachments.decodeForDisplay(path)?.asImageBitmap() }
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .fillMaxSize()
          .background(Color.Black)
          .clickable { fullImagePath = null }
      ) {
        if (bmp != null) {
          Image(bitmap = bmp, contentDescription = "Photo", contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize().padding(6.dp))
        }
      }
      BackHandler { fullImagePath = null }
    }
    playingVideoPath?.let { path ->
      VideoPlayerOverlay(
        path = path,
        onDismiss = { playingVideoPath = null }
      )
    }
    val density = LocalDensity.current
    val densityPx = density.density
    reactingTo?.let { message ->
      androidx.compose.runtime.LaunchedEffect(dialPhaseAnim, dialPointer) {
        val id = dialHitTest(dialOrigin, dialPointer, densityPx, message.fromSelf, dialPhaseAnim)
        if (id != dialHover) { dialHover = id; dialHoverAt = android.os.SystemClock.uptimeMillis() }
      }
      ReactionDial(
        origin = dialOrigin,
        pointer = dialPointer,
        hover = dialHover,
        fill = dialFill,
        phaseDeg = dialPhaseAnim,
        densityPx = densityPx,
        myReaction = message.myReaction,
        canDeleteAll = message.fromSelf,
        onMove = { pos -> dialMove(pos, message.fromSelf) },
        onSelect = { id -> reactingTo = null; fireDial(message, id) },
        onDismiss = { reactingTo = null }
      )
    }
  }
}
@Composable
private fun ChatSettingsOverlay(
  peer: String,
  chatTitle: String,
  onDismiss: () -> Unit
) {
  val account = com.wearosignal.app.AppDeps.account
  var notifyEnabled by remember(peer) { mutableStateOf(!account.isChatMuted(peer)) }
  var showSender by remember(peer) { mutableStateOf(account.showSenderForChat(peer)) }
  var showMessage by remember(peer) { mutableStateOf(account.showMessageForChat(peer)) }
  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color(0xF2060912))
  ) {
    ScalingLazyColumn(modifier = Modifier.fillMaxSize()) {
      item {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp)
        ) {
          Text(
            text = stringResource(R.string.chat_settings_title),
            style = MaterialTheme.typography.title3,
            color = Color.White,
            textAlign = TextAlign.Center
          )
          Text(
            text = chatTitle,
            style = MaterialTheme.typography.caption2,
            color = GlassColors.AccentCyan,
            maxLines = 1,
            textAlign = TextAlign.Center
          )
        }
      }
      item {
        GlassToggleCard(
          title = stringResource(R.string.chat_settings_notify),
          checked = notifyEnabled,
          onCheckedChange = { enabled ->
            notifyEnabled = enabled
            account.setChatMuted(peer, !enabled)
          }
        )
      }
      if (notifyEnabled) {
        item {
          GlassToggleCard(
            title = stringResource(R.string.chat_settings_show_sender),
            checked = showSender,
            onCheckedChange = { show ->
              showSender = show
              account.setShowSenderForChat(peer, show)
            }
          )
        }
        item {
          GlassToggleCard(
            title = stringResource(R.string.chat_settings_show_message),
            checked = showMessage,
            onCheckedChange = { show ->
              showMessage = show
              account.setShowMessageForChat(peer, show)
            }
          )
        }
      }
      item {
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 14.dp)
        ) {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .size(42.dp)
              .liquidBlueGlowCircle()
              .clickable(onClick = onDismiss)
          ) {
            Text("✓", style = MaterialTheme.typography.title3, color = Color.White)
          }
        }
      }
    }
  }
}
// ── Press-and-hold reaction DIAL ───────────────────────────────────────────────
// Long-pressing a bubble pops a small planet cluster AT the touch point: three nodes
// (emotions ▲, delete-for-me ◤, delete-for-everyone ◥). Sliding onto the emotions node
// blooms a second arc of the six quick emojis plus a '+' (full emoji input). Release
// over a node to fire it — a little popup, no scrim, no canned-reply rows anywhere.
private class DialNode(val id: String, val center: Offset, val label: String, val big: Boolean = false)
/**
 * One-tier dial (owner ruling 2026-12-02): the DEFAULT planet (thumbs-up) sits exactly at
 * the anchor — where the finger lands / the fist focuses — and every other planet orbits a
 * FULL 360° circle around it. No more half-circle, no tier 2. The delete pair mirrors
 * Signal's six + the "+" node, evenly spread, starting at 12 o'clock.
 */
private fun dialNodes(origin: Offset, densityPx: Float, canDeleteAll: Boolean, phaseDeg: Float = 0f): List<DialNode> {
  val list = ArrayList<DialNode>()
  list += DialNode("e:$CENTER_REACTION", origin, CENTER_REACTION, big = true)
  // 'plus' leads at 9 o'clock — immediately left of the thumb (owner 2026-12-02): it is the
  // "show me all of them" popup. Then Signal's quick set, then the delete pair.
  val ring: List<Pair<String, String>> =
    listOf("plus" to "＋") +
    REACTION_EMOJIS.map { "e:$it" to it } +
    listOf("delMe" to "🔑") +
    (if (canDeleteAll) listOf("delAll" to "💥") else emptyList())
  val n = ring.size
  val r = 62f * densityPx
  ring.forEachIndexed { idx, (id, label) ->
    val deg = Math.toRadians(180.0 + phaseDeg + idx * 360.0 / n)
    list += DialNode(id, Offset(origin.x + (r * Math.cos(deg)).toFloat(),
                                origin.y + (r * Math.sin(deg)).toFloat()), label)
  }
  return list
}
private fun dialHitTest(origin: Offset, pointer: Offset, densityPx: Float, canDeleteAll: Boolean, phaseDeg: Float = 0f): String? =
  dialNodes(origin, densityPx, canDeleteAll, phaseDeg).firstOrNull {
    (it.center - pointer).getDistance() < (if (it.big) 26f else 22f) * densityPx
  }?.id
@Composable
private fun ReactionDial(
  origin: Offset,
  pointer: Offset,
  hover: String?,
  fill: Float,
  phaseDeg: Float,
  densityPx: Float,
  myReaction: String?,
  canDeleteAll: Boolean,
  onMove: (Offset) -> Unit,
  onSelect: (String) -> Unit,
  onDismiss: () -> Unit
) {
  val nodes = dialNodes(origin, densityPx, canDeleteAll, phaseDeg)
  Box(modifier = Modifier.fillMaxSize()
        .onPreviewKeyEvent { e ->
          android.util.Log.d("SwoKeys", "dial key: ${e.key} type=${e.type}")
          false
        }
        .pointerInput(canDeleteAll) {
          awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            while (true) {
              val ev = awaitPointerEvent()
              val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
              if (!ch.pressed) break
              if ((ch.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                onMove(ch.position); ch.consume()   // drag = aim/spin; taps fall through untouched
              }
            }
          }
        }
        .clickable(onClick = onDismiss)) {
    nodes.forEach { n ->
      val dp = if (n.big) 24.dp else 18.dp
      val hot = n.id == hover
      val mine = n.id.startsWith("e:") && n.id.substring(2) == myReaction
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .offset(
            x = with(LocalDensity.current) { n.center.x.toDp() } - dp,
            y = with(LocalDensity.current) { n.center.y.toDp() } - dp
          )
          .size(dp * 2)
          .clip(CircleShape)
          .background(if (hot || mine) Color(0xFF1E2A44) else Color(0xE6141A24))
          .clickable { onSelect(n.id) }
          .border(
            if (hot || mine) 2.dp else 1.dp,
            if (hot) GlassColors.AccentCyan else if (mine) GlassColors.AccentCyan else Color(0x33FFFFFF),
            CircleShape
          )
      ) {
        Text(text = n.label, style = MaterialTheme.typography.title3, fontSize = if (n.big) 18.sp else 14.sp)
        if (hot && fill > 0f) {
          Canvas(modifier = Modifier.size(dp * 2)) {
            val pad = 3.dp.toPx()
            drawArc(
              color = GlassColors.AccentCyan, startAngle = -90f, sweepAngle = 360f * fill,
              useCenter = false,
              topLeft = Offset(pad, pad), size = Size(size.width - 2 * pad, size.height - 2 * pad),
              style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
            )
          }
        }
      }
    }
    // The finger itself (owner: "like a mouse pointer, but it's your finger"): a 👆 rides
    // exactly at the live touch point. LAST child so it draws OVER the planets.
    Box(
      modifier = Modifier
        .offset(
          x = with(LocalDensity.current) { pointer.x.toDp() } - 13.dp,
          y = with(LocalDensity.current) { pointer.y.toDp() } - 30.dp
        )
    ) { Text(text = "👆", fontSize = 26.sp, color = Color.White) }
    Box(
      modifier = Modifier
        .offset(x = with(LocalDensity.current) { origin.x.toDp() } - 3.dp,
                y = with(LocalDensity.current) { origin.y.toDp() } - 3.dp)
        .size(6.dp)
        .background(Color(0x66FFFFFF), CircleShape)
    )
  }
}
/**
 * Signal-style receipt state: checkmarked circles — one hollow = sent,
 * two hollow = delivered, two filled (check knocked out) = read.
 */
@Composable
private fun ReceiptCircles(delivered: Boolean, read: Boolean, color: Color, knockout: Color) {
  val two = delivered || read
  val dotColor = if (read) color else color.copy(alpha = 0.65f)
  Canvas(modifier = Modifier.size(width = if (two) 17.dp else 8.dp, height = 8.dp)) {
    val radius = size.height / 2f
    val stroke = 1.dp.toPx()
    fun check(centerX: Float, checkColor: Color) {
      val path = Path().apply {
        moveTo(centerX - radius * 0.42f, radius * 1.02f)
        lineTo(centerX - radius * 0.08f, radius * 1.38f)
        lineTo(centerX + radius * 0.48f, radius * 0.62f)
      }
      drawPath(path, checkColor, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
    fun circle(centerX: Float) {
      if (read) {
        // Filled circle, check knocked out in the bubble colour.
        drawCircle(dotColor, radius, Offset(centerX, radius))
        check(centerX, knockout)
      } else {
        drawCircle(dotColor, radius - stroke / 2f, Offset(centerX, radius), style = Stroke(stroke))
        check(centerX, dotColor)
      }
    }
    circle(radius)
    if (two) {
      circle(size.width - radius)
    }
  }
}
/** The image, animated GIF/sticker, audio pill, or video pill when downloaded, else a placeholder. */
@Composable
private fun AttachmentContent(
  message: MessageRow,
  contentColor: Color,
  onPlayVideo: (String) -> Unit,
  onPlayImage: (String) -> Unit = {},
  modifier: Modifier
) {
  val path = message.attachmentPath
  val isAudio = message.attachmentType?.startsWith("audio/") == true
  val isVideo = message.attachmentType?.startsWith("video/") == true
  val isImage = message.attachmentType?.startsWith("image/") == true
  val isAnimated = path != null && (path.endsWith(".gif", ignoreCase = true) || path.endsWith(".webp", ignoreCase = true))
  if (isAudio && path != null && File(path).exists()) {
    AudioPlayPill(path = path, contentColor = contentColor, modifier = modifier)
    return
  }
  if (isVideo && path != null && File(path).exists()) {
    VideoPlayPill(contentColor = contentColor, onPlay = { onPlayVideo(path) }, modifier = modifier)
    return
  }
  if (isAnimated && File(path!!).exists()) {
    AnimatedMediaView(
      path = path,
      modifier = modifier
        .padding(bottom = if (message.body.isNotEmpty()) 3.dp else 0.dp)
        .fillMaxWidth()
        .clip(RoundedCornerShape(10.dp))
    )
    return
  }
  val isDoc = message.attachmentType?.startsWith("image/") == false &&
    message.attachmentType?.startsWith("audio/") == false &&
    message.attachmentType?.startsWith("video/") == false
  if (isDoc && path != null && File(path).exists()) {
    val f = File(path)
    val label = when {
      message.attachmentType?.contains("pdf") == true -> "PDF"
      message.attachmentType?.contains("zip") == true -> "ZIP"
      else -> message.attachmentType?.substringAfter('/')?.uppercase() ?: "FILE"
    }
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = modifier.padding(vertical = 4.dp)
    ) {
      Text(text = "\ud83d\udcce", style = MaterialTheme.typography.title3)
      Spacer(modifier = Modifier.width(6.dp))
      Text(
        text = "$label \u00b7 ${"%,d".format(f.length() / 1024)} KB",
        style = MaterialTheme.typography.body2,
        color = contentColor
      )
    }
    return
  }
  val bitmap = remember(path, isImage) {
    if (isImage && path != null) AppDeps.attachments.decodeForDisplay(path)?.asImageBitmap() else null
  }
  if (bitmap != null) {
    Image(
      bitmap = bitmap,
      contentDescription = "Photo",
      modifier = modifier
        .padding(bottom = if (message.body.isNotEmpty()) 3.dp else 0.dp)
        .fillMaxWidth()
        .aspectRatio(bitmap.width.toFloat() / bitmap.height.toFloat())
        .clip(RoundedCornerShape(10.dp))
        .clickable { path?.let(onPlayImage) }
    )
  } else {
    Text(
      text = attachmentPlaceholder(message.attachmentType) + if (isImage || isAudio || isVideo) "…" else "",
      style = MaterialTheme.typography.body2,
      color = contentColor.copy(alpha = 0.7f),
      modifier = modifier
    )
  }
}
private fun sameDay(a: Long, b: Long): Boolean {
  val calA = Calendar.getInstance().apply { timeInMillis = a }
  val calB = Calendar.getInstance().apply { timeInMillis = b }
  return calA.get(Calendar.YEAR) == calB.get(Calendar.YEAR) &&
    calA.get(Calendar.DAY_OF_YEAR) == calB.get(Calendar.DAY_OF_YEAR)
}
@Composable
private fun DayDivider(at: Long) {
  Text(
    text = SimpleDateFormat("EEE d MMM", Locale.getDefault()).format(Date(at)),
    style = MaterialTheme.typography.caption3,
    color = Color(0xFF9E9E9E),
    textAlign = TextAlign.Center,
    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
  )
}
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageBubble(
  message: MessageRow,
  isGroup: Boolean,
  showSender: Boolean,
  onLongPress: (Offset) -> Unit,
  onDialDrag: (Offset) -> Unit = {},
  onDialRelease: () -> Unit = {},
  onPlayVideo: (String) -> Unit,
  onPlayImage: (String) -> Unit = {}
) {
  val fromSelf = message.fromSelf
  var bubbleRoot by remember { mutableStateOf(Offset.Zero) }
  var bubbleSize by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
  val bubbleShape = if (fromSelf) {
    RoundedCornerShape(14.dp, 14.dp, 4.dp, 14.dp)
  } else {
    RoundedCornerShape(14.dp, 14.dp, 14.dp, 4.dp)
  }
  Box(modifier = Modifier.fillMaxWidth().padding(vertical = 1.dp)) {
    Row(
      verticalAlignment = Alignment.Bottom,
      modifier = Modifier
        .align(if (fromSelf) Alignment.CenterEnd else Alignment.CenterStart)
        .widthIn(max = 150.dp)
    ) {
      if (isGroup && !fromSelf) {
        if (showSender) {
          Avatar(
            name = message.sender,
            colorKey = message.senderAci,
            avatarKey = message.senderAci,
            size = 20.dp,
            modifier = Modifier.shotBlur("av:${message.senderAci}")
          )
        } else {
          Box(modifier = Modifier.widthIn(min = 20.dp)) {} // keep bubbles of a run aligned
        }
      }
      Column(modifier = Modifier.padding(start = if (isGroup && !fromSelf) 4.dp else 0.dp)) {
        if (isGroup && !fromSelf && showSender) {
          Text(
            text = message.sender,
            style = MaterialTheme.typography.caption3,
            color = senderColor(message.senderAci),
            modifier = Modifier.padding(start = 6.dp, bottom = 1.dp).shotBlur("name:${message.senderAci}")
          )
        }
        Column(
          horizontalAlignment = Alignment.End,
          modifier = Modifier
            .onGloballyPositioned {
              bubbleRoot = it.positionInRoot(); bubbleSize = it.size
            }
            // Universal-gestures contract (swo.18): bubbles are focus stops — tap steps
            // between them, and the activate gesture (fist) pops the reaction dial at the
            // bubble centre with the thumbs-up pre-hovered, exactly like touch.
            .focusable()
            .semantics {
              onClick(label = null) {
                onLongPress(bubbleRoot + Offset(bubbleSize.width / 2f, bubbleSize.height / 2f))
                true
              }
            }
            .clip(bubbleShape)
            .background(if (fromSelf) HERMES_SELF else INCOMING_BUBBLE)
            .pointerInput(Unit) {
              awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                var opened = false
                var moved = false
                val longMs = viewConfiguration.longPressTimeoutMillis
                while (true) {
                  val ev = if (opened) awaitPointerEvent() else {
                    val left = (down.uptimeMillis + longMs - android.os.SystemClock.uptimeMillis()).coerceAtLeast(1L)
                    withTimeoutOrNull(left) { awaitPointerEvent() }
                  }
                  if (ev == null) {
                    if (!opened && !moved) { opened = true; onLongPress(bubbleRoot + down.position); continue }
                    break
                  }
                  val ch = ev.changes.firstOrNull { it.id == down.id }
                  if (ch == null) continue
                  if ((ch.position - down.position).getDistance() > viewConfiguration.touchSlop) moved = true
                  if (!opened && ch.uptimeMillis - down.uptimeMillis >= longMs) { opened = true; ch.consume(); onLongPress(bubbleRoot + down.position) }
                  else if (opened) { ch.consume(); onDialDrag(bubbleRoot + ch.position) }
                }
                if (opened) onDialRelease()
              }
            }
            .padding(horizontal = 8.dp, vertical = 5.dp)
            .shotBlur(if (message.fromSelf) "own:${message.sentAt}" else "attach:${message.sentAt}")
        ) {
          val contentColor = Color.White
          if (message.attachmentType != null) {
            AttachmentContent(
              message = message,
              contentColor = contentColor,
              onPlayVideo = onPlayVideo,
              onPlayImage = onPlayImage,
              modifier = Modifier.align(Alignment.Start)
            )
          }
          if (message.body.isNotEmpty()) {
            Text(
              text = message.body,
              style = MaterialTheme.typography.body2,
              color = contentColor,
              modifier = Modifier
                .align(Alignment.Start)
                .shotBlur(if (message.fromSelf) "own:${message.sentAt}" else "body:${message.sentAt}")
            )
          }
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
              text = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(message.sentAt)),
              style = MaterialTheme.typography.caption3,
              color = if (fromSelf) HERMES_STAMP else contentColor.copy(alpha = 0.55f)
            )
            if (fromSelf) {
              Spacer(modifier = Modifier.width(3.dp))
              ReceiptCircles(
                delivered = message.delivered,
                read = message.read,
                color = contentColor,
                knockout = HERMES_SELF
              )
            }
          }
        }
        if (message.reactions.isNotEmpty()) {
          Row(modifier = Modifier.padding(top = 1.dp).align(if (fromSelf) Alignment.End else Alignment.Start)) {
            message.reactions.forEach { reaction ->
              Text(
                text = if (reaction.count > 1) "${reaction.emoji} ${reaction.count}" else reaction.emoji,
                style = MaterialTheme.typography.caption3,
                color = Color.White,
                modifier = Modifier
                  .padding(end = 2.dp)
                  .clip(RoundedCornerShape(8.dp))
                  .background(if (reaction.mine) HERMES_SELF else INCOMING_BUBBLE)
                  .padding(horizontal = 4.dp, vertical = 1.dp)
              )
            }
          }
        }
      }
    }
  }
}