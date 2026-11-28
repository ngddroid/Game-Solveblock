package com.ngstudio.solveblock

import androidx.compose.runtime.Composable

/** Release builds have no developer tools. */
@Composable
@Suppress("UNUSED_PARAMETER")
fun DevPanel(onPlay: (Int) -> Unit, onClose: () -> Unit) = Unit
