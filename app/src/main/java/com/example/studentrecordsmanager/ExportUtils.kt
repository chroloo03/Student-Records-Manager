package com.example.studentrecordsmanager

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.example.studentrecordsmanager.database.AttendanceRecord
import com.example.studentrecordsmanager.database.SchoolClass
import com.example.studentrecordsmanager.database.Student
import java.io.File
import java.io.FileWriter

// --- ENGINE 1: ATTENDANCE EXPORT ---
fun generateAndShareHTML(context: Context, monthDisplay: String, classInfo: SchoolClass, students: List<Student>, records: List<AttendanceRecord>) {
    try {
        val exportDir = File(context.cacheDir, "exports")
        if (!exportDir.exists()) exportDir.mkdirs()

        val safeMonthName = monthDisplay.replace(" ", "_")
        val file = File(exportDir, "Attendance_Report_${classInfo.className}_$safeMonthName.html")
        val writer = FileWriter(file)

        val htmlHeader = """
            <!DOCTYPE html>
            <html>
            <head>
                <title>Attendance Report - $monthDisplay</title>
                <style>
                    body { font-family: Arial, sans-serif; padding: 20px; }
                    h2 { color: #2C3E50; text-align: center; margin-bottom: 5px; }
                    h4 { color: #7F8C8D; text-align: center; margin-top: 0px; }
                    table { width: 100%; border-collapse: collapse; margin-top: 20px; }
                    th, td { border: 1px solid #BDC3C7; padding: 12px; text-align: left; }
                    th { background-color: #34495E; color: white; font-weight: bold; }
                    tr:nth-child(even) { background-color: #F9F9F9; }
                    .absent-text { color: #E74C3C; font-weight: bold; }
                </style>
            </head>
            <body>
                <h2>Monthly Attendance Report: $monthDisplay</h2>
                <h4>Class: ${classInfo.className} | School Year: ${classInfo.schoolYear}</h4>
                <table>
                    <tr>
                        <th>Student ID</th>
                        <th>Name</th>
                        <th>Present</th>
                        <th>Late</th>
                        <th>Absent</th>
                        <th>Specific Dates Absent</th>
                    </tr>
        """.trimIndent()

        writer.append(htmlHeader)

        students.sortedBy { it.lastName }.forEach { student ->
            val studentRecords = records.filter { it.studentId == student.id }
            val presentCount = studentRecords.count { it.status == "Present" }
            val lateCount = studentRecords.count { it.status == "Late" }
            val absentCount = studentRecords.count { it.status == "Absent" }
            val absentDates = studentRecords.filter { it.status == "Absent" }.joinToString(", ") { it.date }
            val displayDates = if (absentDates.isEmpty()) "None" else absentDates

            writer.append("""
                <tr>
                    <td>${student.id}</td>
                    <td>${student.lastName}, ${student.firstName}</td>
                    <td>$presentCount</td>
                    <td>$lateCount</td>
                    <td class="${if (absentCount > 0) "absent-text" else ""}">$absentCount</td>
                    <td>$displayDates</td>
                </tr>
            """.trimIndent())
        }

        writer.append("\n</table></body></html>")
        writer.flush()
        writer.close()

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/html"
            putExtra(Intent.EXTRA_SUBJECT, "Attendance Report - $monthDisplay")
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        context.startActivity(Intent.createChooser(shareIntent, "Share Attendance Report"))

    } catch (e: Exception) { e.printStackTrace() }
}

// --- ENGINE 2: DYNAMIC SUBJECT GRADES EXPORT ---
fun generateAndShareGradesHTML(context: Context, classInfo: SchoolClass, students: List<Student>) {
    try {
        val exportDir = File(context.cacheDir, "exports")
        if (!exportDir.exists()) exportDir.mkdirs()

        val safeClassName = classInfo.className.replace(" ", "_")
        val file = File(exportDir, "Class_Grades_$safeClassName.html")
        val writer = FileWriter(file)

        // Parse subjects dynamically
        val subjects = classInfo.subjects.split(",").map { it.trim() }.filter { it.isNotEmpty() }

        var tableHeaders = "<th>ID</th><th>Student Name</th>"
        subjects.forEach { tableHeaders += "<th>$it (Final Avg)</th>" }
        tableHeaders += "<th>Overall Average</th>"

        val htmlHeader = """
            <!DOCTYPE html>
            <html>
            <head>
                <title>Grades Report - ${classInfo.className}</title>
                <style>
                    body { font-family: Arial, sans-serif; padding: 20px; }
                    h2 { color: #2C3E50; text-align: center; margin-bottom: 5px; }
                    h4 { color: #7F8C8D; text-align: center; margin-top: 0px; }
                    table { width: 100%; border-collapse: collapse; margin-top: 20px; }
                    th, td { border: 1px solid #BDC3C7; padding: 12px; text-align: center; }
                    th { background-color: #2980B9; color: white; font-weight: bold; }
                    td:nth-child(2) { text-align: left; font-weight: bold; }
                    tr:nth-child(even) { background-color: #F9F9F9; }
                    .failing { color: #E74C3C; font-weight: bold; }
                </style>
            </head>
            <body>
                <h2>Academic Grades Report</h2>
                <h4>Class: ${classInfo.className} | School Year: ${classInfo.schoolYear}</h4>
                <table>
                    <tr>$tableHeaders</tr>
        """.trimIndent()

        writer.append(htmlHeader)

        students.sortedBy { it.lastName }.forEach { s ->
            val parsedGrades = parseSubjectGrades(s.subjectGrades, subjects)

            var rowContent = "<td>${s.id}</td><td>${s.lastName}, ${s.firstName}</td>"

            var totalAvgSum = 0.0
            var completedSubjects = 0

            subjects.forEach { subj ->
                val sg = parsedGrades.find { it.subjectName == subj }
                val p1 = sg?.q1?.toIntOrNull() ?: 0; val p2 = sg?.q2?.toIntOrNull() ?: 0
                val p3 = sg?.q3?.toIntOrNull() ?: 0; val p4 = sg?.q4?.toIntOrNull() ?: 0

                if (p1 != 0 && p2 != 0 && p3 != 0 && p4 != 0) {
                    val subjAvg = (p1 + p2 + p3 + p4) / 4.0
                    totalAvgSum += subjAvg
                    completedSubjects++
                    val formatAvg = "%.2f".format(subjAvg)
                    rowContent += if (subjAvg < 75) "<td><span class='failing'>$formatAvg</span></td>" else "<td>$formatAvg</td>"
                } else {
                    rowContent += "<td>Inc</td>"
                }
            }

            val finalOverallStr = if (completedSubjects == subjects.size && subjects.isNotEmpty()) {
                val overallAvg = totalAvgSum / subjects.size
                val formatOverall = "%.2f".format(overallAvg)
                if (overallAvg < 75) "<span class='failing'>$formatOverall</span>" else formatOverall
            } else {
                "Incomplete"
            }

            rowContent += "<td>$finalOverallStr</td>"

            writer.append("<tr>$rowContent</tr>\n")
        }

        writer.append("</table></body></html>")
        writer.flush()
        writer.close()

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/html"
            putExtra(Intent.EXTRA_SUBJECT, "Grades Report - ${classInfo.className}")
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        context.startActivity(Intent.createChooser(shareIntent, "Share Grades Report"))
    } catch (e: Exception) { e.printStackTrace() }
}