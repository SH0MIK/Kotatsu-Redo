package org.koitharu.kotatsu.scrobbling.discord.ui

import android.content.Context
import android.os.SystemClock
import androidx.annotation.AnyThread
import dagger.hilt.android.ViewModelLifecycle
import dagger.hilt.android.lifecycle.RetainedLifecycle
import dagger.hilt.android.scopes.ViewModelScoped
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import okio.utf8Size
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.LocalizedAppContext
import org.koitharu.kotatsu.core.model.appUrl
import org.koitharu.kotatsu.core.model.getTitle
import org.koitharu.kotatsu.core.model.isLocal
import org.koitharu.kotatsu.core.model.isNsfw
import org.koitharu.kotatsu.core.prefs.AppSettings
import org.koitharu.kotatsu.core.util.ext.lifecycleScope
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.reader.ui.pager.ReaderUiState
import javax.inject.Inject

private const val BUTTON_TEXT_LIMIT = 32
private const val UPDATE_DEBOUNCE_MS = 16_000L
private const val CALLBACK_INTERVAL_MS = 100L

/**
 * Sends the current manga and chapter to Discord through the installed Discord app.
 *
 * This uses Discord Social SDK's local Rich Presence transport. It never asks for a Discord
 * password, user token, OAuth authorization, or account-wide status permission.
 */
@ViewModelScoped
class DiscordRpc @Inject constructor(
	@LocalizedAppContext private val context: Context,
	private val settings: AppSettings,
	lifecycle: ViewModelLifecycle,
) : RetainedLifecycle.OnClearedListener {

	private val scope = lifecycle.lifecycleScope + Dispatchers.Default
	private val applicationId = context.getString(R.string.discord_app_id).toLongOrNull()
	private val appName = context.getString(R.string.app_name)
	private val appIcon = context.getString(R.string.app_icon_url)

	private var initialized = false
	private var lastUpdateAt = 0L
	private var readingStartedAt = 0L
	private var updateJob: Job? = null
	private var callbackJob: Job? = null

	init {
		lifecycle.addOnClearedListener(this)
	}

	override fun onCleared() {
		clearRpc()
	}

	@Synchronized
	fun clearRpc() {
		updateJob?.cancel()
		updateJob = null
		if (initialized) {
			DiscordSocialRpc.clear()
		}
		callbackJob?.cancel()
		callbackJob = null
		lastUpdateAt = 0L
		readingStartedAt = 0L
	}

	@Synchronized
	private fun ensureInitialized(): Boolean {
		val appId = applicationId?.takeIf { it > 0L } ?: return false
		if (!initialized) {
			DiscordSocialRpc.initialize(appId)
			initialized = true
		}
		if (callbackJob?.isActive != true) {
			callbackJob = scope.launch {
				while (isActive) {
					DiscordSocialRpc.runCallbacks()
					delay(CALLBACK_INTERVAL_MS)
				}
			}
		}
		return true
	}

	@AnyThread
	@Synchronized
	fun updateRpc(manga: Manga, state: ReaderUiState) {
		if (!settings.isDiscordRpcEnabled || (settings.isDiscordRpcSkipNsfw && manga.isNsfw())) {
			clearRpc()
			return
		}
		if (!ensureInitialized()) return

		val chapterText = context.getString(
			R.string.chapter_d_of_d,
			state.chapterNumber,
			state.chaptersTotal,
		)
		val appButtonLabel = context.getString(R.string.read_on_s, appName)
		val sourceButtonLabel = context.getString(R.string.read_on_s, manga.source.getTitle(context))
		val appButtonUrl = if (manga.isLocal) null else manga.appUrl.toString()
		val sourceButtonUrl = manga.publicUrl
		val showAppButton = appButtonUrl != null && appButtonLabel.utf8Size() <= BUTTON_TEXT_LIMIT
		val showSourceButton = !sourceButtonUrl.isNullOrBlank() &&
			sourceButtonLabel.utf8Size() <= BUTTON_TEXT_LIMIT

		val previousJob = updateJob
		updateJob = scope.launch {
			previousJob?.cancelAndJoin()
			val waitMs = lastUpdateAt + UPDATE_DEBOUNCE_MS - SystemClock.elapsedRealtime()
			if (waitMs > 0L) delay(waitMs)

			if (readingStartedAt == 0L) {
				readingStartedAt = System.currentTimeMillis()
			}
			DiscordSocialRpc.update(
				name = appName,
				details = manga.title,
				state = chapterText,
				largeImage = manga.coverUrl,
				largeText = context.getString(R.string.reading_s, manga.title),
				smallImage = appIcon,
				smallText = context.getString(R.string.discord_rpc_description),
				startTimestamp = readingStartedAt,
				firstButtonLabel = appButtonLabel.takeIf { showAppButton },
				firstButtonUrl = appButtonUrl.takeIf { showAppButton },
				secondButtonLabel = sourceButtonLabel.takeIf { showSourceButton },
				secondButtonUrl = sourceButtonUrl.takeIf { showSourceButton },
			)
			lastUpdateAt = SystemClock.elapsedRealtime()
		}
	}
}
