package com.elearning.media.dto.request;

import jakarta.validation.constraints.NotEmpty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class ConfirmFileRequest {

    @NotEmpty(message = "File names list must not be empty")
    private List<String> fileNames;
}
