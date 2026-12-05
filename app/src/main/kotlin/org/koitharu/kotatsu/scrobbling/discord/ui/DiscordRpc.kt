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
import org.koitharu.kotatsu.core.model.isNsfw
import org.koitharu.kotatsu.core.prefs.AppSettings
import org.koitharu.kotatsu.core.util.ext.lifecycleScope
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.reader.ui.pager.ReaderUiState
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject

private const val BUTTON_TEXT_LIMIT = 32
private const val DEBOUNCE_TIMEOUT = 16_000L
private const val CALLBACK_INTERVAL = 100L

@ViewModelScoped
class DiscordRpc @Inject constructor(
	@LocalizedAppContext private val context: Context,
	private val settings: AppSettings,
	lifecycle: ViewModelLifecycle,
) : RetainedLifecycle.OnClearedListener {

	private val coroutineScope = lifecycle.lifecycleScope + Dispatchers.Default
	private val appId = context.getString(R.string.discord_app_id).toLong()
	private val appName = context.getString(R.string.app_name)
	private val appIcon = context.getString(R.string.app_icon_url)
	private val initialized = AtomicBoolean(false)

	private var lastUpdate = 0L
	private var lastStartTimestamp = 0L
	private var rpcUpdateJob: Job? = null
	private var callbackJob: Job? = null

	init {
		lifecycle.addOnClearedListener(this)
	}

	override fun onCleared() {
		clearRpc()
		callbackJob?.cancel()
		callbackJob = null
	}

	@Synchronized
	fun clearRpc() {
		rpcUpdateJob?.cancel()
		rpcUpdateJob = null
		if (initialized.get()) {
			DiscordSocialRpc.clear()
		}
		lastUpdate = 0L
		lastStartTimestamp = 0L
	}

	/**
	 * The SDK's unauthenticated Rich Presence transport does not expose an idle user-status
	 * operation. Keep the current reading activity visible rather than changing the user's
	 * account-wide Discord status.
	 */
	fun setIdle() = Unit

	@AnyThread
	fun updateRpc(manga: Manga, state: ReaderUiState) {
		if (!settings.isDiscordRpcEnabled) {
			clearRpc()
			return
		}
		if (settings.isDiscordRpcSkipNsfw && manga.isNsfw()) {
			clearRpc()
			return
		}

		if (!initialized.get()) {
			synchronized(initialized) {
				if (!initialized.get()) {
					DiscordSocialRpc.initialize(appId)
					initialized.set(true)
					callbackJob = coroutineScope.launch {
						while (isActive) {
							DiscordSocialRpc.runCallbacks()
							delay(CALLBACK_INTERVAL)
						}
					}
				}
			}
		}

		val details = manga.title
		val chapterState = context.getString(
			R.string.chapter_d_of_d,
			state.chapterNumber,
			state.chaptersTotal,
		)
		val largeText = context.getString(R.string.reading_s, manga.title)
		val smallText = context.getString(R.string.discord_rpc_description)
		val firstButtonLabel = context.getString(R.string.read_on_s, appName)
		val secondButtonLabel = context.getString(R.string.read_on_s, manga.source.getTitle(context))
		val firstButtonUrl = manga.appUrl.toString()
		val secondButtonUrl = manga.publicUrl
		val hideButtons = firstButtonLabel.utf8Size() > BUTTON_TEXT_LIMIT ||
			secondButtonLabel.utf8Size() > BUTTON_TEXT_LIMIT

		val prevJob = rpcUpdateJob
		rpcUpdateJob = coroutineScope.launch {
			prevJob?.cancelAndJoin()
			val debounceTime = lastUpdate + DEBOUNCE_TIMEOUT - SystemClock.elapsedRealtime()
			if (debounceTime > 0) delay(debounceTime)

			if (lastStartTimestamp == 0L) {
				lastStartTimestamp = System.currentTimeMillis()
			}
			DiscordSocialRpc.update(
				name = appName,
				details = details,
				state = chapterState,
				largeImage = manga.coverUrl,
				largeText = largeText,
				smallImage = appIcon,
				smallText = smallText,
				startTimestamp = lastStartTimestamp,
				firstButtonLabel = firstButtonLabel.takeUnless { hideButtons },
				firstButtonUrl = firstButtonUrl.takeUnless { hideButtons },
				secondButtonLabel = secondButtonLabel.takeUnless { hideButtons },
				secondButtonUrl = secondButtonUrl.takeUnless { hideButtons },
			)
			lastUpdate = SystemClock.elapsedRealtime()
		}
	}
}
