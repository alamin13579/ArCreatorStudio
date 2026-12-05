package com.alaminitbd.onecreatorsoft.ui.script

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.alaminitbd.onecreatorsoft.data.AppDatabase
import com.alaminitbd.onecreatorsoft.data.ProjectRepository
import com.alaminitbd.onecreatorsoft.data.ProjectStatus
import com.alaminitbd.onecreatorsoft.data.ScriptLibraryEntity
import com.alaminitbd.onecreatorsoft.data.ScriptLibraryRepository
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import kotlinx.coroutines.launch

@Composable
fun SmartTeleprompterScreen(
    currentLang: AppLanguage,
    scriptId: String,
    onBack: () -> Unit,
    onNavigateToVideoEditor: (String) -> Unit = {},
    onNavigateToProjects: () -> Unit = {}
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val database = remember { AppDatabase.getDatabase(context) }
    val repository = remember { ScriptLibraryRepository(database.scriptLibraryDao()) }
    val projectRepository = remember {
        ProjectRepository(
            context = context.applicationContext,
            projectDao = database.projectDao(),
            scriptDao = database.scriptDao()
        )
    }

    val teleprompterViewModel: TeleprompterStudioViewModel = viewModel(
        factory = TeleprompterStudioViewModel.Factory(projectRepository)
    )
    val activeProjects by projectRepository
        .getProjectsByStatus(ProjectStatus.ACTIVE)
        .collectAsState(initial = emptyList())

    LaunchedEffect(activeProjects) {
        teleprompterViewModel.syncAvailableProjects(activeProjects)
    }

    var script by remember { mutableStateOf<ScriptLibraryEntity?>(null) }
    var isLoading by remember { mutableStateOf(true) }

    LaunchedEffect(scriptId) {
        val loaded = repository.getScriptById(scriptId)
        script = loaded
        isLoading = false
    }

    if (isLoading) {
        BackHandler(onBack = onBack)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF090D16)),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(color = Color(0xFF00E5FF))
        }
    } else if (script == null) {
        BackHandler(onBack = onBack)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF090D16))
                .statusBarsPadding(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Script not found in library.", color = Color.White)
                OutlinedButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = Strings.get(currentLang, "back"),
                        tint = Color.White
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(Strings.get(currentLang, "back"), color = Color.White)
                }
            }
        }
    } else {
        SmartTeleprompterComponent(
            currentLang = currentLang,
            title = script!!.title,
            content = script!!.content,
            language = script!!.language,
            initialScrollPosition = script!!.lastReadPosition,
            onPositionChanged = { pos ->
                coroutineScope.launch {
                    repository.updateLastReadPosition(script!!.id, pos)
                }
            },
            teleprompterViewModel = teleprompterViewModel,
            onBack = onBack,
            onNavigateToVideoEditor = onNavigateToVideoEditor,
            onNavigateToProjects = onNavigateToProjects
        )
    }
}
