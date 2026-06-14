package com.example.studentrecordsmanager.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "students")
data class Student(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    val classId: Int,
    val firstName: String,
    val middleName: String = "", // NEW: Optional, defaults to empty
    val lastName: String,
    val gender: String = "",     // NEW: Gender selection
    val quizScores: String,
    val q1: Int,
    val q2: Int,
    val q3: Int,
    val q4: Int
)