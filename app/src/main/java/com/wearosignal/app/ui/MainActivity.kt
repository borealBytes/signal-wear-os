package com.wearosignal.app.ui

import android.Manifest
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import androidx.wear.input.RemoteInputIntentHelper
import com.wearosignal.app.AppDeps
import com.wearosignal.app.R
import com.wearosignal.app.link.LinkingViewModel
import com.wearosignal.app.messages.ConversationRow
import com.wearosignal.app.messages.MessageRow
import com.wearosignal.app.messages.MessageSender
import com.wearosignal.app.poll.MaintenanceWorker
import com.wearosignal.app.poll.PollScheduler
import com.wearosignal.app.poll.Poller
import com.wearosignal.app.tile.Glanceables
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

  private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    applyScreenshotProtection()
    setContent {
      // swo.33: reassign the live GlassColors palette before composing the tree.
      // Reading revision + uiMode + pref here means any theme flip recomposes and
      // repaints the whole app from the new scheme.
      val scheme = androidx.compose.runtime.remember(
        AppDeps.account.themeMode, AppDeps.account.themeAccent, SwoThemeState.revision.intValue,
        resources.configuration.uiMode
      ) { schemeWithAccent(schemeFor(SwoThemeMode.fromId(AppDeps.account.themeMode), resources.configuration.uiMode), AppDeps.account.themeAccent) }
      GlassColors.applyTheme(scheme)
      MaterialTheme(colors = scheme.wearColors()) {
        var unlockedNow by androidx.compose.runtime.remember {
          androidx.compose.runtime.mutableStateOf(AppLock.unlocked)
        }
        val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
        androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
          val obs = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP && AppDeps.account.hasPin) {
              AppLock.unlocked = false   // belt-and-braces: re-arm even when onPause raced a relaunch
            }
            if (event == androidx.lifecycle.Lifecycle.Event.ON_START) unlockedNow = AppLock.unlocked
          }
          lifecycleOwner.lifecycle.addObserver(obs)
          onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
        }
        val needsPin = AppDeps.account.hasPin
        if (needsPin && !unlockedNow) {
          AppLockScreen(onUnlock = { unlockedNow = true }, onWiped = { unlockedNow = false })
        } else {
          WearSignalNavHost()
        }
      }
    }
  }

  /** Signal-style: leaving the foreground always re-arms the PIN gate. */
  override fun onPause() {
    super.onPause()
    if (AppDeps.account.hasPin) AppLock.unlocked = false
  }

  /** Re-read at every resume so toggling Settings ▸ Screenshot security takes effect app-wide. */
  override fun onResume() {
    super.onResume()
    applyScreenshotProtection()
  }

  private fun applyScreenshotProtection() {
    com.wearosignal.app.ui.ShotBlur.attach(window)
    if (AppDeps.account.screenshotProtectionEnabled) {
      window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
    } else {
      window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
  }
}

