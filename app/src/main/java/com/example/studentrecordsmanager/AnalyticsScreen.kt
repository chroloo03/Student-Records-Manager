package com.example.studentrecordsmanager

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.example.studentrecordsmanager.database.SchoolClass

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalyticsScreen(navController: NavController, viewModel: StudentViewModel, classId: Int) {
    val rawStudents by viewModel.getStudentsInClass(classId).collectAsState(initial = emptyList())
    var classInfo by remember { mutableStateOf<SchoolClass?>(null) }

    LaunchedEffect(classId) { classInfo = viewModel.getClassInfo(classId) }

    val classSubjects = classInfo?.subjects?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList()

    // Aggregate Data for Charts
    var q1Total = 0.0; var q1Count = 0
    var q2Total = 0.0; var q2Count = 0
    var q3Total = 0.0; var q3Count = 0
    var q4Total = 0.0; var q4Count = 0

    var excellent = 0; var good = 0; var average = 0; var failing = 0

    rawStudents.forEach { student ->
        val parsedGrades = parseSubjectGrades(student.subjectGrades, classSubjects)
        var studentTotal = 0.0
        var studentCompletedQuarters = 0

        parsedGrades.forEach { sg ->
            val p1 = sg.q1.toIntOrNull() ?: 0; val p2 = sg.q2.toIntOrNull() ?: 0
            val p3 = sg.q3.toIntOrNull() ?: 0; val p4 = sg.q4.toIntOrNull() ?: 0

            if (p1 > 0) { q1Total += p1; q1Count++ }
            if (p2 > 0) { q2Total += p2; q2Count++ }
            if (p3 > 0) { q3Total += p3; q3Count++ }
            if (p4 > 0) { q4Total += p4; q4Count++ }

            if (p1 > 0 && p2 > 0 && p3 > 0 && p4 > 0) {
                studentTotal += (p1 + p2 + p3 + p4) / 4.0
                studentCompletedQuarters++
            }
        }

        // Calculate distribution bucket if student has completed at least one full subject
        if (studentCompletedQuarters > 0) {
            val studentFinalAvg = studentTotal / studentCompletedQuarters
            when {
                studentFinalAvg >= 90 -> excellent++
                studentFinalAvg in 80.0..89.99 -> good++
                studentFinalAvg in 75.0..79.99 -> average++
                else -> failing++
            }
        }
    }

    val q1Avg = if (q1Count > 0) (q1Total / q1Count).toFloat() else 0f
    val q2Avg = if (q2Count > 0) (q2Total / q2Count).toFloat() else 0f
    val q3Avg = if (q3Count > 0) (q3Total / q3Count).toFloat() else 0f
    val q4Avg = if (q4Count > 0) (q4Total / q4Count).toFloat() else 0f

    val trajectoryData = listOf(q1Avg, q2Avg, q3Avg, q4Avg)
    val hasTrajectoryData = trajectoryData.any { it > 0f }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Class Analytics", fontWeight = FontWeight.Bold) },
                navigationIcon = { IconButton(onClick = { navController.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState())) {

            Text("Grade Trajectory", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Text("Class average progression across quarters", fontSize = 14.sp, color = Color.Gray)
            Spacer(modifier = Modifier.height(16.dp))

            Card(modifier = Modifier.fillMaxWidth().height(250.dp), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                if (hasTrajectoryData) {
                    LineChart(data = trajectoryData, modifier = Modifier.fillMaxSize().padding(24.dp))
                } else {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Not enough data to display trajectory.", color = Color.Gray) }
                }
            }

            Spacer(modifier = Modifier.height(32.dp))

            Text("Performance Distribution", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Text("Based on final overall averages", fontSize = 14.sp, color = Color.Gray)
            Spacer(modifier = Modifier.height(16.dp))

            val totalDistributed = excellent + good + average + failing
            Card(modifier = Modifier.fillMaxWidth().height(250.dp), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                if (totalDistributed > 0) {
                    BarChart(
                        data = listOf(excellent, good, average, failing),
                        labels = listOf("90-100", "80-89", "75-79", "<75"),
                        colors = listOf(Color(0xFF4CAF50), Color(0xFF2196F3), Color(0xFFFF9800), MaterialTheme.colorScheme.error),
                        modifier = Modifier.fillMaxSize().padding(24.dp)
                    )
                } else {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Awaiting final quarterly grades.", color = Color.Gray) }
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

// --- NATIVE COMPOSE CANVAS LINE CHART ---
@Composable
fun LineChart(data: List<Float>, modifier: Modifier = Modifier) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val animationProgress = remember { Animatable(0f) }

    LaunchedEffect(data) {
        animationProgress.animateTo(1f, animationSpec = tween(1500))
    }

    // Filter out 0s to scale the graph dynamically
    val validData = data.filter { it > 0f }
    val minVal = (validData.minOrNull() ?: 75f) - 5f
    val maxVal = 100f
    val range = maxVal - minVal

    Column(modifier = modifier) {
        Canvas(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val width = size.width
            val height = size.height
            val xStep = width / (data.size - 1).coerceAtLeast(1)

            val path = Path()
            var started = false

            data.forEachIndexed { index, value ->
                if (value > 0f) {
                    val x = index * xStep
                    // Calculate Y position (invert because Canvas Y=0 is at the top)
                    val y = height - ((value - minVal) / range * height)

                    if (!started) {
                        path.moveTo(x, y)
                        started = true
                    } else {
                        path.lineTo(x, y)
                    }

                    // Draw the data points
                    drawCircle(color = primaryColor, radius = 6.dp.toPx(), center = Offset(x, y))
                }
            }

            // Draw the line with animation
            drawPath(
                path = path,
                color = primaryColor.copy(alpha = animationProgress.value),
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // X-Axis Labels
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Q1", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.Gray)
            Text("Q2", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.Gray)
            Text("Q3", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.Gray)
            Text("Q4", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.Gray)
        }
    }
}

// --- NATIVE COMPOSE CANVAS BAR CHART ---
@Composable
fun BarChart(data: List<Int>, labels: List<String>, colors: List<Color>, modifier: Modifier = Modifier) {
    val maxCount = data.maxOrNull()?.coerceAtLeast(1) ?: 1
    val animationProgress = remember { Animatable(0f) }

    LaunchedEffect(data) {
        animationProgress.animateTo(1f, animationSpec = tween(1000))
    }

    Column(modifier = modifier) {
        Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Bottom) {
            data.forEachIndexed { index, count ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(count.toString(), fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 4.dp))
                    Box(modifier = Modifier.weight(1f, fill = false), contentAlignment = Alignment.BottomCenter) {
                        Canvas(modifier = Modifier.width(32.dp).fillMaxHeight()) {
                            val barHeight = (count.toFloat() / maxCount) * size.height * animationProgress.value
                            drawRoundRect(
                                color = colors[index],
                                topLeft = Offset(0f, size.height - barHeight),
                                size = Size(size.width, barHeight),
                                cornerRadius = CornerRadius(12f, 12f)
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            labels.forEach { label ->
                Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.Gray)
            }
        }
    }
}