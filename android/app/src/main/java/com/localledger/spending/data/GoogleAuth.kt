package com.localledger.spending.data

import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.tasks.await

/**
 * Google sign-in for the Sheets permission. The app never sees a password: Google shows its own
 * account picker and consent screen, then hands back a short-lived access token.
 */
object GoogleAuth {
    // shortcut: full Sheets access; switch to drive.file + a file picker for per-file access later.
    private const val SHEETS = "https://www.googleapis.com/auth/spreadsheets"

    private fun request() = AuthorizationRequest.builder()
        .setRequestedScopes(listOf(Scope(SHEETS)))
        .build()

    /** Either has an access token, or a PendingIntent the user must approve first (hasResolution()). */
    suspend fun authorize(context: Context): AuthorizationResult =
        Identity.getAuthorizationClient(context).authorize(request()).await()

    fun tokenFromIntent(context: Context, data: Intent?): String? =
        runCatching { Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(data).accessToken }.getOrNull()
}