@Composable
fun WearSignalNavHost() {
  val navController: NavHostController = rememberSwipeDismissableNavController()
  // Blur regions are window-coordinate snapshots; what leaves the screen must leave the
  // registry, or recycled composables would blur whatever the next screen renders there.
  // New screens re-register on their first layout pass (onGloballyPositioned fires on attach).
  DisposableEffect(navController) {
    val listener = androidx.navigation.NavController.OnDestinationChangedListener { _, _, _ ->
      ShotBlur.regions.clear()
    }
    navController.addOnDestinationChangedListener(listener)
    onDispose { navController.removeOnDestinationChangedListener(listener) }
  }
  val startDestination = if (AppDeps.account.isLinked) "conversations" else "pairing"
  val scope = rememberCoroutineScope()

  // Selected conversation is held here instead of a route argument: peers are
  // base64 group ids ('/', '=') that don't survive route parsing.
  var openConversation by remember { mutableStateOf<ConversationRow?>(null) }
  var callTarget by remember { mutableStateOf<Pair<String, String>?>(null) } // peer to title
  var polling by remember { mutableStateOf(false) }
  var pollCount by remember { mutableIntStateOf(0) } // bumped after each poll so screens reload
  var pollStatus by remember { mutableStateOf<String?>(null) } // error text when the last poll failed
  var lastAutoPollAt by remember { mutableLongStateOf(0L) }
  // Text-input lanes ride Google's remote-input host (canned replies / voice). OneUI Wear
  // ships no provider at all (owner crash, Galaxy Watch Ultra 2026-11-30), so when the
  // intent fails to resolve we open our own TypeScreen instead; the request carries the
  // caller's completion so thread refresh / react logic stays where it lives.
  var inputReq by remember { mutableStateOf<PendingInput?>(null) }
  val pollProgress by Poller.progress.collectAsState()

  fun pollNow() {
    if (polling) return
    polling = true
    lastAutoPollAt = System.currentTimeMillis()
    scope.launch {
      // Silent: the user is looking at the app, so notifying for what they're reading is noise.
      val result = withContext(Dispatchers.IO) { Poller.poll(silent = true) }
      polling = false
      pollCount++
      pollStatus = when (result) {
        is Poller.Result.Failure -> result.message
        is Poller.Result.Success -> null
      }
    }
  }

  fun openType(request: InputRequest, onText: (String) -> Unit) {
    inputReq = PendingInput(request, onText)
    navController.navigate("type")
  }

  // Auto-purge expired messages and auto-sync whenever the user opens or resumes the app.
  // While the app is OPEN (swo.12) a quiet re-poll every 45s keeps replies arriving in view —
  // the ON_RESUME-only auto-sync left a live app frozen at whatever it fetched on launch,
  // which read as 'my reply never came' on first real-hardware use.
  var resumed by remember { mutableStateOf(true) }
  LaunchedEffect(resumed) {
    while (resumed) {
      delay(45_000)
      if (AppDeps.account.isLinked && !AppDeps.account.demoModeEnabled) pollNow()
    }
  }
  val lifecycleOwner = LocalLifecycleOwner.current
  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_STOP) resumed = false
      if (event == Lifecycle.Event.ON_RESUME) resumed = true
      if (event == Lifecycle.Event.ON_RESUME && AppDeps.account.isLinked && !AppDeps.account.demoModeEnabled) {
        scope.launch {
          val purged = withContext(Dispatchers.IO) { AppDeps.messages.purgeExpired() }
          if (purged > 0) pollCount++
        }
        val now = System.currentTimeMillis()
        if (!polling && now - lastAutoPollAt >= 5_000L) {
          pollNow()
        }
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  SwipeDismissableNavHost(navController = navController, startDestination = startDestination) {
    composable("pairing") {
      val viewModel: LinkingViewModel = viewModel()
      val context = androidx.compose.ui.platform.LocalContext.current
      PairingScreen(viewModel = viewModel) {
        PollScheduler.scheduleNext(context)
        MaintenanceWorker.ensureScheduled(context)
        navController.navigate("conversations") {
          popUpTo("pairing") { inclusive = true }
        }
      }
    }
    composable("settings") {
      StatusScreen(
        onChatsCleared = {
          openConversation = null
          pollCount++
          Glanceables.requestUpdate(AppDeps.context)
        },
        onUnlinked = {
          openConversation = null
          navController.navigate("pairing") {
            popUpTo(0) { inclusive = true }
          }
        }
      )
    }
    composable("conversations") {
      val pagerState = androidx.compose.foundation.pager.rememberPagerState(pageCount = { 2 })
      var limit by remember { mutableIntStateOf(10) }
      var conversations by remember { mutableStateOf(listOf<ConversationRow>()) }
      var pinnedPeers by remember { mutableStateOf(AppDeps.account.pinnedPeers) }
      var messages by remember { mutableStateOf(listOf<MessageRow>()) }
      var refreshKey by remember { mutableIntStateOf(0) }
      var sendingVoice by remember { mutableStateOf(false) }
      var voiceRequest by remember { mutableIntStateOf(0) }
      val context = LocalContext.current
      val send = rememberSendLauncher(
        onSent = { refreshKey++ },
        onFallback = { p, g, l ->
          openType(InputRequest.Reply(p, g, l)) { t ->
            scope.launch {
              withContext(Dispatchers.IO) { MessageSender.send(p, g, t) }
              refreshKey++
            }
          }
        }
      )
      // Auto-sync silently once when the home pair opens so active chats stay fresh.
      LaunchedEffect(Unit) {
        if (AppDeps.account.isLinked && !polling && !AppDeps.account.demoModeEnabled) pollNow()
      }
      LaunchedEffect(pollCount, limit, pinnedPeers) {
        val all = withContext(Dispatchers.IO) { AppDeps.messages.conversations(limit + pinnedPeers.size + 1) }
        val pinnedSet = pinnedPeers.toSet()
        val pinnedOrdered = pinnedPeers.mapNotNull { p -> all.firstOrNull { it.peer == p } }
        val unpinned = all.filter { it.peer !in pinnedSet }
        conversations = pinnedOrdered + unpinned
      }
      // The thread page always has a subject: default to the most recent conversation.
      LaunchedEffect(conversations) {
        val cur = openConversation
        if (cur == null) {
          openConversation = conversations.firstOrNull()
        } else {
          openConversation = conversations.firstOrNull { it.peer == cur.peer } ?: conversations.firstOrNull()
        }
      }
      val conversation = openConversation
      // Reload + mark-seen whenever the open thread or any sync lands (was the "thread" route).
      LaunchedEffect(conversation?.peer, refreshKey, pollCount) {
        messages = if (conversation == null) emptyList() else withContext(Dispatchers.IO) {
          val rows = AppDeps.messages.thread(conversation.peer, AppDeps.account.aci?.toString())
          val newlySeen = AppDeps.messages.markThreadSeen(conversation.peer)
          if (newlySeen.isNotEmpty()) {
            Glanceables.requestUpdate(context)
            scope.launch(Dispatchers.IO) {
              MessageSender.sendReadSignals(newlySeen, AppDeps.account.sendReadReceipts)
            }
          }
          rows
        }
      }
      LaunchedEffect(conversation?.peer) {
        if (conversation != null && AppDeps.account.isLinked && !polling && !AppDeps.account.demoModeEnabled) pollNow()
      }
      val sendDirectText: (String) -> Unit = { text ->
        if (conversation != null) {
          scope.launch {
            withContext(Dispatchers.IO) { MessageSender.send(conversation.peer, conversation.isGroup, text) }
            refreshKey++
          }
        }
      }
      fun react(message: MessageRow, emoji: String) {
        scope.launch {
          withContext(Dispatchers.IO) {
            val remove = message.reactions.any { it.mine && it.emoji == emoji }
            if (!remove) AppDeps.account.learnEmoji(emoji)  // swo.34: dial learns its wearer
            if (!AppDeps.account.demoModeEnabled && AppDeps.account.isLinked) {
              MessageSender.sendReaction(
                peer = conversation!!.peer,
                isGroup = conversation.isGroup,
                targetAuthorAci = message.senderAci,
                targetSentAt = message.sentAt,
                emoji = emoji,
                remove = remove
              )
            } else {
              // Demo preview: apply straight to the local store — the dial must behave
              // identically before pairing, minus the wire.
              val self = AppDeps.account.aci?.toString() ?: com.wearosignal.app.messages.DemoData.SELF
              AppDeps.messages.applyReaction(
                peer = conversation!!.peer,
                targetSentAt = message.sentAt,
                targetAuthorAci = message.senderAci,
                reacterAci = self,
                emoji = emoji,
                remove = remove
              )
            }
          }
          refreshKey++
        }
      }
      // (The dial's ＋ opens the in-app big emoji grid inside ThreadScreen itself — owner
      // 2026-12-02 "adding the larger emoji list from landing on +"; it reacts through the
      // same react() path the dial uses. rememberEmojiInputLauncher stays available for
      // notification-action lanes.)

      HomeScreen(
        pagerState = pagerState,
        orbStyle = AppDeps.account.mainButtonStyle,
        orbPosition = AppDeps.account.orbPosition,
        onOpenSettings = { navController.navigate("settings") },
        onOpenKeyboard = {
          val c = openConversation
          if (c != null) send(c.peer, c.isGroup, c.title) else navController.navigate("compose")
        },
        onOpenTalk = {
          if (openConversation != null) {
            scope.launch { pagerState.animateScrollToPage(1) }
            voiceRequest++
          } else navController.navigate("compose")
        },
        onNewConversation = { navController.navigate("compose") },
        onCallFromThread = {
          openConversation?.let { row ->
            callTarget = row.peer to row.title
            navController.navigate("call")
          }
        },
        listPage = {
          ConversationsScreen(
            conversations = conversations.take(limit),
            pinnedPeers = pinnedPeers,
            hasMore = conversations.size > limit,
            polling = polling,
            pollProgress = pollProgress,
            pollStatus = pollStatus,
            onLoadMore = { limit += 10 },
            onOpen = { row ->
              openConversation = row
              scope.launch { pagerState.animateScrollToPage(1) }
            },
            onTogglePin = { row ->
              val ok = AppDeps.account.togglePin(row.peer)
              pinnedPeers = AppDeps.account.pinnedPeers
              ok
            },
            onDeleteConversation = { row ->
              scope.launch {
                withContext(Dispatchers.IO) {
                  MessageSender.deleteConversationSynced(row.peer, row.isGroup)
                }
                pinnedPeers = AppDeps.account.pinnedPeers
                pollCount++
                Glanceables.requestUpdate(context)
              }
            },
            onCall = { row ->
              callTarget = row.peer to row.title
              navController.navigate("call")
            }
          )
        },
        threadPage = {
          if (conversation == null) {
            androidx.wear.compose.material.Text(
              text = androidx.compose.ui.res.stringResource(R.string.conversations_empty),
              style = MaterialTheme.typography.caption1,
              color = GlassColors.TextSecondary,
              textAlign = androidx.compose.ui.text.style.TextAlign.Center,
              modifier = Modifier.fillMaxSize().padding(24.dp)
            )
          } else {
            ThreadScreen(
              peer = conversation.peer,
              title = conversation.title,
              isGroup = conversation.isGroup,
              messages = messages,
              favoriteEmojis = AppDeps.account.favoriteEmojis,
              polling = polling,
              pollProgress = pollProgress,
              pollStatus = pollStatus,
              sendingVoice = sendingVoice,
              voiceRequest = voiceRequest,
              onPoll = { pollNow() },
              onReply = { send(conversation.peer, conversation.isGroup, conversation.title) },
              onSendEmoji = sendDirectText,
              onReplaceFavoriteEmoji = { },
              onSendVoiceNote = { file ->
                sendingVoice = true
                scope.launch {
                  val result = withContext(Dispatchers.IO) {
                    try {
                      MessageSender.sendVoiceNote(conversation.peer, conversation.isGroup, file)
                    } finally {
                      file.delete()
                    }
                  }
                  sendingVoice = false
                  pollStatus = if (result is MessageSender.Result.Failure) result.message else null
                  refreshKey++
                }
              },
              onReact = ::react,
              onDeleteForMe = { message ->
                scope.launch {
                  withContext(Dispatchers.IO) {
                    MessageSender.deleteMessageForMe(
                      peer = conversation.peer,
                      isGroup = conversation.isGroup,
                      authorAci = message.senderAci,
                      sentAt = message.sentAt
                    )
                  }
                  refreshKey++
                  pollCount++
                }
              },
              onDeleteForEveryone = { message ->
                scope.launch {
                  val result = withContext(Dispatchers.IO) {
                    MessageSender.deleteMessageForEveryone(
                      peer = conversation.peer,
                      isGroup = conversation.isGroup,
                      targetSentAt = message.sentAt
                    )
                  }
                  pollStatus = if (result is MessageSender.Result.Failure) result.message else null
                  refreshKey++
                  pollCount++
                }
              }
            )
          }
        }
      )
    }
    composable("compose") {
      val send = rememberSendLauncher(
        onSent = { navController.popBackStack() },
        onFallback = { p, g, l ->
          openType(InputRequest.Reply(p, g, l)) { t ->
            scope.launch { withContext(Dispatchers.IO) { MessageSender.send(p, g, t) } }
          }
        }
      )
      ComposeScreen(
        onPick = { entry -> send(entry.serviceId, false, entry.name) },
        onAddNumber = { navController.navigate("numberpad") },
        onAddUsername = { navController.navigate("username") }
      )
    }
    composable("username") {
      val send = rememberSendLauncher(
        onSent = { navController.popBackStack() },
        onFallback = { p, g, l ->
          openType(InputRequest.Reply(p, g, l)) { t ->
            scope.launch { withContext(Dispatchers.IO) { MessageSender.send(p, g, t) } }
          }
        }
      )
      UsernameScreen(
        onPick = { entry -> send(entry.serviceId, false, entry.name) },
        onCancel = { navController.popBackStack() }
      )
    }
    composable("call") {
      val target = callTarget
      if (target == null) {
        LaunchedEffect(Unit) { navController.popBackStack() }
      } else {
        CallScreen(peer = target.first, title = target.second, onEnd = { navController.popBackStack() })
      }
    }
    composable("numberpad") {
      val send = rememberSendLauncher(
        onSent = { navController.popBackStack() },
        onFallback = { p, g, l ->
          openType(InputRequest.Reply(p, g, l)) { t ->
            scope.launch { withContext(Dispatchers.IO) { MessageSender.send(p, g, t) } }
          }
        }
      )
      NumberPadScreen(onPick = { entry -> send(entry.serviceId, false, entry.name) })
    }
    composable("type") {
      val req = inputReq
      if (req == null) {
        // Route restored without a pending request (process death): nothing to type for.
        LaunchedEffect(Unit) { navController.popBackStack() }
      } else {
        TypeScreen(
          request = req.request,
          onSubmit = { text ->
            inputReq = null
            req.onText(text)
            navController.popBackStack("conversations", false)
          },
          onCancel = { inputReq = null }
        )
      }
    }
  }
}

