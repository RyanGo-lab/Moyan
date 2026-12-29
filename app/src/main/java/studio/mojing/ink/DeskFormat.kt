package studio.mojing.ink

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration

// Classify the full app window in dp; keyboard and panel insets must not change the format.
internal enum class DeskFormat { PHONE, OPEN_PORTRAIT, LANDSCAPE }

internal fun deskFormat(widthDp:Int,heightDp:Int):DeskFormat=when{
    widthDp>heightDp -> DeskFormat.LANDSCAPE
    widthDp>=600 -> DeskFormat.OPEN_PORTRAIT
    else -> DeskFormat.PHONE
}

@Composable internal fun windowFormat():DeskFormat{
    val config=LocalConfiguration.current
    return deskFormat(config.screenWidthDp,config.screenHeightDp)
}
