
package com.wtn.Student_managementjpa.Controller;

import com.wtn.Student_managementjpa.Entity.Student;
import com.wtn.Student_managementjpa.Service.StudentService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/students")
public class StudentController {

    private final StudentService studentService;

    public StudentController(StudentService studentService) {
        this.studentService = studentService;
    }

    @PostMapping
    public Student addStudent(@RequestBody Student student) {
        return studentService.saveStudent(student);
    }

    @GetMapping
    public List<Student> getAllStudents() {
        return studentService.getAllStudents();
    }

    @GetMapping("/{id}")
    public ResponseEntity<Student> getStudentById(@PathVariable Long id) {
        return studentService.getStudentById(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteStudent(@PathVariable Long id) {
        studentService.deleteStudent(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/department/{department}")
    public List<Student> getStudentsByDepartment(@PathVariable String department) {
        return studentService.getStudentsByDepartment(department);
    }

    @GetMapping("/name/{studentName}")
    public List<Student> getStudentsByName(@PathVariable String studentName) {
        return studentService.getStudentsByName(studentName);
    }

    @GetMapping("/marks/{marks}")
    public List<Student> getStudentsWithMarksGreaterThan(@PathVariable double marks) {
        return studentService.getStudentsWithMarksGreaterThan(marks);
    }
}