/**
 * Hosts the Wear OS native text-input (voice/keyboard/canned) and returns a callback that, given a
 * conversation peer (ServiceId or group id) and a display label, opens the input and sends the
 * typed text. Used for replies in a thread and for starting a new conversation.
 */
@Composable
fun rememberSendLauncher(
  onSent: () -> Unit,
  onFallback: (peer: String, isGroup: Boolean, label: String) -> Unit = { _, _, _ -> }
): (peer: String, isGroup: Boolean, label: String) -> Unit {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val pending = remember { mutableStateOf<Pair<String, Boolean>?>(null) }

  val launcher = androidx.activity.compose.rememberLauncherForActivityResult(
    ActivityResultContracts.StartActivityForResult()
  ) { result ->
    val target = pending.value
    pending.value = null
    val text = result.data
      ?.let { android.app.RemoteInput.getResultsFromIntent(it) }
      ?.getCharSequence(REPLY_INPUT_KEY)
      ?.toString()
      ?.trim()
    if (result.resultCode == android.app.Activity.RESULT_OK && target != null && !text.isNullOrEmpty()) {
      scope.launch {
        withContext(Dispatchers.IO) { MessageSender.send(target.first, target.second, text) }
        onSent()
      }
    }
  }

  return { peer, isGroup, label ->
    pending.value = peer to isGroup
    val remoteInput = android.app.RemoteInput.Builder(REPLY_INPUT_KEY)
      .setLabel(context.getString(R.string.thread_message_label, label))
      .build()
    val intent = RemoteInputIntentHelper.createActionRemoteInputIntent()
    RemoteInputIntentHelper.putRemoteInputsExtra(intent, listOf(remoteInput))
    try {
      launcher.launch(intent)
    } catch (e: android.content.ActivityNotFoundException) {
      // OneUI Wear has no remote-input provider — fork's own input screen takes over.
      pending.value = null
      onFallback(peer, isGroup, label)
    }
  }
}

