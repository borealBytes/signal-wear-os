package com.wearosignal.app.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.wear.compose.material.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.abs
import kotlin.math.hypot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.foundation.layout.height
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text
import com.wearosignal.app.R
import com.wearosignal.app.contacts.ContactDirectory
import com.wearosignal.app.contacts.ContactReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Pick a Signal contact to start a new conversation with.
 * A search box filters the synced directory live (swo.13 — "search users you already have"),
 * and an add-by-number row opens the CDSI-backed keypad for people not in the directory.
 * Shows Signal-registered contacts first ("On Signal"), followed by a dimmed "Not on Signal"
 * section so the user clearly sees which watch contacts are reachable on Signal.
 */
@Composable
fun ComposeScreen(onPick: (ContactDirectory.Entry) -> Unit, onAddNumber: () -> Unit, onAddUsername: () -> Unit) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val listState = rememberScalingLazyListState()
  var entries by remember { mutableStateOf(emptyList<ContactDirectory.Entry>()) }
  var nonSignal by remember { mutableStateOf(emptyList<ContactReader.DeviceContact>()) }
  var status by remember { mutableStateOf<String?>(null) }
  var refreshing by remember { mutableStateOf(false) }
  var query by remember { mutableStateOf("") }

  fun matchesName(name: String, number: String) =
    query.isBlank() || name.contains(query, ignoreCase = true) || number.contains(query)
  val shownEntries = entries.filter { matchesName(it.name, it.e164) }
  val shownNonSignal = nonSignal.filter { matchesName(it.name, it.e164) }

  suspend fun reloadLists() {
    val signalEntries = withContext(Dispatchers.IO) { ContactDirectory.all() }
    val signalNumbers = signalEntries.map { it.e164 }.toSet()
    val others = if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) {
      withContext(Dispatchers.IO) {
        runCatching { ContactReader.read(context) }
          .getOrDefault(emptyList())
          .filter { it.e164 !in signalNumbers }
          .sortedBy { it.name.lowercase() }
      }
    } else {
      emptyList()
    }
    entries = signalEntries
    nonSignal = others
  }

  fun runRefresh() {
    if (refreshing) return
    refreshing = true
    status = context.getString(R.string.compose_looking_up)
    scope.launch {
      val result = withContext(Dispatchers.IO) { ContactDirectory.refresh(context) }
      reloadLists()
      status = when (result) {
        is ContactDirectory.RefreshResult.Success -> when {
          result.lookedUp == 0 -> context.getString(R.string.compose_no_contacts)
          result.registered == 0 -> context.getString(R.string.compose_none_on_signal, result.lookedUp)
          else -> context.getString(R.string.compose_found_on_signal, result.registered, result.lookedUp)
        }
        is ContactDirectory.RefreshResult.RateLimited ->
          context.getString(R.string.compose_rate_limited, result.retryAfterSeconds)
        is ContactDirectory.RefreshResult.Failure -> result.message
      }
      refreshing = false
    }
  }

  val permissionLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.RequestPermission()
  ) { granted ->
    if (granted) runRefresh() else status = context.getString(R.string.compose_permission_needed)
  }

  fun refreshOrRequestPermission() {
    if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) {
      runRefresh()
    } else {
      permissionLauncher.launch(Manifest.permission.READ_CONTACTS)
    }
  }

  LaunchedEffect(Unit) {
    reloadLists()
    if (entries.isEmpty()) refreshOrRequestPermission()
  }

  // swo.26 (owner: "I want pinch zoom to work on the user screen too, that way I can zoom
  // out more... the text and everything and the little users get smaller too"): same laws
  // as chat — full-screen pinch surface, shared persisted scale, density-scaled layout.
  val pinch = remember { mutableFloatStateOf(com.wearosignal.app.AppDeps.account.uiTextScale) }
  LaunchedEffect(pinch.floatValue) { com.wearosignal.app.AppDeps.account.uiTextScale = pinch.floatValue }
  Box(
    modifier = Modifier
      .fillMaxSize()
      .pinchTextScale { f -> pinch.floatValue = UiFontScale.apply(pinch.floatValue, f) }
      .rawDoubleTap { pinch.floatValue = UiFontScale.DEFAULT }
  ) {
    val orbitPhase = remember { mutableFloatStateOf(0f) }
    val ringCenter = remember { mutableStateOf<Offset?>(null) }
    val ringRadius = remember { mutableFloatStateOf(100f) }
    val orbitFinger = remember { mutableStateOf<Offset?>(null) }
    val phaseAnim by animateFloatAsState(orbitPhase.floatValue, tween(260), label = "orbitspin")
    ScaledUi(pinch.floatValue) {
  ScalingLazyColumn(state = listState,
    modifier = Modifier.pointerInput(Unit) {
      // swo.26 (owner: "let go on it and that executes"): the ring spin gesture lives on
      // the PAGE, like the list-page cross — horizontal-dominant drags anywhere on the
      // picker spin the orbit (and get consumed); vertical drags are yielded untouched so
      // the list still scrolls. Release within ±22° of a face opens that thread.
      awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        var grabX = Float.NaN; var grabY = Float.NaN; var grabPhase = 0f
        var owned = false
        var last = down.position
        while (true) {
          val ev = awaitPointerEvent(PointerEventPass.Main)
          val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
          if (!ch.pressed) break
          last = ch.position
          if (grabX.isNaN()) { grabX = ch.position.x; grabY = ch.position.y; grabPhase = orbitPhase.floatValue }
          val dx = ch.position.x - grabX
          val dy = ch.position.y - grabY
          if (!owned && hypot(dx, dy) > 14f) owned = abs(dx) > abs(dy)
          if (!owned) continue   // keep watching until the drag declares a direction
          val r = ringRadius.value
          orbitPhase.floatValue = grabPhase + dx * 45f / (2f * Math.PI.toFloat() * r / 8f)
          orbitFinger.value = ch.position
          ch.consume()
        }
        orbitFinger.value = null
        if (!owned) return@awaitEachGesture
        orbitPhase.floatValue = Math.round(orbitPhase.floatValue / 45f) * 45f
        val c = ringCenter.value ?: return@awaitEachGesture
        val rel = Offset(last.x - c.x, last.y - c.y)
        if (hypot(rel.x, rel.y) > ringRadius.value * 0.55f) {
          val deg = ((Math.toDegrees(Math.atan2(rel.y.toDouble(), rel.x.toDouble())) + 360.0).toFloat()) % 360f
          val n = shownEntries.size
          val base = Math.floorMod(-Math.round(orbitPhase.floatValue / 45f), n)
          var bestIdx = -1; var bestDelta = 999f
          for (i in 0 until minOf(n, 8)) {
            val ang = ((270f + 45f * i + phaseAnim) % 360f + 360f) % 360f
            var d = Math.abs(ang - deg); d = minOf(d, 360f - d)
            if (d < bestDelta) { bestDelta = d; bestIdx = i }
          }
          if (bestIdx >= 0 && bestDelta < 26f) onPick(shownEntries[(base + bestIdx) % n])
        }
      }
    }) {
    item {
      Text(
        text = stringResource(R.string.compose_title),
        style = MaterialTheme.typography.title3,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
      )
    }
    item {
      BasicTextField(
        value = query,
        onValueChange = { query = it.trimEnd() },
        singleLine = true,
        cursorBrush = SolidColor(MaterialTheme.colors.primary),
        textStyle = MaterialTheme.typography.body2.copy(color = MaterialTheme.colors.onSurface),
        decorationBox = { inner ->
          Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
              .fillMaxWidth()
              .background(Color(0xFF141A24), RoundedCornerShape(18.dp))
              .padding(horizontal = 14.dp, vertical = 9.dp)
          ) {
            if (query.isEmpty()) {
              Text(
                stringResource(R.string.compose_search_hint),
                style = MaterialTheme.typography.body2,
                color = Color(0xFF6E7B94)
              )
            }
            inner()
          }
        },
        modifier = Modifier.fillMaxWidth().shotBlur("search")
      )
    }
    item {
      Chip(
        label = { Text(stringResource(R.string.compose_by_number)) },
        onClick = { onAddNumber() },
        colors = ChipDefaults.primaryChipColors(),
        icon = {
          Icon(
            painterResource(R.drawable.ic_person_add),
            contentDescription = null,
            tint = MaterialTheme.colors.primary
          )
        },
        modifier = Modifier.fillMaxWidth().shotBlur("bynumber")
      )
    }
    item {
      Chip(
        label = { Text(stringResource(R.string.compose_by_username)) },
        onClick = { onAddUsername() },
        colors = ChipDefaults.secondaryChipColors(),
        icon = {
          Icon(
            painterResource(R.drawable.ic_at),
            contentDescription = null,
            tint = MaterialTheme.colors.primary
          )
        },
        modifier = Modifier.fillMaxWidth().shotBlur("byname")
      )
    }
    item {
      Chip(
        label = {
          Text(
            stringResource(if (refreshing) R.string.compose_refreshing else R.string.compose_refresh)
          )
        },
        onClick = { refreshOrRequestPermission() },
        colors = ChipDefaults.secondaryChipColors(),
        modifier = Modifier.fillMaxWidth()
      )
    }
    status?.let { message ->
      item {
        Text(
          text = message,
          style = MaterialTheme.typography.caption2,
          color = MaterialTheme.colors.secondary,
          textAlign = TextAlign.Center,
          modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
        )
      }
    }

    if (shownEntries.isNotEmpty()) {
      item {
        Text(
          text = stringResource(R.string.compose_on_signal),
          style = MaterialTheme.typography.caption2,
          color = MaterialTheme.colors.primary,
          textAlign = TextAlign.Center,
          modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 2.dp)
        )
      }
      item {
        // swo.25 (owner: "the user selection one — kind of how it has the scroll and the
        // center icons get bigger... I want to just be able to let go on it and that
        // executes"): the directory is an ORBIT. Contacts ride a 45° wheel; drag spins it
        // with snap (the scroll), the planet nearest the finger swells to 1.35x and the
        // rest sink to 0.55x (the reaction dial's exact proximity law), and releasing over
        // a face picks it — no separate tap anywhere. Query filters the wheel live.
        UserOrbit(contacts = shownEntries, onPick = onPick,
          ringCenterPx = ringCenter, ringRadiusPx = ringRadius, phase = phaseAnim, orbitFinger = orbitFinger)
      }
    }

    if (shownNonSignal.isNotEmpty()) {
      item {
        Text(
          text = stringResource(R.string.compose_without_signal),
          style = MaterialTheme.typography.caption2,
          color = Color(0xFF9E9E9E),
          textAlign = TextAlign.Center,
          modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 2.dp)
        )
      }
      items(shownNonSignal.size) { i ->
        val contact = shownNonSignal[i]
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
        ) {
          Text(
            text = contact.name,
            style = MaterialTheme.typography.caption1,
            color = Color(0xFF9E9E9E),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.shotBlur("name:n$i")
          )
          Text(
            text = contact.e164,
            style = MaterialTheme.typography.caption3,
            color = Color(0xFF6E6E6E),
            maxLines = 1,
            modifier = Modifier.shotBlur("phone:n$i")
          )
        }
      }
    }
  }
    }
  }
}


