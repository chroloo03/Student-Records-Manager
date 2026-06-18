package com.example.studentrecordsmanager.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "classes")
data class SchoolClass(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    val className: String,
    val schoolYear: String = "",
    val subjects: String = ""
)