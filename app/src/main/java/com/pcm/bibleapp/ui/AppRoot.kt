package com.pcm.bibleapp.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.pcm.bibleapp.AppViewModel
import com.pcm.bibleapp.Overlay
import com.pcm.bibleapp.Tab
import com.pcm.bibleapp.data.shareToWhatsApp
import kotlinx.coroutines.launch

@Composable
fun AppRoot(vm: AppViewModel, dark: Boolean) {
    // Held here so the reading position survives visits to other tabs and pages.
    val readerListState = rememberLazyListState()
    val overlay = vm.overlays.lastOrNull()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    BackHandler(enabled = overlay != null || vm.tab != Tab.Bible) {
        if (overlay != null) vm.overlays.removeAt(vm.overlays.lastIndex) else vm.tab = Tab.Bible
    }

    val daily = vm.verseOfDay
    if (vm.showVerseOfDay && daily != null) {
        VerseOfDayDialog(
            verse = daily,
            translation = vm.settings.translation,
            reading = vm.todayReading,
            onReadDevotional = {
                vm.showVerseOfDay = false
                vm.openTodayReading()
            },
            onShareDevotional = { scope.launch { shareToWhatsApp(context, vm.devotionalShareText(it)) } },
            onRead = {
                vm.showVerseOfDay = false
                vm.showInReader(daily.bookId, daily.chapter, daily.verse)
            },
            onClose = { vm.showVerseOfDay = false },
        )
    }

    when (overlay) {
        Overlay.Picker -> PickerScreen(vm)
        Overlay.Insights -> InsightsScreen(vm)
        Overlay.Plan -> PlanScreen(vm)
        Overlay.Search -> SearchScreen(vm)
        Overlay.Saved -> SavedScreen(vm, dark)
        Overlay.JournalEntry -> JournalEntryScreen(vm)
        Overlay.Study -> StudyScreen(vm)
        Overlay.Dictionary -> DictionaryScreen(vm)
        Overlay.Topics -> TopicsScreen(vm)
        Overlay.Memory -> MemoryScreen(vm)
        Overlay.Quiz -> QuizScreen(vm, dark)
        Overlay.Overview -> OverviewScreen(vm)
        Overlay.Devotional -> DevotionalScreen(vm)
        Overlay.Settings -> SettingsScreen(vm)
        Overlay.Journal -> JournalScreen(vm)
        Overlay.Books -> BooksScreen(vm)
        Overlay.Pdf -> PdfScreen(vm)
        Overlay.Help -> HelpScreen(vm)
        Overlay.BornAgain -> BornAgainScreen(vm)
        Overlay.AudioDownloads -> AudioDownloadsScreen(vm)
        null -> Scaffold(
            bottomBar = {
                NavigationBar {
                    for (tab in Tab.entries) {
                        NavigationBarItem(
                            selected = vm.tab == tab,
                            onClick = { vm.goToTab(tab) },
                            icon = {
                                Icon(
                                    imageVector = when (tab) {
                                        Tab.Bible -> Icons.Default.Home
                                        Tab.Plans -> Icons.Default.DateRange
                                        Tab.Study -> Icons.AutoMirrored.Filled.List
                                        Tab.Alarms -> Icons.Default.Notifications
                                        Tab.More -> Icons.Default.Menu
                                    },
                                    contentDescription = null,
                                )
                            },
                            label = { Text(tab.label) },
                        )
                    }
                }
            },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
                when (vm.tab) {
                    Tab.Bible -> ReaderScreen(vm, readerListState, dark)
                    Tab.Plans -> PlansScreen(vm)
                    Tab.Study -> StudyHomeScreen(vm)
                    Tab.Alarms -> AlarmsScreen()
                    Tab.More -> MoreScreen(vm)
                }
            }
        }
    }
}
