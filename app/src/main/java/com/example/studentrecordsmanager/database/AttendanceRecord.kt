package com.example.studentrecordsmanager.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "attendance",
    indices = [Index(value = ["studentId", "date"], unique = true)] // Ensures only one record per student per day
)
data class AttendanceRecord(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    val studentId: Int,
    val classId: Int,
    val date: String, // Stored as "YYYY-MM-DD"
    val status: String // "Present", "Absent", "Late"
)