package com.elearning.paymentservice.dto.response;

import elearning.common.dto.MetaData;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
@NoArgsConstructor
public class UserProfileSearchApiResponse {
    private List<UserProfileResponse> data;
    private MetaData metadata;
}
