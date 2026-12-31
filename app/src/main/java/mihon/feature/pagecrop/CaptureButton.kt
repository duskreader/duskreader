package mihon.feature.pagecrop

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.PhotoCamera
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

/** Floats over the page. Tapping it saves what's on screen, holding it opens the crop screen. */
@Composable
fun CaptureButton(onClick: () -> Unit, onLongClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(modifier = modifier, shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .combinedClickable(
                    role = Role.Button,
                    onLongClickLabel = stringResource(MR.strings.reader_crop),
                    onLongClick = onLongClick,
                    onClick = onClick,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = MaterialSymbols.Rounded.PhotoCamera,
                contentDescription = stringResource(MR.strings.reader_capture),
            )
        }
    }
}