/**
 * Hosts the Wear OS native text-input for reacting with any emoji (Gboard's emoji tab, or voice).
 * Returns a callback that opens the input for a message; the first emoji typed is passed to
 * [onEmoji] with that message.
 */
@Composable
fun rememberEmojiInputLauncher(
  onEmoji: (MessageRow, String) -> Unit,
  onFallback: (MessageRow) -> Unit = { }
): (MessageRow) -> Unit {
  val context = LocalContext.current
  val pending = remember { mutableStateOf<MessageRow?>(null) }

  val launcher = androidx.activity.compose.rememberLauncherForActivityResult(
    ActivityResultContracts.StartActivityForResult()
  ) { result ->
    val message = pending.value
    pending.value = null
    val text = result.data
      ?.let { android.app.RemoteInput.getResultsFromIntent(it) }
      ?.getCharSequence(REACTION_INPUT_KEY)
      ?.toString()
    val emoji = text?.let { firstEmoji(it) }
    if (result.resultCode == android.app.Activity.RESULT_OK && message != null && emoji != null) {
      onEmoji(message, emoji)
    }
  }

  return { message ->
    pending.value = message
    val remoteInput = android.app.RemoteInput.Builder(REACTION_INPUT_KEY)
      .setLabel(context.getString(R.string.thread_react_label))
      .build()
    val intent = RemoteInputIntentHelper.createActionRemoteInputIntent()
    RemoteInputIntentHelper.putRemoteInputsExtra(intent, listOf(remoteInput))
    try {
      launcher.launch(intent)
    } catch (e: android.content.ActivityNotFoundException) {
      pending.value = null
      onFallback(message)
    }
  }
}

