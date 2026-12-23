package com.madliar.tuntun

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.madliar.tuntun.data.ProbeState
import com.madliar.tuntun.data.ServerProbe
import com.madliar.tuntun.ui.files.FilesScreen
import com.madliar.tuntun.ui.home.HomeScreen
import com.madliar.tuntun.ui.settings.SettingsScreen
import kotlinx.coroutines.launch

private data class Tab(
    @param:StringRes val label: Int,
    @param:DrawableRes val icon: Int,
)

private val tabs = listOf(
    Tab(R.string.tab_home, R.drawable.ic_home),
    Tab(R.string.tab_files, R.drawable.ic_folder),
    Tab(R.string.tab_settings, R.drawable.ic_tune),
)

/**
 * 应用外壳：底部三个标签页（首页 / 文件 / 设置）。
 * 目前只有首页的“连接检测”是真的，其余是给后续功能留的位置。
 */
@Composable
fun TuntunApp() {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var probeState by remember { mutableStateOf<ProbeState>(ProbeState.Idle) }
    val scope = rememberCoroutineScope()

    val probe: () -> Unit = {
        if (probeState !is ProbeState.Checking) {
            probeState = ProbeState.Checking
            scope.launch {
                probeState = ServerProbe.check(AppConfig.BASE_URL)
            }
        }
    }

    // 在次级标签页按返回键时先回到首页，而不是直接退出应用。
    BackHandler(enabled = selectedTab != 0) {
        selectedTab = 0
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                tabs.forEachIndexed { index, tab ->
                    NavigationBarItem(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        icon = {
                            Icon(
                                painter = painterResource(tab.icon),
                                contentDescription = null,
                            )
                        },
                        label = { Text(stringResource(tab.label)) },
                    )
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            when (selectedTab) {
                0 -> HomeScreen(
                    probeState = probeState,
                    onProbe = probe,
                )

                1 -> FilesScreen(
                    onBackHome = { selectedTab = 0 },
                )

                else -> SettingsScreen()
            }
        }
    }
}
