package com.bharti.pro.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import com.bharti.pro.ui.theme.C

/**
 * v123: neeche se khulne wala har form isi se kholo, seedha ModalBottomSheet NAHI.
 * Material ka apna back Android 13+ par keyboard se pehle back pakad leta hai (PRIORITY_OVERLAY), isliye keyboard ki jagah
 * poora form band hota tha aur bhari hui rakam chali jaati thi. Yahan: pehla back = keyboard band, doosra back = form band.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSheet(
    onDismissRequest: () -> Unit,
    sheetState: SheetState = rememberModalBottomSheetState(),
    containerColor: Color = C.Card,
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismissRequest, sheetState = sheetState, containerColor = containerColor,
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = false),
    ) {
        val keyboardOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0
        val keyboard = LocalSoftwareKeyboardController.current
        val focus = LocalFocusManager.current
        BackHandler { if (keyboardOpen) { keyboard?.hide(); focus.clearFocus() } else onDismissRequest() }
        content()
    }
}
