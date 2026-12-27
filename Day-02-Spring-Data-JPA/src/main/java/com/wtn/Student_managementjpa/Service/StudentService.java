
package com.wtn.Student_managementjpa.Service;

import com.wtn.Student_managementjpa.Entity.Student;
import com.wtn.Student_managementjpa.repository.StudentRepository;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
public class StudentService {

    private final StudentRepository studentRepository;

    public StudentService(StudentRepository studentRepository) {
        this.studentRepository = studentRepository;
    }

    public Student saveStudent(Student student) {
        return studentRepository.save(student);
    }

    public List<Student> getAllStudents() {
        return studentRepository.findAll();
    }

    public Optional<Student> getStudentById(Long id) {
        return studentRepository.findById(id);
    }

    public void deleteStudent(Long id) {
        studentRepository.deleteById(id);
    }

    public List<Student> getStudentsByDepartment(String department) {
        return studentRepository.findByDepartment(department);
    }

    public List<Student> getStudentsByName(String studentName) {
        return studentRepository.findByStudentName(studentName);
    }

    public List<Student> getStudentsWithMarksGreaterThan(double marks) {
        return studentRepository.findByMarksGreaterThan(marks);
    }
}
