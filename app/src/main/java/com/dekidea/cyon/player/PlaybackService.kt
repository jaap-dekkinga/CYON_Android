package com.dekidea.cyon.player

import android.app.PendingIntent
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.dekidea.cyon.CyonApplication
import com.dekidea.cyon.MainActivity

/**
 * Background playback: wraps the [PlayerController]'s ExoPlayer in a
 * MediaSession (iOS: AVAudioSession `.playback` + MPRemoteCommandCenter).
 * Next / previous go to the controller's playlist, as on iOS.
 */
class PlaybackService : MediaSessionService() {

    private var session: MediaSession? = null

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        val controller = (application as CyonApplication).container.playerController
        val player = object : ForwardingPlayer(controller.player) {
            override fun getAvailableCommands(): Player.Commands = super.getAvailableCommands().buildUpon()
                .add(Player.COMMAND_SEEK_TO_NEXT).add(Player.COMMAND_SEEK_TO_PREVIOUS)
                .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM).add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                .build()

            override fun isCommandAvailable(command: Int): Boolean =
                availableCommands.contains(command)

            override fun seekToNext() = controller.next()
            override fun seekToNextMediaItem() = controller.next()
            override fun seekToPrevious() = controller.previous()
            override fun seekToPreviousMediaItem() = controller.previous()
        }
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        session = MediaSession.Builder(this, player).setSessionActivity(open).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        // the ExoPlayer belongs to the PlayerController (application scope): don't release it here
        session?.release()
        session = null
        super.onDestroy()
    }
}
