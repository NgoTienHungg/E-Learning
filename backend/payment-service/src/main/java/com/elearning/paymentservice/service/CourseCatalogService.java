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
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Khóa học chưa được phát hành");
        }
        if (Boolean.TRUE.equals(course.getIsFree())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Khóa học miễn phí không cần thanh toán");
        }
        BigDecimal price = course.getPrice();
        if (price == null || price.signum() <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Giá khóa học phải lớn hơn 0");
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
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy khóa học");
        }
        CourseDetails course = courseCatalogMapper.toCourseDetails(catalogCourse);
        if (!courseId.equals(course.getId())) {
            throw new IllegalStateException("Dịch vụ khóa học trả về dữ liệu khóa học không hợp lệ");
        }
        return course;
    }
}
