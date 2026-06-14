package com.example.studentrecordsmanager

import android.app.Activity
import android.app.Application
import androidx.compose.animation.*
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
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
import com.example.studentrecordsmanager.database.SchoolClass
import com.example.studentrecordsmanager.database.Student

// --- DYNAMIC QUIZ DATA STRUCTURE ---
data class QuizEntry(var name: String, var score: String, var total: String = "10")

fun serializeQuizzes(quizzes: List<QuizEntry>): String {
    return quizzes.joinToString("|") { "${it.name}:${it.score}:${it.total}" }
}

fun parseQuizzes(data: String): List<QuizEntry> {
    if (data.isBlank()) return emptyList()
    return data.split("|").map {
        val parts = it.split(":")
        QuizEntry(
            name = parts.getOrElse(0) { "" },
            score = parts.getOrElse(1) { "" },
            total = parts.getOrElse(2) { "10" }
        )
    }
}

// --- VIEWMODEL ---
class StudentViewModel(application: Application) : AndroidViewModel(application) {
    private val dao = AppDatabase.getDatabase(application).studentDao()
    val allClasses = dao.getAllClasses()
    var isDarkMode by mutableStateOf<Boolean?>(null)

    fun toggleTheme(currentSystemDark: Boolean) {
        val currentIsDark = isDarkMode ?: currentSystemDark
        isDarkMode = !currentIsDark
    }

    fun addClass(className: String) = viewModelScope.launch { dao.insertClass(SchoolClass(className = className)) }
    fun getStudentsInClass(classId: Int) = dao.getStudentsByClass(classId)
    fun searchStudentsInClass(classId: Int, query: String) = dao.searchStudentsInClass(classId, query)

    fun addStudent(student: Student) = viewModelScope.launch { dao.insertStudent(student) }
    fun updateStudent(student: Student) = viewModelScope.launch { dao.updateStudent(student) }
    fun deleteStudent(student: Student) = viewModelScope.launch { dao.deleteStudent(student) }

    suspend fun getStudent(id: Int): Student? = dao.getStudentById(id)
    suspend fun getClassInfo(id: Int): SchoolClass? = dao.getClassById(id)
}

// --- NAVIGATION & THEME WRAPPER ---
@Composable
fun StudentApp() {
    val navController = rememberNavController()
    val viewModel: StudentViewModel = viewModel()
    val systemIsDark = isSystemInDarkTheme()
    val useDarkTheme = viewModel.isDarkMode ?: systemIsDark

    StudentRecordsManagerTheme(darkTheme = useDarkTheme) {
        val view = LocalView.current
        if (!view.isInEditMode) {
            SideEffect {
                val window = (view.context as Activity).window
                WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !useDarkTheme
            }
        }

        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            NavHost(
                navController = navController, startDestination = "home",
                enterTransition = { slideInHorizontally(animationSpec = tween(400)) { 1000 } + fadeIn(tween(400)) },
                exitTransition = { slideOutHorizontally(animationSpec = tween(400)) { -1000 } + fadeOut(tween(400)) },
                popEnterTransition = { slideInHorizontally(animationSpec = tween(400)) { -1000 } + fadeIn(tween(400)) },
                popExitTransition = { slideOutHorizontally(animationSpec = tween(400)) { 1000 } + fadeOut(tween(400)) }
            ) {
                composable("home") { HomeScreen(navController, viewModel) }
                composable("addClass") { AddClassScreen(navController, viewModel) }
                composable("class/{classId}") { backStackEntry -> ClassStudentListScreen(navController, viewModel, backStackEntry.arguments?.getString("classId")?.toIntOrNull() ?: 0) }
                composable("addStudent/{classId}") { backStackEntry -> AddStudentScreen(navController, viewModel, backStackEntry.arguments?.getString("classId")?.toIntOrNull() ?: 0) }
                composable("details/{studentId}") { backStackEntry -> StudentDetailScreen(navController, viewModel, backStackEntry.arguments?.getString("studentId")?.toIntOrNull() ?: 0) }
            }
        }
    }
}

