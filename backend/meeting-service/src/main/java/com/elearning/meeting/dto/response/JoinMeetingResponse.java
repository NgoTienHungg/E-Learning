package com.elearning.meeting.dto.response;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class JoinMeetingResponse {
    private final String serverUrl;
    private final String roomName;
    private final String displayName;
    private final String token;
}
