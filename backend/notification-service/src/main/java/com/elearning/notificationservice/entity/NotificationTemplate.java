//package com.elearning.notificationservice.entity;
//
//import jakarta.persistence.Column;
//import jakarta.persistence.Entity;
//import jakarta.persistence.GeneratedValue;
//import jakarta.persistence.GenerationType;
//import jakarta.persistence.Id;
//import jakarta.persistence.Table;
//import lombok.AllArgsConstructor;
//import lombok.Builder;
//import lombok.Getter;
//import lombok.NoArgsConstructor;
//import lombok.Setter;
//import org.hibernate.annotations.UpdateTimestamp;
//
//import java.time.LocalDateTime;
//
//@Entity
//@Table(name = "notification_templates")
//@Getter
//@Setter
//@NoArgsConstructor
//@AllArgsConstructor
//@Builder
//public class NotificationTemplate {
//    @Id
//    @GeneratedValue(strategy = GenerationType.UUID)
//    @Column(name = "id", updatable = false, nullable = false, length = 36)
//    private String id;
//
//    @Column(name = "template_code", nullable = false, unique = true, length = 100)
//    private String templateCode;
//
//    @Column(name = "subject_template", nullable = false, length = 500)
//    private String subjectTemplate;
//
//    @Column(name = "body_template", nullable = false, columnDefinition = "TEXT")
//    private String bodyTemplate;
//
//    @UpdateTimestamp
//    @Column(name = "updated_at")
//    private LocalDateTime updatedAt;
//}
