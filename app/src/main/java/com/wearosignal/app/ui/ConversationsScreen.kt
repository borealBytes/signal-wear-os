package com.wearosignal.app.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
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
  var confirmDelete by remember { mutableStateOf(false) }
  var pinLimitNotice by remember { mutableStateOf(false) }
  // 'Hold to call' feedback for too-short taps on the call key (buttons never silent).
  var callHint by remember { mutableStateOf<String?>(null) }
  LaunchedEffect(callHint) { if (callHint != null) { delay(1500); callHint = null } }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(
        Brush.radialGradient(
          colors = listOf(Color(0xFF0E1729), Color(0xFF000000))
        )
      )
  ) {
    val pinch = remember { mutableFloatStateOf(com.wearosignal.app.AppDeps.account.uiTextScale) }
    LaunchedEffect(pinch.floatValue) { com.wearosignal.app.AppDeps.account.uiTextScale = pinch.floatValue }
    val rotaryBehavior = RotaryScrollableDefaults.snapBehavior(listState)
    val rotFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { rotFocus.requestFocus() } }
    ScaledUi(pinch.floatValue) {
    ScalingLazyColumn(
      state = listState,
      modifier = Modifier
        .pinchTextScale { f -> pinch.floatValue = (pinch.floatValue * f).coerceIn(0.75f, 1.5f) }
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
            color = Color.White,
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

      callHint?.let { hint ->
        item {
          Text(
            text = "\uD83D\uDC46 $hint",
            style = MaterialTheme.typography.caption3,
            color = GlassColors.AccentCyan,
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
              .fillMaxWidth()
              .padding(vertical = 3.dp)
              .liquidGlassSurface(shape = RoundedCornerShape(22.dp), pinned = isPinned)
              .combinedClickable(
                onClick = { onOpen(conversation) },
                onLongClick = {
                  selectedForMenu = conversation
                  confirmDelete = false
                  pinLimitNotice = false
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
                    color = Color.White,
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
                  if (!isSelfRow && !conversation.isGroup) {
                    CallHoldButton(
                      onCall = { onCall(conversation) },
                      onTooShort = { callHint = "Hold to call" },
                      modifier = Modifier.padding(start = 6.dp)
                    )
                  }
                }
                Text(
                  text = if (conversation.isGroup || conversation.lastFromSelf) {
                    "${conversation.lastSender}: ${conversation.lastBody}"
                  } else {
                    conversation.lastBody
                  },
                  style = MaterialTheme.typography.body2,
                  color = Color(0xFFD6E0F5),
                  maxLines = 1,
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

    selectedForMenu?.let { target ->
      val isPinned = target.peer in pinnedPeers
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(Color(0xEE050810))
          .clickable { selectedForMenu = null },
        contentAlignment = Alignment.Center
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .liquidGlassSurface(shape = RoundedCornerShape(24.dp))
            .padding(14.dp)
        ) {
          Text(
            text = target.title,
            style = MaterialTheme.typography.title3,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(bottom = 8.dp)
          )
          if (pinLimitNotice) {
            Text(
              text = stringResource(R.string.conversations_pin_limit),
              style = MaterialTheme.typography.caption3,
              color = Color(0xFFFFAB91),
              textAlign = TextAlign.Center,
              modifier = Modifier.padding(bottom = 6.dp)
            )
          }
          Chip(
            label = {
              Text(
                if (isPinned) "📌 ${stringResource(R.string.conversations_unpin)}"
                else "📌 ${stringResource(R.string.conversations_pin)}"
              )
            },
            onClick = {
              val ok = onTogglePin(target)
              if (ok) {
                selectedForMenu = null
              } else {
                pinLimitNotice = true
              }
            },
            colors = ChipDefaults.primaryChipColors(),
            modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)
          )
          Chip(
            label = {
              Text(
                if (confirmDelete) stringResource(R.string.conversations_delete_confirm)
                else "🗑 ${stringResource(R.string.conversations_delete)}"
              )
            },
            onClick = {
              if (!confirmDelete) {
                confirmDelete = true
              } else {
                selectedForMenu = null
                onDeleteConversation(target)
              }
            },
            colors = ChipDefaults.chipColors(
              backgroundColor = if (confirmDelete) Color(0xFFD32F2F) else Color(0xFF5C1E1E),
              contentColor = Color.White
            ),
            modifier = Modifier.fillMaxWidth()
          )
        }
      }
    }
  }
}
