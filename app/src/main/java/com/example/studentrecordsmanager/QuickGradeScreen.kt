package com.example.studentrecordsmanager

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.example.studentrecordsmanager.database.Student

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickGradeScreen(navController: NavController, viewModel: StudentViewModel, classId: Int) {
    val rawStudents by viewModel.getStudentsInClass(classId).collectAsState(initial = emptyList())
    var classInfo by remember { mutableStateOf<com.example.studentrecordsmanager.database.SchoolClass?>(null) }
    LaunchedEffect(classId) { classInfo = viewModel.getClassInfo(classId) }

    // Dropdown State
    val gradingPeriods = listOf("Quarter 1", "Quarter 2", "Quarter 3", "Quarter 4")
    var selectedPeriod by remember { mutableStateOf(gradingPeriods[0]) }
    var expanded by remember { mutableStateOf(false) }

    // A map to hold the temporary typed grades before the teacher clicks "Save All"
    var draftGrades by remember { mutableStateOf<Map<Int, String>>(emptyMap()) }
    var errorMessage by remember { mutableStateOf("") }

    // When the user changes the dropdown or loads the screen, populate the draft map with existing grades
    LaunchedEffect(selectedPeriod, rawStudents) {
        val newDrafts = mutableMapOf<Int, String>()
        rawStudents.forEach { student ->
            val grade = when (selectedPeriod) {
                "Quarter 1" -> student.q1
                "Quarter 2" -> student.q2
                "Quarter 3" -> student.q3
                "Quarter 4" -> student.q4
                else -> 0
            }
            newDrafts[student.id] = if (grade == 0) "" else grade.toString()
        }
        draftGrades = newDrafts
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Quick Grade", fontWeight = FontWeight.Bold) },
                navigationIcon = { IconButton(onClick = { navController.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = {
                    // SAVE ALL BUTTON
                    IconButton(onClick = {
                        val updatedStudents = mutableListOf<Student>()

                        for (student in rawStudents) {
                            val gradeInput = draftGrades[student.id] ?: ""
                            val parsedGrade = gradeInput.toIntOrNull() ?: 0

                            // Validation
                            if (gradeInput.isNotBlank() && parsedGrade !in 75..100) {
                                errorMessage = "Grades must be between 75-100 or left blank."
                                return@IconButton
                            }

                            val updatedStudent = when (selectedPeriod) {
                                "Quarter 1" -> student.copy(q1 = parsedGrade)
                                "Quarter 2" -> student.copy(q2 = parsedGrade)
                                "Quarter 3" -> student.copy(q3 = parsedGrade)
                                "Quarter 4" -> student.copy(q4 = parsedGrade)
                                else -> student
                            }
                            updatedStudents.add(updatedStudent)
                        }

                        viewModel.updateStudents(updatedStudents)
                        navController.popBackStack()
                    }) {
                        Icon(Icons.Default.Check, contentDescription = "Save All", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize().padding(16.dp)) {

            if (errorMessage.isNotEmpty()) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer), modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                    Text(errorMessage, color = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.padding(12.dp), fontWeight = FontWeight.Bold)
                }
            }

            // Target Dropdown
            Box(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = selectedPeriod, onValueChange = {}, readOnly = true, label = { Text("Currently Grading") },
                    trailingIcon = { Icon(Icons.Default.ArrowDropDown, null) },
                    modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = MaterialTheme.colorScheme.primary)
                )
                Box(modifier = Modifier.matchParentSize().clickable { expanded = true })
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    gradingPeriods.forEach { period ->
                        DropdownMenuItem(text = { Text(period) }, onClick = { selectedPeriod = period; expanded = false })
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (rawStudents.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("No students to grade.", color = Color.Gray) }
            } else {
                LazyColumn {
                    items(rawStudents, key = { it.id }) { student ->
                        Card(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            shape = RoundedCornerShape(12.dp),
                            elevation = CardDefaults.cardElevation(1.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp).fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("${student.lastName}, ${student.firstName}", fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.weight(1f))

                                // The Quick Entry Field!
                                OutlinedTextField(
                                    value = draftGrades[student.id] ?: "",
                                    onValueChange = { newVal ->
                                        val newMap = draftGrades.toMutableMap()
                                        newMap[student.id] = newVal
                                        draftGrades = newMap
                                    },
                                    modifier = Modifier.width(80.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Number,
                                        imeAction = ImeAction.Next // Forces keyboard to show 'Next' arrow!
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}