/** A pending fork-input request: the screen spec plus the caller's completion. */
class PendingInput(val request: InputRequest, val onText: (String) -> Unit)

/**
 * The first grapheme cluster of [text], if it looks like an emoji. Grapheme-aware because
 * emoji are multi-code-point (skin tones, ZWJ sequences like ❤️‍🔥) — String.take(1) would
 * corrupt them. Plain text (a voice reply of "ok") is rejected rather than sent as a reaction.
 */
private fun firstEmoji(text: String): String? {
  val trimmed = text.trim()
  if (trimmed.isEmpty()) return null
  val breaker = android.icu.text.BreakIterator.getCharacterInstance()
  breaker.setText(trimmed)
  val end = breaker.next()
  if (end == android.icu.text.BreakIterator.DONE) return null
  val grapheme = trimmed.substring(0, end)
  return grapheme.takeIf { g -> g.any { it.code > 0x2000 } }
}

@Composable
fun rememberFavoriteEmojiLauncher(
  onPicked: (slotIndex: Int, emoji: String) -> Unit,
  onFallback: (slotIndex: Int) -> Unit = { }
): (Int) -> Unit {
  val context = LocalContext.current
  val pendingSlot = remember { mutableStateOf<Int?>(null) }
  val launcher = androidx.activity.compose.rememberLauncherForActivityResult(
    ActivityResultContracts.StartActivityForResult()
  ) { result ->
    val slot = pendingSlot.value
    pendingSlot.value = null
    val text = result.data
      ?.let { android.app.RemoteInput.getResultsFromIntent(it) }
      ?.getCharSequence(REACTION_INPUT_KEY)
      ?.toString()
    val emoji = text?.let { firstEmoji(it) } ?: text?.trim()?.takeIf { it.isNotEmpty() }
    if (result.resultCode == android.app.Activity.RESULT_OK && slot != null && emoji != null) {
      onPicked(slot, emoji)
    }
  }

  return { slotIndex ->
    pendingSlot.value = slotIndex
    val remoteInput = android.app.RemoteInput.Builder(REACTION_INPUT_KEY)
      .setLabel(context.getString(R.string.thread_emoji_pick_favorite))
      .build()
    val intent = RemoteInputIntentHelper.createActionRemoteInputIntent()
    RemoteInputIntentHelper.putRemoteInputsExtra(intent, listOf(remoteInput))
    try {
      launcher.launch(intent)
    } catch (e: android.content.ActivityNotFoundException) {
      pendingSlot.value = null
      onFallback(slotIndex)
    }
  }
}

