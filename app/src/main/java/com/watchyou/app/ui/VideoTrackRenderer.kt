package com.watchyou.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import org.webrtc.EglBase
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack

@Composable
fun VideoTrackRenderer(
    videoTrack: VideoTrack?,
    modifier: Modifier = Modifier
) {
    val eglBase = remember { EglBase.create() }
    val rendererRef = remember { mutableStateOf<SurfaceViewRenderer?>(null) }
    val attachedTrackRef = remember { mutableStateOf<VideoTrack?>(null) }

    AndroidView(
        modifier = modifier,
        factory = { context ->
            SurfaceViewRenderer(context).apply {
                init(eglBase.eglBaseContext, null)
                setMirror(false)
                setEnableHardwareScaler(true)
                rendererRef.value = this
            }
        },
        update = { renderer ->
            val previouslyAttached = attachedTrackRef.value
            if (previouslyAttached !== videoTrack) {
                previouslyAttached?.removeSink(renderer)
                videoTrack?.addSink(renderer)
                attachedTrackRef.value = videoTrack
            }
        }
    )

    DisposableEffect(Unit) {
        onDispose {
            val renderer = rendererRef.value
            attachedTrackRef.value?.let { track ->
                renderer?.let { track.removeSink(it) }
            }
            renderer?.release()
            rendererRef.value = null
            attachedTrackRef.value = null
            eglBase.release()
        }
    }
}
