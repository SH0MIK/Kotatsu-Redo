package org.koitharu.kotatsu.scrobbling.discord.ui

/**
 * Minimal JNI boundary around Discord Social SDK's Android Rich Presence client.
 * No OAuth flow or Discord account token is used.
 */
internal object DiscordSocialRpc {

	@Volatile
	private var initialized = false

	init {
		System.loadLibrary("kotatsu_discord_rpc")
	}

	@Synchronized
	fun initialize(applicationId: Long) {
		if (initialized) return
		nativeInit(applicationId)
		initialized = true
	}

	@Synchronized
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
			name, details, state,
			largeImage.orEmpty(), largeText,
			smallImage.orEmpty(), smallText,
			startTimestamp,
			firstButtonLabel.orEmpty(), firstButtonUrl.orEmpty(),
			secondButtonLabel.orEmpty(), secondButtonUrl.orEmpty(),
		)
	}

	@Synchronized
	fun clear() {
		if (initialized) nativeClear()
	}

	@Synchronized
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