/** 8-slot contact wheel with the reaction dial's physics: spin+snap, proximity zoom,
 *  release-over-face to select. Center is the search glyph (release there = no-op). */
@Composable
private fun UserOrbit(
  contacts: List<ContactDirectory.Entry>,
  onPick: (ContactDirectory.Entry) -> Unit,
  ringCenterPx: androidx.compose.runtime.MutableState<Offset?>,
  ringRadiusPx: androidx.compose.runtime.MutableState<Float>,
  phase: Float,
  orbitFinger: androidx.compose.runtime.MutableState<Offset?>
) {
  val density = LocalDensity.current.density
  val slotDeg = 45f
  val radiusPx = 62f * density            // same 62dp orbit as the reaction dial
  val phaseAnim = phase
  val n = contacts.size
  val base = Math.floorMod(-Math.round(phase / slotDeg), n)
  var boxPx by remember { mutableStateOf(IntSize.Zero) }   // window advances one face per slot

  Box(
    modifier = Modifier
      .fillMaxWidth()
      .height(150.dp)
      .onSizeChanged { boxPx = it }
      .onGloballyPositioned { coords: LayoutCoordinates ->
        val pos = coords.positionInRoot()
        ringCenterPx.value = Offset(pos.x + coords.size.width / 2f, pos.y + coords.size.height / 2f)
        ringRadiusPx.value = radiusPx
      },
    contentAlignment = Alignment.Center
  ) {
    // planets
    for (i in 0 until minOf(n, 8)) {
      val entry = contacts[(base + i) % n]
      val ang = (270f + slotDeg * i + phaseAnim) % 360f
      val rad = Math.toRadians(ang.toDouble())
      val x = (Math.cos(rad) * radiusPx / density).toFloat()
      val y = (Math.sin(rad) * radiusPx / density).toFloat()
      val p = orbitFinger.value
      val c0 = ringCenterPx.value
      val fDeg: Float? = if (p == null || c0 == null) null else {
        val rel = Offset((p.x - c0.x) / density, (p.y - c0.y) / density)
        if (hypot(rel.x, rel.y) < 16f) null
        else ((Math.toDegrees(Math.atan2(rel.y.toDouble(), rel.x.toDouble())) + 360.0).toFloat() % 360f)
      }
      val delta = fDeg?.let { f -> var d = Math.abs(ang - f); minOf(d, 360f - d) }
      val tgt = if (delta == null) 1f else (1.35f - 0.8f * (delta / 180f)).coerceIn(0.55f, 1.35f)
      val scale by animateFloatAsState(tgt, tween(140), label = "orbitplanet")
      val hot = delta != null && delta < 22f
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .offset(x = x.dp, y = y.dp)
          .graphicsLayer { scaleX = scale; scaleY = scale }
          .size(30.dp)
          .clip(CircleShape)
          .background(com.wearosignal.app.ui.GlassColors.GlassTop)
          .border(2.dp,
            if (hot) com.wearosignal.app.ui.GlassColors.AccentCyan else Color(0x33FFFFFF),
            CircleShape)
      ) {
        Text(entry.name.trim().take(1).uppercase(),
          style = MaterialTheme.typography.title3, color = GlassColors.Ink)
      }
    }
    // center: search glyph, constant size (the dial's center law)
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .size(26.dp)
        .clip(CircleShape)
        .background(Color(0xE6141A24))
        .border(2.dp, com.wearosignal.app.ui.GlassColors.AccentCyan.copy(alpha = 0.8f), CircleShape)
    ) { Text("🔍", style = MaterialTheme.typography.title3) }
    Text(
      "spin · release on a face",
      style = MaterialTheme.typography.caption3,
      color = GlassColors.TextSecondary,
      modifier = Modifier.offset(y = 74.dp).align(Alignment.Center)
    )
  }
}
