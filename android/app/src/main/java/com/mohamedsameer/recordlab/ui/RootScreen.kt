package com.mohamedsameer.recordlab.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.mohamedsameer.recordlab.services.AppModel

/** Root: three tabs under a floating tab bar, the editor full screen over them, the splash over everything. */
@Composable
fun RootScreen(model: AppModel, router: Router, onReady: (Boolean) -> Unit) {
    var splashDone by rememberSaveable { mutableStateOf(false) }
    val ready = model.authResolved && splashDone
    LaunchedEffect(ready) { onReady(ready) }
    // The plan belongs to the Record Lab account: re-read it whenever who's signed in changes.
    val uid = model.user?.takeUnless { it.isDemo }?.uid
    LaunchedEffect(uid) {
        val plans = com.mohamedsameer.recordlab.RecordLabApp.instance.plans
        if (uid != null) plans.refresh() else plans.reset()
    }

    val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomInset = nav + 76.dp

    Box(Modifier.fillMaxSize().background(Palette.canvas)) {
        if (model.authResolved) {
            AnimatedContent(router.tab, transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) }, label = "tab") { tab ->
                when (tab) {
                    Router.Tab.HOME -> HomeScreen(model, router, bottomInset)
                    Router.Tab.FILES -> FilesScreen(model, router, bottomInset)
                    Router.Tab.SETTINGS -> SettingsScreen(model, bottomInset)
                }
            }
            TabBar(router, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 10.dp))
        }

        AnimatedVisibility(
            router.editor != null, Modifier.zIndex(3f),
            enter = slideInVertically(tween(320)) { it }, exit = slideOutVertically(tween(260)) { it },
        ) {
            // Keep the last session while the sheet slides away.
            val last = remember { arrayOfNulls<EditorSession>(1) }
            router.editor?.let { last[0] = it }
            last[0]?.let { s -> Box(Modifier.fillMaxSize().background(Palette.paper)) { EditorScreen(model, router, s) } }
        }

        AnimatedVisibility(!ready, Modifier.zIndex(5f), enter = fadeIn(tween(0)), exit = fadeOut(tween(450)) + scaleOut(tween(450), targetScale = 1.08f)) {
            SplashScreen { splashDone = true }
        }

        if (router.editor == null) ToastHost(model.toast, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 8.dp).zIndex(10f))
    }

    if (router.signingIn) SignInSheet(model) { router.signingIn = false }
    router.shared?.let { ref -> SharedLinkSheet(model, router, ref) { router.shared = null } }
    if (router.pasteLink) SharedLinkSheet(model, router, null) { router.pasteLink = false }
}

/** Floating pill tab bar (the iOS 26 tab bar): white glass, accent capsule behind the current tab. */
@Composable
private fun TabBar(router: Router, modifier: Modifier) {
    val tabs = listOf(
        Triple(Router.Tab.HOME, "Home", Icons.Outlined.Home to Icons.Filled.Home),
        Triple(Router.Tab.FILES, "Files", Icons.Outlined.Description to Icons.Filled.Description),
        Triple(Router.Tab.SETTINGS, "Settings", Icons.Outlined.Settings to Icons.Filled.Settings),
    )
    Row(
        modifier.softShadow(CircleShape, 20.dp, 8.dp, 0.18f).clip(CircleShape).background(Color.White.copy(alpha = 0.94f))
            .border(1.dp, Color.Black.copy(alpha = 0.06f), CircleShape).padding(5.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        tabs.forEach { (tab, label, icons) ->
            val on = router.tab == tab
            TabItem(label, if (on) icons.second else icons.first, on) {
                if (on && tab == Router.Tab.FILES) router.filesFolder = null
                router.tab = tab
            }
        }
    }
}

@Composable
private fun TabItem(label: String, icon: ImageVector, on: Boolean, onClick: () -> Unit) {
    val bg by animateColorAsState(if (on) Palette.accentSoft else Color.Transparent, label = "tabbg")
    val fg by animateColorAsState(if (on) Palette.accentInk else Palette.inkSoft, label = "tabfg")
    Column(
        Modifier.width(88.dp).height(54.dp).clip(CircleShape).background(bg)
            .clickable(remember { MutableInteractionSource() }, null, role = Role.Tab, onClick = onClick)
            .semantics { selected = on },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, tint = fg, modifier = Modifier.size(22.dp))
        T(label, Typeface.text(11f, if (on) FontWeight.SemiBold else FontWeight.Medium), fg)
    }
}
