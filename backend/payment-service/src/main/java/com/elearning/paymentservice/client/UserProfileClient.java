package com.elearning.paymentservice.client;

import com.elearning.paymentservice.dto.response.UserProfileApiResponse;
import com.elearning.paymentservice.dto.response.UserProfileSearchApiResponse;
import com.elearning.paymentservice.dto.response.UserProfileResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

@FeignClient(name = "auth-service", contextId = "userProfileClient", path = "/users")
public interface UserProfileClient {
    @GetMapping("/admin/{userId}")
    UserProfileApiResponse getAdminUser(@PathVariable("userId") String userId);

    @GetMapping("/admin/search")
    UserProfileSearchApiResponse searchAdminUsers(
            @RequestParam("query") String query,
            @RequestParam("page") int page,
            @RequestParam("size") int size);
}
