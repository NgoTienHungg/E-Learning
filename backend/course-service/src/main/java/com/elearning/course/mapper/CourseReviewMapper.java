package com.elearning.course.mapper;

import com.elearning.course.dto.request.CourseReviewCreationRequest;
import com.elearning.course.dto.response.CourseReviewResponse;
import com.elearning.course.entity.CourseReview;
import org.mapstruct.*;

@Mapper(componentModel = "spring", nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
public interface CourseReviewMapper {

    @Mapping(target = "courseId", source = "course.id")
    CourseReviewResponse toResponse(CourseReview review);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "course", ignore = true)
    @Mapping(target = "studentId", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    CourseReview toEntity(CourseReviewCreationRequest request);
}
