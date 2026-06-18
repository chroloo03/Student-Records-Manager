package com.example.studentrecordsmanager.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "students")
data class Student(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    val classId: Int,
    val firstName: String,
    val middleName: String,
    val lastName: String,
    val gender: String,
    val quizScores: String = "",
    val subjectGrades: String = ""
)