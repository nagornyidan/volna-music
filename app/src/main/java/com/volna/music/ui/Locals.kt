package com.volna.music.ui

import androidx.compose.runtime.compositionLocalOf
import com.volna.music.data.Track

/** Ids of tracks that are currently liked ("Мне нравится"). */
val LocalLikedIds = compositionLocalOf<Set<String>> { emptySet() }

/** Opens the "add to playlist" dialog for the given track. */
val LocalAddToPlaylist = compositionLocalOf<(Track) -> Unit> { {} }