@Composable
fun rememberQuickReplyEditorLauncher(
  onEdited: (slotIndex: Int, text: String) -> Unit,
  onFallback: (slotIndex: Int) -> Unit = { }
): (Int) -> Unit {
  val context = LocalContext.current
  val pendingSlot = remember { mutableStateOf<Int?>(null) }
  val launcher = androidx.activity.compose.rememberLauncherForActivityResult(
    ActivityResultContracts.StartActivityForResult()
  ) { result ->
    val slot = pendingSlot.value
    pendingSlot.value = null
    val text = result.data
      ?.let { android.app.RemoteInput.getResultsFromIntent(it) }
      ?.getCharSequence(REPLY_INPUT_KEY)
      ?.toString()
      ?.trim()
    if (result.resultCode == android.app.Activity.RESULT_OK && slot != null && !text.isNullOrEmpty()) {
      onEdited(slot, text)
    }
  }

  return { slotIndex ->
    pendingSlot.value = slotIndex
    val remoteInput = android.app.RemoteInput.Builder(REPLY_INPUT_KEY)
      .setLabel(context.getString(R.string.thread_quick_edit_label))
      .build()
    val intent = RemoteInputIntentHelper.createActionRemoteInputIntent()
    RemoteInputIntentHelper.putRemoteInputsExtra(intent, listOf(remoteInput))
    try {
      launcher.launch(intent)
    } catch (e: android.content.ActivityNotFoundException) {
      pendingSlot.value = null
      onFallback(slotIndex)
    }
  }
}

private const val REPLY_INPUT_KEY = "reply_text"
private const val REACTION_INPUT_KEY = "reaction_emoji"
