package com.madliar.tuntun.ui.home

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madliar.tuntun.AppConfig
import com.madliar.tuntun.R
import com.madliar.tuntun.data.ProbeState
import com.madliar.tuntun.ui.theme.Amber500
import com.madliar.tuntun.ui.theme.OnlineDark
import com.madliar.tuntun.ui.theme.OnlineLight
import com.madliar.tuntun.ui.theme.Orange700

@Composable
fun HomeScreen(
    probeState: ProbeState,
    onProbe: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(16.dp))
        BrandHeader()

        Spacer(Modifier.height(24.dp))
        ServerCard(state = probeState, onProbe = onProbe)

        Spacer(Modifier.height(28.dp))
        Text(
            text = stringResource(R.string.home_upcoming_title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(8.dp))
        FeatureRow(
            icon = R.drawable.ic_folder,
            title = stringResource(R.string.home_feature_files_title),
            description = stringResource(R.string.home_feature_files_desc),
        )
        FeatureRow(
            icon = R.drawable.ic_cloud,
            title = stringResource(R.string.home_feature_upload_title),
            description = stringResource(R.string.home_feature_upload_desc),
        )
        FeatureRow(
            icon = R.drawable.ic_tune,
            title = stringResource(R.string.home_feature_more_title),
            description = stringResource(R.string.home_feature_more_desc),
        )

        Spacer(Modifier.height(20.dp))
        Text(
            text = stringResource(R.string.home_footer, AppConfig.VERSION_NAME),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun BrandHeader() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Brush.linearGradient(listOf(Amber500, Orange700))),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "囤",
                color = Color.White,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.brand_name),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = stringResource(R.string.brand_tagline),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Surface(
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Text(
                text = stringResource(R.string.version_badge, AppConfig.VERSION_NAME),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            )
        }
    }
}

@Composable
private fun ServerCard(
    state: ProbeState,
    onProbe: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val statusColor = when (state) {
        ProbeState.Idle -> colors.outline
        ProbeState.Checking -> colors.primary
        is ProbeState.Online -> if (isSystemInDarkTheme()) OnlineDark else OnlineLight
        is ProbeState.Offline -> colors.error
    }
    val statusText = when (state) {
        ProbeState.Idle -> stringResource(R.string.home_status_idle)
        ProbeState.Checking -> stringResource(R.string.home_status_checking)
        is ProbeState.Online -> stringResource(R.string.home_status_online, state.elapsedMs)
        is ProbeState.Offline -> stringResource(R.string.home_status_offline)
    }
    val buttonText = when (state) {
        ProbeState.Idle, is ProbeState.Offline -> stringResource(R.string.home_check_start)
        ProbeState.Checking -> stringResource(R.string.home_check_checking)
        is ProbeState.Online -> stringResource(R.string.home_check_again)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerLowest),
        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.55f)),
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(statusColor),
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.home_server_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.onSurface,
                    )
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (state is ProbeState.Offline) colors.error else colors.onSurfaceVariant,
                    )
                }
                if (state is ProbeState.Checking) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.5.dp,
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = AppConfig.BASE_URL,
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = FontFamily.Monospace,
                    color = colors.onSurface,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                )
            }

            if (state is ProbeState.Offline) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.home_offline_hint, state.reason),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.error,
                )
            }

            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onProbe,
                enabled = state !is ProbeState.Checking,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
            ) {
                Text(text = buttonText)
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.home_endpoint_note),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun FeatureRow(
    @DrawableRes icon: Int,
    title: String,
    description: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.width(14.dp))
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
