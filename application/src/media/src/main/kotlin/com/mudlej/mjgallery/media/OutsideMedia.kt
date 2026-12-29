package com.mudlej.mjgallery.media

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import coil3.ImageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import me.saket.telephoto.zoomable.ZoomSpec
import me.saket.telephoto.zoomable.coil3.ZoomableAsyncImage
import me.saket.telephoto.zoomable.rememberZoomableImageState
import me.saket.telephoto.zoomable.rememberZoomableState

data class OutsideMediaLabels(
    val image: String,
    val imageFailed: String,
)

@EntryPoint
@InstallIn(SingletonComponent::class)
interface OutsideImageLoaderEntryPoint {
    fun imageLoader(): ImageLoader
}

@Composable
fun OutsideMedia(
    uri: Uri,
    labels: OutsideMediaLabels,
    onTapLabel: String,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutsideImage(uri, labels, onTapLabel, onTap, modifier)
}

@Composable
private fun OutsideImage(
    uri: Uri,
    labels: OutsideMediaLabels,
    onTapLabel: String,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val loader = remember(context) {
        EntryPointAccessors.fromApplication(context.applicationContext, OutsideImageLoaderEntryPoint::class.java).imageLoader()
    }
    var failed by remember(uri) { mutableStateOf(false) }
    val request = remember(context, uri) {
        ImageRequest.Builder(context)
            .data(uri)
            .diskCachePolicy(CachePolicy.DISABLED)
            .listener(
                onError = { _, _ -> failed = true },
                onSuccess = { _, _ -> failed = false },
            )
            .build()
    }
    Box(
        modifier.fillMaxSize().background(Color.Black).testTag("outside-image").clearAndSetSemantics {
            contentDescription = if (failed) labels.imageFailed else labels.image
            role = Role.Image
            onClick(onTapLabel) { onTap(); true }
        },
        contentAlignment = Alignment.Center,
    ) {
        ZoomableAsyncImage(
            model = request,
            imageLoader = loader,
            contentDescription = null,
            state = rememberZoomableImageState(rememberZoomableState(ZoomSpec(maxZoomFactor = 8f))),
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
            onClick = { onTap() },
        )
        if (failed) Text(labels.imageFailed, color = Color.White)
    }
}
