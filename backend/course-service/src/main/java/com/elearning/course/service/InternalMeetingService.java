package com.elearning.course.service;

import com.elearning.course.dto.response.MeetingCourseRosterResponse;
import com.elearning.course.entity.Course;
import com.elearning.course.repository.CourseRepository;
import com.elearning.course.repository.EnrollmentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
@RequiredArgsConstructor
public class InternalMeetingService {
    private final CourseRepository courseRepository;
    private final EnrollmentRepository enrollmentRepository;

    @Transactional(readOnly = true)
    public MeetingCourseRosterResponse getCourseRoster(String courseId) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Course not found"));
        return MeetingCourseRosterResponse.builder()
                .courseId(course.getId())
                .courseTitle(course.getTitle())
                .teacherId(course.getTeacherId())
                .studentIds(enrollmentRepository.findEnrolledStudentIdsByCourseId(courseId))
                .build();
    }

    @Transactional(readOnly = true)
    public List<String> getStudentCourseIds(String studentId) {
        return enrollmentRepository.findEnrolledCourseIdsByStudentId(studentId);
    }
}
