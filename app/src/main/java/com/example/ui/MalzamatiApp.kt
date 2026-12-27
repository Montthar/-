package com.example.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.AccountRole
import com.example.data.AiStudyRepository
import com.example.data.CloudParentLinkRepository
import com.example.data.IraqiCurriculumCatalog
import com.example.data.LanParentClient
import com.example.data.LanStudentServer
import com.example.data.LanadrusDatabase
import com.example.data.LocalAccountEntity
import com.example.data.LocalStudyRepository
import com.example.data.StudyDataSource
import com.example.data.StudyRepository
import com.example.data.StudyTask
import com.example.data.TaskPriority
import com.example.data.TaskType
import com.example.data.authStateFlow
import com.example.data.signOutUser
import com.example.ui.screens.AddEditTaskSheet
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CloudParentMonitorSheet
import com.example.ui.screens.CloudStudentLinkSheet
import com.example.ui.screens.CurriculaScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.NetworkPairingSheet
import com.example.ui.screens.ParentDashboardScreen
import com.example.ui.screens.PasteHomeworkSheet
import com.example.ui.screens.ProfileSheet
import com.example.ui.screens.QuizSessionScreen
import com.example.ui.screens.ScanAndQuizScreen
import com.example.ui.screens.StagePickerSheet
import com.example.ui.screens.TasksScreen
import com.example.viewmodel.DataUiState
import com.example.viewmodel.ParentViewModel
import com.example.viewmodel.StudyViewModel
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

private enum class AppTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
) {
    HOME("الرئيسية", Icons.Rounded.Home, Icons.Outlined.Home, "nav_home"),
    TASKS("واجباتي", Icons.Rounded.Checklist, Icons.Outlined.Checklist, "nav_tasks"),
    SCAN("صوّر ملزمة", Icons.Rounded.CameraAlt, Icons.Outlined.CameraAlt, "nav_scan"),
    CURRICULA("المناهج", Icons.Rounded.MenuBook, Icons.Outlined.MenuBook, "nav_curricula")
}

@Composable
fun MalzamatiRoot(auth: FirebaseAuth? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val activeAuth = remember(context, auth) {
        auth ?: FirebaseApp.getApps(context).firstOrNull()?.let { FirebaseAuth.getInstance(it) }
    }
    val localRepo = remember(context) {
        LocalStudyRepository(LanadrusDatabase.getInstance(context))
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        val googleUserFlow = activeAuth?.authStateFlow() ?: flowOf(null)
        val googleUser by googleUserFlow.collectAsStateWithLifecycle(initialValue = activeAuth?.currentUser)
        var localAccountLoaded by remember(localRepo) { mutableStateOf(false) }
        val localAccount by remember(localRepo) {
            localRepo.observeAccount().onEach { localAccountLoaded = true }
        }.collectAsStateWithLifecycle(initialValue = null)

        val currentGoogle = googleUser
        val currentLocal = localAccount

        when {
            // Optional Google cloud mode (strictly gated behind authenticated Firebase user)
            currentGoogle != null && activeAuth != null -> {
                key("cloud_${currentGoogle.uid}") {
                    val cloudDb = remember(context) {
                        FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))
                    }
                    val cloudLinkRepo = remember(cloudDb, activeAuth) {
                        CloudParentLinkRepository(cloudDb, activeAuth)
                    }
                    StudentAppContainer(
                        sessionKey = "cloud_${currentGoogle.uid}",
                        cloudStudentUid = currentGoogle.uid,
                        displayName = currentGoogle.displayName ?: currentGoogle.email?.substringBefore("@") ?: "طالب العراق",
                        localAccount = null,
                        localRepo = null,
                        cloudLinkRepo = cloudLinkRepo,
                        dataSourceProvider = { StudyRepository(cloudDb) },
                        onLogout = {
                            val cm = CredentialManager.create(context)
                            signOutUser(credentialManager = cm, scope = scope)
                        }
                    )
                }
            }

            // Local phone-number mode (NO Google/cloud login required!)
            currentLocal != null -> {
                val role = AccountRole.safeFrom(currentLocal.role)
                if (role == AccountRole.PARENT) {
                    key("local_parent_${currentLocal.phoneNumber}") {
                        val parentVm: ParentViewModel = viewModel(
                            key = "parent_${currentLocal.phoneNumber}",
                            factory = viewModelFactory {
                                initializer {
                                    val app = checkNotNull(this[APPLICATION_KEY])
                                    ParentViewModel(
                                        appContext = app,
                                        localRepo = localRepo,
                                        lanClient = LanParentClient(app)
                                    )
                                }
                            }
                        )
                        ParentDashboardScreen(
                            viewModel = parentVm,
                            onSwitchToStudent = {
                                scope.launch { localRepo.switchRole(AccountRole.STUDENT) }
                            },
                            onLogout = {
                                scope.launch { localRepo.logoutLocalAccount() }
                            }
                        )
                    }
                } else {
                    key("local_student_${currentLocal.phoneNumber}") {
                        StudentAppContainer(
                            sessionKey = "local_${currentLocal.phoneNumber}",
                            cloudStudentUid = null,
                            displayName = currentLocal.displayName,
                            localAccount = currentLocal,
                            localRepo = localRepo,
                            cloudLinkRepo = null,
                            dataSourceProvider = { localRepo },
                            onLogout = {
                                scope.launch { localRepo.logoutLocalAccount() }
                            }
                        )
                    }
                }
            }

            !localAccountLoaded -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }

            else -> {
                AuthScreen(
                    onRegisterLocal = { name, phone, role, stageId ->
                        scope.launch {
                            localRepo.registerLocalAccount(name, phone, role, stageId)
                        }
                    },
                    onGoogleAuthSuccess = { /* AuthStateListener drives transition */ }
                )
            }
        }
    }
}

