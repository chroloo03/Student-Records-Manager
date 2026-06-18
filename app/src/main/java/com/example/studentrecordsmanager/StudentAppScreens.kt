package com.example.studentrecordsmanager

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.*
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.* // <-- NEW: For Tablet Adaptive Grids
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.studentrecordsmanager.ui.theme.StudentRecordsManagerTheme
import kotlinx.coroutines.launch

import com.example.studentrecordsmanager.database.AppDatabase
import com.example.studentrecordsmanager.database.AttendanceRecord
import com.example.studentrecordsmanager.database.SchoolClass
import com.example.studentrecordsmanager.database.Student

// --- DATA STRUCTURES & SERIALIZERS ---
data class QuizEntry(var name: String, var score: String, var total: String = "10")
data class SubjectGrade(val subjectName: String, var q1: String, var q2: String, var q3: String, var q4: String)

fun serializeQuizzes(quizzes: List<QuizEntry>): String = quizzes.joinToString("|") { "${it.name}:${it.score}:${it.total}" }
fun parseQuizzes(data: String): List<QuizEntry> {
    if (data.isBlank()) return emptyList()
    return data.split("|").map { parts -> val p = parts.split(":"); QuizEntry(p.getOrElse(0){""}, p.getOrElse(1){""}, p.getOrElse(2){"10"}) }
}

fun serializeSubjectGrades(grades: List<SubjectGrade>): String {
    return grades.joinToString("|") { "${it.subjectName}:${it.q1}:${it.q2}:${it.q3}:${it.q4}" }
}

fun parseSubjectGrades(data: String, classSubjects: List<String>): List<SubjectGrade> {
    val parsed = data.split("|").filter { it.isNotBlank() }.associate {
        val parts = it.split(":")
        parts[0] to SubjectGrade(parts[0], parts.getOrElse(1){""}, parts.getOrElse(2){""}, parts.getOrElse(3){""}, parts.getOrElse(4){""})
    }
    return classSubjects.map { subject -> parsed[subject] ?: SubjectGrade(subject, "", "", "", "") }
}

// --- VIEWMODEL ---
class StudentViewModel(application: Application) : AndroidViewModel(application) {
    private val dao = AppDatabase.getDatabase(application).studentDao()
    val allClasses = dao.getAllClasses()
    var isDarkMode by mutableStateOf<Boolean?>(null)

    fun toggleTheme(currentSystemDark: Boolean) { isDarkMode = !(isDarkMode ?: currentSystemDark) }

    fun addClass(className: String, schoolYear: String, subjects: String) = viewModelScope.launch { dao.insertClass(SchoolClass(className = className, schoolYear = schoolYear, subjects = subjects)) }
    fun getStudentsInClass(classId: Int) = dao.getStudentsByClass(classId)
    fun searchStudentsInClass(classId: Int, query: String) = dao.searchStudentsInClass(classId, query)

    fun addStudent(student: Student) = viewModelScope.launch { dao.insertStudent(student) }
    fun updateStudent(student: Student) = viewModelScope.launch { dao.updateStudent(student) }
    fun updateStudents(students: List<Student>) = viewModelScope.launch { dao.updateStudents(students) }
    fun deleteStudent(student: Student) = viewModelScope.launch { dao.deleteStudent(student) }

    suspend fun getStudent(id: Int): Student? = dao.getStudentById(id)
    suspend fun getClassInfo(id: Int): SchoolClass? = dao.getClassById(id)

    fun saveAttendance(record: AttendanceRecord) = viewModelScope.launch { dao.insertAttendance(record) }
    fun getAttendance(classId: Int, date: String) = dao.getAttendanceByDate(classId, date)
    fun getAttendanceForMonth(classId: Int, monthPrefix: String) = dao.getAttendanceForMonth(classId, monthPrefix)
}

