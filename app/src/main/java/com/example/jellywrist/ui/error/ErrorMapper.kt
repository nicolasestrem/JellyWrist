package com.example.jellywrist.ui.error

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import com.example.jellywrist.R
import kotlinx.coroutines.CancellationException
import org.jellyfin.sdk.api.client.exception.InvalidStatusException
import java.io.IOException
import java.security.cert.CertificateException

/** Single recovery action offered alongside a [UiError]. */
@Immutable
sealed interface UiAction {
    data object Retry : UiAction
    data object SignInAgain : UiAction
}

/** Label of the button for this action. */
@StringRes
internal fun UiAction.labelRes(): Int = when (this) {
    UiAction.Retry -> R.string.error_retry
    UiAction.SignInAgain -> R.string.error_sign_in_again
}

/**
 * Classified, user-facing UI error with localized string resource and optional recovery action.
 *
 * Raw [Throwable.message] strings are never surfaced on main watch UI screens (technical causes
 * belong in `SyncLogEntity`).
 */
@Immutable
sealed class UiError(
    @param:StringRes @get:StringRes val messageRes: Int,
    val action: UiAction? = null,
) {
    data object AuthExpired : UiError(
        messageRes = R.string.error_auth_expired,
        action = UiAction.SignInAgain,
    )

    data object NotFound : UiError(
        messageRes = R.string.error_not_found,
        action = null,
    )

    data object ServerError : UiError(
        messageRes = R.string.error_server,
        action = UiAction.Retry,
    )

    data object HttpError : UiError(
        messageRes = R.string.error_http,
        action = UiAction.Retry,
    )

    data object UntrustedCertificate : UiError(
        messageRes = R.string.error_untrusted_cert,
        action = null,
    )

    data object Offline : UiError(
        messageRes = R.string.error_offline,
        action = UiAction.Retry,
    )

    data object Unreachable : UiError(
        messageRes = R.string.error_unreachable,
        action = UiAction.Retry,
    )

    data object Unexpected : UiError(
        messageRes = R.string.error_unexpected,
        action = UiAction.Retry,
    )
}

/** Pure JVM-testable mapper from runtime exceptions to [UiError]. */
object ErrorMapper {

    fun map(throwable: Throwable, isNetworkConnected: Boolean): UiError {
        if (throwable is CancellationException) throw throwable

        val causes = causeChain(throwable)
        val statusException = causes.filterIsInstance<InvalidStatusException>().firstOrNull()
        if (statusException != null) {
            return when (statusException.status) {
                401, 403 -> UiError.AuthExpired
                404 -> UiError.NotFound
                in 500..599 -> UiError.ServerError
                else -> UiError.HttpError
            }
        }

        if (causes.any { it is CertificateException }) {
            return UiError.UntrustedCertificate
        }

        if (causes.any { it is IOException }) {
            return if (!isNetworkConnected) UiError.Offline else UiError.Unreachable
        }

        return UiError.Unexpected
    }

    private fun causeChain(root: Throwable): List<Throwable> {
        val seen = HashSet<Throwable>()
        val result = ArrayList<Throwable>(4)
        var current: Throwable? = root
        while (current != null && seen.add(current)) {
            result.add(current)
            current = current.cause
        }
        return result
    }
}
