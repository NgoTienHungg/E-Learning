package com.elearning.ai_service.client;

import com.elearning.ai_service.config.AiClientConfiguration;
import feign.Response;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@FeignClient(name = "media-service", configuration = AiClientConfiguration.class)
public interface MediaServiceClient {

    @GetMapping("/media/download")
    Response downloadFile(@RequestParam("objectName") String objectName);
}
