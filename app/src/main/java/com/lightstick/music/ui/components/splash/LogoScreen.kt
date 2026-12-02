package com.lightstick.music.ui.components.splash

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.lightstick.music.R
import com.lightstick.music.ui.theme.customColors
import kotlinx.coroutines.delay

/** 스플래시 로고 폭 — 진행 바 최대 폭(로고의 120%)의 기준이기도 하다 */
val SPLASH_LOGO_WIDTH = 240.dp

/** 스플래시 로고 영역 높이 — 초기화 화면에서 로고 아래 내용을 배치하는 기준 */
val SPLASH_LOGO_HEIGHT = 80.dp

/**
 * 로고 화면 컴포넌트
 * - GLOWSYNC 로고를 중앙에 표시
 * - 일정 시간 후 자동으로 다음 화면으로 전환
 */
@Composable
fun LogoScreen(
    onTimeout: () -> Unit,
    modifier: Modifier = Modifier,
    displayDuration: Long = 2000L
) {
    LaunchedEffect(Unit) {
        delay(displayDuration)
        onTimeout()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.customColors.background),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.logo_glowsync),
            contentDescription = "GLOWSYNC Logo",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .width(SPLASH_LOGO_WIDTH)
                .height(SPLASH_LOGO_HEIGHT)
        )
    }
}
