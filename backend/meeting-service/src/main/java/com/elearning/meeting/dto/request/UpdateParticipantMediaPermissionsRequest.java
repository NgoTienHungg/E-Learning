package com.elearning.meeting.dto.request;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class UpdateParticipantMediaPermissionsRequest {

    @NotNull
    private Boolean canPublishMicrophone;

    @NotNull
    private Boolean canPublishCamera;
}
