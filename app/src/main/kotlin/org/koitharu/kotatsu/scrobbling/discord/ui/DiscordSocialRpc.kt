package org.koitharu.kotatsu.scrobbling.discord.ui

/**
 * JNI bridge to Discord Social SDK's Android Rich Presence transport.
 *
 * The SDK is intentionally used without Client.Connect() or an OAuth flow.
 */
internal object DiscordSocialRpc {

	@Volatile
	private var initialized = false

	init {
		System.loadLibrary("kotatsu_discord_rpc")
	}

	@Synchronized
	fun initialize(applicationId: Long) {
		if (!initialized) {
			nativeInit(applicationId)
			initialized = true
		}
	}

	fun update(
		name: String,
		details: String,
		state: String,
		largeImage: String?,
		largeText: String,
		smallImage: String?,
		smallText: String,
		startTimestamp: Long,
		firstButtonLabel: String?,
		firstButtonUrl: String?,
		secondButtonLabel: String?,
		secondButtonUrl: String?,
	) {
		if (!initialized) return
		nativeUpdate(
			name,
			details,
			state,
			largeImage.orEmpty(),
			largeText,
			smallImage.orEmpty(),
			smallText,
			startTimestamp,
			firstButtonLabel.orEmpty(),
			firstButtonUrl.orEmpty(),
			secondButtonLabel.orEmpty(),
			secondButtonUrl.orEmpty(),
		)
	}

	fun clear() {
		if (initialized) nativeClear()
	}

	fun runCallbacks() {
		if (initialized) nativeRunCallbacks()
	}

	private external fun nativeInit(applicationId: Long)
	private external fun nativeUpdate(
		name: String,
		details: String,
		state: String,
		largeImage: String,
		largeText: String,
		smallImage: String,
		smallText: String,
		startTimestamp: Long,
		firstButtonLabel: String,
		firstButtonUrl: String,
		secondButtonLabel: String,
		secondButtonUrl: String,
	)
	private external fun nativeClear()
	private external fun nativeRunCallbacks()
}
