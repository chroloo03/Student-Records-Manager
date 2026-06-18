package com.example.studentrecordsmanager

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.example.studentrecordsmanager.database.SchoolClass
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AttendanceHistoryScreen(navController: NavController, viewModel: StudentViewModel, classId: Int) {
    val context = LocalContext.current

    // Fetch Class Info for the Export Engine
    var classInfo by remember { mutableStateOf<SchoolClass?>(null) }
    LaunchedEffect(classId) { classInfo = viewModel.getClassInfo(classId) }

    // Generate a dynamic list of the last 12 months for the dropdown
    val monthOptions = remember {
        val list = mutableListOf<Pair<String, String>>() // Pair(Display Name, Query Value)
        val cal = Calendar.getInstance()
        val displayFormat = SimpleDateFormat("MMMM yyyy", java.util.Locale.getDefault())
        val queryFormat = SimpleDateFormat("yyyy-MM", java.util.Locale.getDefault())

        for (i in 0..11) {
            list.add(Pair(displayFormat.format(cal.time), queryFormat.format(cal.time)))
            cal.add(Calendar.MONTH, -1)
        }
        list
    }

    var expanded by remember { mutableStateOf(false) }
    var selectedMonthIndex by remember { mutableStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }

    // Grab the database query value for the currently selected month
    val selectedMonthQueryValue = monthOptions[selectedMonthIndex].second
    val selectedMonthDisplayName = monthOptions[selectedMonthIndex].first

    val rawStudents by viewModel.getStudentsInClass(classId).collectAsState(initial = emptyList())
    val records by viewModel.getAttendanceForMonth(classId, selectedMonthQueryValue).collectAsState(initial = emptyList())

    // Apply the search filter
    val filteredStudents = rawStudents.filter {
        it.lastName.contains(searchQuery, ignoreCase = true) || it.firstName.contains(searchQuery, ignoreCase = true)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Monthly Report", fontWeight = FontWeight.Bold) },
                navigationIcon = { IconButton(onClick = { navController.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = {
                    IconButton(onClick = {
                        // Passing the classInfo safely to the updated export engine!
                        classInfo?.let { info ->
                            generateAndShareHTML(context, selectedMonthDisplayName, info, rawStudents, records)
                        }
                    }) {
                        Icon(Icons.Default.Share, contentDescription = "Export to HTML")
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize().padding(16.dp)) {

            // --- DROPDOWN MONTH SELECTOR ---
            Box(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = selectedMonthDisplayName,
                    onValueChange = {}, readOnly = true, label = { Text("Select Month") },
                    trailingIcon = { Icon(Icons.Default.ArrowDropDown, null) },
                    modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)
                )
                Box(modifier = Modifier.matchParentSize().clickable { expanded = true })
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    monthOptions.forEachIndexed { index, option ->
                        DropdownMenuItem(
                            text = { Text(option.first) },
                            onClick = { selectedMonthIndex = index; expanded = false }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // --- SEARCH BAR ---
            OutlinedTextField(
                value = searchQuery, onValueChange = { searchQuery = it },
                label = { Text("Search Student") }, leadingIcon = { Icon(Icons.Default.Search, null) },
                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), singleLine = true
            )

            Spacer(modifier = Modifier.height(16.dp))

            if (filteredStudents.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("No students found.", color = Color.Gray) }
            } else {
                LazyColumn {
                    items(filteredStudents, key = { it.id }) { student ->

                        val studentRecords = records.filter { it.studentId == student.id }
                        val present = studentRecords.count { it.status == "Present" }
                        val late = studentRecords.count { it.status == "Late" }
                        val absent = studentRecords.count { it.status == "Absent" }

                        val absentDates = studentRecords.filter { it.status == "Absent" }.joinToString(", ") { it.date }

                        Card(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            elevation = CardDefaults.cardElevation(2.dp), shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text("${student.lastName}, ${student.firstName}", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                                Spacer(modifier = Modifier.height(8.dp))

                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Present: $present", color = Color(0xFF4CAF50), fontWeight = FontWeight.SemiBold)
                                    Text("Late: $late", color = Color(0xFFFF9800), fontWeight = FontWeight.SemiBold)
                                    Text("Absent: $absent", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
                                }

                                // Show exact absent dates if they exist
                                if (absent > 0) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text("Dates Absent:", fontSize = 12.sp, color = Color.Gray)
                                    Text(absentDates, fontSize = 14.sp, color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Medium)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}