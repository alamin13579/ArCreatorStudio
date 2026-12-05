package com.alaminitbd.onecreatorsoft.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.alaminitbd.onecreatorsoft.R

@Composable
fun AppLogo(
    modifier: Modifier = Modifier,
    size: Dp = 76.dp,
    contentDescription: String = "AR Creator Studio logo"
) {
    Image(
        painter = painterResource(id = R.drawable.ar_creator_studio_logo),
        contentDescription = contentDescription,
        contentScale = ContentScale.Fit,
        modifier = modifier
            .size(size)
            .aspectRatio(1f)
            .testTag("official_app_logo")
    )
}