// --- SCREEN 1: HOME ---
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(navController: NavController, viewModel: StudentViewModel) {
    val classes by viewModel.allClasses.collectAsState(initial = emptyList())
    val systemIsDark = isSystemInDarkTheme()
    val currentIsDark = viewModel.isDarkMode ?: systemIsDark

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Teacher Dashboard", fontWeight = FontWeight.Bold) },
                actions = { IconButton(onClick = { viewModel.toggleTheme(systemIsDark) }) { Icon(if (currentIsDark) Icons.Default.LightMode else Icons.Default.DarkMode, "Toggle Theme") } }
            )
        },
        floatingActionButton = { FloatingActionButton(onClick = { navController.navigate("addClass") }, shape = RoundedCornerShape(16.dp)) { Icon(Icons.Default.Add, "Add Class") } }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize().padding(horizontal = 16.dp)) {
            Spacer(modifier = Modifier.height(8.dp))
            Text("Your Classes / Batches", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.height(16.dp))

            if (classes.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("No classes yet. Click + to create one!", color = Color.Gray) }
            } else {
                LazyColumn {
                    items(classes) { schoolClass ->
                        Card(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).clickable { navController.navigate("class/${schoolClass.id}") },
                            elevation = CardDefaults.cardElevation(4.dp), shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Row(modifier = Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Folder, null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(16.dp))
                                Text(schoolClass.className, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

// --- SCREEN 2: ADD CLASS ---
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddClassScreen(navController: NavController, viewModel: StudentViewModel) {
    var className by remember { mutableStateOf("") }
    Scaffold(
        topBar = { TopAppBar(title = { Text("Create New Class") }, navigationIcon = { IconButton(onClick = { navController.popBackStack() }) { Icon(Icons.Default.ArrowBack, "Back") } }) }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize().padding(16.dp)) {
            OutlinedTextField(value = className, onValueChange = { className = it }, label = { Text("Class Name") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp))
            Spacer(modifier = Modifier.height(24.dp))
            Button(modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(12.dp), onClick = { if (className.isNotBlank()) { viewModel.addClass(className); navController.popBackStack() } }) { Text("Save Class", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

// --- HELPER COMPONENT: ANIMATED DASHBOARD CARD ---
@Composable
fun RowScope.DashboardCard(title: String, count: Int, containerColor: Color, contentColor: Color) {
    val animatedCount by animateIntAsState(targetValue = count, animationSpec = tween(600), label = "counter")

    Card(
        modifier = Modifier.weight(1f).height(85.dp),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        elevation = CardDefaults.cardElevation(2.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(title, fontSize = 13.sp, color = contentColor.copy(alpha = 0.8f), fontWeight = FontWeight.SemiBold)
            Text(animatedCount.toString(), fontSize = 26.sp, fontWeight = FontWeight.Bold, color = contentColor)
        }
    }
}

// --- SCREEN 3: STUDENT LIST ---
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClassStudentListScreen(navController: NavController, viewModel: StudentViewModel, classId: Int) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf("All") }
    var isFilterExpanded by remember { mutableStateOf(false) }
    var classInfo by remember { mutableStateOf<SchoolClass?>(null) }

    val rawStudents by if (searchQuery.isEmpty()) viewModel.getStudentsInClass(classId).collectAsState(initial = emptyList()) else viewModel.searchStudentsInClass(classId, searchQuery).collectAsState(initial = emptyList())
    val displayedStudents = rawStudents.filter { selectedFilter == "All" || it.gender.equals(selectedFilter, ignoreCase = true) }

    val totalCount = rawStudents.size
    val maleCount = rawStudents.count { it.gender.equals("Male", ignoreCase = true) }
    val femaleCount = rawStudents.count { it.gender.equals("Female", ignoreCase = true) }

    LaunchedEffect(classId) { classInfo = viewModel.getClassInfo(classId) }

    Scaffold(
        topBar = { TopAppBar(title = { Text(classInfo?.className ?: "Loading...", fontWeight = FontWeight.Bold) }, navigationIcon = { IconButton(onClick = { navController.popBackStack() }) { Icon(Icons.Default.ArrowBack, "Back") } }) },
        floatingActionButton = { FloatingActionButton(onClick = { navController.navigate("addStudent/$classId") }, shape = RoundedCornerShape(16.dp)) { Icon(Icons.Default.PersonAdd, "Add Student") } }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize().padding(horizontal = 16.dp)) {

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DashboardCard("Total", totalCount, MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
                DashboardCard("Males", maleCount, MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                DashboardCard("Females", femaleCount, MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = searchQuery, onValueChange = { searchQuery = it },
                    label = { Text("Search") }, leadingIcon = { Icon(Icons.Default.Search, null) },
                    modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp), singleLine = true
                )

                Spacer(modifier = Modifier.width(8.dp))

                Box {
                    Button(
                        onClick = { isFilterExpanded = true },
                        modifier = Modifier.height(56.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant, contentColor = MaterialTheme.colorScheme.onSurfaceVariant)
                    ) {
                        Text(selectedFilter)
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(Icons.Default.FilterList, contentDescription = "Filter")
                    }
                    DropdownMenu(expanded = isFilterExpanded, onDismissRequest = { isFilterExpanded = false }) {
                        DropdownMenuItem(text = { Text("All Students") }, onClick = { selectedFilter = "All"; isFilterExpanded = false })
                        DropdownMenuItem(text = { Text("Male Only") }, onClick = { selectedFilter = "Male"; isFilterExpanded = false })
                        DropdownMenuItem(text = { Text("Female Only") }, onClick = { selectedFilter = "Female"; isFilterExpanded = false })
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (displayedStudents.isEmpty()) { Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("No students found.", color = Color.Gray) } } else {
                LazyColumn {
                    items(displayedStudents, key = { it.id }) { student ->

                        // --- DYNAMIC ICON LOGIC ---
                        val genderIcon = when (student.gender) {
                            "Female" -> Icons.Default.Face3 // Woman face
                            "Male" -> Icons.Default.Face // Standard face
                            else -> Icons.Default.AccountCircle // Generic fallback
                        }

                        val genderTint = when (student.gender) {
                            "Female" -> MaterialTheme.colorScheme.tertiary // Often a pink/purple tone
                            "Male" -> MaterialTheme.colorScheme.primary // Often a blue tone
                            else -> MaterialTheme.colorScheme.secondary
                        }

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp)
                                .animateItem()
                                .clickable { navController.navigate("details/${student.id}") },
                            elevation = CardDefaults.cardElevation(2.dp), shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                // Applying the dynamic icon!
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
}

// --- HELPER COMPONENT: GENDER DROPDOWN ---
@Composable
fun GenderDropdown(selectedGender: String, onGenderSelected: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = selectedGender, onValueChange = {}, readOnly = true, label = { Text("Gender") },
            trailingIcon = { Icon(Icons.Default.ArrowDropDown, null) }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)
        )
        Box(modifier = Modifier.matchParentSize().clickable { expanded = true })
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            listOf("Male", "Female", "Other").forEach { selection ->
                DropdownMenuItem(text = { Text(selection) }, onClick = { onGenderSelected(selection); expanded = false })
            }
        }
    }
}

// --- SCREEN 4: ADD STUDENT ---
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddStudentScreen(navController: NavController, viewModel: StudentViewModel, classId: Int) {
    var firstName by remember { mutableStateOf("") }
    var middleName by remember { mutableStateOf("") }
    var lastName by remember { mutableStateOf("") }
    var gender by remember { mutableStateOf("") }
    var quizzes by remember { mutableStateOf(listOf<QuizEntry>()) }
    var q1 by remember { mutableStateOf("") }
    var q2 by remember { mutableStateOf("") }
    var q3 by remember { mutableStateOf("") }
    var q4 by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf("") }

    Scaffold(topBar = { TopAppBar(title = { Text("Add New Student") }, navigationIcon = { IconButton(onClick = { navController.popBackStack() }) { Icon(Icons.Default.ArrowBack, "Back") } }) }) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState())) {

            AnimatedVisibility(visible = errorMessage.isNotEmpty()) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer), modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) { Text(errorMessage, color = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.padding(12.dp), fontWeight = FontWeight.Bold) }
            }

            Text("Personal Details", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(value = firstName, onValueChange = { firstName = it }, label = { Text("First Name") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp))
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(value = middleName, onValueChange = { middleName = it }, label = { Text("Middle Name (Optional)") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp))
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(value = lastName, onValueChange = { lastName = it }, label = { Text("Last Name") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp))
            Spacer(modifier = Modifier.height(8.dp))
            GenderDropdown(selectedGender = gender, onGenderSelected = { gender = it })

            Spacer(modifier = Modifier.height(24.dp))
            Text("Quizzes", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.height(8.dp))

            quizzes.forEachIndexed { index, quiz ->
                Row(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = quiz.name, onValueChange = { newName -> val newList = quizzes.toMutableList(); newList[index] = quiz.copy(name = newName); quizzes = newList }, label = { Text("Name") }, modifier = Modifier.weight(1.5f), shape = RoundedCornerShape(12.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    OutlinedTextField(value = quiz.score, onValueChange = { newScore -> val newList = quizzes.toMutableList(); newList[index] = quiz.copy(score = newScore); quizzes = newList }, label = { Text("Score") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp))
                    Text("/", modifier = Modifier.padding(horizontal = 4.dp), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.Gray)
                    OutlinedTextField(value = quiz.total, onValueChange = { newTotal -> val newList = quizzes.toMutableList(); newList[index] = quiz.copy(total = newTotal); quizzes = newList }, label = { Text("Total") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp))
                    IconButton(onClick = { val newList = quizzes.toMutableList(); newList.removeAt(index); quizzes = newList }) { Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error) }
                }
            }
            TextButton(onClick = { quizzes = quizzes + QuizEntry("Quiz ${quizzes.size + 1}", "", "10") }) { Icon(Icons.Default.Add, null); Spacer(Modifier.width(4.dp)); Text("Add a Quiz") }

            Spacer(modifier = Modifier.height(16.dp))
            Text("Quarterly Grades", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Text("Leave blank if not yet graded.", fontSize = 12.sp, color = Color.Gray)
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(value = q1, onValueChange = { q1 = it }, label = { Text("Q1") }, modifier = Modifier.weight(1f).padding(end = 4.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), shape = RoundedCornerShape(12.dp))
                OutlinedTextField(value = q2, onValueChange = { q2 = it }, label = { Text("Q2") }, modifier = Modifier.weight(1f).padding(start = 4.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), shape = RoundedCornerShape(12.dp))
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(value = q3, onValueChange = { q3 = it }, label = { Text("Q3") }, modifier = Modifier.weight(1f).padding(end = 4.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), shape = RoundedCornerShape(12.dp))
                OutlinedTextField(value = q4, onValueChange = { q4 = it }, label = { Text("Q4") }, modifier = Modifier.weight(1f).padding(start = 4.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), shape = RoundedCornerShape(12.dp))
            }

            Spacer(modifier = Modifier.height(24.dp))
            Button(
                modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(12.dp),
                onClick = {
                    fun isValid(g: String) = g.isBlank() || (g.toIntOrNull() != null && g.toInt() in 75..100)
                    if (!isValid(q1) || !isValid(q2) || !isValid(q3) || !isValid(q4)) { errorMessage = "Error: Grades must be between 75 and 100, or left blank."; return@Button }
                    if (firstName.isBlank() || lastName.isBlank() || gender.isBlank()) { errorMessage = "Error: Name and Gender are required."; return@Button }

                    viewModel.addStudent(Student(
                        classId = classId, firstName = firstName, middleName = middleName, lastName = lastName, gender = gender,
                        quizScores = serializeQuizzes(quizzes),
                        q1 = q1.toIntOrNull() ?: 0, q2 = q2.toIntOrNull() ?: 0, q3 = q3.toIntOrNull() ?: 0, q4 = q4.toIntOrNull() ?: 0
                    ))
                    navController.popBackStack()
                }
            ) { Text("Save Student", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

// --- SCREEN 5: STUDENT PROFILE ---
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudentDetailScreen(navController: NavController, viewModel: StudentViewModel, studentId: Int) {
    var student by remember { mutableStateOf<Student?>(null) }
    var isEditing by remember { mutableStateOf(false) }

    var firstName by remember { mutableStateOf("") }
    var middleName by remember { mutableStateOf("") }
    var lastName by remember { mutableStateOf("") }
    var gender by remember { mutableStateOf("") }
    var quizzes by remember { mutableStateOf(listOf<QuizEntry>()) }
    var q1 by remember { mutableStateOf("") }
    var q2 by remember { mutableStateOf("") }
    var q3 by remember { mutableStateOf("") }
    var q4 by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf("") }

    LaunchedEffect(studentId) {
        val s = viewModel.getStudent(studentId)
        if (s != null) {
            student = s
            firstName = s.firstName
            middleName = s.middleName
            lastName = s.lastName
            gender = s.gender
            quizzes = parseQuizzes(s.quizScores)
            q1 = if (s.q1 == 0) "" else s.q1.toString()
            q2 = if (s.q2 == 0) "" else s.q2.toString()
            q3 = if (s.q3 == 0) "" else s.q3.toString()
            q4 = if (s.q4 == 0) "" else s.q4.toString()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (isEditing) "Edit Profile" else "Student Profile") },
                navigationIcon = { IconButton(onClick = { navController.popBackStack() }) { Icon(Icons.Default.ArrowBack, "Back") } },
                actions = {
                    if (isEditing) { IconButton(onClick = { isEditing = false }) { Icon(Icons.Default.Close, "Cancel Edit") } }
                    else { IconButton(onClick = { isEditing = true }) { Icon(Icons.Default.Edit, "Edit Profile") } }
                }
            )
        }
    ) { padding ->
        student?.let { currentStudent ->
            Column(modifier = Modifier.padding(padding).fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState())) {

                // --- DYNAMIC HEADER ICON LOGIC ---
                val headerIcon = when (currentStudent.gender) {
                    "Female" -> Icons.Default.Face3
                    "Male" -> Icons.Default.Face
                    else -> Icons.Default.AccountCircle
                }
                val headerTint = when (currentStudent.gender) {
                    "Female" -> MaterialTheme.colorScheme.tertiary
                    "Male" -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.secondary
                }

                Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(headerIcon, null, modifier = Modifier.size(80.dp), tint = headerTint)
                    Spacer(modifier = Modifier.height(8.dp))
                    val displayMiddle = if (currentStudent.middleName.isNotBlank()) " ${currentStudent.middleName} " else " "
                    Text(if (isEditing) "Editing Data..." else "${currentStudent.firstName}$displayMiddle${currentStudent.lastName}", fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    Text("Student ID: ${currentStudent.id} | ${currentStudent.gender}", fontSize = 16.sp, color = Color.Gray)
                }

                Spacer(modifier = Modifier.height(24.dp))

                if (isEditing) {
                    AnimatedVisibility(visible = errorMessage.isNotEmpty()) { Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer), modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) { Text(errorMessage, color = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.padding(12.dp)) } }

                    OutlinedTextField(value = firstName, onValueChange = { firstName = it }, label = { Text("First Name") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp))
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(value = middleName, onValueChange = { middleName = it }, label = { Text("Middle Name (Optional)") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp))
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(value = lastName, onValueChange = { lastName = it }, label = { Text("Last Name") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp))
                    Spacer(modifier = Modifier.height(8.dp))
                    GenderDropdown(selectedGender = gender, onGenderSelected = { gender = it })

                    Spacer(modifier = Modifier.height(16.dp))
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
                    Text("Quarterly Grades", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Text("Leave blank if not yet graded.", fontSize = 12.sp, color = Color.Gray)
                    Spacer(modifier = Modifier.height(8.dp))

                    Row(modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(value = q1, onValueChange = { q1 = it }, label = { Text("Q1") }, modifier = Modifier.weight(1f).padding(end = 4.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), shape = RoundedCornerShape(12.dp))
                        OutlinedTextField(value = q2, onValueChange = { q2 = it }, label = { Text("Q2") }, modifier = Modifier.weight(1f).padding(start = 4.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), shape = RoundedCornerShape(12.dp))
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(value = q3, onValueChange = { q3 = it }, label = { Text("Q3") }, modifier = Modifier.weight(1f).padding(end = 4.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), shape = RoundedCornerShape(12.dp))
                        OutlinedTextField(value = q4, onValueChange = { q4 = it }, label = { Text("Q4") }, modifier = Modifier.weight(1f).padding(start = 4.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), shape = RoundedCornerShape(12.dp))
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    Button(
                        modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(12.dp),
                        onClick = {
                            fun isValid(g: String) = g.isBlank() || (g.toIntOrNull() != null && g.toInt() in 75..100)
                            if (!isValid(q1) || !isValid(q2) || !isValid(q3) || !isValid(q4)) { errorMessage = "Error: Grades must be between 75 and 100, or left blank."; return@Button }
                            if (firstName.isBlank() || lastName.isBlank() || gender.isBlank()) { errorMessage = "Error: Name and Gender are required."; return@Button }

                            val updatedStudent = currentStudent.copy(
                                firstName = firstName, middleName = middleName, lastName = lastName, gender = gender, quizScores = serializeQuizzes(quizzes),
                                q1 = q1.toIntOrNull() ?: 0, q2 = q2.toIntOrNull() ?: 0, q3 = q3.toIntOrNull() ?: 0, q4 = q4.toIntOrNull() ?: 0
                            )
                            viewModel.updateStudent(updatedStudent)
                            student = updatedStudent
                            isEditing = false
                        }
                    ) { Text("Save Changes", fontSize = 16.sp, fontWeight = FontWeight.Bold) }

                    Spacer(modifier = Modifier.height(12.dp))

                    Button(
                        modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        onClick = { viewModel.deleteStudent(currentStudent); navController.popBackStack() }
                    ) { Text("Delete Student", fontSize = 16.sp, fontWeight = FontWeight.Bold) }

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
                            Text("Quarterly Grades", fontWeight = FontWeight.Bold, fontSize = 20.sp, color = MaterialTheme.colorScheme.primary)
                            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                GradeBox("Q1", currentStudent.q1)
                                GradeBox("Q2", currentStudent.q2)
                                GradeBox("Q3", currentStudent.q3)
                                GradeBox("Q4", currentStudent.q4)
                            }

                            val allGradesFilled = currentStudent.q1 != 0 && currentStudent.q2 != 0 && currentStudent.q3 != 0 && currentStudent.q4 != 0

                            Spacer(modifier = Modifier.height(20.dp))

                            Card(
                                colors = CardDefaults.cardColors(containerColor = if (allGradesFilled) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant),
                                shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()
                            ) {
                                if (allGradesFilled) {
                                    val average = (currentStudent.q1 + currentStudent.q2 + currentStudent.q3 + currentStudent.q4) / 4.0
                                    Text("Final Average: %.2f".format(average), fontWeight = FontWeight.Bold, fontSize = 18.sp, color = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.padding(16.dp).align(Alignment.CenterHorizontally))
                                } else {
                                    Text("Incomplete grade. Cannot compute final average.", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp).align(Alignment.CenterHorizontally))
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