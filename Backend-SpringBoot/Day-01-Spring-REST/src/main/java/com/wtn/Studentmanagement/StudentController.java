package com.wtn.Studentmanagement;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/students")
public class StudentController {

    private final List<Student> students = new ArrayList<>();

    // GET all students
    @GetMapping
    public List<Student> getAllStudents() {
        return students;
    }

    // GET student by ID
    @GetMapping("/{id}")
    public ResponseEntity<Student> getStudentById(
            @PathVariable int id) {

        return students.stream()
                .filter(s -> s.getStudentId() == id)
                .findFirst()
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    // POST add student
    @PostMapping
    public ResponseEntity<Student> addStudent(
            @RequestBody Student student) {

        students.add(student);

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(student);
    }

    // PUT update student
    @PutMapping("/{id}")
    public ResponseEntity<Student> updateStudent(
            @PathVariable int id,
            @RequestBody Student updatedStudent) {

        for (Student student : students) {
            if (student.getStudentId() == id) {
                student.setStudentName(updatedStudent.getStudentName());
                student.setDepartment(updatedStudent.getDepartment());
                student.setEmail(updatedStudent.getEmail());
                student.setMarks(updatedStudent.getMarks());

                return ResponseEntity.ok(student);
            }
        }

        return ResponseEntity.notFound().build();
    }

    // DELETE student
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteStudent(
            @PathVariable int id) {

        boolean removed = students.removeIf(
                student -> student.getStudentId() == id);

        if (removed) {
            return ResponseEntity.noContent().build();
        }

        return ResponseEntity.notFound().build();
    }

}
