package dev.silver.burble

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.util.Log

/**
 * Pauses other apps' music and videos while the microphone listens, the way Gboard's voice
 * typing and the Assistant do, and lets them play on once the audio ends.
 *
 * Burble asks for transient exclusive focus, Android's request for speech recognition and voice
 * memos (https://developer.android.com/media/optimize/audio-focus): a player that follows the
 * focus rules pauses on AUDIOFOCUS_LOSS_TRANSIENT and resumes on the gain that follows, and the
 * system holds back notification sounds meanwhile. Ducking would leave the music in the
 * recording. Focus is held only while [Dictation.State.Listening]: once the audio ends, the
 * music comes back while the server finishes the text. [Settings.pauseAudio] turns it off.
 *
 * From Android 15, only the top app or one running a foreground service gets focus. The bubble's
 * tap usually qualifies at once (the accessibility service carries the system's capabilities);
 * when it doesn't, [MicService] asks again as soon as it is in the foreground.
 */
object AudioFocus {
    private const val TAG = "AudioFocus"
    private var request: AudioFocusRequest? = null
    private var held = false

    /** Asks for focus if a dictation is listening and doesn't hold it yet. Main thread. */
    fun hold(context: Context) {
        if (held || Dictation.state.value != Dictation.State.Listening || !Prefs.settings.value.pauseAudio) return
        // The application's: Android matches a release to its request by the AudioManager too.
        val am = context.applicationContext.getSystemService(AudioManager::class.java) ?: return
        val r = request ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
            .setAudioAttributes(AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build())
            // Focus that comes late is no use: the dictation may be over.
            .setAcceptsDelayedFocusGain(false)
            .setOnAudioFocusChangeListener { change ->
                // A call or another app took it: don't fight for it, and don't give back
                // focus Burble no longer has.
                if (change == AudioManager.AUDIOFOCUS_LOSS) held = false
            }
            .build()
            .also { request = it }
        held = am.requestAudioFocus(r) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        Log.d(TAG, if (held) "held: other audio pauses" else "refused")
    }

    /** Gives focus back: paused players resume. Main thread. */
    fun release(context: Context) {
        val r = request ?: return
        if (!held) return
        held = false
        context.applicationContext.getSystemService(AudioManager::class.java)?.abandonAudioFocusRequest(r)
        Log.d(TAG, "released")
    }
}
