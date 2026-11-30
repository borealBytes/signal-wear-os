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
 * Liquid Glass home screen: frosted glass chat cards (pinned chats first with 📌, relative age in
 * cyan, long-press to pin/unpin or delete) with a glowing floating Settings gear button at bottom center.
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
  onPoll: () -> Unit,
  onLoadMore: () -> Unit,
  onOpen: (ConversationRow) -> Unit,
  onTogglePin: (ConversationRow) -> Boolean,
  onDeleteConversation: (ConversationRow) -> Unit,
  onNewMessage: () -> Unit,
  onOpenSettings: () -> Unit
) {
  val listState = rememberScalingLazyListState()
  var selectedForMenu by remember { mutableStateOf<ConversationRow?>(null) }
  var confirmDelete by remember { mutableStateOf(false) }
  var pinLimitNotice by remember { mutableStateOf(false) }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(
        Brush.radialGradient(
          colors = listOf(Color(0xFF0E1729), Color(0xFF000000))
        )
      )
  ) {
    ScalingLazyColumn(state = listState) {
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

      // Frosted quick actions (Sync & New message) — Settings floats at bottom center
      item {
        Row(
          horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
        ) {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .size(44.dp)
              .liquidGlassSurface(shape = CircleShape)
              .clickable(enabled = !polling, onClick = onPoll)
          ) {
            if (polling) {
              CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            } else {
              Icon(
                painter = painterResource(R.drawable.ic_refresh),
                contentDescription = stringResource(R.string.conversations_check),
                tint = Color.White,
                modifier = Modifier.size(20.dp)
              )
            }
          }
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .size(44.dp)
              .liquidGlassSurface(shape = CircleShape)
              .clickable(onClick = onNewMessage)
          ) {
            Text("＋", style = MaterialTheme.typography.title3, color = Color.White)
          }
        }
      }

      // Clearance so scrolled content never hides behind the floating Settings gear
      item { Spacer(modifier = Modifier.height(52.dp)) }
    }

    // Floating main button anchored at bottom center: Hermes-style Orb (fork default) or the
    // upstream glowing-blue glass circle, and its tap action (Settings / New message / Sync) is
    // user-selectable in Settings ▸ Main button.
    run {
      val account = com.wearosignal.app.AppDeps.account
      val action = account.mainButtonAction
      val glyph = when (action) {
        "compose" -> R.drawable.ic_message
        "poll" -> R.drawable.ic_refresh
        else -> R.drawable.ic_settings
      }
      val actionLabel = stringResource(
        when (action) {
          "compose" -> R.string.conversations_new_message
          "poll" -> R.string.conversations_check
          else -> R.string.conversations_settings
        }
      )
      val fire: () -> Unit = when (action) {
        "compose" -> onNewMessage
        "poll" -> { { if (!polling) onPoll() } }
        else -> onOpenSettings
      }
      Box(modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp)) {
        if (account.mainButtonStyle == "orb") {
          OrbButton(glyphRes = glyph, contentDescription = actionLabel, onTap = fire, diameter = 48.dp)
        } else {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .size(46.dp)
              .liquidBlueGlowCircle()
              .clickable(onClick = fire)
          ) {
            Icon(
              painter = painterResource(glyph),
              contentDescription = actionLabel,
              tint = Color.White,
              modifier = Modifier.size(22.dp)
            )
          }
        }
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
