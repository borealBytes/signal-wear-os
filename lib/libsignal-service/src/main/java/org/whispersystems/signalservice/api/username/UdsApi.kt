package org.whispersystems.signalservice.api.username

import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.signal.core.models.ServiceId
import org.signal.libsignal.net.RequestResult
import org.signal.libsignal.net.UnauthUsernamesService
import org.signal.libsignal.usernames.Username
import org.whispersystems.signalservice.api.websocket.SignalWebSocket

/**
 * Username → ACI lookup (UDS, swo.13). A trimmed copy of Signal-Android's
 * `org.signal.network.api.UsernameApi.getAciByUsername`: hash the username client-side with
 * libsignal, ask the unauthenticated chat connection. Key-transparency made this lookup
 * public in the 2025 username redesign — NO account credentials required, so a linked
 * watch can search usernames without re-pairing.
 *
 * A successful result with a null value means the username isn't taken.
 */
class UdsApi(private val unauthWebSocket: SignalWebSocket.UnauthenticatedWebSocket) {

  @Suppress("UNCHECKED_CAST")
  fun getAciByUsername(username: Username): RequestResult<UUID?, Nothing> {
    return runBlocking {
      unauthWebSocket.runCatchingWithChatConnection<UUID?, Nothing> { chatConnection ->
        UnauthUsernamesService(chatConnection).lookUpUsernameHash(username.hash)
          as org.signal.libsignal.internal.CompletableFuture<RequestResult<UUID?, Nothing>>
      }
    }
  }
}
