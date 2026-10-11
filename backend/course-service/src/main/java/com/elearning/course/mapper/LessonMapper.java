package com.elearning.course.mapper;

import com.elearning.course.dto.request.LessonCreationRequest;
import com.elearning.course.dto.request.LessonUpdateRequest;
import com.elearning.course.dto.response.LessonResponse;
import com.elearning.course.entity.Lesson;
import org.mapstruct.*;

@Mapper(componentModel = "spring", nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
public interface LessonMapper {

    @Mapping(target = "chapterId", source = "chapter.id")
    LessonResponse toResponse(Lesson lesson);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "chapter", ignore = true)
    Lesson toEntity(LessonCreationRequest request);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "chapter", ignore = true)
    void updateLessonFromRequest(LessonUpdateRequest request, @MappingTarget Lesson lesson);
}
