package com.elearning.course.mapper;

import com.elearning.course.dto.request.ChapterCreationRequest;
import com.elearning.course.dto.request.ChapterUpdateRequest;
import com.elearning.course.dto.response.ChapterResponse;
import com.elearning.course.entity.Chapter;
import org.mapstruct.*;

@Mapper(componentModel = "spring", uses = {LessonMapper.class}, nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
public interface ChapterMapper {

    @Mapping(target = "courseId", source = "course.id")
    @Mapping(target = "lessons", source = "lessons")
    ChapterResponse toResponse(Chapter chapter);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "course", ignore = true)
    @Mapping(target = "lessons", ignore = true)
    Chapter toEntity(ChapterCreationRequest request);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "course", ignore = true)
    @Mapping(target = "lessons", ignore = true)
    void updateChapterFromRequest(ChapterUpdateRequest request, @MappingTarget Chapter chapter);
}
