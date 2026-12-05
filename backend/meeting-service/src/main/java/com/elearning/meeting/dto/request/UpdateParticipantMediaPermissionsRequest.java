package com.elearning.meeting.dto.request;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class UpdateParticipantMediaPermissionsRequest {

    @NotNull(message = "Quyền phát micro không được để trống")
    private Boolean canPublishMicrophone;

    @NotNull(message = "Quyền phát camera không được để trống")
    private Boolean canPublishCamera;
}
