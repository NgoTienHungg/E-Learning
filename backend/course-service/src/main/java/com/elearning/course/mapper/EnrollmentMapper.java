package com.elearning.course.mapper;

import com.elearning.course.dto.response.EnrollmentResponse;
import com.elearning.course.entity.Enrollment;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.NullValuePropertyMappingStrategy;

@Mapper(componentModel = "spring", nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
public interface EnrollmentMapper {

    @Mapping(target = "studentName", ignore = true)
    @Mapping(target = "courseId", source = "course.id")
    @Mapping(target = "courseTitle", source = "course.title")
    @Mapping(target = "courseThumbnailUrl", source = "course.thumbnailUrl")
    EnrollmentResponse toResponse(Enrollment enrollment);
}
