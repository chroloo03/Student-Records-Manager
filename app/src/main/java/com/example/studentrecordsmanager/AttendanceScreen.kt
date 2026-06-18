package com.example.studentrecordsmanager

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.example.studentrecordsmanager.database.AttendanceRecord
import java.text.SimpleDateFormat
import java.util.*
import androidx.compose.ui.platform.LocalLocale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AttendanceScreen(navController: NavController, viewModel: StudentViewModel, classId: Int) {
    // Formatting today's date
    val locale = LocalLocale.current.platformLocale
    val dateFormat = remember { SimpleDateFormat("yyyy-MM-dd", locale) }
    val displayFormat = remember { SimpleDateFormat("MMMM dd, yyyy", locale) }
    val todayRaw = dateFormat.format(Date())
    val todayDisplay = displayFormat.format(Date())

    // Pulling students (already sorted by last name via DAO) and today's attendance
    val students by viewModel.getStudentsInClass(classId).collectAsState(initial = emptyList())
    val attendanceRecords by viewModel.getAttendance(classId, todayRaw).collectAsState(initial = emptyList())

    // Map existing attendance to student IDs for quick lookup
    val attendanceMap = attendanceRecords.associate { it.studentId to it.status }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Daily Attendance", fontWeight = FontWeight.Bold) },
                navigationIcon = { IconButton(onClick = { navController.popBackStack() }) { Icon(Icons.Default.ArrowBack, "Back") } }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {

            // Header
            Card(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Today's Date", fontSize = 14.sp, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f))
                    Text(todayDisplay, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }

            // Student List
            if (students.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("No students in this class.", color = Color.Gray) }
            } else {
                LazyColumn(modifier = Modifier.padding(horizontal = 16.dp)) {
                    items(students, key = { it.id }) { student ->

                        val currentStatus = attendanceMap[student.id] ?: "Present" // Defaults to Present
                        val fullName = "${student.lastName}, ${student.firstName}"

                        Card(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            elevation = CardDefaults.cardElevation(1.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(fullName, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                                Spacer(modifier = Modifier.height(12.dp))

                                // Three-way toggle buttons
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    AttendanceChip("Present", currentStatus == "Present", Color(0xFF4CAF50)) {
                                        viewModel.saveAttendance(AttendanceRecord(studentId = student.id, classId = classId, date = todayRaw, status = "Present"))
                                    }
                                    AttendanceChip("Late", currentStatus == "Late", Color(0xFFFF9800)) {
                                        viewModel.saveAttendance(AttendanceRecord(studentId = student.id, classId = classId, date = todayRaw, status = "Late"))
                                    }
                                    AttendanceChip("Absent", currentStatus == "Absent", MaterialTheme.colorScheme.error) {
                                        viewModel.saveAttendance(AttendanceRecord(studentId = student.id, classId = classId, date = todayRaw, status = "Absent"))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// Custom UI Component for the selectable attendance chips
@Composable
fun RowScope.AttendanceChip(label: String, isSelected: Boolean, activeColor: Color, onClick: () -> Unit) {
    val bgColor = if (isSelected) activeColor else MaterialTheme.colorScheme.surfaceVariant
    val contentColor = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant

    Box(
        modifier = Modifier
            .weight(1f)
            .padding(horizontal = 4.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bgColor)
            .clickable { onClick() }
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (isSelected) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
            }
            Text(label, color = contentColor, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
    }
}