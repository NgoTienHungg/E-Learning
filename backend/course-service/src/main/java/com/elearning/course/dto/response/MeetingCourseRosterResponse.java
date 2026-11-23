package com.elearning.course.dto.response;

import lombok.Builder;
import lombok.Value;

import java.util.List;

@Value
@Builder
public class MeetingCourseRosterResponse {
    String courseId;
    String courseTitle;
    String teacherId;
    List<String> studentIds;
}
