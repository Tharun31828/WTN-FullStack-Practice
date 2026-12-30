package com.hms.patient;

import com.hms.common.PageResponse;
import com.hms.patient.PatientDtos.*;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class PatientController {
    private final PatientService patientService;

    @GetMapping("/patients")
    @PreAuthorize("hasAnyRole('ADMIN','DOCTOR','NURSE','RECEPTIONIST','PHARMACIST','LAB_TECH')")
    public PageResponse<PatientDto> listPatients(@RequestParam(required = false) String search,
                                                 @RequestParam(defaultValue = "0") int page,
                                                 @RequestParam(defaultValue = "20") int size) {
        return patientService.listPatients(search, page, size);
    }

    @GetMapping("/patients/me")
    public PatientDto myProfile() {
        return patientService.getMyProfile();
    }

    @GetMapping("/patients/{id}")
    public PatientDto getPatient(@PathVariable String id) {
        return patientService.getPatient(id);
    }

    @PostMapping("/patients")
    @PreAuthorize("hasAnyRole('ADMIN','RECEPTIONIST','DOCTOR','NURSE')")
    public ResponseEntity<PatientDto> createPatient(@Valid @RequestBody PatientRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(patientService.createPatient(req));
    }

    @PutMapping("/patients/{id}")
    public PatientDto updatePatient(@PathVariable String id, @Valid @RequestBody PatientRequest req) {
        return patientService.updatePatient(id, req);
    }

    @GetMapping("/patients/{id}/records")
    public List<MedicalRecordDto> listRecords(@PathVariable String id) {
        return patientService.listRecords(id);
    }

    @PostMapping("/patients/{id}/records")
    @PreAuthorize("hasAnyRole('ADMIN','DOCTOR','NURSE')")
    public ResponseEntity<MedicalRecordDto> createRecord(@PathVariable String id,
                                                         @Valid @RequestBody MedicalRecordRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(patientService.createRecord(id, req));
    }

    @PutMapping("/records/{recordId}")
    @PreAuthorize("hasAnyRole('ADMIN','DOCTOR')")
    public MedicalRecordDto updateRecord(@PathVariable String recordId,
                                         @Valid @RequestBody MedicalRecordRequest req) {
        return patientService.updateRecord(recordId, req);
    }

    @GetMapping("/patients/{id}/documents")
    public List<DocumentDto> listDocuments(@PathVariable String id) {
        return patientService.listDocuments(id);
    }

    @PostMapping(value = "/patients/{id}/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN','DOCTOR','NURSE','LAB_TECH','RECEPTIONIST','PATIENT')")
    public ResponseEntity<DocumentDto> uploadDocument(@PathVariable String id,
                                                      @RequestParam("file") MultipartFile file,
                                                      @RequestParam(defaultValue = "TEST_REPORT") String category,
                                                      @RequestParam(required = false) String title,
                                                      @RequestParam(required = false) String medicalRecordId) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(patientService.uploadDocument(id, file, category, title, medicalRecordId));
    }

    @GetMapping("/documents/{documentId}/download")
    public ResponseEntity<Resource> downloadDocument(@PathVariable String documentId) {
        var dl = patientService.getDocumentForDownload(documentId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(dl.document().getContentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + dl.document().getOriginalFilename().replace("\"", "") + "\"")
                .body(dl.resource());
    }

    @DeleteMapping("/documents/{documentId}")
    @PreAuthorize("hasAnyRole('ADMIN','DOCTOR','LAB_TECH')")
    public Map<String, String> deleteDocument(@PathVariable String documentId) {
        patientService.deleteDocument(documentId);
        return Map.of("message", "Document deleted.");
    }

    @GetMapping("/prescriptions")
    public List<PrescriptionDto> listPrescriptions(@RequestParam(required = false) String patientId) {
        return patientService.listPrescriptions(patientId);
    }

    @PostMapping("/patients/{id}/prescriptions")
    @PreAuthorize("hasAnyRole('ADMIN','DOCTOR')")
    public ResponseEntity<PrescriptionDto> createPrescription(@PathVariable String id,
                                                              @Valid @RequestBody PrescriptionRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(patientService.createPrescription(id, req));
    }
}
