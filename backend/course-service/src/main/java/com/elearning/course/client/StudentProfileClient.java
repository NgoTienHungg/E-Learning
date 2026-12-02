package com.elearning.course.client;

import com.elearning.course.dto.response.StudentNameResponse;
import elearning.common.dto.ApiResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;

import java.util.List;

@FeignClient(name = "auth-service", contextId = "studentProfileClient", path = "/users")
public interface StudentProfileClient {
    @PostMapping("/internal/student-names")
    ApiResponse<List<StudentNameResponse>> getStudentNames(
            @RequestHeader("X-Internal-Api-Key") String apiKey,
            @RequestBody List<String> userIds);
}
