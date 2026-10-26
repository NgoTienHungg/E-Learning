package com.elearning.paymentservice.mapper;

import com.elearning.paymentservice.dto.response.CourseCatalogResponse;
import com.elearning.paymentservice.dto.response.CourseDetails;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface CourseCatalogMapper {
    CourseDetails toCourseDetails(CourseCatalogResponse response);
}
