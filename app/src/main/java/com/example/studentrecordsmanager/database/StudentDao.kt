package com.example.studentrecordsmanager.database

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface StudentDao {
    @Insert
    suspend fun insertClass(schoolClass: SchoolClass)

    @Query("SELECT * FROM classes ORDER BY className ASC")
    fun getAllClasses(): Flow<List<SchoolClass>>

    @Query("SELECT * FROM classes WHERE id = :classId")
    suspend fun getClassById(classId: Int): SchoolClass?

    @Insert
    suspend fun insertStudent(student: Student)

    @Update
    suspend fun updateStudent(student: Student)

    @Update
    suspend fun updateStudents(students: List<Student>)

    @Delete
    suspend fun deleteStudent(student: Student)

    @Query("SELECT * FROM students WHERE classId = :classId ORDER BY lastName ASC")
    fun getStudentsByClass(classId: Int): Flow<List<Student>>

    @Query("SELECT * FROM students WHERE id = :studentId")
    suspend fun getStudentById(studentId: Int): Student?

    @Query("SELECT * FROM students WHERE classId = :classId AND (lastName LIKE '%' || :searchQuery || '%' OR id LIKE '%' || :searchQuery || '%')")
    fun searchStudentsInClass(classId: Int, searchQuery: String): Flow<List<Student>>

    // --- NEW: ATTENDANCE QUERIES ---
    @Insert(onConflict = OnConflictStrategy.REPLACE) // If record exists for today, it gracefully updates it
    suspend fun insertAttendance(record: AttendanceRecord)

    @Query("SELECT * FROM attendance WHERE classId = :classId AND date = :date")
    fun getAttendanceByDate(classId: Int, date: String): Flow<List<AttendanceRecord>>

    @Query("SELECT * FROM attendance WHERE classId = :classId AND date LIKE :monthPrefix || '%'")
    fun getAttendanceForMonth(classId: Int, monthPrefix: String): Flow<List<AttendanceRecord>>
}