// --- REUSABLE WARNING DIALOG ---
@Composable
fun DiscardChangesDialog(onConfirmDiscard: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Discard Changes?", fontWeight = FontWeight.Bold) },
        text = { Text("You have unsaved data. If you leave now, your changes will be lost.") },
        confirmButton = { TextButton(onClick = onConfirmDiscard) { Text("Discard", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Keep Editing") } }
    )
}

// --- APP NAVIGATION ---
@Composable
fun StudentApp() {
    val navController = rememberNavController()
    val viewModel: StudentViewModel = viewModel()
    val systemIsDark = isSystemInDarkTheme()
    val useDarkTheme = viewModel.isDarkMode ?: systemIsDark
    val context = LocalContext.current

    LaunchedEffect(Unit) { NotificationUtils.createNotificationChannel(context) }

    StudentRecordsManagerTheme(darkTheme = useDarkTheme) {
        val view = LocalView.current
        if (!view.isInEditMode) { SideEffect { WindowCompat.getInsetsController((view.context as Activity).window, view).isAppearanceLightStatusBars = !useDarkTheme } }

        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            NavHost(
                navController = navController, startDestination = "login",
                enterTransition = { slideInHorizontally(animationSpec = tween(400)) { 1000 } + fadeIn(tween(400)) },
                exitTransition = { slideOutHorizontally(animationSpec = tween(400)) { -1000 } + fadeOut(tween(400)) },
                popEnterTransition = { slideInHorizontally(animationSpec = tween(400)) { -1000 } + fadeIn(tween(400)) },
                popExitTransition = { slideOutHorizontally(animationSpec = tween(400)) { 1000 } + fadeOut(tween(400)) }
            ) {
                composable("login") { LoginScreen(navController) }
                composable("home") { HomeScreen(navController, viewModel) }
                composable("addClass") { AddClassScreen(navController, viewModel) }
                composable("class/{classId}") { backStackEntry -> ClassStudentListScreen(navController, viewModel, backStackEntry.arguments?.getString("classId")?.toIntOrNull() ?: 0) }
                composable("addStudent/{classId}") { backStackEntry -> AddStudentScreen(navController, viewModel, backStackEntry.arguments?.getString("classId")?.toIntOrNull() ?: 0) }
                composable("details/{studentId}") { backStackEntry -> StudentDetailScreen(navController, viewModel, backStackEntry.arguments?.getString("studentId")?.toIntOrNull() ?: 0) }
                composable("attendance/{classId}") { backStackEntry -> AttendanceScreen(navController, viewModel, backStackEntry.arguments?.getString("classId")?.toIntOrNull() ?: 0) }
                composable("attendanceHistory/{classId}") { backStackEntry -> AttendanceHistoryScreen(navController, viewModel, backStackEntry.arguments?.getString("classId")?.toIntOrNull() ?: 0) }
                composable("quickGrade/{classId}") { backStackEntry -> QuickGradeScreen(navController, viewModel, backStackEntry.arguments?.getString("classId")?.toIntOrNull() ?: 0) }
                composable("analytics/{classId}") { backStackEntry -> AnalyticsScreen(navController, viewModel, backStackEntry.arguments?.getString("classId")?.toIntOrNull() ?: 0) }
            }
        }
    }
}

@Composable
fun LoginScreen(navController: NavController) {
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf("") }

    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val authenticator = remember { BiometricAuthenticator(context) }
    val isBiometricReady = remember { authenticator.isBiometricAvailable() }

    val navigateToHome = {
        navController.navigate("home") { popUpTo("login") { inclusive = true } }
    }

    LaunchedEffect(isBiometricReady) {
        if (isBiometricReady && activity != null) {
            authenticator.promptBiometricAuth(
                activity = activity,
                onAuthSuccess = { navigateToHome() },
                onAuthError = { _, _ -> },
                onAuthFailed = { errorMessage = "Biometric authentication failed." }
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp)
            .wrapContentWidth(Alignment.CenterHorizontally)
            .widthIn(max = 400.dp), // Prevents massive stretch on tablets
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Default.Lock, null, modifier = Modifier.size(80.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(modifier = Modifier.height(16.dp))
        Text("Teacher Portal", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        Text("Please sign in to access records", color = Color.Gray)
        Spacer(modifier = Modifier.height(32.dp))

        if (errorMessage.isNotEmpty()) { Text(errorMessage, color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold); Spacer(modifier = Modifier.height(8.dp)) }

        OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text("Username") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp))
        Spacer(modifier = Modifier.height(16.dp))
        OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text("Password") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), visualTransformation = PasswordVisualTransformation())

        Spacer(modifier = Modifier.height(32.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = { if (username == "admin" && password == "admin123") navigateToHome() else errorMessage = "Invalid username or password" },
                modifier = Modifier.weight(1f).height(50.dp), shape = RoundedCornerShape(12.dp)
            ) { Text("Login", fontSize = 18.sp, fontWeight = FontWeight.Bold) }

            if (isBiometricReady && activity != null) {
                FilledIconButton(
                    onClick = { authenticator.promptBiometricAuth(activity, { navigateToHome() }, { _, err -> errorMessage = err.toString() }, { errorMessage = "Authentication failed." }) },
                    modifier = Modifier.size(50.dp), shape = RoundedCornerShape(12.dp), colors = IconButtonDefaults.filledIconButtonColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                ) { Icon(Icons.Default.Fingerprint, "Biometric Login", tint = MaterialTheme.colorScheme.onSecondaryContainer) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(navController: NavController, viewModel: StudentViewModel) {
    val classes by viewModel.allClasses.collectAsState(initial = emptyList())
    val systemIsDark = isSystemInDarkTheme()
    val currentIsDark = viewModel.isDarkMode ?: systemIsDark
    val context = LocalContext.current
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Teacher Dashboard", fontWeight = FontWeight.Bold) }, actions = { IconButton(onClick = { viewModel.toggleTheme(systemIsDark) }) { Icon(if (currentIsDark) Icons.Default.LightMode else Icons.Default.DarkMode, "Toggle Theme") } }) },
        floatingActionButton = { FloatingActionButton(onClick = { navController.navigate("addClass") }, shape = RoundedCornerShape(16.dp)) { Icon(Icons.Default.Add, "Add Class") } }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .wrapContentWidth(Alignment.CenterHorizontally)
                .widthIn(max = 840.dp) // Limits width on ultra-wide tablets
                .padding(16.dp)
        ) {
            Text("Your Classes / Batches", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.height(16.dp))

            if (classes.isEmpty()) { Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("No classes yet. Click + to create one!", color = Color.Gray) } } else {
                // --- TABLET ADAPTIVE GRID ---
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 320.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 80.dp)
                ) {
                    items(classes) { schoolClass ->
                        Card(modifier = Modifier.fillMaxWidth().clickable { navController.navigate("class/${schoolClass.id}") }, elevation = CardDefaults.cardElevation(4.dp), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                            Row(modifier = Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Folder, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
                                Spacer(modifier = Modifier.width(16.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(schoolClass.className, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                    Text("SY: ${schoolClass.schoolYear}", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(onClick = { NotificationUtils.showAttendanceReminder(context, schoolClass.className) }) { Icon(Icons.Default.NotificationsActive, null, tint = MaterialTheme.colorScheme.secondary) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddClassScreen(navController: NavController, viewModel: StudentViewModel) {
    var className by remember { mutableStateOf("") }
    var schoolYear by remember { mutableStateOf("2026-2027") }
    var subjects by remember { mutableStateOf("Math, Science, English, History") }
    var showDiscardDialog by remember { mutableStateOf(false) }

    val hasChanges = className.isNotBlank() || schoolYear != "2026-2027" || subjects != "Math, Science, English, History"
    BackHandler(enabled = hasChanges) { showDiscardDialog = true }

    if (showDiscardDialog) { DiscardChangesDialog({ showDiscardDialog = false; navController.popBackStack() }, { showDiscardDialog = false }) }

    Scaffold(topBar = { TopAppBar(title = { Text("Create New Class") }, navigationIcon = { IconButton(onClick = { if (hasChanges) showDiscardDialog = true else navController.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } }) }) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .wrapContentWidth(Alignment.CenterHorizontally)
                .widthIn(max = 600.dp) // Keeps forms beautiful on tablets
                .padding(16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            OutlinedTextField(value = className, onValueChange = { className = it }, label = { Text("Class Name") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)); Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(value = schoolYear, onValueChange = { schoolYear = it }, label = { Text("School Year") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)); Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(value = subjects, onValueChange = { subjects = it }, label = { Text("Subjects (comma separated)") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)); Spacer(modifier = Modifier.height(24.dp))
            Button(modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(12.dp), onClick = { if (className.isNotBlank() && schoolYear.isNotBlank()) { viewModel.addClass(className, schoolYear, subjects); navController.popBackStack() } }) { Text("Save Class", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
fun RowScope.DashboardCard(title: String, count: Int, containerColor: Color, contentColor: Color) {
    val animatedCount by animateIntAsState(targetValue = count, animationSpec = tween(600), label = "counter")
    Card(modifier = Modifier.weight(1f).height(85.dp), shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = containerColor), elevation = CardDefaults.cardElevation(2.dp)) {
        Column(modifier = Modifier.fillMaxSize().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(title, fontSize = 13.sp, color = contentColor.copy(alpha = 0.8f), fontWeight = FontWeight.SemiBold)
            Text(animatedCount.toString(), fontSize = 26.sp, fontWeight = FontWeight.Bold, color = contentColor)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClassStudentListScreen(navController: NavController, viewModel: StudentViewModel, classId: Int) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf("All") }
    var isFilterExpanded by remember { mutableStateOf(false) }
    var classInfo by remember { mutableStateOf<SchoolClass?>(null) }
    val context = LocalContext.current

    val rawStudents by if (searchQuery.isEmpty()) viewModel.getStudentsInClass(classId).collectAsState(initial = emptyList()) else viewModel.searchStudentsInClass(classId, searchQuery).collectAsState(initial = emptyList())

    val displayedStudents by remember(rawStudents, selectedFilter) {
        derivedStateOf { rawStudents.filter { selectedFilter == "All" || it.gender.equals(selectedFilter, ignoreCase = true) } }
    }
    val totalCount by remember(rawStudents) { derivedStateOf { rawStudents.size } }
    val maleCount by remember(rawStudents) { derivedStateOf { rawStudents.count { it.gender.equals("Male", ignoreCase = true) } } }
    val femaleCount by remember(rawStudents) { derivedStateOf { rawStudents.count { it.gender.equals("Female", ignoreCase = true) } } }

    LaunchedEffect(classId) { classInfo = viewModel.getClassInfo(classId) }

    Scaffold(
        topBar = { TopAppBar(title = { Text(classInfo?.className ?: "Loading...", fontWeight = FontWeight.Bold) }, navigationIcon = { IconButton(onClick = { navController.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } }) },
        floatingActionButton = { FloatingActionButton(onClick = { navController.navigate("addStudent/$classId") }, shape = RoundedCornerShape(16.dp)) { Icon(Icons.Default.PersonAdd, "Add Student") } }
    ) { padding ->
        // --- NEW: Entire screen is now scrollable to prevent buttons getting cut off! ---
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(bottom = 80.dp)
        ) {

            // 1. DASHBOARD CARDS
            item {
                Spacer(modifier = Modifier.height(16.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DashboardCard("Total", totalCount, MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
                    DashboardCard("Males", maleCount, MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                    DashboardCard("Females", femaleCount, MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
                }
                Spacer(modifier = Modifier.height(24.dp))
            }

            // 2. ACTION BUTTONS (Clean 2x2 Grid)
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { navController.navigate("attendance/$classId") }, modifier = Modifier.weight(1f).height(50.dp), shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary), contentPadding = PaddingValues(0.dp)) { Icon(Icons.Default.EventAvailable, null, modifier = Modifier.size(18.dp)); Spacer(modifier = Modifier.width(4.dp)); Text("Attendance", fontWeight = FontWeight.Bold, fontSize = 13.sp) }
                    Button(onClick = { navController.navigate("attendanceHistory/$classId") }, modifier = Modifier.weight(1f).height(50.dp), shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary), contentPadding = PaddingValues(0.dp)) { Icon(Icons.Default.Assessment, null, modifier = Modifier.size(18.dp)); Spacer(modifier = Modifier.width(4.dp)); Text("Reports", fontWeight = FontWeight.Bold, fontSize = 13.sp) }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { navController.navigate("quickGrade/$classId") }, modifier = Modifier.weight(1f).height(50.dp), shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF009688)), contentPadding = PaddingValues(0.dp)) { Icon(Icons.Default.Edit, null, modifier = Modifier.size(18.dp)); Spacer(modifier = Modifier.width(4.dp)); Text("Quick Grade", fontWeight = FontWeight.Bold, fontSize = 13.sp) }
                    Button(onClick = { navController.navigate("analytics/$classId") }, modifier = Modifier.weight(1f).height(50.dp), shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary), contentPadding = PaddingValues(0.dp)) { Icon(Icons.Default.Insights, null, modifier = Modifier.size(18.dp)); Spacer(modifier = Modifier.width(4.dp)); Text("Analytics", fontWeight = FontWeight.Bold, fontSize = 13.sp) }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Button(onClick = { classInfo?.let { info -> generateAndShareGradesHTML(context, info, rawStudents) } }, modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary)) { Icon(Icons.Default.Share, null); Spacer(modifier = Modifier.width(8.dp)); Text("Export Class Grades", fontWeight = FontWeight.Bold, fontSize = 15.sp) }
                Spacer(modifier = Modifier.height(24.dp))
            }

            // 3. SEARCH & FILTER
            item {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = searchQuery, onValueChange = { searchQuery = it }, label = { Text("Search") }, leadingIcon = { Icon(Icons.Default.Search, null) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp), singleLine = true)
                    Spacer(modifier = Modifier.width(8.dp))
                    Box {
                        Button(onClick = { isFilterExpanded = true }, modifier = Modifier.height(56.dp), shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant, contentColor = MaterialTheme.colorScheme.onSurfaceVariant)) { Text(selectedFilter); Spacer(modifier = Modifier.width(4.dp)); Icon(Icons.Default.FilterList, "Filter") }
                        DropdownMenu(expanded = isFilterExpanded, onDismissRequest = { isFilterExpanded = false }) {
                            DropdownMenuItem(text = { Text("All") }, onClick = { selectedFilter = "All"; isFilterExpanded = false })
                            DropdownMenuItem(text = { Text("Male") }, onClick = { selectedFilter = "Male"; isFilterExpanded = false })
                            DropdownMenuItem(text = { Text("Female") }, onClick = { selectedFilter = "Female"; isFilterExpanded = false })
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }

            // 4. STUDENT LIST
            if (displayedStudents.isEmpty()) {
                item { Box(modifier = Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) { Text("No students found.", color = Color.Gray) } }
            } else {
                items(displayedStudents, key = { it.id }) { student ->
                    val genderIcon = when (student.gender) { "Female" -> Icons.Default.Face3; "Male" -> Icons.Default.Face; else -> Icons.Default.AccountCircle }
                    val genderTint = when (student.gender) { "Female" -> MaterialTheme.colorScheme.tertiary; "Male" -> MaterialTheme.colorScheme.primary; else -> MaterialTheme.colorScheme.secondary }

                    Card(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).animateItem().clickable { navController.navigate("details/${student.id}") }, elevation = CardDefaults.cardElevation(2.dp), shape = RoundedCornerShape(12.dp)) {
                        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(genderIcon, null, modifier = Modifier.size(44.dp), tint = genderTint)
                            Spacer(modifier = Modifier.width(16.dp))
                            Column {
                                val fullName = if (student.middleName.isNotBlank()) "${student.lastName}, ${student.firstName} ${student.middleName.first()}." else "${student.lastName}, ${student.firstName}"
                                Text(fullName, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                                Text("ID: ${student.id} | ${student.gender}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun GenderDropdown(selectedGender: String, onGenderSelected: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(value = selectedGender, onValueChange = {}, readOnly = true, label = { Text("Gender") }, trailingIcon = { Icon(Icons.Default.ArrowDropDown, null) }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp))
        Box(modifier = Modifier.matchParentSize().clickable { expanded = true })
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) { listOf("Male", "Female", "Other").forEach { selection -> DropdownMenuItem(text = { Text(selection) }, onClick = { onGenderSelected(selection); expanded = false }) } }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddStudentScreen(navController: NavController, viewModel: StudentViewModel, classId: Int) {
    var firstName by remember { mutableStateOf("") }; var middleName by remember { mutableStateOf("") }
    var lastName by remember { mutableStateOf("") }; var gender by remember { mutableStateOf("") }
    var quizzes by remember { mutableStateOf(listOf<QuizEntry>()) }
    var errorMessage by remember { mutableStateOf("") }
    var showDiscardDialog by remember { mutableStateOf(false) }

    var classInfo by remember { mutableStateOf<SchoolClass?>(null) }
    LaunchedEffect(classId) { classInfo = viewModel.getClassInfo(classId) }

    val classSubjects = remember(classInfo) { classInfo?.subjects?.split(",")?.map{it.trim()}?.filter{it.isNotEmpty()} ?: emptyList() }
    var subjectGrades by remember { mutableStateOf<List<SubjectGrade>>(emptyList()) }

    LaunchedEffect(classSubjects) { if (subjectGrades.isEmpty() && classSubjects.isNotEmpty()) { subjectGrades = parseSubjectGrades("", classSubjects) } }

    val hasChanges = firstName.isNotBlank() || lastName.isNotBlank() || gender.isNotBlank() || quizzes.isNotEmpty() || subjectGrades.any { it.q1.isNotBlank() || it.q2.isNotBlank() || it.q3.isNotBlank() || it.q4.isNotBlank() }
    BackHandler(enabled = hasChanges) { showDiscardDialog = true }

    if (showDiscardDialog) { DiscardChangesDialog({ showDiscardDialog = false; navController.popBackStack() }, { showDiscardDialog = false }) }

    Scaffold(topBar = { TopAppBar(title = { Text("Add New Student") }, navigationIcon = { IconButton(onClick = { if (hasChanges) showDiscardDialog = true else navController.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } }) }) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .wrapContentWidth(Alignment.CenterHorizontally)
                .widthIn(max = 600.dp) // Tablet Optimization
                .padding(16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            AnimatedVisibility(visible = errorMessage.isNotEmpty()) { Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer), modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) { Text(errorMessage, color = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.padding(12.dp), fontWeight = FontWeight.Bold) } }

            Text("Personal Details", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary); Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(value = firstName, onValueChange = { firstName = it }, label = { Text("First Name") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)); Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(value = middleName, onValueChange = { middleName = it }, label = { Text("Middle Name") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)); Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(value = lastName, onValueChange = { lastName = it }, label = { Text("Last Name") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)); Spacer(modifier = Modifier.height(8.dp))
            GenderDropdown(selectedGender = gender, onGenderSelected = { gender = it })

            Spacer(modifier = Modifier.height(24.dp))
            Text("Quizzes", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary); Spacer(modifier = Modifier.height(8.dp))
            quizzes.forEachIndexed { index, quiz ->
                Row(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = quiz.name, onValueChange = { newName -> val newList = quizzes.toMutableList(); newList[index] = quiz.copy(name = newName); quizzes = newList }, label = { Text("Name") }, modifier = Modifier.weight(1.5f), shape = RoundedCornerShape(12.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    OutlinedTextField(value = quiz.score, onValueChange = { newScore -> val newList = quizzes.toMutableList(); newList[index] = quiz.copy(score = newScore); quizzes = newList }, label = { Text("Score") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp))
                    Text("/", modifier = Modifier.padding(horizontal = 4.dp), fontWeight = FontWeight.Bold)
                    OutlinedTextField(value = quiz.total, onValueChange = { newTotal -> val newList = quizzes.toMutableList(); newList[index] = quiz.copy(total = newTotal); quizzes = newList }, label = { Text("Total") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp))
                    IconButton(onClick = { val newList = quizzes.toMutableList(); newList.removeAt(index); quizzes = newList }) { Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error) }
                }
            }
            TextButton(onClick = { quizzes = quizzes + QuizEntry("Quiz ${quizzes.size + 1}", "", "10") }) { Text("+ Add a Quiz") }

            Spacer(modifier = Modifier.height(24.dp))
            Text("Quarterly Grades by Subject", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Text("Leave blank if not yet graded.", fontSize = 12.sp, color = Color.Gray); Spacer(modifier = Modifier.height(8.dp))

            subjectGrades.forEachIndexed { index, sg ->
                Card(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(sg.subjectName, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant); Spacer(modifier = Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            OutlinedTextField(value = sg.q1, onValueChange = { n -> val list = subjectGrades.toMutableList(); list[index] = sg.copy(q1=n); subjectGrades = list }, label = { Text("Q1") }, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                            OutlinedTextField(value = sg.q2, onValueChange = { n -> val list = subjectGrades.toMutableList(); list[index] = sg.copy(q2=n); subjectGrades = list }, label = { Text("Q2") }, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                            OutlinedTextField(value = sg.q3, onValueChange = { n -> val list = subjectGrades.toMutableList(); list[index] = sg.copy(q3=n); subjectGrades = list }, label = { Text("Q3") }, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                            OutlinedTextField(value = sg.q4, onValueChange = { n -> val list = subjectGrades.toMutableList(); list[index] = sg.copy(q4=n); subjectGrades = list }, label = { Text("Q4") }, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
            Button(
                modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(12.dp),
                onClick = {
                    if (firstName.isBlank() || lastName.isBlank() || gender.isBlank()) { errorMessage = "Error: Name and Gender are required."; return@Button }
                    viewModel.addStudent(Student(classId = classId, firstName = firstName, middleName = middleName, lastName = lastName, gender = gender, quizScores = serializeQuizzes(quizzes), subjectGrades = serializeSubjectGrades(subjectGrades)))
                    navController.popBackStack()
                }
            ) { Text("Save Student", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudentDetailScreen(navController: NavController, viewModel: StudentViewModel, studentId: Int) {
    var student by remember { mutableStateOf<Student?>(null) }
    var classInfo by remember { mutableStateOf<SchoolClass?>(null) }
    var isEditing by remember { mutableStateOf(false) }
    var showDiscardDialog by remember { mutableStateOf(false) }

    var firstName by remember { mutableStateOf("") }; var middleName by remember { mutableStateOf("") }
    var lastName by remember { mutableStateOf("") }; var gender by remember { mutableStateOf("") }
    var quizzes by remember { mutableStateOf(listOf<QuizEntry>()) }
    var subjectGrades by remember { mutableStateOf(listOf<SubjectGrade>()) }
    var errorMessage by remember { mutableStateOf("") }
    val context = LocalContext.current

    fun reloadOriginalData() {
        student?.let { s ->
            firstName = s.firstName; middleName = s.middleName; lastName = s.lastName; gender = s.gender
            quizzes = parseQuizzes(s.quizScores)
            val classSubjects = classInfo?.subjects?.split(",")?.map{it.trim()}?.filter{it.isNotEmpty()} ?: emptyList()
            subjectGrades = parseSubjectGrades(s.subjectGrades, classSubjects)
        }
    }

    LaunchedEffect(studentId) {
        val s = viewModel.getStudent(studentId)
        if (s != null) {
            student = s
            val cInfo = viewModel.getClassInfo(s.classId)
            classInfo = cInfo
            reloadOriginalData()
        }
    }

    BackHandler(enabled = isEditing) { showDiscardDialog = true }

    if (showDiscardDialog) { DiscardChangesDialog({ showDiscardDialog = false; isEditing = false; reloadOriginalData() }, { showDiscardDialog = false }) }

    Scaffold(
        topBar = { TopAppBar(title = { Text(if (isEditing) "Edit Profile" else "Student Profile") }, navigationIcon = { IconButton(onClick = { if (isEditing) showDiscardDialog = true else navController.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } }, actions = { if (isEditing) { IconButton(onClick = { showDiscardDialog = true }) { Icon(Icons.Default.Close, "Cancel Edit") } } else { IconButton(onClick = { isEditing = true }) { Icon(Icons.Default.Edit, "Edit Profile") } } }) }
    ) { padding ->
        student?.let { currentStudent ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .wrapContentWidth(Alignment.CenterHorizontally)
                    .widthIn(max = 600.dp) // Tablet Optimization
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                val headerIcon = when (currentStudent.gender) { "Female" -> Icons.Default.Face3; "Male" -> Icons.Default.Face; else -> Icons.Default.AccountCircle }
                val headerTint = when (currentStudent.gender) { "Female" -> MaterialTheme.colorScheme.tertiary; "Male" -> MaterialTheme.colorScheme.primary; else -> MaterialTheme.colorScheme.secondary }

                Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(headerIcon, null, modifier = Modifier.size(80.dp), tint = headerTint)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(if (isEditing) "Editing Data..." else "${currentStudent.firstName} ${currentStudent.lastName}", fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    Text("Student ID: ${currentStudent.id} | ${currentStudent.gender}", fontSize = 16.sp, color = Color.Gray)
                }
                Spacer(modifier = Modifier.height(24.dp))

                if (isEditing) {
                    AnimatedVisibility(visible = errorMessage.isNotEmpty()) { Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer), modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) { Text(errorMessage, color = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.padding(12.dp)) } }
                    OutlinedTextField(value = firstName, onValueChange = { firstName = it }, label = { Text("First Name") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)); Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(value = middleName, onValueChange = { middleName = it }, label = { Text("Middle Name") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)); Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(value = lastName, onValueChange = { lastName = it }, label = { Text("Last Name") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)); Spacer(modifier = Modifier.height(8.dp))
                    GenderDropdown(selectedGender = gender, onGenderSelected = { gender = it }); Spacer(modifier = Modifier.height(16.dp))

                    Text("Quizzes", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    quizzes.forEachIndexed { index, quiz ->
                        Row(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(value = quiz.name, onValueChange = { newName -> val newList = quizzes.toMutableList(); newList[index] = quiz.copy(name = newName); quizzes = newList }, label = { Text("Name") }, modifier = Modifier.weight(1.5f), shape = RoundedCornerShape(12.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            OutlinedTextField(value = quiz.score, onValueChange = { newScore -> val newList = quizzes.toMutableList(); newList[index] = quiz.copy(score = newScore); quizzes = newList }, label = { Text("Score") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp))
                            Text("/", modifier = Modifier.padding(horizontal = 4.dp), fontWeight = FontWeight.Bold)
                            OutlinedTextField(value = quiz.total, onValueChange = { newTotal -> val newList = quizzes.toMutableList(); newList[index] = quiz.copy(total = newTotal); quizzes = newList }, label = { Text("Total") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp))
                            IconButton(onClick = { val newList = quizzes.toMutableList(); newList.removeAt(index); quizzes = newList }) { Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error) }
                        }
                    }
                    TextButton(onClick = { quizzes = quizzes + QuizEntry("Quiz ${quizzes.size + 1}", "", "10") }) { Text("+ Add a Quiz") }

                    Spacer(modifier = Modifier.height(16.dp))
                    Text("Quarterly Grades by Subject", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary); Spacer(modifier = Modifier.height(8.dp))
                    subjectGrades.forEachIndexed { index, sg ->
                        Card(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(sg.subjectName, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant); Spacer(modifier = Modifier.height(8.dp))
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    OutlinedTextField(value = sg.q1, onValueChange = { n -> val list = subjectGrades.toMutableList(); list[index] = sg.copy(q1=n); subjectGrades = list }, label = { Text("Q1") }, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                                    OutlinedTextField(value = sg.q2, onValueChange = { n -> val list = subjectGrades.toMutableList(); list[index] = sg.copy(q2=n); subjectGrades = list }, label = { Text("Q2") }, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                                    OutlinedTextField(value = sg.q3, onValueChange = { n -> val list = subjectGrades.toMutableList(); list[index] = sg.copy(q3=n); subjectGrades = list }, label = { Text("Q3") }, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                                    OutlinedTextField(value = sg.q4, onValueChange = { n -> val list = subjectGrades.toMutableList(); list[index] = sg.copy(q4=n); subjectGrades = list }, label = { Text("Q4") }, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(24.dp))
                    Button(
                        modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(12.dp),
                        onClick = {
                            if (firstName.isBlank() || lastName.isBlank() || gender.isBlank()) { errorMessage = "Error: Name and Gender are required."; return@Button }

                            var totalSubjects = 0; var totalAverage = 0.0
                            subjectGrades.forEach { sg ->
                                val p1 = sg.q1.toIntOrNull() ?: 0; val p2 = sg.q2.toIntOrNull() ?: 0; val p3 = sg.q3.toIntOrNull() ?: 0; val p4 = sg.q4.toIntOrNull() ?: 0
                                if (p1 != 0 && p2 != 0 && p3 != 0 && p4 != 0) { totalAverage += (p1 + p2 + p3 + p4) / 4.0; totalSubjects++ }
                            }
                            if (totalSubjects > 0 && (totalAverage / totalSubjects) < 75.0) { NotificationUtils.showFailingAlert(context, "$firstName $lastName", totalAverage / totalSubjects) }

                            val updatedStudent = currentStudent.copy(firstName = firstName, middleName = middleName, lastName = lastName, gender = gender, quizScores = serializeQuizzes(quizzes), subjectGrades = serializeSubjectGrades(subjectGrades))
                            viewModel.updateStudent(updatedStudent); student = updatedStudent; isEditing = false
                        }
                    ) { Text("Save Changes", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(onClick = { viewModel.deleteStudent(currentStudent); navController.popBackStack() }, modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { Text("Delete Student", fontSize = 16.sp, fontWeight = FontWeight.Bold) }

                } else {
                    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), elevation = CardDefaults.cardElevation(2.dp)) {
                        Column(modifier = Modifier.padding(20.dp)) {
                            Text("Quiz Records", fontWeight = FontWeight.Bold, fontSize = 20.sp, color = MaterialTheme.colorScheme.primary)
                            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
                            if (quizzes.isEmpty()) { Text("No quizzes recorded.", color = Color.Gray) }
                            quizzes.forEach { quiz ->
                                Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(quiz.name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                                    Text("${if(quiz.score.isEmpty()) "-" else quiz.score} / ${quiz.total}", fontSize = 16.sp, color = MaterialTheme.colorScheme.secondary)
                                }
                            }
                            Spacer(modifier = Modifier.height(24.dp))
                            Text("Subject Grades", fontWeight = FontWeight.Bold, fontSize = 20.sp, color = MaterialTheme.colorScheme.primary)
                            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                            var overallTotal = 0.0; var completedCount = 0

                            subjectGrades.forEach { sg ->
                                val p1 = sg.q1.toIntOrNull() ?: 0; val p2 = sg.q2.toIntOrNull() ?: 0; val p3 = sg.q3.toIntOrNull() ?: 0; val p4 = sg.q4.toIntOrNull() ?: 0
                                val allFilled = p1 != 0 && p2 != 0 && p3 != 0 && p4 != 0

                                Column(modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(sg.subjectName, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                                        if (allFilled) {
                                            val avg = (p1 + p2 + p3 + p4) / 4.0
                                            overallTotal += avg; completedCount++
                                            Text("Avg: %.2f".format(avg), color = if (avg < 75) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                        } else { Text("Inc", color = Color.Gray) }
                                    }
                                    Row(modifier = Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                        GradeBox("Q1", p1); GradeBox("Q2", p2); GradeBox("Q3", p3); GradeBox("Q4", p4)
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(16.dp))
                            Card(colors = CardDefaults.cardColors(containerColor = if (completedCount == subjectGrades.size && subjectGrades.isNotEmpty()) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                                if (completedCount == subjectGrades.size && subjectGrades.isNotEmpty()) {
                                    val finalAvg = overallTotal / completedCount
                                    Text("Final Overall Average: %.2f".format(finalAvg), fontWeight = FontWeight.Bold, fontSize = 18.sp, color = if (finalAvg < 75) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.padding(16.dp).align(Alignment.CenterHorizontally))
                                } else {
                                    Text("Incomplete subjects. Cannot compute final average.", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp).align(Alignment.CenterHorizontally))
                                }
                            }
                        }
                    }
                }
            }
        } ?: Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
    }
}

@Composable
fun GradeBox(label: String, grade: Int) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, fontSize = 14.sp, color = Color.Gray)
        Text(if (grade == 0) "-" else grade.toString(), fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickGradeScreen(navController: NavController, viewModel: StudentViewModel, classId: Int) {
    val rawStudents by viewModel.getStudentsInClass(classId).collectAsState(initial = emptyList())
    var classInfo by remember { mutableStateOf<SchoolClass?>(null) }
    LaunchedEffect(classId) { classInfo = viewModel.getClassInfo(classId) }

    val classSubjects = remember(classInfo) { classInfo?.subjects?.split(",")?.map{it.trim()}?.filter{it.isNotEmpty()} ?: emptyList() }

    var selectedSubject by remember { mutableStateOf("") }
    var subjectExpanded by remember { mutableStateOf(false) }

    val gradingPeriods = listOf("Quarter 1", "Quarter 2", "Quarter 3", "Quarter 4")
    var selectedPeriod by remember { mutableStateOf(gradingPeriods[0]) }
    var periodExpanded by remember { mutableStateOf(false) }

    var draftGrades by remember { mutableStateOf<Map<Int, String>>(emptyMap()) }
    var showDiscardDialog by remember { mutableStateOf(false) }

    LaunchedEffect(classSubjects) { if (selectedSubject.isEmpty() && classSubjects.isNotEmpty()) { selectedSubject = classSubjects[0] } }

    LaunchedEffect(selectedSubject, selectedPeriod, rawStudents) {
        val newDrafts = mutableMapOf<Int, String>()
        rawStudents.forEach { student ->
            val parsedGrades = parseSubjectGrades(student.subjectGrades, classSubjects)
            val sg = parsedGrades.find { it.subjectName == selectedSubject }
            val gradeStr = when (selectedPeriod) { "Quarter 1" -> sg?.q1; "Quarter 2" -> sg?.q2; "Quarter 3" -> sg?.q3; "Quarter 4" -> sg?.q4; else -> "" }
            newDrafts[student.id] = gradeStr ?: ""
        }
        draftGrades = newDrafts
    }

    val hasChanges = remember(draftGrades, rawStudents, selectedSubject, selectedPeriod) {
        rawStudents.any { student ->
            val currentGrades = parseSubjectGrades(student.subjectGrades, classSubjects)
            val sg = currentGrades.find { it.subjectName == selectedSubject }
            val originalGrade = when (selectedPeriod) { "Quarter 1" -> sg?.q1; "Quarter 2" -> sg?.q2; "Quarter 3" -> sg?.q3; "Quarter 4" -> sg?.q4; else -> "" } ?: ""
            val draftGrade = draftGrades[student.id] ?: ""
            originalGrade != draftGrade
        }
    }

    BackHandler(enabled = hasChanges) { showDiscardDialog = true }

    if (showDiscardDialog) { DiscardChangesDialog({ showDiscardDialog = false; navController.popBackStack() }, { showDiscardDialog = false }) }

    Scaffold(
        topBar = {
            TopAppBar(title = { Text("Quick Grade", fontWeight = FontWeight.Bold) }, navigationIcon = { IconButton(onClick = { if (hasChanges) showDiscardDialog = true else navController.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = {
                    IconButton(onClick = {
                        val updatedStudents = rawStudents.map { student ->
                            val input = draftGrades[student.id] ?: ""
                            val parsedInput = input.toIntOrNull() ?: 0
                            val currentGrades = parseSubjectGrades(student.subjectGrades, classSubjects).toMutableList()
                            val subjectIndex = currentGrades.indexOfFirst { it.subjectName.equals(selectedSubject, ignoreCase=true) }

                            if (subjectIndex != -1) {
                                val sg = currentGrades[subjectIndex]
                                val v = if (parsedInput == 0) "" else parsedInput.toString()
                                val updatedSg = when (selectedPeriod) { "Quarter 1" -> sg.copy(q1=v); "Quarter 2" -> sg.copy(q2=v); "Quarter 3" -> sg.copy(q3=v); "Quarter 4" -> sg.copy(q4=v); else -> sg }
                                currentGrades[subjectIndex] = updatedSg
                            }
                            student.copy(subjectGrades = serializeSubjectGrades(currentGrades))
                        }
                        viewModel.updateStudents(updatedStudents)
                        navController.popBackStack()
                    }) { Icon(Icons.Default.Check, "Save All", tint = MaterialTheme.colorScheme.primary) }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .wrapContentWidth(Alignment.CenterHorizontally)
                .widthIn(max = 800.dp) // Tablet Optimization
                .padding(16.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(modifier = Modifier.weight(1f)) {
                    OutlinedTextField(value = selectedSubject, onValueChange = {}, readOnly = true, label = { Text("Subject") }, trailingIcon = { Icon(Icons.Default.ArrowDropDown, null) }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp))
                    Box(modifier = Modifier.matchParentSize().clickable { subjectExpanded = true })
                    DropdownMenu(expanded = subjectExpanded, onDismissRequest = { subjectExpanded = false }) { classSubjects.forEach { s -> DropdownMenuItem(text = { Text(s) }, onClick = { selectedSubject = s; subjectExpanded = false }) } }
                }
                Box(modifier = Modifier.weight(1f)) {
                    OutlinedTextField(value = selectedPeriod, onValueChange = {}, readOnly = true, label = { Text("Quarter") }, trailingIcon = { Icon(Icons.Default.ArrowDropDown, null) }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp))
                    Box(modifier = Modifier.matchParentSize().clickable { periodExpanded = true })
                    DropdownMenu(expanded = periodExpanded, onDismissRequest = { periodExpanded = false }) { gradingPeriods.forEach { p -> DropdownMenuItem(text = { Text(p) }, onClick = { selectedPeriod = p; periodExpanded = false }) } }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (rawStudents.isEmpty() || classSubjects.isEmpty()) { Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(if (classSubjects.isEmpty()) "No subjects added to class." else "No students to grade.", color = Color.Gray) } } else {
                LazyColumn {
                    items(rawStudents, key = { it.id }) { student ->
                        Card(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), shape = RoundedCornerShape(12.dp), elevation = CardDefaults.cardElevation(1.dp)) {
                            Row(modifier = Modifier.padding(16.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${student.lastName}, ${student.firstName}", fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.weight(1f))
                                OutlinedTextField(
                                    value = draftGrades[student.id] ?: "", onValueChange = { newVal -> val newMap = draftGrades.toMutableMap(); newMap[student.id] = newVal; draftGrades = newMap },
                                    modifier = Modifier.width(80.dp), shape = RoundedCornerShape(8.dp), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}