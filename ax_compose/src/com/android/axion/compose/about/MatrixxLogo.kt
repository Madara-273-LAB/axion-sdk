/*
 * Copyright (C) 2025-2026 AxionOS & Project Matrixx
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.axion.compose.about

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.animateLottieCompositionAsState
import com.airbnb.lottie.compose.rememberLottieComposition
import com.android.axion.compose.R

/** The moving logo. Its picture has wide empty borders, they do not take any place here. */
@Composable
internal fun MatrixxLogo(modifier: Modifier = Modifier) {
    val composition by
        rememberLottieComposition(LottieCompositionSpec.RawRes(R.raw.matrixx_illustration))
    val progress by
        animateLottieCompositionAsState(composition, iterations = LottieConstants.IterateForever)
    Box(modifier.size(width = 165.dp, height = 40.dp), contentAlignment = Alignment.Center) {
        LottieAnimation(
            composition = composition,
            progress = { progress },
            modifier = Modifier.requiredSize(width = 220.dp, height = 88.dp),
        )
    }
}