@Composable
private fun StudentAppContainer(
    sessionKey: String,
    cloudStudentUid: String?,
    displayName: String,
    localAccount: LocalAccountEntity?,
    localRepo: LocalStudyRepository?,
    cloudLinkRepo: CloudParentLinkRepository?,
    dataSourceProvider: (android.content.Context) -> StudyDataSource,
    onLogout: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val viewModel: StudyViewModel = viewModel(
        key = sessionKey,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                StudyViewModel(
                    studyRepository = dataSourceProvider(app),
                    aiRepository = AiStudyRepository(),
                    currentUserId = sessionKey,
                    initialDisplayName = displayName
                )
            }
        }
    )

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    // Same-Wi-Fi Student LAN Server (runs ONLY in local Student mode when sharing is enabled)
    val lanServer = remember(localRepo) {
        localRepo?.let { repo ->
            LanStudentServer(
                context = context,
                localRepo = repo,
                onParentTaskReceived = { taskTitle ->
                    scope.launch {
                        snackbarHostState.showSnackbar("وصلك واجب جديد من ولي الأمر: $taskTitle")
                    }
                }
            )
        }
    }

    val isLanServerRunning = lanServer?.isRunning?.collectAsStateWithLifecycle()?.value ?: false
    val localIp = lanServer?.localIp?.collectAsStateWithLifecycle()?.value
    val serverPort = lanServer?.serverPort?.collectAsStateWithLifecycle()?.value ?: 0

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val tasksState by viewModel.tasksState.collectAsStateWithLifecycle()
    val quizzesState by viewModel.quizzesState.collectAsStateWithLifecycle()
    val scanBitmap by viewModel.scanBitmap.collectAsStateWithLifecycle()
    val scanState by viewModel.scanState.collectAsStateWithLifecycle()
    val homeworkParseState by viewModel.homeworkParseState.collectAsStateWithLifecycle()
    val quizGenerationState by viewModel.quizGenerationState.collectAsStateWithLifecycle()
    val summaryState by viewModel.summaryState.collectAsStateWithLifecycle()
    val activeQuiz by viewModel.activeQuiz.collectAsStateWithLifecycle()

    val profile = (profileState as? DataUiState.Success)?.data
    val tasks = (tasksState as? DataUiState.Success)?.data.orEmpty()
    val quizzes = (quizzesState as? DataUiState.Success)?.data.orEmpty()
    val stage = IraqiCurriculumCatalog.stageById(profile?.stageId ?: localAccount?.stageId ?: "prep_6_sci")

    LaunchedEffect(lanServer, localAccount?.lanSharingEnabled, localAccount?.displayName, stage.name) {
        if (lanServer != null && localAccount != null) {
            if (localAccount.lanSharingEnabled) {
                lanServer.start(
                    displayName = localAccount.displayName,
                    stageName = stage.name,
                    phoneNumber = localAccount.phoneNumber
                )
            } else {
                lanServer.stop()
            }
        }
    }

    // Keep remote cloud parent snapshot updated when the student has an active cloud link
    LaunchedEffect(cloudLinkRepo, cloudStudentUid, profile, tasksState, quizzesState, stage.name) {
        if (cloudLinkRepo != null && cloudStudentUid != null &&
            tasksState is DataUiState.Success && quizzesState is DataUiState.Success
        ) {
            val latestCompleted = tasks.firstOrNull { it.completed }?.title
            val eventText = if (latestCompleted != null) {
                "منجز: ${tasks.count { it.completed }} • متبقي: ${tasks.count { !it.completed }} • آخر إنجاز: $latestCompleted"
            } else {
                "منجز: ${tasks.count { it.completed }} • متبقي: ${tasks.count { !it.completed }}"
            }
            cloudLinkRepo.syncStudentSnapshot(
                displayName = profile?.displayName ?: displayName,
                stageName = stage.name,
                profile = profile,
                tasks = tasks,
                quizzes = quizzes,
                lastEvent = eventText
            )
        }
    }

    // Auto-import homework tasks sent remotely by a linked parent over the cloud
    if (cloudLinkRepo != null && cloudStudentUid != null) {
        val inboxTasks by remember(cloudLinkRepo, cloudStudentUid) {
            cloudLinkRepo.observeInbox(cloudStudentUid)
        }.collectAsStateWithLifecycle(initialValue = emptyList())

        LaunchedEffect(inboxTasks) {
            inboxTasks.forEach { msg ->
                viewModel.addTask(
                    title = msg.title,
                    subject = msg.subject,
                    details = msg.details,
                    taskType = TaskType.HOMEWORK,
                    priority = TaskPriority.safeFrom(msg.priority),
                    dueLabel = msg.dueLabel,
                    listGroup = "من ولي الأمر"
                )
                cloudLinkRepo.deleteInboxTask(cloudStudentUid, msg.id)
                snackbarHostState.showSnackbar("وصلك واجب جديد من ولي الأمر: ${msg.title}")
            }
        }
    }

    DisposableEffect(lanServer) {
        onDispose { lanServer?.stop() }
    }

    var activeTab by remember { mutableStateOf(AppTab.HOME) }
    var showStagePicker by remember { mutableStateOf(false) }
    var showPasteSheet by remember { mutableStateOf(false) }
    var showProfileSheet by remember { mutableStateOf(false) }
    var showNetworkSheet by remember { mutableStateOf(false) }
    var showCloudLinkSheet by remember { mutableStateOf(false) }
    var showCloudParentMonitor by remember { mutableStateOf(false) }
    var showAddTaskSheet by remember { mutableStateOf(false) }
    var editingTask by remember { mutableStateOf<StudyTask?>(null) }

    val quiz = activeQuiz
    if (quiz != null) {
        QuizSessionScreen(
            session = quiz,
            onSelectOption = viewModel::selectQuizOption,
            onWrittenAnswerChange = viewModel::updateQuizWrittenAnswer,
            onToggleHint = viewModel::toggleQuizHint,
            onSubmitAnswer = viewModel::submitCurrentAnswer,
            onNextQuestion = viewModel::nextQuestionOrFinish,
            onClose = viewModel::closeActiveQuiz
        )
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { activeTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag(tab.tag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { activeTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag(tab.tag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    when (activeTab) {
                        AppTab.HOME -> HomeScreen(
                            profile = profile,
                            stage = stage,
                            tasks = tasks,
                            quizzes = quizzes,
                            onOpenStagePicker = { showStagePicker = true },
                            onOpenScanTab = { activeTab = AppTab.SCAN },
                            onOpenPasteHomework = { showPasteSheet = true },
                            onOpenCurriculaTab = { activeTab = AppTab.CURRICULA },
                            onOpenTasksTab = { activeTab = AppTab.TASKS },
                            onOpenProfile = { showProfileSheet = true },
                            onToggleTask = viewModel::toggleTaskCompleted,
                            onOpenNetworkPairing = when {
                                localRepo != null -> ({ showNetworkSheet = true })
                                cloudLinkRepo != null -> ({ showCloudLinkSheet = true })
                                else -> null
                            },
                            isLanSharingActive = if (localRepo != null) {
                                (localAccount?.lanSharingEnabled == true) && isLanServerRunning
                            } else {
                                cloudLinkRepo != null
                            }
                        )

                        AppTab.TASKS -> TasksScreen(
                            tasks = tasks,
                            onToggleTask = viewModel::toggleTaskCompleted,
                            onEditTask = { editingTask = it },
                            onDeleteTask = { viewModel.deleteTask(it.id) },
                            onOpenAddManual = { showAddTaskSheet = true },
                            onOpenPasteSmart = { showPasteSheet = true },
                            onFormatChecklistForCopy = viewModel::formatTasksChecklistForCopy,
                            onNotify = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
                        )

                        AppTab.SCAN -> ScanAndQuizScreen(
                            stage = stage,
                            bitmap = scanBitmap,
                            scanState = scanState,
                            onBitmapSelected = viewModel::setScanBitmap,
                            onAnalyzePage = viewModel::analyzeCurrentScan,
                            onStartQuiz = viewModel::startQuizFromScan,
                            onAddSuggestedTasks = viewModel::addSuggestedTasksFromScan,
                            onNotify = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
                        )

                        AppTab.CURRICULA -> CurriculaScreen(
                            stage = stage,
                            quizGenerationState = quizGenerationState,
                            summaryState = summaryState,
                            onOpenStagePicker = { showStagePicker = true },
                            onStartQuiz = viewModel::startCurriculumQuiz,
                            onSummarizeLesson = viewModel::summarizeLesson,
                            onClearSummary = viewModel::clearSummaryState,
                            onFormatSummaryForCopy = viewModel::formatSummaryForCopy,
                            onAddLessonTask = { subj, topic ->
                                viewModel.addTask(
                                    title = "مراجعة: $topic",
                                    subject = subj,
                                    details = "منهج ${stage.name}",
                                    taskType = TaskType.LESSON,
                                    priority = TaskPriority.MEDIUM,
                                    dueLabel = "اليوم",
                                    listGroup = "دروس المنهج"
                                )
                            },
                            onNotify = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
                        )
                    }
                }
            }
        }
    }

    if (showStagePicker) {
        StagePickerSheet(
            currentStageId = stage.id,
            onSelectStage = { viewModel.selectStage(it.id) },
            onDismiss = { showStagePicker = false }
        )
    }

    if (showPasteSheet) {
        PasteHomeworkSheet(
            stage = stage,
            parseState = homeworkParseState,
            onParse = viewModel::parseHomeworkText,
            onSaveDrafts = viewModel::saveParsedHomeworkDrafts,
            onReset = viewModel::clearHomeworkParseState,
            onDismiss = { showPasteSheet = false }
        )
    }

    if (showAddTaskSheet) {
        AddEditTaskSheet(
            stage = stage,
            onSave = { title, subject, details, type, priority, due, group ->
                viewModel.addTask(title, subject, details, type, priority, due, group)
            },
            onDismiss = { showAddTaskSheet = false }
        )
    }

    val taskToEdit = editingTask
    if (taskToEdit != null) {
        AddEditTaskSheet(
            stage = stage,
            existingTask = taskToEdit,
            onSave = { title, subject, details, type, priority, due, group ->
                viewModel.updateTask(taskToEdit.id, title, subject, details, type, priority, due, group)
            },
            onDismiss = { editingTask = null }
        )
    }

    if (showProfileSheet) {
        ProfileSheet(
            profile = profile,
            stage = stage,
            quizzes = quizzes,
            onChangeStage = { showStagePicker = true },
            onUpdateDailyGoal = viewModel::updateDailyGoal,
            onDeleteQuiz = viewModel::deleteQuizRecord,
            onSignOut = onLogout,
            onDismiss = { showProfileSheet = false },
            phoneNumber = localAccount?.phoneNumber,
            onOpenNetworkPairing = when {
                localRepo != null -> ({ showNetworkSheet = true })
                cloudLinkRepo != null -> ({ showCloudLinkSheet = true })
                else -> null
            },
            onSwitchToParent = if (localRepo != null) {
                { scope.launch { localRepo.switchRole(AccountRole.PARENT) } }
            } else {
                null
            },
            onOpenCloudParentMonitor = if (cloudLinkRepo != null) {
                { showCloudParentMonitor = true }
            } else {
                null
            }
        )
    }

    if (showCloudLinkSheet && cloudLinkRepo != null && cloudStudentUid != null) {
        CloudStudentLinkSheet(
            studentUid = cloudStudentUid,
            displayName = profile?.displayName ?: displayName,
            stageName = stage.name,
            profile = profile,
            tasks = tasks,
            quizzes = quizzes,
            cloudLinkRepo = cloudLinkRepo,
            onNotify = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
            onDismiss = { showCloudLinkSheet = false }
        )
    }

    if (showCloudParentMonitor && cloudLinkRepo != null) {
        CloudParentMonitorSheet(
            cloudLinkRepo = cloudLinkRepo,
            onNotify = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
            onDismiss = { showCloudParentMonitor = false }
        )
    }

    if (showNetworkSheet && localRepo != null && localAccount != null) {
        NetworkPairingSheet(
            sharingEnabled = localAccount.lanSharingEnabled,
            isServerRunning = isLanServerRunning,
            pairingPin = localAccount.pairingPin,
            localIp = localIp,
            serverPort = serverPort,
            onToggleSharing = { enabled ->
                scope.launch { localRepo.setLanSharingEnabled(enabled) }
            },
            onRegeneratePin = {
                scope.launch {
                    localRepo.regeneratePairingPin().onSuccess {
                        snackbarHostState.showSnackbar("تم تحديث رمز الربط الجديد ✓")
                    }
                }
            },
            onRefreshIp = { lanServer?.refreshLocalIp() },
            onNotify = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
            onDismiss = { showNetworkSheet = false }
        )
    }
}
