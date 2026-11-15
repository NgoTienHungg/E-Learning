package com.elearning.paymentservice.service;

import com.elearning.paymentservice.client.CourseCatalogClient;
import com.elearning.paymentservice.dto.response.CourseCatalogApiResponse;
import com.elearning.paymentservice.dto.response.CourseCatalogResponse;
import com.elearning.paymentservice.dto.response.CourseDetails;
import com.elearning.paymentservice.mapper.CourseCatalogMapper;
import feign.FeignException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;

@Service
public class CourseCatalogService {
    private final CourseCatalogClient courseCatalogClient;
    private final CourseCatalogMapper courseCatalogMapper;

    public CourseCatalogService(CourseCatalogClient courseCatalogClient, CourseCatalogMapper courseCatalogMapper) {
        this.courseCatalogClient = courseCatalogClient;
        this.courseCatalogMapper = courseCatalogMapper;
    }

    public CourseDetails getPublishedCourse(String courseId) {
        CourseDetails course = getCourseDetails(courseId);
        if (!"PUBLISHED".equals(course.getPublishStatus())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Course is not published");
        }
        if (Boolean.TRUE.equals(course.getIsFree())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Free courses do not require payment");
        }
        BigDecimal price = course.getPrice();
        if (price == null || price.signum() <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Course price must be greater than zero");
        }
        return course;
    }

    public CourseDetails getCourseDetails(String courseId) {
        CourseCatalogApiResponse response;
        try {
            response = courseCatalogClient.getCourse(courseId);
        } catch (FeignException exception) {
            if (exception.status() != HttpStatus.NOT_FOUND.value()) {
                throw exception;
            }
            response = courseCatalogClient.getAdminCourse(courseId);
        }
        CourseCatalogResponse catalogCourse = response == null ? null : response.getData();
        if (catalogCourse == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Course was not found");
        }
        CourseDetails course = courseCatalogMapper.toCourseDetails(catalogCourse);
        if (!courseId.equals(course.getId())) {
            throw new IllegalStateException("Course service returned an unexpected course");
        }
        return course;
    }
}
