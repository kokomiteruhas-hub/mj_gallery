package com.mudlej.mjgallery.feature.editor

import com.mudlej.mjgallery.media.edit.AnimatedSource
import com.mudlej.mjgallery.media.edit.EditCrop
import com.mudlej.mjgallery.media.edit.EditRecipe
import com.mudlej.mjgallery.media.edit.EditStateFormat
import com.mudlej.mjgallery.media.edit.ListedFrames
import com.mudlej.mjgallery.media.edit.VideoEdit

internal object AnimatedEntryFormat {
    fun recipe(span: TrimSpan, source: AnimatedSource) =
        EditRecipe(EditCrop(0, 0, source.width, source.height), video = VideoEdit(span.startMs, span.endMs))

    fun span(recipe: EditRecipe): TrimSpan = checkNotNull(recipe.video).parts.single().let { TrimSpan(it.startMs, it.endMs) }

    fun decode(bytes: ByteArray, source: AnimatedSource, frames: ListedFrames): EditRecipe? {
        val recipe = EditStateFormat.decode(bytes)?.recipe ?: return null
        val video = recipe.video ?: return null
        val part = video.parts.singleOrNull() ?: return null
        val plain = EditRecipe(EditCrop(0, 0, source.width, source.height), video = VideoEdit(part.startMs, part.endMs))
        return recipe.takeIf { it == plain && frames.accepts(TrimSpan(part.startMs, part.endMs)) }
    }
}
