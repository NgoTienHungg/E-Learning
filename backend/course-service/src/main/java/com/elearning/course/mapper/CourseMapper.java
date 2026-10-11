package com.elearning.course.mapper;

import com.elearning.course.dto.request.CourseCreationRequest;
import com.elearning.course.dto.request.CourseUpdateRequest;
import com.elearning.course.dto.response.CourseResponse;
import com.elearning.course.entity.Course;
import elearning.common.mapper.GenericMapper;
import org.mapstruct.*;

@Mapper(componentModel = "spring", nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
public interface CourseMapper extends GenericMapper<Course, CourseResponse> {

    @Override
    CourseResponse toDto(Course course);

    default CourseResponse toResponse(Course course) {
        return toDto(course);
    }

    @Mapping(target = "publishStatus", constant = "DRAFT") // Mặc định khi tạo là DRAFT
    Course toEntity(CourseCreationRequest request);

    // Update entity có sẵn từ Request, bỏ qua các trường null
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "teacherId", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    void updateCourseFromRequest(CourseUpdateRequest request, @MappingTarget Course course);
}
